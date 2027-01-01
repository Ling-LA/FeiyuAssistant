package io.github.ling.echocheck;

import java.util.regex.*;
import java.util.*;

final class IntentWords {
    static final String NUM="[零〇一二两三四五六七八九十百0-9]+";
    static int number(String n){
        if(n==null||n.isEmpty())return 0;
        if(n.matches("[0-9]{1,4}"))return Integer.parseInt(n);
        if(n.matches("[0-9]+"))return -1;
        int sum=0,v=0;
        for(char c:n.replace('两','二').replace('〇','零').toCharArray()){
            if(c=='十'||c=='百'){sum+=(v==0?1:v)*(c=='十'?10:100);v=0;}
            else{int k="零一二三四五六七八九".indexOf(c);if(k<0)return -1;v=10*v+k;}
            if(v>9999||sum>9999)return -1;
        }
        return sum+v;
    }
    static final Pattern TIMER=Pattern.compile("^(?:设置|设定|设|开始|开|来|定|计时|倒计时)*(?:一个|个)?(?:倒计时|计时器?)?(?:("+NUM+")(?:小时|个小时))?(?:("+NUM+")(?:分钟|分))?(?:("+NUM+")秒钟?)?(?:的)?(?:倒计时|计时器?|定时器|后提醒我)?$");
    static int timer(String s){
        if(!s.matches(".*(计时|定时器|后提醒我).*"))return -1;
        Matcher m=TIMER.matcher(s);if(!m.matches())return -1;
        int h=number(m.group(1)),n=number(m.group(2)),sec=number(m.group(3));if(h<0||n<0||sec<0)return -1;
        int t=h*3600+n*60+sec;return t>0&&t<86400?t:-1;
    }
    static final Pattern ALARM=Pattern.compile("^(?:设定|设置|设|定|添加|新建|创建)?(?:个|一个)?(?:闹钟|闹铃)?(早上|上午|中午|下午|傍晚|晚上)?("+NUM+")点(?:(半|一刻|三刻)|("+NUM+")分?)?(?:的)?(?:叫醒我|叫我起床|叫我|闹钟|闹铃|提醒我起床)?$");
    static int[] alarm(String s){
        if(!s.matches(".*(闹钟|闹铃|叫我|叫醒我|提醒我起床).*"))return null;
        Matcher m=ALARM.matcher(s);if(!m.matches())return null;
        int h=number(m.group(2)),n=number(m.group(4));String period=m.group(1),q=m.group(3);
        if(q!=null)n=q.equals("半")?30:q.equals("一刻")?15:45;
        if(period!=null&&h<12&&period.matches("中午|下午|晚上|傍晚"))h+=12;
        if(period!=null&&h==12&&period.matches("晚上|早上|上午"))h=0;
        return h<0||h>23||n<0||n>=60?null:new int[]{h,n};
    }
}
