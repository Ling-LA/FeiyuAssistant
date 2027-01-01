package io.github.ling.echocheck;

import java.util.*;
import java.text.Normalizer;
import java.util.regex.*;

final class SearchText {
    static final String[] TYPES={"其他","文档","图片","音频","视频","文件夹","压缩包"};
    static String ext(String name){
        int i=name.lastIndexOf('.');return i<0?"":name.substring(i+1).toLowerCase(Locale.ROOT);
    }
    static int kind(String name){
        String x=ext(name);
        if(x.matches("jpg|jpeg|png|webp|heif|heic|avif|bmp|gif|tiff?|dng"))return 2;
        if(x.matches("wav|mp3|m4a|m4b|aac|flac|amr|ogg|oga|opus|wma|awb|weba|silk|caf|ac3"))return 3;
        if(x.matches("mp4|mov|mkv|avi|webm|3gp|flv|m4v|wmv|mpeg|ts|rmvb|mpg|m2ts"))return 4;
        if(x.matches("zip|7z|rar|gz|tar|xz|bz2|tgz|iso"))return 6;
        if(document(x)||x.matches("doc|xls|ppt|pages|rtf|wps|et|key|numbers|ofd|mobi|azw3"))return 1;
        return 0;
    }
    static boolean document(String x){
        return x.matches("txt|text|md|markdown|csv|tsv|log|srt|ass|lrc|vtt|htm|html|xhtml|xml|json|jsonl|yml|yaml|ini|conf|java|py|js|tsv|kt|c|h|rs|go|sql|cpp|css|tex|pdf|docx|xlsx|pptx|odt|ods|odp|epub");
    }
    static boolean extract(int k,String name){
        String x=ext(name);
        return (k==1&&document(x))||(k==2&&!x.matches("dng|tiff?"))||(k==3&&!x.matches("wma|awb|silk|caf|ac3"))
            ||(k==4&&x.equals("3gp")&&name.toLowerCase(Locale.ROOT).matches(".*(?:record|录音).*"));
    }
    static String fold(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('\\','/').replaceAll("\\s+"," ").trim();
    }
    static String keys(String text){
        String s=fold(text);StringBuilder b=new StringBuilder(s.length());
        for(int j=0;j<s.length();j++)if(Character.isLetterOrDigit(s.charAt(j)))b.append(s.charAt(j));
        return b.toString();
    }
    // Prefix tokens are ASCII only, so paths or search text can never become FTS query syntax.
    static String token(char x,char y){return "g"+Integer.toHexString(((int)x<<16)|y);}
    static String grams(String cleaned,boolean query){
        LinkedHashSet<String> terms=new LinkedHashSet<>();
        for(int i=1;i<cleaned.length();i++){
            terms.add(token(cleaned.charAt(i-1),cleaned.charAt(i)));
            if(query&&terms.size()>=15)break;
        }
        return String.join(" ",terms);
    }
    static String request(String raw){
        String input=raw.trim();
        Matcher m=Pattern.compile("^(?:请|帮我|请帮我)?(?:搜索文件|搜文件|找文件|全局搜索|搜索本机文件|查找文件|文件搜索|在手机里找|查找本机文件)[，,。 ：:、]*(.*)$").matcher(input);
        if(m.matches())return m.group(1).trim();
        m=Pattern.compile("^(?:请|请帮我|帮我)?(?:找一下|查找|搜索|找找|搜一下|找)(?:手机里|本机|本地|我的)?(?:含有|包含|名叫|关于|名为|叫)?(.{1,60}?)(?:的)?(文件|图片|照片|录音|文档|视频|音频)$").matcher(input);
        if(!m.matches())return null;
        String word=m.group(1).trim().replaceFirst("的$","");
        String type=m.group(2);return type.equals("文件")?word:type+" "+word;
    }
    static int filter(String w){
        if(w.matches("图片|照片|截图"))return 2;
        if(w.matches("音频|录音|声音"))return 3;
        if(w.equals("视频"))return 4;
        if(w.equals("文档"))return 1;
        if(w.matches("目录|文件夹"))return 5;
        if(w.equals("压缩包"))return 6;
        return -1;
    }
}
