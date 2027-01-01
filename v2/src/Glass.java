package io.github.ling.echocheck;

import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.res.*;
import android.database.ContentObserver;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Shared adaptive surfaces. Never writes device settings or samples another screen. */
final class Glass {
    final Context c;
    final boolean night;
    final int ink,muted,accent,solid,tint,red,field;
    final float density;
    final WindowManager wm;
    boolean blur;
    int dim;
    final Set<Surface> panes=Collections.newSetFromMap(new WeakHashMap<>());
    static boolean dark(Context c){return (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
    Glass(Context context){
        c=context;density=c.getResources().getDisplayMetrics().density;night=dark(c);
        ink=night?0xfff0f4ff:0xff15213b;
        muted=night?0xffbac6dd:0xff4b5c76;
        accent=night?0xff9ac5ff:0xff0b57c6;
        solid=night?0xff2567d3:0xff1165df;
        tint=night?0x663c5b8b:0x9bd8e8ff;
        field=night?0x80151e30:0x99e9f0fb;
        red=night?0xffffa5a7:0xffb12232;
        wm=context.getSystemService(WindowManager.class);
        readLight();
        if(Build.VERSION.SDK_INT>=31)try{blur=wm.isCrossWindowBlurEnabled();}catch(Exception ignored){}
    }
    int dp(float v){return Math.round(v*density);}
    static int alpha(int v,int a){return (v&0xffffff)|(Math.min(255,Math.max(0,a))<<24);}
    void readLight(){
        int b=Settings.System.getInt(c.getContentResolver(),Settings.System.SCREEN_BRIGHTNESS,128);
        dim=b<48?2:b<110?1:0;
    }
    void update(){for(Surface p:new ArrayList<>(panes))if(p!=null)p.invalidateSelf();}
    void observe(View v,Runnable change){
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            final ContentObserver light=new ContentObserver(Run.ui){
                @Override public void onChange(boolean self){int old=dim;readLight();if(old!=dim)update();}
            };
            final Consumer<Boolean> blurred=enabled->{if(blur!=enabled){blur=enabled;update();if(change!=null)change.run();}};
            public void onViewAttachedToWindow(View view){
                try{c.getContentResolver().registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),false,light);}catch(Exception ignored){}
                if(Build.VERSION.SDK_INT>=31)try{wm.addCrossWindowBlurEnabledListener(c.getMainExecutor(),blurred);}catch(Exception ignored){}
                readLight();update();
            }
            public void onViewDetachedFromWindow(View view){
                try{c.getContentResolver().unregisterContentObserver(light);}catch(Exception ignored){}
                if(Build.VERSION.SDK_INT>=31)try{wm.removeCrossWindowBlurEnabledListener(blurred);}catch(Exception ignored){}
            }
        });
    }
    void bars(Window w){
        w.setDecorFitsSystemWindows(false);w.setNavigationBarContrastEnforced(false);w.setStatusBarContrastEnforced(false);
        w.setNavigationBarColor(Color.TRANSPARENT);w.setStatusBarColor(Color.TRANSPARENT);
        int flags=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        WindowInsetsController ctl=w.getInsetsController();if(ctl!=null)ctl.setSystemBarsAppearance(night?0:flags,flags);
    }
    static void window(Activity a){
        if(Build.VERSION.SDK_INT>=34){
            a.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN,android.R.anim.fade_in,0);
            a.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE,0,android.R.anim.fade_out);
        }else a.overridePendingTransition(android.R.anim.fade_in,0);
    }
    void editorBlur(Window w,boolean preview){
        if(Build.VERSION.SDK_INT<31)return;
        try{
            WindowManager.LayoutParams lp=w.getAttributes();
            if(blur&&!preview){lp.flags|=WindowManager.LayoutParams.FLAG_BLUR_BEHIND;lp.setBlurBehindRadius(Math.min(50,dp(9)));}
            else{lp.flags&=~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;lp.setBlurBehindRadius(0);}
            w.setAttributes(lp);
        }catch(Exception ignored){}
    }
    void panelBlur(WindowManager.LayoutParams lp,boolean active){
        if(Build.VERSION.SDK_INT<31)return;
        if(blur&&active){lp.flags|=WindowManager.LayoutParams.FLAG_BLUR_BEHIND;lp.setBlurBehindRadius(Math.min(38,dp(6)));}
        else {lp.flags&=~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;lp.setBlurBehindRadius(0);}
    }
    static boolean motion(){return ValueAnimator.areAnimatorsEnabled();}
    static void enter(View v,int dy){
        v.animate().cancel();if(!motion()){v.setAlpha(1);v.setTranslationY(0);return;}
        v.setAlpha(0f);v.setTranslationY(dy);
        v.animate().alpha(1).translationY(0).setDuration(215).setInterpolator(new PathInterpolator(.2f,.72f,.25f,1f)).start();
    }
    static void exit(View v,Runnable finish){
        v.animate().cancel();
        if(!motion()||!v.isAttachedToWindow()){finish.run();return;}
        v.animate().alpha(0).translationY(v.getResources().getDisplayMetrics().density*5).setDuration(135)
            .setInterpolator(new AccelerateInterpolator()).withEndAction(finish).start();
    }
    GradientDrawable shape(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    RippleDrawable ripple(Drawable d,int r){
        return new RippleDrawable(ColorStateList.valueOf(night?0x30ffffff:0x241b62ac),d,shape(Color.WHITE,r));
    }
    Surface glass(int r,boolean floating){Surface s=new Surface(r,floating);panes.add(s);return s;}
    final class Surface extends Drawable {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF b=new RectF();
        final boolean floating;final float radius;
        int opacity=255;
        Surface(int r,boolean f){radius=dp(r);floating=f;}
        public void draw(Canvas x){
            b.set(getBounds());if(b.isEmpty())return;
            float u=Math.max(1,density*.32f);
            b.inset(u/2,u/2);
            int base=floating?(blur?217:249):night?160:170;
            int a=Math.min(255,base+dim*(floating?8:12));
            int hi=night?0xff2d3a53:0xffffffff,lo=night?0xff151f32:0xfff7fbff;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(b.left,b.top,b.right,b.bottom,
                new int[]{alpha(hi,a+26),alpha(lo,a-7),alpha(hi,a+7)},null,Shader.TileMode.CLAMP));
            paint.setAlpha(opacity);x.drawRoundRect(b,radius,radius,paint);
            paint.setStrokeWidth(u);paint.setStyle(Paint.Style.STROKE);
            paint.setShader(new LinearGradient(b.left,b.top,b.right,b.bottom,
                night?new int[]{0x66e0eeff,0x10c6dbff,0x46c2d6ff}:new int[]{0xffffffff,0x78ffffff,0xe0ffffff},null,Shader.TileMode.CLAMP));
            x.drawRoundRect(b,radius,radius,paint);
        }
        public void setAlpha(int v){opacity=v;invalidateSelf();}
        public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void getOutline(Outline out){out.setRoundRect(getBounds(),Math.round(radius));out.setAlpha(.45f);}
    }
    void frost(View v,int radius,boolean floating){
        v.setBackground(glass(radius,floating));v.setElevation(dp(floating?10:3));
        v.setOutlineAmbientShadowColor(0x402a426a);v.setOutlineSpotShadowColor(0x28183a69);
    }
    static final class Sky extends View {
        final boolean dark;
        Bitmap sky;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Sky(Context c){super(c);dark=dark(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onSizeChanged(int w,int h,int ow,int oh){
            if(w<1||h<1)return;
            // Diffuse 1/4 dp backing layer. Controls and text are never blurred.
            int a=160,b=Math.max(70,Math.min(400,Math.round(h*160f/w)));
            sky=Bitmap.createBitmap(a,b,Bitmap.Config.ARGB_8888);Canvas cv=new Canvas(sky);
            cv.drawColor(dark?0xff0b101d:0xffedf3fb);
            glow(cv,.9f,.14f,1.04f,dark?0xff243a6e:0xffb9d6ff);
            glow(cv,-.08f,.38f,.97f,dark?0xff0d4051:0xffb0eeec);
            glow(cv,.16f,.03f,.91f,dark?0xff16213c:0xfff2f5ff);
            glow(cv,1.08f,.68f,1.08f,dark?0xff352d61:0xffd5ccff);
            glow(cv,.05f,1.04f,.96f,dark?0xff14294d:0xffc5e1ff);
            glow(cv,.62f,.46f,.71f,dark?0xaa203155:0xc0f7faff);
            if(Build.VERSION.SDK_INT>=31)setRenderEffect(RenderEffect.createBlurEffect(24,24,Shader.TileMode.CLAMP));
        }
        void glow(Canvas c,float x,float y,float r,int color){
            p.setShader(new RadialGradient(x*c.getWidth(),y*c.getHeight(),r*c.getWidth(),color,alpha(color,0),Shader.TileMode.CLAMP));
            c.drawPaint(p);p.setShader(null);
        }
        @Override protected void onDraw(Canvas c){if(sky!=null)c.drawBitmap(sky,null,new Rect(0,0,getWidth(),getHeight()),p);}
    }
    static void font(TextView t,int weight){t.setTypeface(Typeface.create(Typeface.DEFAULT,weight,false));}
    Icon icon(int kind,int color,int size){return new Icon(kind,color,dp(size));}
    static final int HOME=0,MODEL=1,TOOLS=2,LINK=3,VOICE=4,GEAR=5,CLOSE=6,SEND=7,TYPE=8,SCAN=9,BACK=10,DOWN=11,UP=12,PLAY=13,PAUSE=14,CALENDAR=15,ROOM=16,CHECK=17,MIC=18,MORE=19;
    static final int SEARCH=20,PHOTO=21,CAMERA=22,FOLDER=23,NOTE=24,EDIT=25,RIGHT=26,
        SHIELD=27,HISTORY=28,CHAT=29,DOWNLOAD=30,PHONE=31,TASK=32,SWITCHES=33;
    int tone(int icon){
        switch(icon){
            case ROOM:case FOLDER:case SHIELD:case CHECK:return night?0xff6ae0cc:0xff087f75;
            case VOICE:case PHOTO:case SCAN:case SWITCHES:return night?0xffbca7ff:0xff7554ce;
            case NOTE:case CALENDAR:case HISTORY:return night?0xffffc397:0xffb76125;
            default:return accent;
        }
    }
    ImageView badge(int icon,int size){
        int color=tone(icon);
        ImageView v=new ImageView(c);
        v.setImageDrawable(icon(icon,color,size>=38?23:19));
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setBackground(shape(alpha(color,night?43:24),size>=38?14:10));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));
        return v;
    }
    void divide(LinearLayout l,int inset){
        View line=new View(c);line.setBackgroundColor(alpha(ink,night?30:24));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,Math.max(1,dp(.33f)));
        p.setMarginStart(dp(inset));l.addView(line,p);
    }
    static final class Icon extends Drawable {
        final int kind,size;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(int k,int color,int n){kind=k;size=n;p.setColor(color);p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.85f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);setBounds(0,0,n,n);}
        public int getIntrinsicWidth(){return size;}public int getIntrinsicHeight(){return size;}
        public void draw(Canvas c){
            Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
            Path s=new Path();p.setStyle(Paint.Style.STROKE);
            switch(kind){
                case HOME:
                    s.moveTo(3,11);s.quadTo(3,9,5,7.5f);s.lineTo(10,3.6f);s.quadTo(12,2,14,3.6f);s.lineTo(19,7.5f);s.quadTo(21,9,21,11);
                    s.lineTo(21,18);s.quadTo(21,21,18,21);s.lineTo(6,21);s.quadTo(3,21,3,18);s.close();c.drawLine(10,17,14,17,p);break;
                case MODEL:
                    s.moveTo(12,2);s.lineTo(21,7);s.lineTo(21,17);s.lineTo(12,22);s.lineTo(3,17);s.lineTo(3,7);s.close();
                    c.drawLine(3,7,12,12,p);c.drawLine(21,7,12,12,p);c.drawLine(12,12,12,22,p);break;
                case TOOLS:
                    for(int i=0;i<4;i++){float x=3+11*(i%2),y=3+11*(i/2);
                        if(i==1)c.drawCircle(x+3.5f,y+3.5f,3.6f,p);else c.drawRoundRect(x,y,x+7,y+7,2,2,p);}break;
                case LINK:
                    c.save();c.rotate(45,12,12);c.drawRoundRect(8,1,16,12,4,4,p);c.drawRoundRect(8,12,16,23,4,4,p);c.drawLine(12,8,12,16,p);c.restore();break;
                case VOICE:
                    for(int i=0;i<5;i++){int r=new int[]{3,7,10,6,3}[i];c.drawLine(3+4.5f*i,12-r,3+4.5f*i,12+r,p);}break;
                case GEAR:
                    c.drawCircle(12,12,3.3f,p);
                    for(int i=0;i<8;i++){c.drawLine(12,2.4f,12,4.3f,p);c.rotate(45,12,12);}c.drawCircle(12,12,7.6f,p);break;
                case CLOSE:c.drawLine(6,6,18,18,p);c.drawLine(6,18,18,6,p);break;
                case SEND:c.drawLine(12,20,12,4,p);s.moveTo(5,11);s.lineTo(12,4);s.lineTo(19,11);break;
                case TYPE:
                    c.drawRoundRect(2,5,22,19,3,3,p);for(int y=9;y<=12;y+=3)for(int x=6;x<=18;x+=3)c.drawPoint(x,y,p);
                    c.drawLine(8,15.5f,16,15.5f,p);break;
                case SCAN:for(int i=0;i<4;i++){c.drawLine(3,8,3,5,p);c.drawArc(3,3,7,7,180,90,false,p);c.drawLine(5,3,8,3,p);c.rotate(90,12,12);}
                    c.drawCircle(12,12,4,p);break;
                case BACK:s.moveTo(15,5);s.lineTo(8,12);s.lineTo(15,19);break;
                case DOWN:case UP:if(kind==UP)c.rotate(180,12,12);s.moveTo(6,9);s.lineTo(12,15);s.lineTo(18,9);break;
                case PLAY:p.setStyle(Paint.Style.FILL);s.moveTo(7,4);s.lineTo(20,12);s.lineTo(7,20);s.close();break;
                case PAUSE:p.setStyle(Paint.Style.FILL);c.drawRoundRect(6,4,10,20,2,2,p);c.drawRoundRect(14,4,18,20,2,2,p);break;
                case CALENDAR:c.drawRoundRect(3,5,21,21,4,4,p);c.drawLine(3,10,21,10,p);c.drawLine(8,3,8,7,p);c.drawLine(16,3,16,7,p);break;
                case ROOM:c.drawCircle(12,12,9,p);s.moveTo(7,12);s.lineTo(12,7);s.lineTo(17,12);s.lineTo(17,16);s.lineTo(7,16);s.close();break;
                case CHECK:s.moveTo(4,12);s.lineTo(10,18);s.lineTo(21,6);break;
                case PHOTO:
                    c.drawRoundRect(3,3,21,21,5,5,p);c.drawCircle(9,9,1.6f,p);
                    s.moveTo(4,18);s.lineTo(9,13);s.lineTo(12,16);s.lineTo(17,10);s.lineTo(21,14);break;
                case CAMERA:
                    s.moveTo(6,7);s.lineTo(8,7);s.lineTo(10,4);s.lineTo(14,4);s.lineTo(16,7);s.lineTo(18,7);
                    s.quadTo(22,7,22,11);s.lineTo(22,16);s.quadTo(22,20,18,20);s.lineTo(6,20);s.quadTo(2,20,2,16);s.lineTo(2,11);s.quadTo(2,7,6,7);
                    c.drawCircle(12,13,3.5f,p);break;
                case FOLDER:
                    s.moveTo(3,9);s.lineTo(3,7);s.quadTo(3,4,6,4);s.lineTo(10,4);s.lineTo(13,7);s.lineTo(18,7);
                    s.quadTo(21,7,21,10);s.lineTo(21,17);s.quadTo(21,20,18,20);s.lineTo(6,20);s.quadTo(3,20,3,17);
                    s.close();c.drawLine(3,10,21,10,p);break;
                case NOTE:
                    c.drawRoundRect(4,3,20,21,4,4,p);for(int i=0;i<3;i++)c.drawLine(8,8+4*i,i==2?12:16,8+4*i,p);break;
                case EDIT:
                    s.moveTo(4,20);s.lineTo(5,15);s.lineTo(16,4);s.quadTo(17,3,18,4);s.lineTo(20,6);s.quadTo(21,7,20,8);s.lineTo(9,19);s.close();c.drawLine(14,6,18,10,p);break;
                case RIGHT:s.moveTo(9,5);s.lineTo(16,12);s.lineTo(9,19);break;
                case SHIELD:
                    s.moveTo(12,2);s.lineTo(20,5.5f);s.lineTo(20,11);s.quadTo(20,18,12,22);s.quadTo(4,18,4,11);s.lineTo(4,5.5f);s.close();
                    s.moveTo(8.7f,11.8f);s.lineTo(11,14);s.lineTo(15.4f,9.5f);break;
                case HISTORY:c.drawCircle(12,12,9,p);s.moveTo(12,6.5f);s.lineTo(12,12);s.lineTo(16,14.5f);break;
                case CHAT:
                    s.moveTo(3,7);s.quadTo(3,3,7,3);s.lineTo(17,3);s.quadTo(21,3,21,7);s.lineTo(21,14);s.quadTo(21,18,17,18);
                    s.lineTo(11,18);s.lineTo(6,21);s.lineTo(6,18);s.quadTo(3,17,3,14);s.close();c.drawLine(8,10,16,10,p);break;
                case DOWNLOAD:c.drawLine(12,3,12,15,p);s.moveTo(7,10);s.lineTo(12,15);s.lineTo(17,10);c.drawLine(5,20,19,20,p);break;
                case PHONE:c.drawRoundRect(5,2,19,22,4,4,p);c.drawLine(10,18.5f,14,18.5f,p);break;
                case TASK:
                    c.drawRoundRect(4,3,20,21,4,4,p);s.moveTo(8,12);s.lineTo(11,15);s.lineTo(16,9);break;
                case SWITCHES:
                    c.drawCircle(8,7,2.5f,p);c.drawCircle(16,17,2.5f,p);c.drawLine(3,7,5,7,p);c.drawLine(11,7,21,7,p);c.drawLine(3,17,13,17,p);c.drawLine(19,17,21,17,p);break;
                case SEARCH:c.drawCircle(10.5f,10.5f,7.1f,p);c.drawLine(16,16,21,21,p);break;
                case MIC:c.drawRoundRect(9,2,15,15,3,3,p);c.drawArc(5,5,19,19,0,180,false,p);c.drawLine(12,19,12,22,p);break;
                default:p.setStyle(Paint.Style.FILL);for(int i=5;i<21;i+=7)c.drawCircle(i,12,1.7f,p);
            }
            c.drawPath(s,p);c.restore();
        }
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        public void setAlpha(int a){p.setAlpha(a);invalidateSelf();}
        public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    }
}
