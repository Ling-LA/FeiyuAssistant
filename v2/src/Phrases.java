package io.github.ling.echocheck;

import java.util.*;
import java.util.function.Consumer;
import java.util.regex.*;

/** Incoming messages are cumulative. Only commit stable prefixes; never read deltas twice. */
final class Phrases {
    String committed="";
    static String clean(String s){
        return s.replaceAll("(?s)\u0060\u0060\u0060.*?\u0060\u0060\u0060","代码见屏幕。")
                .replaceAll("https?://[^\\s，。？！]+","链接见屏幕")
                .replaceAll("[#*_~\u0060>\\[\\]{}]","").replaceAll("\\s+"," ").trim();
    }
    static String numerals(String s){
        Matcher m=Pattern.compile("[0-9]+").matcher(s);StringBuffer b=new StringBuffer();
        while(m.find()){
            String z=m.group();String v="";
            if(z.length()<=2&&z.charAt(0)!='0'&&Integer.parseInt(z)>=10){
                int t=Integer.parseInt(z);v=(t>=20?"零一二三四五六七八九".substring(t/10,t/10+1):"")+"十"+(t%10==0?"":"零一二三四五六七八九".substring(t%10,t%10+1));
            }else for(int j=0;j<z.length();j++)v+="零一二三四五六七八九".charAt(z.charAt(j)-48);
            m.appendReplacement(b,v);
        }
        return m.appendTail(b).toString();
    }
    static int boundary(String input,int from,int end,boolean last){
        int best=-1,words=0,first=from==0?10:17,soft=from==0?19:26;
        int cap=from==0?32:45;
        for(int i=from;i<end;i++){
            char c=input.charAt(i);
            if(Character.isLetterOrDigit(c))words++;
            boolean newline=c=='\n';
            boolean dot=c=='.'&&((i+1<end&&Character.isWhitespace(input.charAt(i+1)))||(i+1==end&&last));
            boolean terminal=newline||dot||"。！？!?；;".indexOf(c)>=0;
            boolean comma="，,：:、".indexOf(c)>=0;
            boolean digit=i>from&&i+1<end&&Character.isDigit(input.charAt(i-1))&&Character.isDigit(input.charAt(i+1));
            if(terminal&&!digit){
                if(words>=4)best=i+1;
                if(words>=first||(newline&&words>1)||("？！?!".indexOf(c)>=0&&words>=6)){
                    int j=i+1;while(j<end&&"”’」』）】！?？!。".indexOf(input.charAt(j))>=0)j++;
                    return j;
                }
            }
            if(comma&&!digit&&words>=7){
                best=i+1;
                if(words>=soft&&c!='、'&&c!='：'&&c!=':')return i+1;
            }
            if(c==' '&&words>=9)best=i+1;
            if(i-from+1>=cap&&words>=13){
                if(best>from)return best;
                if(i-from>=cap+15&&Character.isLetter(c))return i+1;
            }
        }
        return last?end:-1;
    }
    void feed(String all,boolean last,Consumer<String> emit){
        if(all==null||!all.startsWith(committed)||committed.length()>=550)return;
        int end=Math.min(550,all.length());
        int pos=committed.length();
        while(pos<end){
            int cut=boundary(all,pos,end,last||end==550);
            if(cut<=pos)break;
            if(last&&end-cut<5)cut=end;
            if(cut<all.length()&&Character.isHighSurrogate(all.charAt(cut-1)))cut--;
            if(cut<=pos)break;
            String t=clean(all.substring(pos,cut));
            boolean paragraph=all.charAt(cut-1)=='\n';
            pos=cut;committed=all.substring(0,pos);
            if(t.matches("(?s).*[\\p{L}\\p{N}].*"))emit.accept(t+(paragraph?"\n":""));
        }
    }
}
