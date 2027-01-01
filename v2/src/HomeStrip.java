package io.github.ling.echocheck;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import static io.github.ling.echocheck.Run.*;

/**
 * Opt-in, visible two-button control tied to the launcher's real search bounds.
 * No transparent input surface, input monitoring, synthetic taps or device-wide coordinates.
 */
final class HomeStrip {
    static final String PREF="home_bar_direct";
    static final String BAR="com.miui.home:id/search_bar_extra_layout";
    static final String DOCK="com.miui.home:id/hotseat";
    final Probe p;
    final Rect current=new Rect();
    // Temporary geometry is for the existing type pane only. It is never a
    // source of hit targets for the launcher search or microphone buttons.
    final Rect observed=new Rect(),screenAtMeasure=new Rect();
    int observedWindow=-1;
    long observedAt;
    void forget(){observedWindow=-1;observed.setEmpty();screenAtMeasure.setEmpty();}
    void remember(Found match,Rect screen){
        observedWindow=match.window;observed.set(match.rect);screenAtMeasure.set(screen);observedAt=now();
    }
    boolean alignReturningPane(){
        Caption a=panel();
        if(a==null||bar!=null||hostWindow>=0||observedWindow<0||observed.isEmpty()||
           now()-observedAt>120000||!available())return false;
        try{
            if(focused(observedWindow)==null||p.desktop.style()!=1||
                    !screenAtMeasure.equals(p.getSystemService(WindowManager.class).getCurrentWindowMetrics().getBounds()))return false;
            hostWindow=observedWindow;current.set(observed);a.dock(current);
            ui.removeCallbacks(guard);ui.postDelayed(guard,160);
            request(50);note("INPUT_RESUME","");return true;
        }catch(RuntimeException ignored){return false;}
    }
    final Runnable probe=this::refresh;
    // Some launcher transitions have no TYPE_WINDOW_STATE_CHANGED on HyperOS.
    // Recheck only after a change of focus id. No event text is inspected.
    int lastFocus=-2,possibleLauncher=-1;
    long nextRetry;
    final Runnable transitions=new Runnable(){
        @Override public void run(){
            if(!enabled||Probe.live!=p||!p.unlocked())return;
            AccessibilityWindowInfo w=focused(-1);
            int id=w==null?-1:w.getId();
            if(lastFocus!=id){
                lastFocus=id;
                if(hostWindow>=0&&id!=hostWindow)remove();
                if(bar==null&&id>=0&&!alignReturningPane())request(10);
            }else if(hostWindow<0&&id>=0&&possibleLauncher==id&&now()>nextRetry&&!ui.hasCallbacks(probe)){
                nextRetry=now()+2400;request(45);
            }
            ui.postDelayed(this,bar==null?430:900);
        }
    };
    void watch(){
        ui.removeCallbacks(transitions);lastFocus=-2;
        if(enabled)ui.post(transitions);
    }
    final Runnable guard=new Runnable(){
        @Override public void run(){
            if(!enabled||hostWindow<0)return;
            if(!available()||focused(hostWindow)==null){remove();return;}
            ui.postDelayed(this,175);
        }
    };
    AccessibilityWindowInfo focused(int expected){
        try{
            for(AccessibilityWindowInfo w:p.getWindows()){
                if(!w.isFocused()||w.getDisplayId()!=Display.DEFAULT_DISPLAY)continue;
                if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION||expected>=0&&expected!=w.getId())return null;
                return w;
            }
        }catch(RuntimeException ignored){}
        return null;
    }
    boolean enabled,registered;
    long pauseUntil,checked,lastMiss,batch,blockedUntil;
    int additions;
    int hostWindow=-1,attempts;
    View bar;
    HomeStrip(Probe service){p=service;}
    static boolean selected(Context c){return Restore.pref(c).getBoolean(PREF,false);}
    static void set(Context c,boolean on){
        SharedPreferences.Editor e=Restore.pref(c).edit().putBoolean(PREF,on);
        if(on)e.putBoolean(DesktopSearch.KEY,true);
        e.apply();
        if(Probe.live!=null)Probe.live.desktop.configure();
    }
    final BroadcastReceiver screen=new BroadcastReceiver(){
        public void onReceive(Context c,Intent intent){
            if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction())){ui.removeCallbacks(probe);ui.removeCallbacks(transitions);forget();remove();}
            else {watch();request(65);}
        }
    };
    void configure(boolean on,AccessibilityServiceInfo info){
        stop();
        enabled=on&&Build.VERSION.SDK_INT>=34;
        if(!enabled){info.flags&=~AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;return;}
        info.eventTypes=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED|AccessibilityEvent.TYPE_WINDOWS_CHANGED;
        info.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        // Transition notifications only. The text of events is never used.
        info.packageNames=new String[]{DesktopSearch.HOME,DesktopSearch.QSB,p.getPackageName(),"android","com.android.systemui"};
        info.eventTypes|=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED;
        IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);f.addAction(Intent.ACTION_SCREEN_ON);
        p.registerReceiver(screen,f,Context.RECEIVER_NOT_EXPORTED);registered=true;
        watch();request(140);
    }
    void stop(){
        enabled=false;forget();ui.removeCallbacks(transitions);
        ui.removeCallbacks(probe);remove();
        if(registered){try{p.unregisterReceiver(screen);}catch(RuntimeException ignored){}registered=false;}
    }
    void theme(){if(enabled){forget();remove();request(100);}}
    void request(int delay){
        if(!enabled)return;
        attempts=0;
        if(ui.hasCallbacks(probe)&&delay>=65)return;
        ui.removeCallbacks(probe);ui.postDelayed(probe,delay);
    }
    void event(AccessibilityEvent e){
        if(!enabled)return;
        int type=e.getEventType();
        if(type==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED){
            if(DesktopSearch.same(e.getPackageName(),DesktopSearch.HOME)&&now()-checked>180&&!ui.hasCallbacks(probe))request(45);
            return;
        }
        if(type==AccessibilityEvent.TYPE_WINDOWS_CHANGED){
            if(hostWindow>=0&&focused(hostWindow)==null)remove();
            if(bar==null&&(e.getWindowChanges()&(AccessibilityEvent.WINDOWS_CHANGE_FOCUSED|AccessibilityEvent.WINDOWS_CHANGE_ACTIVE|AccessibilityEvent.WINDOWS_CHANGE_ADDED))!=0){
                if(!alignReturningPane())request(32);
            }
            return;
        }
        if(type!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;
        if(DesktopSearch.same(e.getPackageName(),DesktopSearch.HOME)){
            if(!alignReturningPane())request(25);return;
        }
        if(DesktopSearch.same(e.getPackageName(),p.getPackageName())&&
           (e.getClassName()==null||!e.getClassName().toString().startsWith(p.getPackageName()+".")))return;
        if(hostWindow>=0&&focused(hostWindow)==null)remove();
    }
    Caption panel(){
        Hub h=Hub.live;
        return h!=null&&!h.dead&&h.panel!=null&&h.panel.owner==p&&h.panel.root!=null?h.panel:null;
    }
    Rect panelBounds(){
        if(!available())return null;
        if(hostWindow>=0&&focused(hostWindow)!=null&&!current.isEmpty())return new Rect(current);
        if(alignReturningPane())return new Rect(current);
        try{
            Found f=find();
            if(f!=null){hostWindow=f.window;current.set(f.rect);return new Rect(current);}
        }catch(RuntimeException ignored){}
        return null;
    }
    void panelShown(){
        if(!enabled)return;
        if(bar!=null)bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        ui.removeCallbacks(guard);if(hostWindow>=0)ui.postDelayed(guard,160);
        request(65);
    }
    void panelGone(){
        if(!enabled)return;
        if(bar!=null)bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if(hostWindow>=0&&bar==null)refresh();
        request(40);
    }
    boolean available(){
        return enabled&&Probe.live==p&&p.unlocked()&&!Finder.visible&&
            p.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_PORTRAIT;
    }
    static final class Found {
        int window=-1,count;
        final Rect rect=new Rect(),dock=new Rect();
        void read(AccessibilityNodeInfo node){
            if(!node.isVisibleToUser())return;
            String s=node.getViewIdResourceName();
            if(BAR.equals(s))node.getBoundsInScreen(rect);
            else if(DOCK.equals(s))node.getBoundsInScreen(dock);
        }
        void collect(AccessibilityNodeInfo node,int depth){
            if(depth>12||count++>220||!rect.isEmpty()&&!dock.isEmpty())return;
            read(node);
            for(int j=node.getChildCount()-1;j>=0&&count<220;j--){
                if(!rect.isEmpty()&&!dock.isEmpty())break;
                AccessibilityNodeInfo child=node.getChild(j);
                if(child!=null){try{collect(child,depth+1);}finally{child.recycle();}}
            }
        }
        void byId(AccessibilityNodeInfo root,String name){
            for(AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByViewId(name)){
                try{read(node);}finally{node.recycle();}
            }
        }
        boolean valid(int w,int h,float scale){
            return window>=0&&rect.width()>=w*.55&&rect.height()>=scale*26&&rect.height()<=scale*67
                &&rect.left>=0&&rect.right<=w&&rect.top>h*.76&&rect.bottom<=h
                &&Math.abs(rect.centerX()-w/2)<w*.07&&!dock.isEmpty()&&dock.bottom<=rect.top+scale*3;
        }
    }
    Found find(){
        if(!available())return null;
        if(bar==null)p.clearCache();
        AccessibilityWindowInfo focus=focused(-1);
        if(focus==null)return null;
        AccessibilityNodeInfo root=focus.getRoot(0);
        if(root==null)return null;
        try{
            if(!DesktopSearch.same(root.getPackageName(),DesktopSearch.HOME))return null;
            possibleLauncher=focus.getId();
            if(bar==null)root.refresh();
            Found f=new Found();
            f.window=root.getWindowId();
            if(f.window<0)return null;
            Rect screenBounds=p.getSystemService(WindowManager.class).getCurrentWindowMetrics().getBounds();
            if(screenBounds.width()>=screenBounds.height())return null;
            float scale=p.getResources().getDisplayMetrics().density;
            f.byId(root,BAR);f.byId(root,DOCK);
            if(f.rect.isEmpty()||f.dock.isEmpty())f.collect(root,0);
            if(f.valid(screenBounds.width(),screenBounds.height(),scale)){
                remember(f,screenBounds);return f;
            }
            if(now()-lastMiss>4500){
                lastMiss=now();note("STRIP_BOUNDS_"+f.rect.width()+"_"+f.rect.height()+"_D"+f.dock.height()+"_N"+f.count,"");
            }
            return null;
        }finally{root.recycle();}
    }
    void refresh(){
        ui.removeCallbacks(probe);
        if(!enabled||Build.VERSION.SDK_INT<34||Probe.live!=p)return;
        checked=now();
        if(checked<blockedUntil)return;
        if(checked<pauseUntil){ui.postDelayed(probe,pauseUntil-checked+10);return;}
        try{
            Found f=find();
            if(f==null){
                // A full-screen circle overlay may temporarily hide the launcher's nodes.
                // Only reuse geometry while the same verified launcher window retains focus.
                if(alignReturningPane())return;
                if(panel()!=null&&hostWindow>=0&&available()&&focused(hostWindow)!=null){
                    if(attempts++<5)ui.postDelayed(probe,attempts<=2?140:300);
                    return;
                }
                if(bar!=null)note("STRIP_LOST","");
                remove();
                if(possibleLauncher>=0&&attempts++<5&&p.unlocked()&&available())ui.postDelayed(probe,attempts==1?85:attempts==2?155:340);
                return;
            }
            Caption active=panel();
            if(active!=null){
                // The opaque input pane owns the dock until the conversation closes.
                // Never add a window above it, even on a delayed return from Finder.
                if(hostWindow!=f.window||!current.equals(f.rect)){
                    remove();hostWindow=f.window;current.set(f.rect);
                }
                active.dock(current);
                ui.removeCallbacks(guard);ui.postDelayed(guard,160);
                return;
            }
            if(bar!=null&&hostWindow==f.window&&current.equals(f.rect))return;
            remove();
            if(checked-batch>1000){batch=checked;additions=0;}
            if(++additions>3){blockedUntil=now()+60000;note("STRIP_GUARD","桌面正在切换，原位覆盖暂时停用");return;}
            attach(f);
        }catch(RuntimeException e){remove();note("STRIP_FAIL_"+e.getClass().getSimpleName().toUpperCase(java.util.Locale.ROOT),"");}
    }
    void click(boolean voice){
        if(panel()!=null)return;
        Found match=null;
        try{match=find();}catch(RuntimeException ignored){}
        if(match==null||match.window!=hostWindow||!match.rect.equals(current)||now()<pauseUntil){
            remove();request(150);return;
        }
        pauseUntil=now()+360;
        note(voice?"STRIP_VOICE":"STRIP_SEARCH","");
        try{
            if(voice&&Hub.live!=null&&Hub.live.mic!=null)Hub.live.activate();
            else p.startActivity(voice?FinderWidget.voice(p):new Intent(p,Finder.class)
                .putExtra("direct",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_NO_ANIMATION));
        }catch(RuntimeException e){note("STRIP_OPEN_FAILED","请检查后台弹出权限");}
        request(430);
    }
    View create(Glass g,int height){
        int radius=Math.round(height/g.density/2f);
        LinearLayout v=new LinearLayout(p);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);
        v.setBackground(opaque(g,height));v.setClipToOutline(true);v.setSoundEffectsEnabled(false);
        return fill(v,g,radius);
    }
    static android.graphics.drawable.GradientDrawable opaque(Glass g,int height){
        android.graphics.drawable.GradientDrawable solid=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            g.night?new int[]{0xff2b394e,0xff172333}:new int[]{0xfff9fcff,0xffe7eff9});
        solid.setCornerRadius(height/2f);
        solid.setStroke(Math.max(1,g.dp(.7f)),g.night?0xff465871:0xffffffff);
        return solid;
    }
    View fill(LinearLayout v,Glass g,int radius){
        TextView q=new TextView(p);q.setText("肥鱼搜索");q.setTextSize(15);q.setTextColor(g.muted);
        Glass.font(q,500);q.setGravity(Gravity.CENTER_VERTICAL);
        q.setSingleLine(true);q.setCompoundDrawables(g.icon(20,g.ink,20),null,null,null);q.setCompoundDrawablePadding(g.dp(10));
        q.setPadding(g.dp(14),0,g.dp(6),0);q.setBackground(g.ripple(null,radius));q.setSoundEffectsEnabled(false);
        q.setOnClickListener(x->click(false));v.addView(q,new LinearLayout.LayoutParams(0,-1,1));
        View sep=new View(p);sep.setBackgroundColor(Glass.alpha(g.ink,42));v.addView(sep,new LinearLayout.LayoutParams(Math.max(1,g.dp(.65f)),g.dp(16)));
        ImageButton b=new ImageButton(p);b.setImageDrawable(g.icon(Glass.VOICE,g.accent,23));b.setContentDescription("静音唤醒肥鱼助手");
        b.setBackground(g.ripple(null,radius));b.setPadding(0,0,0,0);b.setSoundEffectsEnabled(false);
        b.setOnClickListener(x->click(true));v.addView(b,new LinearLayout.LayoutParams(g.dp(54),-1));
        return v;
    }
    void attach(Found f){
        Glass g=new Glass(p);
        current.set(f.rect);hostWindow=f.window;bar=create(g,current.height());
        WindowManager.LayoutParams w=new WindowManager.LayoutParams(
            current.width(),current.height(),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        w.setFitInsetsTypes(0);w.gravity=Gravity.TOP|Gravity.LEFT;
        w.x=current.left;w.y=current.top;w.windowAnimations=0;
        w.setTitle("FeiyuHomeSearch");
        g.wm.addView(bar,w);
        ui.removeCallbacks(guard);ui.postDelayed(guard,160);
        note("STRIP_ON_"+current.left+"_"+current.top+"_"+current.right+"_"+current.bottom,"");
    }
    void remove(){
        ui.removeCallbacks(guard);
        if(bar!=null){try{p.getSystemService(WindowManager.class).removeViewImmediate(bar);}catch(Exception ignored){}note("STRIP_OFF","");}
        bar=null;current.setEmpty();hostWindow=-1;
        Caption a=panel();if(a!=null)a.dock(null);
    }
}
