package io.github.ling.echocheck;

import android.content.*;
import java.time.*;
import java.util.*;
import org.json.*;
import static io.github.ling.echocheck.Run.*;

final class CheckLocal {
    static void expect(boolean condition)throws Phone.Problem{if(!condition)throw new Phone.Problem("自检未通过，请检查最近活动。");}
    static String run(Hub h)throws Exception{
        if(!Phone.unlocked(h))throw new Phone.Problem("请先解锁。");
        LocalDateTime now=LocalDateTime.of(2027,1,1,12,5);
        AgendaWords a=AgendaWords.parse("添加日程明天下午三点项目会议，提前十分钟提醒",now);
        expect(a.at.equals(LocalDateTime.of(2027,1,2,15,0))&&a.ahead==10&&a.title.equals("项目会议"));
        a=AgendaWords.parse("把明天的会议改到下午四点",now);
        expect(a.action.equals("update")&&a.title.equals("会议")&&a.at.getHour()==16);
        a=AgendaWords.parse("工作日早上八点提醒我出发",now);
        expect(a.at.getDayOfWeek()==DayOfWeek.MONDAY);
        expect("录音".equals(Documents.request("总结这段录音")));
        note("CHECK_SCHEDULE","日程、改期和重复规则通过");
        String fixture="fy.audit.sample";
        JSONArray rows=new JSONArray().put(Phone.obj("text","测试片段","id","demo"));
        try{
            Memo.store(h,fixture,rows);expect(Memo.load(h,fixture).getJSONObject(0).getString("text").equals("测试片段"));
        }finally{h.deleteSharedPreferences(fixture);}
        note("CHECK_STORAGE","临时记事加密回读与清理通过");
        expect(Routines.run(h,"电量、时间",false).contains("%"));
        expect(Mcp.tools().length()==8);
        expect(!AnswerCopy.html("<script>test</script>").contains("<script>"));
        java.io.ByteArrayOutputStream presentation=new java.io.ByteArrayOutputStream();
        Deck.write(h.getAssets().open("feiyu-layout.pptx"),presentation,"## 第一页\n测试 & 示例\n## 第二页\n本机导出");
        expect(presentation.size()>3000);
        note("CHECK_DECK","演示文稿本地生成通过");
        note("CHECK_ACTIONS","本地组合动作和八项工具注册通过");
        android.graphics.Bitmap demo=android.graphics.Bitmap.createBitmap(224,224,android.graphics.Bitmap.Config.ARGB_8888);
        expect(Listener.sequence(h,"小鱼同学").contains("@小鱼同学"));
        expect(Listener.sequence(h,"你好小满").contains("@你好小满"));
        expect(SpeechReview.resolve("结束对方","结束对方","",true,false,Accent::syllable).clarify);
        expect(!Conversation.quickEnd("结束对方")&&Conversation.quickEnd("结束对话"));
        expect(SpeechReview.resolve("献在几点","现在几点","",true,false,Accent::syllable).text.equals("现在几点"));
        note("CHECK_EXIT","口音复核与模糊退出保护通过");
        Accent.check(h);
        expect("".equals(WakeNames.afterWake("飞鱼，飞鱼。","肥鱼肥鱼",Accent::syllable)));
        expect("现在几点".equals(WakeNames.afterWake("小鱼同学，小鱼同学， 现在几点","小鱼同学",Accent::syllable)));
        expect(Session.start(Session.Source.BUTTON).next().repeat().silent());
        note("CHECK_REWAKE","重复唤醒、连说指令、按键静音通过");
        note("CHECK_WORDS","自定义唤醒词发音校验通过");
        demo.setPixel(1,2,android.graphics.Color.RED);
        android.graphics.Bitmap rotated=PhotoTools.transform(demo,1);
        expect(rotated.getPixel(221,1)==android.graphics.Color.RED&&demo.getPixel(1,2)==android.graphics.Color.RED);
        rotated.recycle();
        note("CHECK_PHOTO","照片旋转和原图保护通过");
        try(Scenes model=new Scenes(h)){model.classify(demo);note("CHECK_SCENES","离线识物引擎通过");}
        catch(Throwable ex){note("SCENE_ERROR_"+ex.getClass().getSimpleName().toUpperCase(java.util.Locale.ROOT),"识物引擎加载失败");throw new Phone.Problem("无法加载离线识物引擎。");}
        finally{demo.recycle();}
        String s=h.phone.selfCalendar();
        note("CHECK_FINISHED","本地自检通过");
        return "日程语义、待办规则、临时记事、技能、工具注册已通过。"+s;
    }
}
