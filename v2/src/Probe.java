package io.github.ling.echocheck;
import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.app.KeyguardManager;
import android.os.PowerManager;
import static io.github.ling.echocheck.Run.*;

public final class Probe extends AccessibilityService {
    static Probe live;
    final HomeStrip strip=new HomeStrip(this);
    final DesktopSearch desktop=new DesktopSearch(this);
    @Override protected void onServiceConnected(){
        live=this; desktop.configure(); load(this); connect(this); note("ACCESS_ON","实时字幕和桌面服务已连接");
    }
    boolean unlocked(){return !getSystemService(KeyguardManager.class).isKeyguardLocked()&&getSystemService(PowerManager.class).isInteractive();}
    boolean eligible(){return live==this&&cfg.enabled&&unlocked();}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){if(strip.enabled)strip.event(e);else desktop.event(e);}
    @Override public void onConfigurationChanged(android.content.res.Configuration c){
        super.onConfigurationChanged(c);strip.theme();ReplyIsland.configurationChanged();if(Hub.live!=null&&Hub.live.panel!=null)Run.ui.post(()->{if(Hub.live!=null)Hub.live.panel.theme();});
    }
    @Override public void onInterrupt(){}
    @Override public void onDestroy(){ReplyIsland.hide();strip.stop();if(Hub.live!=null&&Hub.live.panel.owner==this)Hub.live.panel.hide();if(live==this)live=null;super.onDestroy();}
}
