package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.os.*;
import android.net.Uri;
import android.widget.Toast;
import java.time.*;
import java.util.*;
import org.json.*;
import static io.github.ling.echocheck.Run.*;

public final class Tasks extends BroadcastReceiver {
    static final String DB="feiyu.tasks",CHANNEL="tasks";
    static synchronized JSONArray read(Context c)throws Exception{return Memo.load(c,DB);}
    static PendingIntent alarm(Context c){
        return PendingIntent.getBroadcast(c,301,new Intent(c,Tasks.class).setAction("due"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static boolean exact(Context c){return Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager.class).canScheduleExactAlarms();}
    static synchronized void schedule(Context c,JSONArray rows)throws Exception{
        long first=Long.MAX_VALUE;
        for(int i=0;i<rows.length();i++){
            long t=rows.getJSONObject(i).optLong("at");if(t>0)first=Math.min(first,t);
        }
        AlarmManager a=c.getSystemService(AlarmManager.class);
        if(first==Long.MAX_VALUE){a.cancel(alarm(c));return;}
        PendingIntent pi=alarm(c);
        try{if(exact(c)){a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,first,pi);return;}}catch(SecurityException ignored){}
        a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,first,pi);
    }
    static String description(JSONObject v){
        return v.optString("title")+(v.optLong("at")==0?"":" · "+Phone.fmt(v.optLong("at")))+
            (v.optString("repeat").isEmpty()?"":" · "+v.optString("repeat"));
    }
    static String request(Hub h,String t,long at,String repeat,String job)throws Exception{
        if(t.trim().isEmpty()||t.length()>180||at!=0&&at<=System.currentTimeMillis())throw new Phone.Problem("请检查待办标题和将来时间。");
        if(at>0&&!h.getSystemService(NotificationManager.class).areNotificationsEnabled())throw new Phone.Problem("请先允许肥鱼助手显示通知。");
        JSONObject data=Phone.obj("action","create","id",UUID.randomUUID().toString(),"title",t,"repeat",repeat,"job",job).put("at",at);
        return h.confirm((job.isEmpty()?"添加待办":"自动执行 · "+job)+"\n"+description(data)+(at>0&&!exact(h)?"\n当前为普通提醒，系统可能延迟。":""),"local_tasks",data);
    }
    static synchronized String requestRemove(Hub h,String name)throws Exception{
        JSONArray a=read(h);JSONObject match=null;
        for(int i=0;i<a.length();i++){
            JSONObject t=a.getJSONObject(i);
            if(!Router.normalize(t.getString("title")).equals(Router.normalize(name)))continue;
            if(match!=null)throw new Phone.Problem("有同名待办，请在工具中选择。");match=t;
        }
        if(match==null)throw new Phone.Problem("没找到这条待办。");
        return h.confirm("完成并移除 · "+description(match),"local_tasks",Phone.obj("action","remove","id",match.getString("id")));
    }
    static synchronized String change(Context c,JSONObject t)throws Exception{
        if(!Phone.unlocked(c))throw new Phone.Problem("请先解锁。");
        JSONArray a=read(c);boolean create=t.optString("action").equals("create");
        if(create){
            if(a.length()>=180)throw new Phone.Problem("请先清理已完成的待办。");
            if(t.optLong("at")!=0&&t.optLong("at")<=System.currentTimeMillis())throw new Phone.Problem("时间已过，请重新设置。");
            a.put(t);
        }else for(int i=a.length()-1;i>=0;i--)if(t.getString("id").equals(a.getJSONObject(i).getString("id")))a.remove(i);
        Memo.store(c,DB,a);schedule(c,a);
        if(!create)return "待办已移除。";
        return "已保存 · "+description(t)+(t.optLong("at")>0&&!exact(c)?"。非精确提醒可能延后。":"");
    }
    static String list(Context c)throws Exception{
        JSONArray a=read(c);StringJoiner items=new StringJoiner("。");
        for(int i=0;i<Math.min(8,a.length());i++)items.add(description(a.getJSONObject(i)));
        return a.length()==0?"没有未完成的待办。":items.toString();
    }
    static synchronized void deliver(Context c)throws Exception{
        JSONArray a=read(c);long now=System.currentTimeMillis();boolean dirty=false;
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"提醒与自动任务",NotificationManager.IMPORTANCE_DEFAULT));
        for(int i=a.length()-1;i>=0;i--){
            JSONObject task=a.getJSONObject(i);long at=task.optLong("at");
            if(at==0||at>now)continue;
            String msg=task.getString("title");
            if(!task.optString("job").isEmpty())try{msg=Routines.run(c,task.getString("job"),true);}
            catch(Exception e){msg="自动任务未完成，请打开肥鱼助手查看。";}
            Intent open=new Intent(c,Dashboard.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent link=PendingIntent.getActivity(c,309,open,PendingIntent.FLAG_IMMUTABLE);
            nm.notify(task.getString("id"),310,new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("肥鱼助手 · "+(task.optString("job").isEmpty()?"待办提醒":"自动任务"))
                .setContentText(msg).setStyle(new Notification.BigTextStyle().bigText(msg)).setContentIntent(link)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build());
            dirty=true;String r=task.optString("repeat");
            if(r.isEmpty()){task.put("at",0);task.put("notified",true);}
            else{
                LocalDateTime dt=LocalDateTime.ofInstant(Instant.ofEpochMilli(at),ZoneId.systemDefault());
                do{dt=AgendaWords.next(dt,r);}while(Phone.ms(dt)<=now);
                task.put("at",Phone.ms(dt));
            }
            note("REMINDER_DUE","");
        }
        if(dirty)Memo.store(c,DB,a);
        schedule(c,a);
    }
    public void onReceive(Context c,Intent i){
        PendingResult receipt=goAsync();
        io.execute(()->{try{deliver(c);}catch(Exception e){note("REMINDER_ERROR","提醒调度失败");}finally{receipt.finish();}});
    }
}
