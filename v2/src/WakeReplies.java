package io.github.ling.echocheck;

import java.util.*;

/** The rotation is advanced only on an audible keyword greeting. */
final class WakeReplies {
    static final String DEFAULTS="我在\n在呢\n我听着呢\n你说吧\n嗯，请讲\n我在听";
    static List<String> parse(String lines){
        LinkedHashMap<String,String> unique=new LinkedHashMap<>();
        for(String entry:lines.split("[\\r\\n]+")){
            String line=entry.trim();
            if(line.isEmpty())continue;
            unique.putIfAbsent(Router.normalize(line),line);
        }
        return new ArrayList<>(unique.values());
    }
    static String validate(String name,String word,List<String> list){
        if(list.isEmpty()||list.size()>10)return "请填 1 到 10 句回应，每行一句。";
        int n=0;
        for(String s:list){
            String msg=WakeNames.error(name,word,s);n++;
            if(msg!=null)return list.size()>1?"第 "+n+" 句 · "+msg:msg;
        }
        return null;
    }
    private final List<String> remaining=new ArrayList<>();
    private List<String> options=Collections.emptyList();
    private final Random random=new Random();
    String choose(List<String> all,String previous,java.util.function.Predicate<String> ready){
        if(all.isEmpty())return "我在";
        if(!options.equals(all)){options=new ArrayList<>(all);remaining.clear();}
        if(remaining.isEmpty()){
            remaining.addAll(all);Collections.shuffle(remaining,random);
        }
        int pick=-1;
        for(int i=0;i<remaining.size();i++){
            String item=remaining.get(i);
            if(all.size()>1&&Router.normalize(item).equals(Router.normalize(previous)))continue;
            if(pick<0)pick=i;
            if(ready.test(item)){pick=i;break;}
        }
        if(pick<0)pick=0;
        return remaining.remove(pick);
    }
}
