package io.github.ling.echocheck;

import android.content.*;
import android.os.*;
import java.util.*;
import java.time.*;
import java.util.regex.*;
import org.json.*;

final class Routines {
    static final String DB="feiyu.routines";
    static final String[] ITEMS={"时间","电量","天气","明天天气","今日日程","明日日程","待办"};
    static String name(String s){return Router.normalize(s).replaceFirst("^(执行|运行|启动)(快捷指令|技能)?","");}
    static String run(Context ctx,String job,boolean notify)throws Exception{
        StringJoiner all=new StringJoiner("\n");
        for(String step:job.split("、")){
            switch(step){
                case "电量":
                    BatteryManager b=ctx.getSystemService(BatteryManager.class);
                    all.add("电量 "+b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)+"%"+(b.isCharging()?" · 充电中":""));break;
                case "时间":all.add(Phone.time());break;
                case "明天天气":case "天气":
                    if(!Restore.pref(ctx).getBoolean("weather_allowed",false))all.add("天气服务未开启");
                    else try{all.add(Weather.manual(ctx,step));}catch(Exception e){all.add(Hub.error(e));}break;
                case "待办":all.add(notify||!Phone.unlocked(ctx)?"待办 · 打开应用查看":Tasks.list(ctx));break;
                case "今日日程":case "明日日程":
                    if(notify||Hub.live==null||!Phone.unlocked(ctx))all.add(step+" · 打开应用查看");
                    else all.add(Hub.live.phone.calendar("list",Phone.obj("date",LocalDate.now().plusDays(step.startsWith("明")?1:0).toString()),false));break;
                default:throw new Phone.Problem("动作不可用，请重新编辑技能。");
            }
        }
        return all.toString();
    }
    static String find(Context c,String name)throws Exception{
        JSONArray a=Memo.load(c,DB);
        for(int j=0;j<a.length();j++)if(name.equals(a.getJSONObject(j).getString("name")))return a.getJSONObject(j).getString("job");
        throw new Phone.Problem("没有同名技能，请在工具中创建。");
    }
    static boolean handle(Hub h,String q,boolean voice){
        Matcher m=Pattern.compile("^(每天|每周[一二三四五六日天]|工作日)(.{2,12}?)(?:自动)?(?:执行|运行)(?:技能|快捷指令)(.+)$").matcher(q);
        if(m.matches()){
            h.work("ROUTINE_PLAN",()->{
                String job=find(h,m.group(3));
                AgendaWords w=AgendaWords.parse(m.group(1)+m.group(2)+"提醒我执行技能",LocalDateTime.now());
                if(w==null||!w.error.isEmpty()||w.at==null)throw new Phone.Problem("请说清周期和时间。");
                return Tasks.request(h,m.group(3),Phone.ms(w.at),w.repeat,job);
            },voice);return true;
        }
        if(q.matches("^(执行|运行|启动)(技能|快捷指令).+")){
            h.work("ROUTINE",()->run(h,find(h,name(q)),false),voice);return true;
        }
        return false;
    }
}
