package io.github.ling.echocheck;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.regex.*;
import java.util.Locale;

/** Parses local wall-clock instructions. No guessing an action when the date is ambiguous. */
final class AgendaWords {
    String action="",title="",repeat="",error="";
    LocalDate day;
    LocalDateTime at;
    int ahead=-1;
    static final String N="[0-9零〇一二两三四五六七八九十百]+";
    static final String D="今天|今晚|今早|明天|明早|明晚|后天|大后天|(?:下周|下星期|本周|这周|周|星期)[一二三四五六日天]|(?:\\d{4}年)?\\d{1,2}月\\d{1,2}[日号]";
    static final String T="(凌晨|早上|上午|中午|下午|傍晚|晚上|早|晚)?("+N+")(?:点(?:钟)?(半|一刻|三刻|"+N+"分?)?|[:：]([0-9]{1,2}))";
    static LocalDate date(String d,LocalDate today){
        if(d==null||d.isEmpty()||d.startsWith("今"))return today;
        if(d.startsWith("明"))return today.plusDays(1);
        if(d.equals("后天")||d.equals("大后天"))return today.plusDays(d.startsWith("大")?3:2);
        if(d.contains("月")){
            String[] a=d.split("[年月日号]");int k=a.length-2;
            int year=k==1?Integer.parseInt(a[0]):today.getYear();
            LocalDate r=LocalDate.of(year,Integer.parseInt(a[k]),Integer.parseInt(a[k+1]));
            return k==0&&r.isBefore(today)?r.plusYears(1):r;
        }
        int k="一二三四五六日".indexOf(d.replace('天','日').charAt(d.length()-1))+1;
        LocalDate r=today.with(DayOfWeek.of(k));
        if(d.startsWith("下")||!d.startsWith("本")&&!d.startsWith("这")&&r.isBefore(today))r=r.plusWeeks(1);
        return r;
    }
    static LocalTime clock(String d,Matcher t){
        int hour=IntentWords.number(t.group(2));
        String p=t.group(1),m=t.group(4)!=null?t.group(4):t.group(3);
        if(p==null)p=d!=null&&d.endsWith("晚")?"晚上":"";
        int minute=m==null?0:m.equals("半")?30:m.equals("一刻")?15:m.equals("三刻")?45:IntentWords.number(m.replace("分",""));
        if(hour<12&&p.matches("中午|下午|傍晚|晚上|晚"))hour+=12;
        else if(hour==12&&p.matches("晚上|凌晨|早上|上午"))hour=0;
        return LocalTime.of(hour,minute);
    }
    static LocalDateTime next(LocalDateTime dt,String repeat){
        if(repeat.startsWith("每周"))return dt.plusWeeks(1);
        if(repeat.equals("每月"))return dt.plusMonths(1);
        dt=dt.plusDays(1);
        while(repeat.contains("工作日")&&dt.getDayOfWeek().getValue()>=6)dt=dt.plusDays(1);
        return dt;
    }
    static AgendaWords parse(String raw,LocalDateTime now){
        AgendaWords r=new AgendaWords();
        String s=raw.trim().replaceFirst("^(?:请帮我|请|麻烦|帮我|给我)+","").replaceAll("[，,。!！、 ]","")
            .replace("明天早上","明早").replace("今天早上","今早").replace("明天晚上","明晚").replace("今天晚上","今晚");
        try{
            if(s.matches("(查看|列出|查询|我的|看看|所有)?(我的)?(待办|提醒|提醒事项|待办事项|待办列表)")){r.action="todos";return r;}
            Matcher task=Pattern.compile("^(完成|删除|取消)(?:待办事项|提醒事项|待办|提醒)(.+)$").matcher(s);
            if(task.matches()){r.action="removeTodo";r.title=task.group(2);return r;}
            Matcher change=Pattern.compile("^(?:把|将)?("+D+")的?(.{1,70}?)(?:改到|改成|改为|延到|移到|调整到|推迟到|提前到)("+D+")?"+T+"$").matcher(s);
            if(change.matches()){
                r.action="update";r.day=date(change.group(1),now.toLocalDate());
                r.title=change.group(2).replaceFirst("^日程","").replaceFirst("的?日程$","");
                String tail=s.substring(change.start(4));Matcher time=Pattern.compile(T).matcher(tail);time.matches();
                LocalDate newDay=change.group(3)==null?r.day:date(change.group(3),now.toLocalDate());
                r.at=newDay.atTime(clock(change.group(3),time));
                if(time.group(1)==null&&r.at.getHour()<12)r.error="改期请说清上午或下午，例如改到下午四点。";
                if(!r.at.isAfter(now))r.error="新时间必须晚于现在，请说明日期和上下午。";
                return r;
            }
            Matcher del=Pattern.compile("^(?:删除|取消)("+D+")的?(.+)$").matcher(s);
            if(del.matches()){
                r.action="delete";r.day=date(del.group(1),now.toLocalDate());
                r.title=del.group(2).replaceFirst("^日程","").replaceFirst("的?日程$","");return r;
            }
            if(s.matches("(查看|查询|看一下|看看)?(本周|这周|下周|这个星期|下星期)(的|有|什么|哪些)*(日程|安排|行程|日历)(安排|有哪些|有什么)?")){
                r.action="week";r.day=now.toLocalDate().with(DayOfWeek.MONDAY).plusWeeks(s.contains("下")?1:0);return r;
            }
            if(s.matches("(日程|日历|行程|我的日程|查询日程|查看日程)")){r.action="list";r.day=now.toLocalDate();return r;}
            Matcher list=Pattern.compile("^(?:查询|查看|看看|我|我的|查一下)?("+D+")(?:有|的|我|什么|哪些|安排)*(?:行程|日程|日历|安排)(?:有什么|有哪些|吗|安排)?$").matcher(s);
            if(list.matches()){r.action="list";r.day=date(list.group(1),now.toLocalDate());return r;}
            if(!s.matches(".*(提醒我|提醒事项|提前.{1,8}提醒|待办|安排|日程|叫我起床|叫醒我|闹钟|闹铃).*"))return null;
            if(s.matches("^(?:教学|如何|什么是|怎么|为什么|交给|请教|问模型|不要|不用|别).*"))return null;
            boolean alarm=s.matches(".*(闹钟|闹铃|叫我起床|叫醒我).*");
            if(alarm&&!s.matches(".*("+D+"|每天|工作日|每周.).*"))return null;
            r.action=alarm?"alarm":s.contains("日程")||s.contains("安排")?"create":"todo";
            Matcher early=Pattern.compile("提前("+N+")(分钟|小时)提醒(?:我)?").matcher(s);
            if(early.find()){r.ahead=IntentWords.number(early.group(1))*(early.group(2).equals("小时")?60:1);s=early.replaceFirst("");}
            if(r.ahead>10080||r.ahead<-1)throw new IllegalArgumentException();
            Matcher freq=Pattern.compile("每周[一二三四五六日天]|每天|每个工作日|每工作日|工作日|每月").matcher(s);
            if(freq.find()){
                r.repeat=freq.group();
                s=freq.replaceFirst(r.repeat.startsWith("每周")?r.repeat.substring(1):"");
                if(r.action.equals("create"))r.action="todo";
            }
            Matcher rel=Pattern.compile("("+N+")(分钟|小时|天)后").matcher(s);
            if(rel.find()){
                int num=IntentWords.number(rel.group(1));if(num<1||num>3650)throw new IllegalArgumentException();
                r.at=now.plusMinutes((long)num*(rel.group(2).equals("天")?1440:rel.group(2).equals("小时")?60:1)).withSecond(0).withNano(0);
                s=rel.replaceFirst("");
            }else{
                Matcher day=Pattern.compile(D).matcher(s);String d=null;
                if(day.find()){d=day.group();s=day.replaceFirst("");}
                r.day=date(d,now.toLocalDate());
                Matcher tm=Pattern.compile(T).matcher(s);
                if(tm.find()){
                    r.at=r.day.atTime(clock(d,tm));s=tm.replaceFirst("");
                    if(!r.at.isAfter(now)&&d==null&&r.repeat.isEmpty())r.at=r.at.plusDays(1);
                    if(!r.repeat.isEmpty()){
                        if(r.repeat.contains("工作日")&&r.at.getDayOfWeek().getValue()>=6)r.at=next(r.at,r.repeat);
                        if(!r.at.isAfter(now))r.at=next(r.at,r.repeat);
                    }
                }else if(!s.contains("待办")||d!=null||!r.repeat.isEmpty()){
                    r.error="请补充具体时间，例如明天下午三点提醒我开会。";return r;
                }
            }
            r.title=s.replaceFirst("^(?:新建|添加|创建|设定|设置|设|定|安排|记|一个|个|日程|提醒事项|提醒我|待办事项|待办|在|的|要|帮我|请)+","")
                .replaceFirst("的?(日程|闹钟|闹铃|提醒我|提醒事项|待办事项)$","");
            if(r.action.equals("alarm"))r.title="起床";
            if(r.at!=null&&!r.at.isAfter(now))r.error="时间已过，请说明新的时间。";
            else if(r.title.isEmpty()||r.title.length()>180)r.error="请说明事项内容。";
            return r;
        }catch(RuntimeException e){r.error="日期或时间不明确，请再说一遍。";return r;}
    }
}
