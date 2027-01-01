package io.github.ling.echocheck;

import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.content.*;
import java.util.*;
import static io.github.ling.echocheck.Run.*;

/** Live captions for the current voice turn. Never inspects other windows. */
final class Caption {
    final Hub h;
    Probe owner;
    Glass g;
    Pane upper,lower;
    Ink ink;
    LinearLayout root;
    TextView state,heard,line;
    ScrollView scroller;
    int last;
    String question="",source="正在听";
    long until;
    boolean done,expanded;
    final Runnable expire=()->{if(now()>=until)hide();};
    Caption(Hub h){this.h=h;}
    int d(int i){return g.dp(i);}
    int width(){return Math.min(d(510),owner.getResources().getDisplayMetrics().widthPixels-d(26));}
    TextView label(LinearLayout p,String s,int size,int color,boolean bold){
        TextView t=new TextView(p.getContext());t.setText(s);t.setTextSize(size);t.setTextColor(color);Glass.font(t,bold?600:400);t.setLineSpacing(d(3),1);
        p.addView(t,new LinearLayout.LayoutParams(-2,-2));return t;
    }
    final class Pane {
        final View body;final Glass skin;final WindowManager manager;
        final WindowManager.LayoutParams lp;
        android.app.Dialog window;
        boolean gone,dialog;
        final Rect dock=new Rect();
        final int originalInsets;
        ValueAnimator fade;
        Pane(View view,boolean top){
            body=view;skin=g;manager=g.wm;
            lp=new WindowManager.LayoutParams(top?Math.min(width(),d(Math.max(214,120+16*(Identity.nick(h).length()+h.wakeReply.length())))):width(),-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
            lp.gravity=(top?Gravity.TOP:Gravity.BOTTOM)|Gravity.CENTER_HORIZONTAL;lp.y=d(top?9:18);lp.setTitle(top?"EchoVoiceCaption":"EchoInputBar");
            lp.windowAnimations=0;lp.alpha=Glass.motion()?0.05f:1f;
            originalInsets=lp.getFitInsetsTypes();
            if(!top){
                Rect position=owner.strip.panelBounds();
                if(position!=null){position(position);if(owner.strip.bar==null)lp.alpha=1f;}
            }
            try{
                android.app.Dialog dialogBox=new android.app.Dialog(owner,android.R.style.Theme_Material_Light_Dialog_NoActionBar);
                window=dialogBox;Window w=dialogBox.getWindow();w.setAttributes(lp);
                w.setBackgroundDrawable(g.glass(29,true));w.setDimAmount(0);w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                w.setWindowAnimations(0);w.setContentView(view);dialogBox.setCancelable(false);w.setLayout(lp.width,lp.height);
                g.observe(view,this::blur);dialogBox.show();dialog=true;blur();
            }catch(Exception e){
                if(view.getParent() instanceof ViewGroup)((ViewGroup)view.getParent()).removeView(view);
                if(window!=null)try{window.dismiss();}catch(Exception ignored){}
                dialog=false;window=null;g.frost(view,28,true);
                manager.addView(view,lp);note("GLASS_FALLBACK","");
            }
            if(!dock.isEmpty())surface();
            animate(1f,185,null);
        }
        void position(Rect r){
            if(r==null||r.isEmpty()){
                dock.setEmpty();
                lp.flags&=~WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;lp.setFitInsetsTypes(originalInsets);
                lp.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;lp.x=0;lp.y=d(18);lp.width=width();lp.height=-2;
                return;
            }
            dock.set(r);
            Rect bounds=manager.getCurrentWindowMetrics().getBounds();
            int pad=d(3),w=bounds.width(),h=bounds.height();
            lp.flags|=WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;lp.setFitInsetsTypes(0);
            lp.gravity=Gravity.TOP|Gravity.LEFT;
            lp.width=Math.min(w,Math.max(width(),r.width()+d(12)));
            lp.height=Math.max(d(56),r.height()+2*pad);
            lp.x=Math.max(0,Math.min(w-lp.width,r.centerX()-lp.width/2));
            lp.y=Math.max(0,Math.min(r.top-pad,h-lp.height-d(10)));
        }
        void surface(){
            android.graphics.drawable.Drawable bg=dock.isEmpty()?skin.glass(28,true):HomeStrip.opaque(skin,lp.height);
            if(dialog)window.getWindow().setBackgroundDrawable(bg);
            else body.setBackground(bg);
            blur();
            note(dock.isEmpty()?"INPUT_FLOAT":"INPUT_DOCK_"+lp.x+"_"+lp.y+"_"+lp.width+"_"+lp.height,"");
        }
        void anchor(Rect r){
            if(gone||(r==null?dock.isEmpty():dock.equals(r)))return;
            position(r);surface();update();
        }
        void blur(){
            if(dialog&&!gone&&Build.VERSION.SDK_INT>=31)try{
                window.getWindow().setBackgroundBlurRadius(dock.isEmpty()&&skin.blur?Math.min(104,skin.dp(23)):0);
            }catch(RuntimeException ignored){}
        }
        void update(){
            try{
                if(dialog){
                    Window w=window.getWindow();WindowManager.LayoutParams a=w.getAttributes();
                    a.alpha=lp.alpha;a.width=lp.width;a.height=lp.height;a.flags=lp.flags;
                    a.gravity=lp.gravity;a.x=lp.x;a.y=lp.y;a.setFitInsetsTypes(lp.getFitInsetsTypes());
                    w.setAttributes(a);
                }else manager.updateViewLayout(body,lp);
            }catch(Exception ignored){}
        }
        void resize(int w){if(w!=lp.width){lp.width=w;update();}}
        void animate(float end,int ms,Runnable complete){
            if(fade!=null){fade.removeAllListeners();fade.cancel();}
            if(!Glass.motion()){lp.alpha=end;update();if(complete!=null)complete.run();return;}
            fade=ValueAnimator.ofFloat(lp.alpha,end);fade.setDuration(ms);
            fade.addUpdateListener(v->{lp.alpha=(float)v.getAnimatedValue();update();});
            if(complete!=null)fade.addListener(new AnimatorListenerAdapter(){public void onAnimationEnd(Animator a){complete.run();}});
            fade.start();
        }
        void dismiss(boolean immediate){
            if(gone)return;gone=true;
            Runnable finish=()->{try{if(dialog)window.dismiss();else manager.removeViewImmediate(body);}catch(Exception ignored){}};
            if(immediate){if(fade!=null)fade.cancel();finish.run();return;}
            lp.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;animate(0,125,finish);
            Run.ui.postDelayed(()->{if(body.isAttachedToWindow()){if(fade!=null)fade.end();finish.run();}},270);
        }
    }
    final class Ink extends View {
        final Path stroke=new Path();final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final ArrayList<Float> points=new ArrayList<>();
        final float slop;
        float x0,y0,minX,minY,maxX,maxY;
        boolean drawing;
        Ink(Context c){super(c);slop=ViewConfiguration.get(c).getScaledTouchSlop();setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void pt(float x,float y){
            if(points.size()>4100)return;
            if(points.isEmpty())stroke.moveTo(x,y);else stroke.lineTo(x,y);
            points.add(x);points.add(y);minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y);
        }
        @Override protected void onDraw(Canvas cv){
            if(!drawing)return;
            cv.drawColor(0x200b1530);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(6));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            p.setShader(null);p.setColor(0x910a2856);cv.drawPath(stroke,p);
            p.setStrokeWidth(d(3));p.setShader(new LinearGradient(minX,minY,maxX+1,maxY+1,0xff86fff0,0xff9eb2ff,Shader.TileMode.CLAMP));cv.drawPath(stroke,p);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(!Phone.unlocked(h)||ink!=this||e.getPointerCount()!=1){close();return true;}
            float x=e.getX(),y=e.getY();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    points.clear();stroke.reset();x0=minX=maxX=x;y0=minY=maxY=y;pt(x,y);hold(12000);break;
                case MotionEvent.ACTION_MOVE:
                    if(!drawing&&Math.hypot(x-x0,y-y0)>slop){
                        drawing=true;done=true;if(h.mic!=null)h.mic.cancelCapture=true;
                        if(upper!=null)upper.animate(.01f,65,null);if(lower!=null)lower.animate(.01f,65,null);
                        note("STROKE_START","");
                    }
                    if(drawing){for(int i=0;i<e.getHistorySize();i++)pt(e.getHistoricalX(i),e.getHistoricalY(i));pt(x,y);invalidate();}
                    break;
                case MotionEvent.ACTION_UP:
                    pt(x,y);
                    if(!drawing||points.size()<8||maxX-minX<d(11)||maxY-minY<d(11)){close();break;}
                    int[] offset=new int[2];getLocationOnScreen(offset);
                    float[] path=new float[points.size()];for(int i=0;i<path.length;i++)path[i]=points.get(i)+offset[i%2];
                    note("CIRCLE_DIRECT","已圈选，正在准备局部预览");SelectBox.begin(h,true,path);break;
                case MotionEvent.ACTION_CANCEL:close();break;
            }
            return true;
        }
    }
    void dock(Rect r){if(lower!=null)lower.anchor(r);}
    void close(){if(h.chat){h.exitChat("CHAT_DISMISS");return;}if(h.mic!=null)h.mic.cancelCapture=true;cancel();hide();}
    String taskTitle="",taskText="";
    View extra;
    boolean visible(){
        return root!=null&&root.isAttachedToWindow()&&root.isShown()&&upper!=null&&!upper.gone&&
            (ink==null||!ink.drawing)&&owner==Probe.live;
    }
    void taskAnswer(String title,String text){
        taskTitle=title;taskText=text;
        scroller.scrollTo(0,0);render(title,question,text,24000);
    }
    // Never replace a newer question with the result of an older one.
    void alongside(String text){
        if(extra!=null)root.removeView(extra);
        ScrollView box=new ScrollView(owner);
        TextView t=new TextView(owner);t.setTextSize(15);t.setTextColor(g.accent);
        t.setText("DSH Go  ·  "+text);t.setPadding(d(11),d(10),d(11),d(10));
        t.setBackground(g.ripple(g.shape(g.tint,16),16));t.setSoundEffectsEnabled(false);
        box.addView(t,new ScrollView.LayoutParams(-1,-2));
        box.setLayoutParams(new LinearLayout.LayoutParams(-1,d(44)));
        t.setOnClickListener(v->{
            boolean open=box.getLayoutParams().height==d(44);
            box.getLayoutParams().height=d(open?128:44);box.requestLayout();box.scrollTo(0,0);hold(24000);
        });
        root.addView(box);extra=box;upper.resize(width());hold(24000);
    }
    void show(){
        if(root!=null||h.dead||!Phone.unlocked(h)||!Restore.pref(h).getBoolean("captions",true))return;
        Probe p=Probe.live;if(p==null){note("PANEL_NO_ACCESS","请开启肥鱼助手无障碍服务");return;}
        try{
            ReplyIsland.hide();owner=p;g=new Glass(p);
            if(SelectBox.permitted(h)){
                ink=new Ink(p);
                WindowManager.LayoutParams touch=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
                touch.setTitle("EchoCircleGesture");touch.gravity=Gravity.TOP|Gravity.START;
                g.wm.addView(ink,touch);
            }
            root=new LinearLayout(p);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(d(17),d(5),d(15),d(5));
            LinearLayout row=new LinearLayout(p);row.setGravity(Gravity.CENTER_VERTICAL);root.addView(row,new LinearLayout.LayoutParams(-1,d(47)));
            ImageView sign=new ImageView(p);sign.setImageDrawable(g.icon(Glass.VOICE,g.accent,25));sign.setContentDescription(Identity.nick(p));
            row.addView(sign,new LinearLayout.LayoutParams(d(29),d(34)));
            state=label(row,"正在听",15,g.ink,true);state.setGravity(Gravity.CENTER);state.setSingleLine(true);state.setEllipsize(android.text.TextUtils.TruncateAt.END);
            state.setLayoutParams(new LinearLayout.LayoutParams(0,-1,1));
            ImageView close=new ImageView(p);close.setScaleType(ImageView.ScaleType.CENTER);close.setImageDrawable(g.icon(Glass.CLOSE,g.muted,20));close.setContentDescription("关闭"+Identity.nick(p));
            close.setBackground(g.ripple(null,21));row.addView(close,new LinearLayout.LayoutParams(d(40),d(43)));
            close.setOnClickListener(v->close());
            heard=label(root,"",14,g.muted,false);heard.setMaxLines(3);heard.setVisibility(View.GONE);
            heard.setEllipsize(android.text.TextUtils.TruncateAt.START);heard.setPadding(d(4),0,d(3),d(3));
            scroller=new ScrollView(p){protected void onMeasure(int w,int height){super.onMeasure(w,MeasureSpec.makeMeasureSpec(d(Math.min(236,Math.max(76,p.getResources().getConfiguration().screenHeightDp-247))),MeasureSpec.AT_MOST));}};
            scroller.setVisibility(View.GONE);root.addView(scroller,new LinearLayout.LayoutParams(-1,-2));
            line=new TextView(p);line.setPadding(d(4),d(3),d(4),d(14));line.setTextColor(g.ink);line.setTextSize(18);line.setLineSpacing(d(4),1);
            scroller.addView(line,new ScrollView.LayoutParams(-1,-2));
            upper=new Pane(root,true);
            LinearLayout bar=new LinearLayout(p);bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(d(18),d(3),d(6),d(3));bar.setMinimumHeight(d(56));
            TextView input=label(bar,"问"+Identity.nick(p)+"…",16,g.muted,false);input.setCompoundDrawablePadding(d(11));
            input.setCompoundDrawables(g.icon(Glass.TYPE,g.muted,22),null,null,null);
            input.setContentDescription("打字提问");input.setGravity(Gravity.CENTER_VERTICAL);input.setLayoutParams(new LinearLayout.LayoutParams(0,d(50),1));
            TextView hint=label(bar,ink==null?"打字":"可直接画圈",13,g.muted,false);hint.setPadding(d(6),0,d(13),0);
            bar.setContentDescription("打字");bar.setBackground(g.ripple(null,28));
            bar.setSoundEffectsEnabled(false);close.setSoundEffectsEnabled(false);
            bar.setOnClickListener(v->SelectBox.begin(h,false));
            lower=new Pane(bar,false);p.strip.panelShown();
            note("PANEL_ON","实时字幕已显示");
        }catch(Throwable e){hideNow(true);note("PANEL_ERROR","无法显示字幕");}
    }
    void render(String title,String q,String a,long ms){
        if(root==null||ink!=null&&ink.drawing)return;
        if(!Phone.unlocked(h)){hideNow(true);return;}
        boolean welcome=title.equals("已唤醒");
        boolean compact=extra==null&&q.isEmpty()&&(welcome||a.equals("请说指令…")||a.isEmpty());
        if(expanded==compact){
            expanded=!compact;upper.resize(compact?Math.min(width(),d(214)):width());
            state.setGravity(compact?Gravity.CENTER:Gravity.START|Gravity.CENTER_VERTICAL);
            state.setPadding(compact?0:d(8),0,0,0);
        }
        String prefix=h.turn.silent()?"静音":Identity.nick(h);
        state.setText(compact?(prefix+(welcome&&!h.turn.silent()&&!h.wakeReply.isEmpty()?" · "+h.wakeReply:h.chat?" · 连续对话":" · 正在听")):(h.turn.silent()?"静音 · ":"")+title);
        heard.setVisibility(q.isEmpty()?View.GONE:View.VISIBLE);heard.setText(q);
        line.setText(a);scroller.setVisibility(a.isEmpty()||compact?View.GONE:View.VISIBLE);
        if(a.length()<last||last==0)scroller.scrollTo(0,0);
        last=a.length();hold(ms);
    }
    void hold(long ms){if(h.chat&&h.chatEnds>0)ms=Math.max(ms,h.chatEnds-now()+16500);ui.removeCallbacks(expire);until=now()+ms;ui.postDelayed(expire,ms+30);}
    void wake(){taskTitle=taskText="";question="";source="正在听";done=false;show();render("已唤醒","","",9500);}
    void resumeChat(String prior){
        if(!taskText.isEmpty()&&root!=null){
            done=false;source="连续对话";
            render("DSH Go · 可继续说",question,taskText,h.idleMs()+16500);return;
        }
        source="连续对话";question="";done=false;show();
        render("连续对话 · 正在听","",prior.isEmpty()?"请继续说…":prior,h.idleMs()+16500);
    }
    void listening(String s){
        if(done||(!taskText.isEmpty()&&s.isEmpty()))return;
        taskText=taskTitle="";render(h.chat?"连续对话":"正在听","",s.isEmpty()?"请说指令…":s,h.chat?11500:8000);}
    void submit(String q,String where){
        taskText=taskTitle="";question=q;source=where;done=true;
        render(where,q,where.equals("我的模型")?"正在思考…":where.equals("DSH Go")?"正在转交本机任务…":"正在处理…",42000);
    }
    void result(String text,boolean talking){
        if(root!=null)render(source+(talking?" · 朗读中":""),question,text,talking?152000:11500);
    }
    void dispatch(String s){if("DSH Go".equals(source))render("DSH Go",question,s,4800);}
    void hide(){hideNow(h.dead||h.editing||!Phone.unlocked(h));}
    void hideNow(boolean immediate){
        ui.removeCallbacks(expire);
        if(ink!=null)try{g.wm.removeViewImmediate(ink);}catch(Exception ignored){}
        ink=null;
        if(upper!=null)upper.dismiss(immediate);if(lower!=null)lower.dismiss(immediate);
        upper=lower=null;
        if(root!=null)note("PANEL_OFF","");
        last=0;extra=null;taskText=taskTitle="";question="";root=null;state=heard=line=null;scroller=null;owner=null;expanded=false;
        if(Probe.live!=null)Probe.live.strip.panelGone();
    }
    void theme(){
        if(root==null||Glass.dark(h)==g.night)return;
        String t=state.getText().toString(),q=heard.getText().toString(),a=line.getText().toString(),old=question;
        long timeout=until-now();hideNow(true);show();question=old;render(t,q,a,Math.max(800,timeout));
    }
}
