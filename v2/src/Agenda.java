package io.github.ling.echocheck;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.provider.*;
import android.provider.CalendarContract.*;
import java.time.*;
import java.util.*;
import org.json.*;
import static io.github.ling.echocheck.Run.*;

final class Agenda {
    static boolean handle(Hub h,String q,boolean voice){
        AgendaWords r=AgendaWords.parse(q,LocalDateTime.now());if(r==null)return false;
        h.work("AGENDA",()->execute(h,r),voice);return true;
    }
    static String execute(Hub h,AgendaWords r)throws Exception{
        if(!r.error.isEmpty())throw new Phone.Problem(r.error);
        if(r.action.equals("todos"))return Tasks.list(h);
        if(r.action.equals("removeTodo"))return Tasks.requestRemove(h,r.title);
        if(r.action.equals("alarm")){
            if(r.at==null)throw new Phone.Problem("请说清起床时间。");
            Intent i=new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR,r.at.getHour())
                .putExtra(AlarmClock.EXTRA_MINUTES,r.at.getMinute()).putExtra(AlarmClock.EXTRA_SKIP_UI,false);
            if(!r.repeat.isEmpty()){
                ArrayList<Integer> days=new ArrayList<>();
                if(r.repeat.startsWith("每周"))days.add(r.at.getDayOfWeek().getValue()%7+1);
                else if(r.repeat.equals("每天")||r.repeat.contains("工作日")){
                    for(int j=1;j<=7;j++)if(r.repeat.equals("每天")||j>=2&&j<=6)days.add(j);
                }else throw new Phone.Problem("系统闹钟不支持按月，请用提醒。");
                i.putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS,days);
            }else if(r.at.toLocalDate().isAfter(LocalDate.now().plusDays(1))||
                r.at.toLocalDate().isAfter(LocalDate.now())&&r.at.toLocalTime().isAfter(LocalTime.now())){
                throw new Phone.Problem("系统闹钟无法保证这个日期。请改用指定日期的提醒。");
            }
            h.phone.launch(i);return "已请求打开闹钟，请在时钟里核对时间并保存。";
        }
        if(r.action.equals("todo")){
            if(r.at==null&&r.ahead>0)throw new Phone.Problem("请指定提醒时间。");
            long at=r.at==null?0:Phone.ms(r.at.minusMinutes(Math.max(0,r.ahead)));
            return Tasks.request(h,r.title,at,r.repeat,"");
        }
        JSONObject p=Phone.obj("action",r.action,"title",r.title);
        if(r.action.equals("week"))p.put("action","list").put("days",7).put("date",r.day.toString());
        if(r.action.equals("list"))p.put("date",r.day.toString());
        if(r.at!=null)p.put("start",r.at.toString());
        if(r.ahead>=0)p.put("ahead",r.ahead);
        if(r.action.equals("update")||r.action.equals("delete")){
            if(r.title.trim().isEmpty())throw new Phone.Problem("请提供要更改的日程标题。");
            long lo=Phone.ms(r.day.atStartOfDay()),hi=Phone.ms(r.day.plusDays(1).atStartOfDay());
            Uri.Builder u=Instances.CONTENT_URI.buildUpon();ContentUris.appendId(u,lo);ContentUris.appendId(u,hi-1);
            int found=0;long id=0;
            try(Cursor c=h.getContentResolver().query(u.build(),new String[]{"event_id","title"},"visible=1 AND deleted=0",null,"begin ASC")){
                while(c!=null&&c.moveToNext()){
                    String name=c.getString(1);
                    if(name!=null&&Router.normalize(name).equals(Router.normalize(r.title))){found++;id=c.getLong(0);}
                }
            }
            if(found!=1)throw new Phone.Problem(found==0?"没有找到标题完全匹配的日程。":"有多个同名日程，请在系统日历中选择。");
            p.put("id",id).remove("title");
        }
        return h.phone.run("echo_calendar",p,false);
    }
    static String conflict(ContentResolver db,long a,long b,long except){
        Uri.Builder u=Instances.CONTENT_URI.buildUpon();ContentUris.appendId(u,a);ContentUris.appendId(u,b-1);
        try(Cursor c=db.query(u.build(),new String[]{"event_id","begin","end","allDay"},"visible=1 AND deleted=0",null,null)){
            if(c==null)return "\n未能检查冲突";
            while(c.moveToNext())if(c.getLong(0)!=except&&c.getLong(1)<b&&c.getLong(2)>a&&c.getInt(3)==0)return "\n同一时间已有其他日程，请核对。";
        }catch(Exception e){return "\n未能检查冲突";}
        return "";
    }
    static long insert(ContentResolver db,ContentValues values,int ahead)throws Exception{
        if(ahead<0){
            Uri uri=db.insert(Events.CONTENT_URI,values);
            if(uri==null)throw new Phone.Problem("新建失败。");
            return ContentUris.parseId(uri);
        }
        if(ahead>10080)throw new Phone.Problem("提前时间不能超过七天。");
        values.put(Events.HAS_ALARM,1);
        ArrayList<ContentProviderOperation> batch=new ArrayList<>();
        batch.add(ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(values).build());
        batch.add(ContentProviderOperation.newInsert(Reminders.CONTENT_URI).withValueBackReference(Reminders.EVENT_ID,0)
            .withValue(Reminders.METHOD,Reminders.METHOD_ALERT).withValue(Reminders.MINUTES,ahead).build());
        ContentProviderResult[] out=db.applyBatch(CalendarContract.AUTHORITY,batch);
        if(out.length!=2||out[0].uri==null||out[1].uri==null)throw new Phone.Problem("请核对系统日历中的提醒。");
        return ContentUris.parseId(out[0].uri);
    }
}
