package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.text.*;
import android.widget.*;
import android.view.*;
import java.util.*;
import org.json.*;
import static io.github.ling.echocheck.Run.*;

final class TaskBridge {
    static volatile String id="",question="",state="暂无任务",report="";
    private static long since,lastSeen,ended,preparedAt,generation;
    private static boolean prepared;
    private static boolean open,claimed,stopping,waiting;
    private static Session session;
    private static long stamp;
    static synchronized boolean pendingFor(Hub h){return open&&session==h.turn&&stamp==h.stamp;}
    static synchronized boolean online(){return EngineState.recent(lastSeen,now());}
    static synchronized boolean pending(String key){return key.equals(id)&&open&&!claimed&&!stopping;}
    static synchronized void offline(long before){
        if(lastSeen>before)return;
        lastSeen=0;generation++;TaskBridge.class.notifyAll();
    }
    static synchronized void ready(Hub h,String key){
        if(!pending(key))return;
        prepared=true;preparedAt=now();state="等待后台插件领取";
        TaskBridge.class.notifyAll();publish(h);
        ui.postDelayed(()->expire(h,key,false),EngineState.CLAIM_TIMEOUT+500);
    }
    static synchronized void progress(Hub h,String key,String value){
        if(!pending(key))return;
        state=value;publish(h);
    }
    static synchronized void failBeforeSend(Hub h,String key,String msg){
        if(pending(key))finish(h,"error",msg);
    }
    static synchronized String start(Hub h,String q,boolean retry){
        if(h==null||h.dead||!Phone.unlocked(h)||!cfg.enabled||!cfg.dsh||q.trim().isEmpty()||!DshLink.trusted(h))
            return "请确认本机 DSH Go 已安装并开启任务分流。";
        if(open)return "已有任务正在后台处理，可说「查看任务进度」或「取消后台任务」。";
        if(!retry&&q.equals(question)&&now()-ended<45000)return "刚刚处理过这条任务。如需重试，请到工具页确认。";
        session=h.turn;stamp=h.stamp;question=q;id=UUID.randomUUID().toString();since=now();
        state="正在检查本机引擎";report="";open=true;prepared=false;claimed=false;stopping=false;
        String key=id;
        ReplyIsland.clear(h);
        note("BG_QUEUE","已加入本机后台队列");
        Engine.prepare(h,key);
        ui.postDelayed(()->{synchronized(TaskBridge.class){
            if(pending(key)&&!prepared)finish(h,"timeout","本机引擎没有按时就绪，未发送任务。");
        }},EngineState.START_TIMEOUT);
        ui.postDelayed(()->expire(h,key,true),600000);
        return state;
    }
    static synchronized void expire(Hub h,String key,boolean all){
        if(open&&key.equals(id)&&(all||!claimed))finish(h,"timeout",claimed?"任务超时，执行状态未知。重试前请核对。":"插件未领取任务，未发送。");
    }
    static synchronized void closed(){
        offline(Long.MAX_VALUE);
        if(open&&!claimed)cancel();
    }
    static synchronized void locked(){
        session=null;
        if(open&&!claimed)cancel();
    }
    static synchronized void cancel(){
        if(!open)return;
        if(!claimed){open=false;ended=now();state="已取消，未发送";report="";return;}
        stopping=true;state="已请求停止后台任务";String key=id;
        ui.postDelayed(()->{synchronized(TaskBridge.class){
            if(key.equals(id)&&open&&stopping)finish(Hub.live,"timeout","未收到停止确认，请先核对执行情况。");
        }},15000);
    }
    // One authenticated local worker. A claimed job is never automatically re-issued.
    static synchronized JSONObject exchange(Hub h,JSONObject req)throws Exception{
        if(h.dead)throw new IllegalStateException();
        if(!online())note("BG_ONLINE","DSH Go 本机后台插件已连接");
        lastSeen=now();
        String op=req.getString("op");
        if(op.equals("pull")){
            if(waiting||open&&claimed)return Phone.obj("op","wait");
            long epoch=generation,until=now()+12000;
            waiting=true;
            try{while(epoch==generation&&(!open||!prepared)&&!h.dead&&now()<until)TaskBridge.class.wait(Math.max(1,until-now()));}
            finally{waiting=false;}
            if(epoch==generation&&open&&prepared&&!claimed&&!h.dead&&cfg.enabled&&cfg.dsh&&Engine.interactive(h)&&now()-preparedAt<=EngineState.CLAIM_TIMEOUT){
                claimed=true;state="DSH Go 正在后台处理";note("BG_CLAIM","本机引擎已领取");
                publish(h);
                return Phone.obj("op","run","id",id,"question",question);
            }
            return Phone.obj("op","wait");
        }
        if(!open||!claimed||!id.equals(req.optString("id")))return Phone.obj("op","cancel");
        if(op.equals("status"))return Phone.obj("op",stopping?"cancel":"active");
        if(!op.matches("done|error|stopped"))throw new IllegalArgumentException();
        String text=req.optString("text","").trim();
        if(op.equals("done")&&text.isEmpty())op="error";
        finish(h,op,op.equals("stopped")?"后台执行已停止，已完成的操作不会撤销。":text.substring(0,Math.min(text.length(),6000)));
        return Phone.obj("op","ack");
    }
    private static void finish(Hub h,String code,String result){
        open=false;ended=now();report=result;
        state=code.equals("done")?"DSH Go · 已完成":code.equals("stopped")?"任务已停止":code.equals("timeout")?"任务超时":"后台执行失败";
        note("BG_"+code.toUpperCase(Locale.ROOT),state);
        if(h!=null)publish(h);
        String key=id;
        ui.postDelayed(()->{synchronized(TaskBridge.class){if(!open&&key.equals(id)){report=question=id="";session=null;state="暂无任务";}}},1800000);
    }
    private static void publish(Hub h){
        String key=id,title=state,text=report.isEmpty()?state:report;
        boolean terminal=!open;
        Session owner=session;long ticket=stamp;
        ui.post(()->{
            if(h.dead||!key.equals(id)||(!terminal&&!pendingUpdate(key)))return;
            boolean original=owner!=null&&h.turn==owner&&h.stamp==ticket&&!h.processing&&!h.editing&&!h.speaking;
            boolean visible=h.panel.visible();
            ReplyRoute route=ReplyRoute.choose(terminal,Engine.interactive(h),
                Probe.live!=null&&Restore.pref(h).getBoolean("captions",true),
                visible,original&&"DSH Go".equals(h.panel.source));
            if(original&&route!=ReplyRoute.PRIVATE_NOTICE){message=title;answer=text;}
            switch(route){
                case ORIGINAL:
                    if(terminal){
                        h.panel.taskAnswer(title,text);
                        note("BG_REPLY_PANEL","");
                        if(h.chat)h.nextTurn();
                    }else h.panel.render("DSH Go",h.panel.question,text,60000);
                    break;
                case INLINE:h.panel.alongside(text);note("BG_REPLY_INLINE","");break;
                case ISLAND:
                    // A late answer must not restart the microphone or recreate a dismissed panel.
                    if(original)h.chat=false;
                    ReplyIsland.show(h,title,text);break;
                case PRIVATE_NOTICE:ReplyIsland.notifyPrivate(h);break;
                default:break;
            }
        });
    }
    private static synchronized boolean pendingUpdate(String key){return open&&id.equals(key);}
    // MCP tools do not know the transport ticket. Only the paired worker can finalize it.
    static synchronized String reply(Hub h,JSONObject input)throws Exception{
        if(!"status".equals(input.optString("action")))throw new Phone.Problem("回执由本机后台插件直接提交。");
        return state;
    }
    static synchronized void show(Dashboard a){
        if(!Phone.unlocked(a))return;
        String q=question,key=id;
        FrostDialog.Builder b=new FrostDialog.Builder(a).setTitle(state).setSymbol(Glass.TASK)
            .setMessage(q.isEmpty()?"后台任务的最近一次结果在这里保留 30 分钟。":q+"\n\n"+(report.isEmpty()?state:report))
            .setNegativeButton("关闭",null);
        if(open)b.setNeutralButton("停止任务",(x,i)->{if(id.equals(key)){cancel();a.toast(state);}});
        else if(!q.isEmpty())b.setPositiveButton("重试",(x,i)->new FrostDialog.Builder(a).setTitle("重新提交这条任务？")
            .setMessage("之前的操作可能已执行，请确认不会重复处理。")
            .setNegativeButton("取消",null).setPositiveButton("重新提交",(y,j)->{
                if(id.equals(key))a.toast(start(Hub.live,q,true));
            }).show());
        if(!open&&"DSH Go · 已完成".equals(state)&&!report.isEmpty()){
            String response=report;
            b.setNeutralButton("另存答复",(dlg,i)->AnswerCopy.choose(a,response));
        }
        FrostDialog d=b.create();d.show();
    }
}
