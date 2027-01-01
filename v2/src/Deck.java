package io.github.ling.echocheck;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.util.regex.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Editable text only. All parts and relationships come from the bundled layout. */
final class Deck {
    static final String MIME="application/vnd.openxmlformats-officedocument.presentationml.presentation";
    static String xml(String s){
        return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }
    static final class Page {
        String title="要点";
        final List<String> lines=new ArrayList<>();
    }
    static List<Page> pages(String input){
        List<Page> pages=new ArrayList<>();
        Page p=new Page();
        for(String raw:input.split("\\r?\\n")){
            String t=raw.replaceAll("[\\x00-\\x1f\\ufffe\\uffff]"," ").trim();
            if(t.isEmpty()||t.matches("[-_*]{3,}"))continue;
            boolean heading=t.matches("^#{1,5}\\s+.+|^\\*\\*[^*]+\\*\\*$|^第.{1,3}页[ ：:].+");
            t=t.replaceFirst("^#{1,5}\\s+","").replace("**","").replaceFirst("^[-*] ","• ").trim();
            if(t.isEmpty())continue;
            if(heading&&t.codePointCount(0,t.length())<=22){
                if(!p.lines.isEmpty()){pages.add(p);p=new Page();}
                if(!p.title.equals("要点"))p.lines.add(p.title);
                p.title=t;continue;
            }
            while(!t.isEmpty()){
                if(p.lines.size()>=7){pages.add(p);Page next=new Page();next.title=p.title;p=next;}
                int end=0,units=0,word=0;
                while(end<t.length()){
                    int cp=t.codePointAt(end);
                    units+=cp<128?1:2;
                    if(units>64)break;
                    end+=Character.charCount(cp);
                    if(Character.isWhitespace(cp)||"，。、；？！".indexOf(cp)>=0)word=end;
                }
                if(end<t.length()&&word>end/2)end=word;
                p.lines.add(t.substring(0,end).trim());t=t.substring(end).trim();
            }
        }
        if(!p.lines.isEmpty()||!p.title.equals("要点")||pages.isEmpty())pages.add(p);
        return pages;
    }
    static void put(ZipOutputStream z,String part,String xml)throws IOException{
        z.putNextEntry(new ZipEntry(part));z.write(xml.getBytes(UTF_8));z.closeEntry();
    }
    static String slide(String base,Page page,int n,int count){
        int pos=base.indexOf("__BODY__"),a=base.lastIndexOf("<a:p>",pos),b=base.indexOf("</a:p>",pos)+6;
        String paragraph=base.substring(a,b);
        StringBuilder body=new StringBuilder();
        for(String s:page.lines)body.append(paragraph.replace("__BODY__",xml(s)));
        return base.substring(0,a).replace("__TITLE__",xml(page.title))+body+
            base.substring(b).replace("__PAGE__",String.format(Locale.ROOT,"%02d   /   %02d",n,count));
    }
    static void write(InputStream source,OutputStream target,String input)throws IOException{
        List<Page> pages=pages(input);
        Map<String,String> parts=new LinkedHashMap<>();
        try(ZipInputStream in=new ZipInputStream(source)){
            ZipEntry e;
            while((e=in.getNextEntry())!=null)if(!e.isDirectory())parts.put(e.getName(),new String(in.readAllBytes(),UTF_8));
        }
        String slide=parts.remove("ppt/slides/slide1.xml"),slideRels=parts.remove("ppt/slides/_rels/slide1.xml.rels");
        String notes=parts.remove("ppt/notesSlides/notesSlide1.xml"),noteRels=parts.remove("ppt/notesSlides/_rels/notesSlide1.xml.rels");
        StringBuilder ids=new StringBuilder(),links=new StringBuilder(),types=new StringBuilder();
        try(ZipOutputStream out=new ZipOutputStream(target)){
            for(int n=1;n<=pages.size();n++){
                String id=n==1?"rId2":"fySlide"+n;
                ids.append("<p:sldId id=\""+(255+n)+"\" r:id=\""+id+"\"/>");
                if(n>1){
                    links.append("<Relationship Id=\""+id+"\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide"+n+".xml\"/>");
                    for(String type:new String[]{"slide","notesSlide"})types.append("<Override PartName=\"/ppt/"+type+"s/"+type+n+".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml."+type+"+xml\"/>");
                }
                put(out,"ppt/slides/slide"+n+".xml",slide(slide,pages.get(n-1),n,pages.size()));
                put(out,"ppt/slides/_rels/slide"+n+".xml.rels",slideRels.replace("notesSlide1.xml","notesSlide"+n+".xml"));
                put(out,"ppt/notesSlides/notesSlide"+n+".xml",notes.replace("<a:t>1</a:t>","<a:t>"+n+"</a:t>"));
                put(out,"ppt/notesSlides/_rels/notesSlide"+n+".xml.rels",noteRels.replace("slide1.xml","slide"+n+".xml"));
            }
            for(Map.Entry<String,String> part:parts.entrySet()){
                String s=part.getValue();
                switch(part.getKey()){
                    case "ppt/presentation.xml":s=s.replaceFirst("(?s)<p:sldIdLst>.*?</p:sldIdLst>","<p:sldIdLst>"+ids+"</p:sldIdLst>");break;
                    case "ppt/_rels/presentation.xml.rels":s=s.replace("</Relationships>",links+"</Relationships>");break;
                    case "[Content_Types].xml":s=s.replace("</Types>",types+"</Types>");break;
                    case "docProps/app.xml":s=s.replace("<Slides>1</Slides>","<Slides>"+pages.size()+"</Slides>").replace("<Notes>1</Notes>","<Notes>"+pages.size()+"</Notes>");break;
                }
                put(out,part.getKey(),s);
            }
        }
    }
}
