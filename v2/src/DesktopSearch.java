package io.github.ling.echocheck;

import android.accessibilityservice.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.accessibility.*;
import static io.github.ling.echocheck.Run.*;

/** The launcher owns the dock. This bridge never draws a window or reads query text. */
final class DesktopSearch {
    static final String KEY="native_search_1",QSB="com.android.quicksearchbox",HOME="com.miui.home";
    final Probe service;
    long opened,epoch;
    boolean active;
    DesktopSearch(Probe p){service=p;}
    static boolean enabled(Context c){return Restore.pref(c).getBoolean(KEY,false);}
    static void set(Context c,boolean on){
        Restore.pref(c).edit().putBoolean(KEY,on).apply();
        if(Probe.live!=null)Probe.live.desktop.configure();
    }
    void configure(){
        epoch++;
        active=enabled(service);
        AccessibilityServiceInfo info=service.getServiceInfo();
        if(info==null)return;
        info.eventTypes=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        info.packageNames=active?new String[]{HOME,QSB}:new String[]{HOME};
        info.notificationTimeout=active?0:30;
        service.strip.configure(active&&HomeStrip.selected(service),info);
        service.setServiceInfo(info);
        note(active?"DOCK_ON":"DOCK_OFF","");
    }
    static boolean same(CharSequence a,String b){return a!=null&&b.contentEquals(a);}
    boolean valid(long token){
        return epoch==token&&active&&service==Probe.live&&service.unlocked()&&!Finder.visible;
    }
    int style(){
        try{return Settings.System.getInt(service.getContentResolver(),"key_home_screen_search_bar",-1);}
        catch(RuntimeException ignored){return -1;}
    }
    void event(AccessibilityEvent event){
        if(!active||event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;
        if(!same(event.getPackageName(),QSB)||!same(event.getClassName(),"android.widget.FrameLayout"))return;
        long t=SystemClock.uptimeMillis();
        if(t-event.getEventTime()>450||t-opened<850||t-Finder.closedAt<380||!valid(epoch))return;
        int style=style();if(style>=0&&style!=1)return;
        verify(++epoch,event.getEventTime(),0);
    }
    void verify(long token,long time,int attempt){
        if(!valid(token)||SystemClock.uptimeMillis()-time>380)return;
        if(!linked()){
            connect(service);
            if(attempt<2)ui.postDelayed(()->verify(token,time,attempt+1),100);
            else note("DOCK_NO_LINK","桌面联动需要连接 Shizuku");
            return;
        }
        IBinder b=gate;
        windows.execute(()->{
            int result=Gate.call(b,7);
            ui.post(()->{
                if(!valid(token)||b!=gate||SystemClock.uptimeMillis()-time>500)return;
                if(result==7)closeNative(token,time);
                else if(attempt<1)ui.postDelayed(()->verify(token,time,attempt+1),50);
                else note(result<0?"DOCK_NO_GATE":"DOCK_OTHER","");
            });
        });
    }
    void closeNative(long token,long time){
        if(!valid(token))return;
        opened=SystemClock.uptimeMillis();
        note("DOCK_MATCH_"+(opened-time),"");
        // Both windows belong to the launcher. Dismiss its panel before starting
        // our search activity, so Back cannot reactivate the previous search.
        if(!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)){
            note("DOCK_CLOSE_FAILED","");return;
        }
        ui.post(()->awaitHome(token,time,0));
    }
    void awaitHome(long token,long time,int attempt){
        if(!valid(token)||SystemClock.uptimeMillis()-time>980)return;
        IBinder b=gate;
        windows.execute(()->{
            int result=Gate.call(b,8);
            ui.post(()->{
                if(!valid(token)||b!=gate||SystemClock.uptimeMillis()-time>1040)return;
                // HyperOS keeps focus on its own panel during the close animation.
                // Only proceed if focus still belongs to this exact pair, or to Home.
                if(result==8||result==7)open(token,time);
                else if(attempt<5)ui.postDelayed(()->awaitHome(token,time,attempt+1),112);
                else note("DOCK_HOME_TIMEOUT","");
            });
        });
    }
    void open(long token,long time){
        if(!valid(token))return;
        note("DOCK_OPEN_"+(SystemClock.uptimeMillis()-time),"");
        try{
            Intent i=new Intent(service,Finder.class).putExtra("dock",true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_NO_ANIMATION);
            service.startActivity(i);
        }catch(RuntimeException ex){note("DOCK_FAILED","未能启动肥鱼搜索，请检查后台弹出权限。");}
    }
}
