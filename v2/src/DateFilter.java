package io.github.ling.echocheck;

import java.time.*;
import java.util.regex.*;

final class DateFilter {
    final long after,before;
    final String term;
    DateFilter(String input,LocalDate today){
        Matcher m=Pattern.compile("^(今天|昨天|前天|近七天|最近一周|最近七天|本周|上周|这个月|上个月|本月|上月|今年|去年|前年|[12][0-9]{3}年)(?:的|拍的|拍摄的|保存的|下载的|\\s)*(.+)?$").matcher(input);
        if(!m.matches()){after=before=0;term=input;return;}
        String k=m.group(1);LocalDate start,end;
        if(k.endsWith("年")){
            start=today.withDayOfYear(1);
            if(k.equals("去年"))start=start.minusYears(1);
            else if(k.equals("前年"))start=start.minusYears(2);
            else if(k.length()==5)start=start.withYear(Integer.parseInt(k.substring(0,4)));
            end=start.plusYears(1);
        }else if(k.endsWith("月")){
            start=today.withDayOfMonth(1);if(k.startsWith("上"))start=start.minusMonths(1);
            end=start.plusMonths(1);
        }else if(k.equals("上周")||k.equals("本周")){
            start=today.with(DayOfWeek.MONDAY);if(k.equals("上周"))start=start.minusWeeks(1);
            end=start.plusWeeks(1);
        }else if(k.startsWith("近")||k.startsWith("最近")){start=today.minusDays(6);end=today.plusDays(1);}
        else{start=today.minusDays(k.equals("昨天")?1:k.equals("前天")?2:0);end=start.plusDays(1);}
        after=start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        before=end.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        term=m.group(2)==null?"":m.group(2).trim().replaceFirst("^在","").replaceFirst("(拍摄|拍|保存|下载|的)+$","");
    }
}
