package io.github.ling.echocheck;

import android.content.*;
import android.content.pm.*;
import android.graphics.ImageFormat;
import android.hardware.HardwareBuffer;
import android.hardware.display.*;
import android.media.*;
import android.os.*;
import android.view.Display;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static io.github.ling.echocheck.Run.*;

/** A foreground service is not proof that a plugin can take a job. Use both signals. */
final class Engine {
    static final String PREF="dsh_on_demand";
    private static final ExecutorService control=Executors.newSingleThreadExecutor();
    private static final AtomicBoolean checking=new AtomicBoolean();
    private static volatile int observed=EngineState.UNKNOWN;
    private static volatile long measured,lastAttempt;
    static volatile boolean opening;
    static volatile String error="";
    static boolean enabled(Context c){return Restore.pref(c).getBoolean(PREF,false);}
    static boolean paired(Context c){return BundleFile.store(c).contains("worker");}
    static boolean interactive(Context c){return Phone.unlocked(c)&&c.getSystemService(PowerManager.class).isInteractive();}
    static String status(Context c){
        if(!DshLink.trusted(c))return "未发现已验证的 DSH Go";
        if(opening)return "引擎启动中";
        if(observed==EngineState.STOPPED&&now()-measured<6500&&!TaskBridge.online())return "本机引擎已停止";
        if(TaskBridge.online())return "本机引擎就绪";
        if(observed==EngineState.RUNNING&&now()-measured<6500)return "服务已启动 · 插件未就绪";
        if(observed==EngineState.STARTING&&now()-measured<6500)return "本机引擎连接中";
        return linked()?"正在检查本机引擎":"插件未连接 · 引擎状态未知";
    }
    static String describe(Context c){
        if(linked()&&!opening)probe();
        return status(c)+"。"+(enabled(c)?(linked()?"已开启按需启动。":"按需启动需要连接 Shizuku。"):"未开启按需启动。");
    }
    static void refresh(){
        if(!linked()||opening||now()-measured<4000||!checking.compareAndSet(false,true))return;
        control.execute(()->{try{probe();}finally{checking.set(false);}});
    }
    private static synchronized int probe(){
        long before=now();
        int value=linked()?Gate.call(gate,Gate.ENGINE_STATUS):EngineState.UNKNOWN;
        measured=now();
        if(value==EngineState.STOPPED)TaskBridge.offline(before);
        if(value!=observed)note("ENGINE_STATE_"+value,"");
        observed=value;return value;
    }
    static void preflight(Context context){
        Context app=context.getApplicationContext();
        control.execute(()->{
            if(!linked()||!interactive(app)||!enabled(app))return;
            try(PrivateScreen screen=new PrivateScreen(app)){
                int status=Gate.call(gate,Gate.ENGINE_TEST,screen.id());
                note("ENGINE_SCREEN_TEST_"+status,"");
                if(status!=1)error="系统未确认副屏可用。";
            }catch(RuntimeException ex){
                note("ENGINE_SCREEN_TEST_"+ex.getClass().getSimpleName().toUpperCase(java.util.Locale.ROOT),"");
                error="设备不支持临时副屏。";
            }
        });
    }
    static void prepare(Hub h,String key){
        if(enabled(h)&&!linked())connect(h);
        control.execute(()->{
            try{ensure(h,key);}
            catch(Exception ex){fail(h,key,"PROBE_FAILED","引擎检查失败，任务未发送。");}
            finally{opening=false;}
        });
    }
    private static boolean pending(Hub h,String key){
        return h==Hub.live&&!h.dead&&TaskBridge.pending(key)&&cfg.enabled&&cfg.dsh&&interactive(h);
    }
    private static void fail(Hub h,String key,String code,String text){
        if(!TaskBridge.pending(key))return;
        error=text;note("ENGINE_"+code,"");
        TaskBridge.failBeforeSend(h,key,text);
    }
    private static boolean releaseJob(Hub h,String key){
        if(!pending(h,key)||!TaskBridge.online())return false;
        error="";TaskBridge.ready(h,key);return true;
    }
    private static void ensure(Hub h,String key)throws Exception{
        if(!pending(h,key))return;
        if(h.server==null||h.server.closed||h.server.socket==null||!h.server.socket.isBound()){
            fail(h,key,"NO_SERVER","肥鱼本机服务未就绪，任务未发送。");return;
        }
        if(!paired(h)){fail(h,key,"UNPAIRED","请先在「连接」中配对本机后台插件。");return;}
        long until=now()+EngineState.START_TIMEOUT-2000;
        if(!linked()&&enabled(h)&&auth()){
            for(int i=0;i<16&&!linked()&&pending(h,key);i++)Thread.sleep(125);
        }
        // A swipe can leave a service record and an abandoned long poll for the old process.
        // End that poll and require the local worker to make a new authenticated request.
        TaskBridge.offline(Long.MAX_VALUE);
        int service=probe();
        if(releaseJob(h,key)||!pending(h,key))return;
        if(service==EngineState.UNKNOWN){
            // Without permission we can still dispatch to a newly connected authenticated worker.
            for(int i=0;i<18&&pending(h,key);i++){Thread.sleep(200);if(releaseJob(h,key))return;}
            fail(h,key,"UNKNOWN","未收到本机插件连接。请检查 Shizuku 和本机引擎。");return;
        }
        if(service!=EngineState.STOPPED){
            TaskBridge.progress(h,key,"正在确认本机插件连接");
            int tries=service==EngineState.STARTING?32:16;
            for(int i=0;i<tries&&pending(h,key);i++){
                Thread.sleep(200);if(releaseJob(h,key))return;
            }
            if(!pending(h,key))return;
            service=probe();
            if(releaseJob(h,key))return;
            if(service==EngineState.RUNNING||service==EngineState.STARTING){
                service=EngineState.DORMANT;
                note("ENGINE_DORMANT","");
            }
        }
        if(!pending(h,key))return;
        if(!enabled(h)){fail(h,key,"DISABLED","本机插件未连接，按需启动未开启。任务未发送。");return;}
        if(!EngineState.canLaunch(service,enabled(h),paired(h),interactive(h),linked(),TaskBridge.online(),lastAttempt,now())){
            if(!releaseJob(h,key))fail(h,key,"DEFER","暂时无法启动，请稍后重试。");return;
        }
        if(!DshLink.trusted(h)||!h.getPackageManager().hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS)){
            fail(h,key,"UNSUPPORTED","设备或客户端不支持后台启动。");return;
        }
        ApplicationInfo info=h.getPackageManager().getApplicationInfo(DshLink.PACKAGE,0);
        if(!info.enabled||(info.flags&ApplicationInfo.FLAG_STOPPED)!=0){
            fail(h,key,"STOPPED","DSH Go 已被系统停用或强行停止。请手动打开一次。");return;
        }
        TaskBridge.progress(h,key,"正在启动本机引擎");
        opening=true;int result;
        try(PrivateScreen screen=new PrivateScreen(h)){
            if(!pending(h,key))return;
            if(!enabled(h)||!linked()){fail(h,key,"DEFER","启动已取消，任务未发送。");return;}
            if(TaskBridge.online())result=1;
            else{
                lastAttempt=now();
                note("ENGINE_LAUNCH","正在按需启动本机引擎");
                result=Gate.call(gate,Gate.ENGINE_WAKE,screen.id());
                note("ENGINE_LAUNCH_RESULT_"+result,"");
            }
            if(result==1){
                while(pending(h,key)&&enabled(h)&&!TaskBridge.online()&&now()<until)Thread.sleep(200);
            }
        }catch(RuntimeException ex){
            note("ENGINE_DISPLAY_"+ex.getClass().getSimpleName().toUpperCase(java.util.Locale.ROOT),"");result=-7;
        }finally{opening=false;note("ENGINE_DISPLAY_CLOSED","");}
        if(!pending(h,key))return;
        if(result!=1){fail(h,key,"REJECTED","系统未允许副屏启动，已取消，未打开主屏。");return;}
        if(!enabled(h)){fail(h,key,"DISABLED","按需启动已关闭，本次任务未发送。");return;}
        if(!TaskBridge.online()){fail(h,key,"TIMEOUT","未收到后台插件连接。请检查 DSH Go 本机引擎的自动启动选项。");return;}
        Thread.sleep(400);
        if(probe()==EngineState.STOPPED||!releaseJob(h,key))
            fail(h,key,"LOST","引擎未能保持后台运行，任务未发送。");
        else note("ENGINE_RECOVERED","本机引擎已按需恢复");
    }

    /** This private display never mirrors the phone. Opaque buffers are discarded, not mapped. */
    private static final class PrivateScreen implements AutoCloseable {
        ImageReader sink;VirtualDisplay display;
        PrivateScreen(Context c){
            try{
                sink=ImageReader.newInstance(640,1080,ImageFormat.PRIVATE,2,HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE);
                sink.setOnImageAvailableListener(q->{
                    try(Image frame=q.acquireLatestImage()){}catch(IllegalStateException ignored){}
                },ui);
                DisplayManager dm=c.getSystemService(DisplayManager.class);
                display=dm.createVirtualDisplay(Gate.DISPLAY_NAME,640,1080,280,sink.getSurface(),
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY);
                if(display==null||id()<=Display.DEFAULT_DISPLAY||
                    (display.getDisplay().getFlags()&Display.FLAG_PRIVATE)==0)throw new IllegalStateException();
            }catch(RuntimeException ex){close();throw ex;}
        }
        int id(){return display.getDisplay().getDisplayId();}
        @Override public void close(){
            try{if(display!=null)display.release();}
            finally{if(sink!=null){sink.setOnImageAvailableListener(null,null);sink.close();}}
        }
    }
}
