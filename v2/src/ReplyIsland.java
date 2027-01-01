package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.Build;

import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import static io.github.ling.echocheck.Run.*;

/** App-owned task reply. Only the pill accepts touches. No audio, keyboard or full-screen input. */
final class ReplyIsland {
    private static final String CHANNEL="task-replies";
    private static final int NOTICE=826;
    private static ReplyIsland current;
    private final Probe service;
    private final Glass g;
    private final LinearLayout body,head;
    private final TextView label;
    private final ImageView toggle;
    private final ScrollView detail;
    private final WindowManager.LayoutParams lp;
    private final String result,title;
    private final Runnable expire=()->dismiss(false);
    private boolean expanded,closed;
    private Dialog dialog;
    private View surface;
    private long deadline;
    static void configurationChanged(){
        ReplyIsland old=current;
        if(old==null||old.closed)return;
        if(!Engine.interactive(old.service)){hide();return;}
        int offset=old.detail.getScrollY();
        long left=Math.max(500,old.deadline-now());
        old.dismiss(true);
        try{
            ReplyIsland next=new ReplyIsland(old.service,old.title,old.result);
            current=next;next.expanded=old.expanded;next.layout();next.attach();
            next.detail.post(()->next.detail.scrollTo(0,offset));
            next.schedule(left);
        }catch(RuntimeException e){hide();notifyPrivate(old.service);}
    }
    static void hide(){if(current!=null)current.dismiss(true);}
    static void clear(Context c){
        hide();
        c.getSystemService(NotificationManager.class).cancel(NOTICE);
    }
    static void notifyPrivate(Context c){
        try{
            NotificationManager nm=c.getSystemService(NotificationManager.class);
            NotificationChannel nc=new NotificationChannel(CHANNEL,"后台任务答复",NotificationManager.IMPORTANCE_LOW);
            nc.setSound(null,null);nc.enableVibration(false);nc.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
            nm.createNotificationChannel(nc);
            PendingIntent tap=PendingIntent.getActivity(c,NOTICE,new Intent(c,Dashboard.class)
                .setAction("io.github.ling.echocheck.TASK_REPLY"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(NOTICE,new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("肥鱼助手 · DSH Go").setContentText("后台任务有新结果，点按查看")
                .setVisibility(Notification.VISIBILITY_SECRET).setContentIntent(tap).setOnlyAlertOnce(true)
                .setTimeoutAfter(1800000).setAutoCancel(true).build());
            note("BG_REPLY_PRIVATE","");
        }catch(RuntimeException e){note("BG_NOTICE_UNAVAILABLE","");}
    }
    static void show(Hub h,String title,String result){
        hide();
        if(!Engine.interactive(h)||Probe.live==null){notifyPrivate(h);return;}
        try{
            ReplyIsland island=new ReplyIsland(Probe.live,title,result);
            current=island;island.attach();
        }catch(RuntimeException e){hide();notifyPrivate(h);}
    }
    private int dp(int n){return g.dp(n);}
    private TextView text(int size,int color,int weight){
        TextView t=new TextView(service);t.setTextSize(size);t.setTextColor(color);Glass.font(t,weight);return t;
    }
    private int limit(int n){return Math.min(dp(n),service.getResources().getDisplayMetrics().widthPixels-dp(28));}
    private ReplyIsland(Probe p,String state,String response){
        service=p;g=new Glass(p);title=state;result=response;
        lp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        lp.setTitle("FeiyuTaskReply");lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;lp.y=dp(5);
        lp.windowAnimations=0;
        body=new LinearLayout(p);body.setOrientation(LinearLayout.VERTICAL);
        head=new LinearLayout(p);head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(15),0,dp(6),0);head.setMinimumHeight(dp(48));
        head.setSoundEffectsEnabled(false);head.setOnClickListener(v->expand());
        head.setOnTouchListener(new View.OnTouchListener(){
            float start;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN)start=e.getRawY();
                if(e.getActionMasked()==MotionEvent.ACTION_UP&&start-e.getRawY()>dp(16)){
                    v.setPressed(false);dismiss(false);return true;
                }
                return false;
            }
        });
        body.addView(head,new LinearLayout.LayoutParams(-1,-2));
        ImageView mark=new ImageView(p);mark.setImageDrawable(g.icon(Glass.TASK,g.accent,20));
        mark.setContentDescription("肥鱼助手");head.addView(mark,new LinearLayout.LayoutParams(dp(23),dp(32)));
        label=text(15,g.ink,600);label.setPadding(dp(8),0,0,0);label.setMaxLines(1);label.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        toggle=new ImageView(p);toggle.setScaleType(ImageView.ScaleType.CENTER);toggle.setSoundEffectsEnabled(false);toggle.setBackground(g.ripple(null,22));
        toggle.setOnClickListener(v->{if(expanded)dismiss(false);else expand();});
        head.addView(toggle,new LinearLayout.LayoutParams(dp(41),dp(48)));
        detail=new ScrollView(p){
            @Override protected void onMeasure(int w,int h){
                int cap=Math.max(dp(54),Math.min(dp(276),getResources().getDisplayMetrics().heightPixels/2-dp(52)));
                super.onMeasure(w,MeasureSpec.makeMeasureSpec(cap,MeasureSpec.AT_MOST));
            }
        };
        TextView t=text(17,g.ink,400);t.setLineSpacing(dp(4),1);t.setText(result);t.setPadding(dp(18),0,dp(18),dp(17));
        detail.addView(t,new ScrollView.LayoutParams(-1,-2));
        detail.setOnTouchListener((v,e)->{schedule(45000);return false;});
        detail.setOnScrollChangeListener((v,x,y,ox,oy)->schedule(45000));
        body.addView(detail,new LinearLayout.LayoutParams(-1,-2));
        layout();
    }
    private void layout(){
        String snippet="DSH Go  ·  "+ReplyRoute.truncate(ReplyRoute.preview(result),72);
        label.setText(expanded?title:snippet);
        lp.width=expanded?limit(410):Math.min(limit(332),Math.max(dp(177),(int)Math.ceil(label.getPaint().measureText(snippet))+dp(98)));
        toggle.setContentDescription(expanded?"关闭任务答复":"展开任务答复");
        toggle.setImageDrawable(g.icon(expanded?Glass.CLOSE:Glass.DOWN,g.muted,17));
        detail.setVisibility(expanded?View.VISIBLE:View.GONE);
        if(surface!=null)applyGlass();
    }
    private void applyGlass(){
        int radius=expanded?27:30;
        if(dialog==null){g.frost(body,radius,true);return;}
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(g.glass(radius,true));
        if(Build.VERSION.SDK_INT>=31)try{
            window.setBackgroundBlurRadius(g.blur?Math.min(104,dp(23)):0);
        }catch(RuntimeException ignored){}
    }
    private void attachSurface(){
        g.observe(body,()->{if(!closed&&surface!=null)applyGlass();});
        try{
            dialog=new Dialog(service,android.R.style.Theme_Material_Light_Dialog_NoActionBar);
            Window w=dialog.getWindow();w.setAttributes(lp);w.setDimAmount(0);
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setWindowAnimations(0);
            dialog.setCancelable(false);dialog.setContentView(body);w.setLayout(lp.width,lp.height);
            surface=w.getDecorView();applyGlass();dialog.show();applyGlass();
        }catch(RuntimeException e){
            if(dialog!=null)try{dialog.dismiss();}catch(RuntimeException ignored){}
            if(body.getParent() instanceof ViewGroup)((ViewGroup)body.getParent()).removeView(body);
            dialog=null;surface=body;applyGlass();g.wm.addView(body,lp);
        }
    }
    private void schedule(long delay){
        deadline=now()+delay;ui.removeCallbacks(expire);ui.postDelayed(expire,delay);
    }
    private void attach(){
        attachSurface();
        if(Glass.motion()){
            surface.setAlpha(.1f);surface.setTranslationY(-dp(7));surface.setScaleX(.91f);
            surface.animate().alpha(1f).translationY(0).scaleX(1).setDuration(185).start();
        }
        schedule(14000);note("BG_REPLY_ISLAND","");
    }
    private void expand(){
        if(closed||!Engine.interactive(service)){dismiss(true);return;}
        expanded=!expanded;
        surface.animate().cancel();surface.setAlpha(1);surface.setScaleX(1);surface.setTranslationY(0);
        try{
            layout();
            if(dialog!=null)dialog.getWindow().setLayout(lp.width,lp.height);
            else g.wm.updateViewLayout(body,lp);
            if(expanded){
                detail.scrollTo(0,0);
                if(Glass.motion()){detail.setAlpha(.1f);detail.animate().alpha(1f).setDuration(160).start();}
            }
            schedule(expanded?45000:14000);note(expanded?"BG_ISLAND_EXPAND":"BG_ISLAND_FOLD","");
        }catch(RuntimeException e){dismiss(true);notifyPrivate(service);}
    }
    private void dismiss(boolean immediate){
        if(closed)return;
        closed=true;if(current==this)current=null;ui.removeCallbacks(expire);
        Runnable remove=()->{try{if(dialog!=null){if(dialog.isShowing())dialog.dismiss();}else if(body.isAttachedToWindow())g.wm.removeViewImmediate(body);}catch(RuntimeException ignored){}};
        if(surface==null){remove.run();return;}
        surface.animate().cancel();
        if(immediate||!Glass.motion())remove.run();
        else{
            surface.animate().alpha(0).translationY(-dp(5)).setDuration(130).withEndAction(remove).start();
            ui.postDelayed(remove,280);
        }
        note("BG_ISLAND_CLOSED","");
    }
}
