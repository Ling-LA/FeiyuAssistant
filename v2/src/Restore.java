package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.os.Build;

public final class Restore extends BroadcastReceiver {
    static SharedPreferences pref(Context c){return c.getSharedPreferences("v2",0);}
    static boolean enabled(Context c){return pref(c).getBoolean("autoWake",true);}
    static void visible(Activity a){
        if(a.isFinishing()||a.isDestroyed()||!a.hasWindowFocus()||!Phone.unlocked(a)||!enabled(a))return;
        Hub h=Hub.live;
        if(h!=null&&(h.mic!=null||h.dead))return;
        if(a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){
            if(a instanceof Dashboard&&!pref(a).getBoolean("askedMic",false)){
                pref(a).edit().putBoolean("askedMic",true).apply();
                a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},51);
            }
            return;
        }
        try{
            a.startForegroundService(new Intent(a,Hub.class).setAction("auto"));
            Run.note("AUTO_WAKE","已请求恢复本地语音");
        }catch(RuntimeException e){Run.note("AUTO_DENIED","系统限制了麦克风，请在首页开启。");}
    }
    static void ask(Context c){
        if(!enabled(c)||!pref(c).getBoolean("listening",false))return;
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)return;
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(Hub.channel,"肥鱼助手后台服务",NotificationManager.IMPORTANCE_LOW));
        PendingIntent pi=PendingIntent.getActivity(c,902,new Intent(c,Resume.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        nm.notify(822,new Notification.Builder(c,Hub.channel).setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("肥鱼助手 · 唤醒已暂停").setContentText("点按恢复本机麦克风和 MCP 服务")
            .setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true).build());
    }
    @Override public void onReceive(Context c,Intent i){
        if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))ask(c);
    }
}
