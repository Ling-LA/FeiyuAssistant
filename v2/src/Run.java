package io.github.ling.echocheck;

import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.util.Log;
import rikka.shizuku.Shizuku;
import java.util.*;
import java.util.concurrent.*;

final class Run {
    static final Handler ui=new Handler(Looper.getMainLooper());
    static final ExecutorService io=Executors.newFixedThreadPool(3);
    static final ExecutorService windows=Executors.newSingleThreadExecutor();
    static volatile IBinder gate;
    static Shizuku.UserServiceArgs args;
    static int mask=-1;
    static long lastConnect,serial;
    static boolean busy,loaded;
    static Config cfg=new Config();
    static String message="设置模型后即可开启分流。",answer="",report="";
    static int requests,kept,delegated;
    static long now(){return SystemClock.elapsedRealtime();}
    static void note(String code,String line){
        if(Looper.myLooper()!=Looper.getMainLooper()){ui.post(()->note(code,line));return;}
        Log.i("EchoRoute",code+" t="+now());
        if(!line.isEmpty()){
            String time=new java.text.SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date());
            report=time+"    "+line+"\n"+report;
            String[] parts=report.split("\n");
            if(parts.length>7)report=String.join("\n",Arrays.copyOf(parts,7));
        }
    }
    static void load(Context c){
        if(loaded)return;
        try{cfg=Config.load(c);loaded=true;
            note(cfg.configured()?cfg.enabled?"CONFIG_ACTIVE":"CONFIG_PAUSED":"CONFIG_EMPTY","");
            if(cfg.configured())message=cfg.enabled?"正在等待新问题。":"配置已保存，分流已暂停。";
        }catch(Exception ex){message="配置暂时无法解密，请检查设备解锁状态或清空后重设。";}
    }
    static boolean auth(){
        try{return Shizuku.pingBinder()&&Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;}
        catch(Throwable ex){return false;}
    }
    static boolean linked(){return gate!=null&&gate.isBinderAlive()&&mask>=0&&(mask&1)!=0&&auth();}
    static final ServiceConnection conn=new ServiceConnection(){
        public void onServiceConnected(ComponentName c,IBinder b){
            gate=b;busy=false;
            windows.execute(()->{int m=Gate.call(b,1);ui.post(()->{
                if(gate!=b)return;
                mask=m;
                note("LINK_"+m,m>=0?"Shizuku 已连接。":"系统状态读取失败，请重新连接。");
            });});
        }
        public void onServiceDisconnected(ComponentName c){gate=null;mask=-1;busy=false;}
    };
    static void connect(Context c){
        if(!auth()||busy||(gate!=null&&gate.isBinderAlive()&&mask>=0)||now()-lastConnect<3500)return;
        lastConnect=now();busy=true;
        try{
            args=new Shizuku.UserServiceArgs(new ComponentName(c,Gate.class)).daemon(false).version(36).processNameSuffix("state");
            Shizuku.bindUserService(args,conn);ui.postDelayed(()->busy=false,4200);
        }catch(Throwable t){busy=false;note("LINK_ERROR","请确认 Shizuku 运行状态。");}
    }
    static void cancel(){
        serial++;
        if(Hub.live!=null)Hub.live.clear();
        answer="";
    }
    static void save(Context c,Config conf)throws Exception{
        conf.save(c);if(!conf.dsh||!conf.enabled)TaskBridge.cancel();cancel();cfg=conf;loaded=true;
        message=conf.enabled?"已开启独立问答。":"已暂停模型和自动转交。";
        note(conf.enabled?"ENABLED":"PAUSED",message);
    }
    static void remove(Context c)throws Exception{
        cancel();cfg=new Config();Config.erase(c);loaded=true;
        requests=kept=delegated=0;report="";message="已清除配置与会话。";
        note("CLEARED","");
    }
}
