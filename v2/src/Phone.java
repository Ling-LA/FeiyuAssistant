package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.provider.CalendarContract.*;
import android.provider.Settings;
import java.net.*;
import java.io.*;
import java.util.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.regex.*;
import org.json.*;
import static io.github.ling.echocheck.Run.*;

final class Phone {
    final Hub h;
    final ContentResolver db;
    Phone(Hub h){this.h=h;db=h.getContentResolver();}
    static final class Problem extends Exception{Problem(String msg){super(msg);}}
    static boolean unlocked(Context c){return !c.getSystemService(KeyguardManager.class).isKeyguardLocked();}
    static final DateTimeFormatter F=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    static String time(){return LocalDateTime.now().format(F);}
    static long ms(LocalDateTime t){return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();}
    static String fmt(long t){return LocalDateTime.ofInstant(Instant.ofEpochMilli(t),ZoneId.systemDefault()).format(F);}
    static JSONObject obj(String... kv)throws Exception{
        JSONObject o=new JSONObject();for(int i=0;i<kv.length;i+=2)o.put(kv[i],kv[i+1]);return o;
    }
    String run(String name,JSONObject p,boolean confirmed)throws Exception{
        String a=p.optString("action","list");
        if(name.equals("echo_status"))return "肥鱼助手 "+AppVersion.NAME+" · 本机 MCP 在线 · "+(h.mic!=null?"语音已开启":"语音已暂停")+" · "+time();
        if(name.equals("echo_clock"))return time()+" "+ZoneId.systemDefault();
        if(!unlocked(h))throw new Problem("请解锁后重试。");
        if(confirmed&&name.equals("local_home"))return HomeExtra.run(h,p,true);
        if(confirmed&&name.equals("local_save"))return Memo.remember(h,p.getString("data"));
        if(confirmed&&name.equals("local_tasks"))return Tasks.change(h,p);
        if(name.equals("echo_task"))return TaskBridge.reply(h,p);
        if(name.equals("echo_files")||name.equals("echo_notes"))return Shares.access(h,name,p,confirmed);
        if(name.equals("echo_apps"))return apps(a,p.optString("query",""),confirmed);
        if(name.equals("echo_calendar"))return calendar(a,p,confirmed);
        if(name.equals("echo_mijia"))return home(a,p.optString("alias",""),confirmed,false);
        throw new Problem("工具不存在");
    }
    String launch(Intent i)throws Exception{
        if(i==null)throw new Problem("没有可用的应用入口。");
        if(!unlocked(h))throw new Problem("请先解锁。");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{h.startActivity(i);}catch(Exception ex){throw new Problem("系统未允许打开，请在肥鱼助手前台重试。");}
        return "已请求打开，请查看手机。";
    }
    String apps(String a,String query,boolean ok)throws Exception{
        PackageManager pm=h.getPackageManager();
        String q=query.trim().toLowerCase(Locale.ROOT);
        if(q.equals("dshgo")||q.equals("任务助手"))q=DshLink.PACKAGE;
        if(q.equals("米家"))q="com.xiaomi.smarthome";
        if(a.equals("market")&&q.matches("[a-z0-9_.]{3,150}"))return launch(new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id="+q)));
        TreeMap<String,String> matches=new TreeMap<>(),exact=new TreeMap<>();
        for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
            String pkg=r.activityInfo.packageName,label=r.loadLabel(pm).toString().trim();
            String l=label.toLowerCase(Locale.ROOT).replace(" ","");
            if(pkg.contains(q)||l.contains(q))matches.put(pkg,label);
            if(pkg.equals(q)||l.equals(q))exact.put(pkg,label);
        }
        if(a.equals("list")){
            StringBuilder b=new StringBuilder();
            for(String pkg:matches.keySet()){b.append(matches.get(pkg)).append(" · ").append(pkg).append('\n');if(b.length()>1500)break;}
            return b.length()==0?"没有匹配的桌面应用。":b.toString().trim();
        }
        if(q.isEmpty()||exact.size()!=1)throw new Problem("请指定唯一的应用全名或包名，可先查询应用。");
        String pkg=exact.firstKey(),label=exact.get(pkg);
        if(a.equals("info"))return label+" · "+pm.getPackageInfo(pkg,0).versionName+" · "+pkg;
        if(a.equals("open")&&DshLink.PACKAGE.equals(pkg))return "任务助手保持后台运行。如需进入设置，请手动打开 DSH Go。";
        if(a.equals("open"))return launch(pm.getLaunchIntentForPackage(pkg));
        Uri u=Uri.parse("package:"+pkg);
        if(a.equals("settings"))return launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,u));
        if(a.equals("uninstall")&&!pkg.equals(h.getPackageName())&&(pm.getApplicationInfo(pkg,0).flags&ApplicationInfo.FLAG_SYSTEM)==0){
            if(!ok)return h.confirm("提交卸载请求 · "+label+" ("+pkg+")","echo_apps",obj("action",a,"query",pkg));
            return launch(new Intent(Intent.ACTION_UNINSTALL_PACKAGE,u));
        }
        throw new Problem("不支持该操作，系统应用及肥鱼助手不能在此卸载。");
    }
    long writable(boolean local)throws Exception{
        String sql="visible=1 AND calendar_access_level>=500"+(local?" AND account_type='LOCAL'":"");
        try(Cursor c=db.query(Calendars.CONTENT_URI,new String[]{"_id"},sql,null,"isPrimary DESC, _id ASC")){
            if(c!=null&&c.moveToFirst())return c.getLong(0);
        }
        throw new Problem(local?"没有本地日历，已跳过写入测试。":"没有可写的日历。");
    }
    ContentValues values(String title,long onset,long end)throws Exception{
        if(title.trim().isEmpty()||title.length()>180||end<=onset||end-onset>7*86400000L)throw new Problem("请检查标题与起止时间，最长七天。");
        ContentValues v=new ContentValues();v.put(Events.TITLE,title.trim());v.put(Events.DTSTART,onset);
        v.put(Events.DTEND,end);v.put(Events.EVENT_TIMEZONE,ZoneId.systemDefault().getId());return v;
    }
    String calendar(String a,JSONObject p,boolean ok)throws Exception{
        if(h.checkSelfPermission("android.permission.READ_CALENDAR")!=0)throw new Problem("请在肥鱼助手授权日历。");
        if(a.equals("list")){
            LocalDate d=LocalDate.parse(p.optString("date",LocalDate.now().toString()));
            long start=ms(d.atStartOfDay()),end=ms(d.plusDays(Math.min(31,Math.max(1,p.optInt("days",1)))).atStartOfDay());
            Uri.Builder uri=Instances.CONTENT_URI.buildUpon();ContentUris.appendId(uri,start);ContentUris.appendId(uri,end-1);
            StringBuilder out=new StringBuilder();
            try(Cursor c=db.query(uri.build(),new String[]{"event_id","title","begin","end"},"visible=1 AND deleted=0",null,"begin ASC")){
                if(c==null)throw new Problem("日历服务不可用。");
                for(int i=0;i<25&&c.moveToNext();i++)out.append("#").append(c.getLong(0)).append(" ").append(fmt(c.getLong(2))).append(" 到 ").append(fmt(c.getLong(3))).append(" ").append(c.getString(1)).append('\n');
            }
            return out.length()==0?"这段时间没有日程。":out.toString().trim();
        }
        if(h.checkSelfPermission("android.permission.WRITE_CALENDAR")!=0)throw new Problem("没有日历写入权限。");
        String title=p.optString("title",""),old="",guard="";
        long start=0,end=0,id=p.optLong("id",0);
        Uri u=ContentUris.withAppendedId(Events.CONTENT_URI,id);
        if(a.equals("update")||a.equals("delete")){
            try(Cursor c=db.query(u,new String[]{"title","dtstart","dtend","rrule","allDay","rdate","hasAttendeeData"},"deleted=0",null,null)){
                if(id<=0||c==null||!c.moveToFirst())throw new Problem("未找到该日程。");
                if(!c.isNull(3)||c.getInt(4)!=0||!c.isNull(5)||c.getInt(6)!=0)throw new Problem("重复、全天或邀请日程请在系统日历中编辑。");
                old=c.getString(0);start=c.getLong(1);end=c.getLong(2);
                guard=old+"|"+start+"|"+end;
                if(ok&&!guard.equals(p.optString("_guard")))throw new Problem("日程发生变化，请重新确认。");
                p.put("_guard",guard);
            }
        }else if(!a.equals("create"))throw new Problem("不支持的日历操作。");
        if(a.equals("delete")){
            if(!ok)return h.confirm("删除日程 #"+id+" · "+old+"\n"+fmt(start),"echo_calendar",p);
            if(db.delete(u,null,null)!=1)throw new Problem("删除失败。");
            return "日程已删除。";
        }
        if(title.isEmpty())title=old;
        long duration=end>start?end-start:3600000;
        if(p.has("start"))start=ms(LocalDateTime.parse(p.getString("start").replace(' ','T')));
        if(start<=0)throw new Problem("请提供开始时间。");
        end=p.has("end")?ms(LocalDateTime.parse(p.getString("end").replace(' ','T'))):start+duration;
        ContentValues v=values(title,start,end);
        int ahead=p.optInt("ahead",-1);
        if(!ok)return h.confirm((a.equals("create")?"新建日程":"修改 #"+id+" "+old+" 为")+"\n"+title+"\n"+fmt(start)+" 至 "+fmt(end)+(ahead>=0&&a.equals("create")?" · 提前"+ahead+"分钟提醒":"")+Agenda.conflict(db,start,end,id),"echo_calendar",p);
        if(a.equals("create")){
            v.put("calendar_id",writable(false));return "已新建日程 #"+Agenda.insert(db,v,ahead)+(ahead<0?"":"，已添加日历提醒。");
        }
        if(db.update(u,v,null,null)!=1)throw new Problem("修改失败。");return "已修改日程 #"+id;
    }
    Uri localUri(Uri uri,String owner){
        return uri.buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME,owner)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL).build();
    }
    String selfCalendar()throws Exception{
        String owner="echo-local-"+UUID.randomUUID();
        ContentValues cv=new ContentValues();
        cv.put(Calendars.ACCOUNT_NAME,owner);cv.put(Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL);
        cv.put(Calendars.OWNER_ACCOUNT,owner);cv.put(Calendars.CALENDAR_DISPLAY_NAME,"肥鱼 · 临时自检");
        cv.put(Calendars.NAME,owner);cv.put(Calendars.CALENDAR_ACCESS_LEVEL,Calendars.CAL_ACCESS_OWNER);
        cv.put(Calendars.VISIBLE,0);cv.put(Calendars.SYNC_EVENTS,1);cv.put(Calendars.CALENDAR_TIME_ZONE,ZoneId.systemDefault().getId());
        Uri calendar=db.insert(localUri(Calendars.CONTENT_URI,owner),cv);
        if(calendar==null)throw new Problem("未能创建独立的本地测试日历。");
        long cid=ContentUris.parseId(calendar);
        Uri only=ContentUris.withAppendedId(Calendars.CONTENT_URI,cid);
        try{return selfEvent(cid);}
        finally{
            if(db.delete(localUri(only,owner),null,null)!=1)throw new Problem("临时日历未清理。");
            try(Cursor left=db.query(only,new String[]{"_id"},null,null,null)){
                if(left==null||left.moveToFirst())throw new Problem("临时日历清理未确认。");
            }
            note("CAL_CLEAN","已核对临时日历完全移除");
        }
    }
    String selfEvent(long cal)throws Exception{
        calendar("list",obj("date",LocalDate.now().plusYears(10).toString()),false);
        try{writable(false);note("CAL_WRITABLE","已有可写日历");}catch(Problem e){note("CAL_NO_DEFAULT","没有可见的可写日历");}
        note("CAL_READ","日历读取通过，内容不记录");
        long t=ms(LocalDate.now().plusYears(10).atTime(12,0));
        String unique="肥鱼助手 临时自检 "+UUID.randomUUID();
        ContentValues v=values(unique,t,t+60000);v.put("calendar_id",cal);
        long test=Agenda.insert(db,v,10);
        Uri u=ContentUris.withAppendedId(Events.CONTENT_URI,test);
        try{
            try(Cursor due=db.query(Reminders.CONTENT_URI,new String[]{"minutes"},"event_id=?",new String[]{Long.toString(test)},null)){
                if(due==null||!due.moveToFirst()||due.getInt(0)!=10)throw new Problem("未回读到临时提醒。");
                note("CAL_ALERT_OK","日历提醒回读通过");
            }
            ContentValues edit=new ContentValues();edit.put("dtend",t+120000);
            if(db.update(u,edit,null,null)!=1)throw new Problem("修改测试失败");
            try(Cursor c=db.query(u,new String[]{"title","dtend"},null,null,null)){
                if(c==null||!c.moveToFirst()||!unique.equals(c.getString(0))||c.getLong(1)!=t+120000)throw new Problem("回读测试失败");
            }
        }finally{if(db.delete(u,null,null)!=1)throw new Problem("临时测试日程未能删除，请检查日历。");}
        try(Cursor c=db.query(u,new String[]{"deleted"},null,null,null)){
            if(c!=null&&c.moveToFirst()&&c.getInt(0)!=1)throw new Problem("删除结果未确认。");
        }
        note("CAL_CRUD_OK","本地日历增改查删全部通过");return "本地日历测试通过，临时日程已删除。";
    }
    static Map<String,String> devices(String raw)throws Exception{
        Map<String,String> result=new LinkedHashMap<>();
        for(String item:raw.split("[，,\\n]")){
            if(item.trim().isEmpty())continue;
            String[] kv=item.trim().split("\\s*=\\s*");
            if(kv.length!=2||!kv[0].matches("[\\p{L}0-9_]{1,25}")||!kv[1].matches("(light|fan|switch)\\.[a-z0-9_]+")||result.put(kv[0],kv[1])!=null)
                throw new Problem("请按「客厅灯=light.room」逐行填写，不可重名。");
        }
        return result;
    }
    boolean mockOn;
    String home(String a,String alias,boolean ok,boolean demo)throws Exception{
        if(a.equals("open"))return apps("open","米家",false);
        Map<String,String> allow=demo?Collections.singletonMap("测试灯","light.echo_demo"):devices(cfg.devices);
        if(a.equals("list"))return allow.isEmpty()?"尚未添加设备，请在「工具」设置米家桥接。":String.join("、",allow.keySet());
        String id=allow.get(alias);
        if(id==null||!a.matches("state|on|off"))throw new Problem("设备未授权或动作不支持。");
        if(!a.equals("state")&&!ok)return h.confirm((a.equals("on")?"打开":"关闭")+alias+" · "+id,"echo_mijia",obj("action",a,"alias",alias,"_entity",id));
        if(demo){if(!a.equals("state"))mockOn=a.equals("on");return mockOn?"on":"off";}
        Config c=cfg;
        if(c.ha.isEmpty()||c.haKey.isEmpty())throw new Problem("请先配置 Home Assistant。");
        String state="/api/states/"+id;
        if(!a.equals("state"))request(c,"/api/services/"+id.split("\\.")[0]+"/turn_"+a,obj("entity_id",id).toString());
        String got="";
        for(int i=0;i<4;i++){
            if(i>0)Thread.sleep(600);
            got=new JSONObject(request(c,state,null)).optString("state","");
            if(a.equals("state")||got.equals(a))break;
        }
        if(!got.matches("on|off"))throw new Problem("设备离线或状态未知。");
        if(!a.equals("state")&&!a.equals(got))throw new Problem("请求已发出，但设备状态还未确认。");
        return alias+(got.equals("on")?"已开启":"已关闭");
    }
    static String request(Config c,String path,String json)throws Exception{
        HttpURLConnection x=(HttpURLConnection)new URL(c.ha+path).openConnection();
        try{
            x.setInstanceFollowRedirects(false);x.setUseCaches(false);x.setConnectTimeout(4000);x.setReadTimeout(6000);
            x.setRequestProperty("Authorization","Bearer "+c.haKey);
            if(json!=null){x.setDoOutput(true);x.setRequestMethod("POST");x.setRequestProperty("Content-Type","application/json");
                try(OutputStream os=x.getOutputStream()){os.write(json.getBytes("UTF-8"));}}
            if(x.getResponseCode()!=200)throw new Problem("米家桥接返回 HTTP "+x.getResponseCode());
            try(InputStream in=x.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int r;while((r=in.read(buf))!=-1){b.write(buf,0,r);if(b.size()>512000)throw new IOException();}
                return b.toString("UTF-8");
            }
        }finally{x.disconnect();}
    }
    String self()throws Exception{
        String version=apps("info","米家",false);note("APPS_OK","应用查询通过 · "+version);
        if(!home("on","测试灯",true,true).equals("on")||!home("state","测试灯",true,true).equals("on")||
           !home("off","测试灯",true,true).equals("off"))throw new Problem("模拟设备测试失败");
        note("MOCK_HOME_OK","模拟灯开启、查询和关闭通过");return version+"\n模拟灯测试通过。无真实设备操作。";
    }
}
