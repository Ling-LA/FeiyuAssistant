package io.github.ling.echocheck;

import java.util.*;

/** Speech only. Text entry, calendar titles, names, numbers and device aliases are never fuzzy-routed. */
final class SpeechReview {
    interface Pronunciation {String syllable(char c);}
    static final String[] READY={"现在几点","现在几点钟","今天几号","今天星期几","你叫什么名字","你的名字是什么",
        "你的昵称是什么","你是谁","你叫什么","现在时间","今天几月几号","现在的时间","还有多少电","电池电量",
        "手机电量","今天天气怎么样","明天天气怎么样","今天的日程","明天的日程","今天有什么安排","明天有什么安排",
        "查看任务进度","查看任务结果","今天有什么日程","明天有什么日程","查询待办","我的待办"};
    static final String[] END={"结束对话","结束会话","结束本轮对话","结束连续对话","退出对话","停止对话","结束聊天"};
    static final class Decision {
        final String text;
        final boolean clarify;
        final String code;
        Decision(String t,String c){text=t;code=c;clarify=c.equals("ASK_EXIT");}
    }
    static String normalize(String s){
        return Router.normalize(s).replaceFirst("^(?:嗯|呃|那个|麻烦你|麻烦|请帮我|请问|请|帮我|好的)","")
            .replaceFirst("(?:啊|呀|呢|啦|哈|吧|谢谢)$","");
    }
    // Tone-free syllables first, then bounded, common Mandarin accent variations.
    static String fold(String p){
        return p.replaceFirst("^([zcs])h","$1").replaceFirst("^n","l").replaceFirst("^f","h")
            .replaceFirst("(an|en|in)g$","$1");
    }
    static int distance(String n,String target,Pronunciation py){
        if(n.length()!=target.length())return 1000;
        int total=0;
        for(int i=0;i<n.length();i++){
            char a=n.charAt(i),b=target.charAt(i);
            if(a==b)continue;
            String x=py.syllable(a),y=py.syllable(b);
            if(x.isEmpty()||y.isEmpty())return 1000;
            total+=x.equals(y)?1:fold(x).equals(fold(y))?2:6;
            if(total>7)return 1000;
        }
        return total;
    }
    static boolean nearStop(String n,Pronunciation py){
        if(n.length()<4||n.length()>6||n.startsWith("解释")||n.startsWith("讲述")||n.startsWith("怎么")||n.startsWith("如何"))return false;
        for(String t:END)if(distance(n,t,py)<=6)return true;
        return false;
    }
    static boolean simple(String text){
        String n=normalize(text);
        return Conversation.end(n)||Conversation.enable(n)||Conversation.disable(n)||Arrays.asList(READY).contains(n);
    }
    static boolean same(String a,String b){return !a.isEmpty()&&Router.normalize(a).equals(Router.normalize(b));}
    static Decision resolve(String sense,String fast,String nano,boolean chat,boolean acousticEnd,Pronunciation py){
        String best=nano.isEmpty()?sense.isEmpty()?fast:sense:nano;
        if(best.isEmpty())return new Decision("","EMPTY");
        String n=normalize(best),s=normalize(sense),f=normalize(fast);
        if(Conversation.disable(n)||Conversation.enable(n))return new Decision(best,"LITERAL");
        // Never infer an exit from a dissimilar question or a substring.
        if(chat){
            if(Conversation.quickEnd(n))return new Decision(best,"EXIT");
            if(nearStop(n,py)){
                boolean recognized=Conversation.end(s)||Conversation.end(f);
                if(recognized||acousticEnd)return new Decision("结束对话","EXIT_AUDIO");
                if(n.startsWith("结束")||n.startsWith("退出")||n.startsWith("停止"))return new Decision(best,"ASK_EXIT");
            }
        }
        if(n.length()>=3&&n.length()<=9){
            String match=null;int bestScore=10;
            for(String cmd:READY){
                if(n.equals(cmd))return new Decision(best,"LITERAL");
                int score=distance(n,cmd,py);
                boolean vote=cmd.equals(f)||cmd.equals(s);
                if(score>2&&!vote||score>6)continue;
                if(score==bestScore)match=null;
                if(score<bestScore){match=cmd;bestScore=score;}
            }
            if(match!=null)return new Decision(match,"PHONETIC");
        }
        return new Decision(best,nano.isEmpty()?"BASE":"ACCENT");
    }
    /** Apply only to ordinary model questions, after intent routing. */
    static String terms(String q,String list,Pronunciation py){
        if(list.trim().isEmpty()||q.length()>240)return q;
        String result=q;
        for(String term:list.split("[，,、\\s]+")){
            if(!term.matches("[\\u4e00-\\u9fa5]{2,10}"))continue;
            int size=term.length();
            for(int i=0;i+size<=result.length();i++){
                String part=result.substring(i,i+size);
                if(part.equals(term)){i+=size-1;continue;}
                if(distance(part,term,py)<=2){
                    result=result.substring(0,i)+term+result.substring(i+size);
                    i+=size-1;
                }
            }
        }
        return result;
    }
}
