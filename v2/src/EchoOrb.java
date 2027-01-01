package io.github.ling.echocheck;

import android.content.*;
import android.graphics.*;
import android.view.*;

/** Cached glass lens. Only the five inner strokes move while the microphone is active. */
final class EchoOrb extends View {
    final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final RectF rect=new RectF();
    final boolean night;
    Bitmap lens;
    int mode;
    EchoOrb(Context c){
        super(c);night=Glass.dark(c);setContentDescription("立即唤醒");setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    @Override public CharSequence getAccessibilityClassName(){return "android.widget.Button";}
    void setMode(int m){if(mode!=m){mode=m;invalidate();}}
    void glow(Canvas c,float x,float y,float r,int core,int rim){
        brush.setShader(new RadialGradient(x,y,r,core,rim,Shader.TileMode.CLAMP));c.drawCircle(x,y,r,brush);
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        int size=Math.min(945,Math.min(w,h));if(size<1)return;
        lens=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(lens);c.scale(size/240f,size/240f);
        brush.setStyle(Paint.Style.FILL);
        glow(c,120,125,115,night?0x905d99ff:0x804c81f9,0x003986ff);
        c.save();c.translate(120,206);c.scale(1,.14f);glow(c,0,0,86,night?0x995895ff:0x554179c6,0x005080ee);c.restore();
        c.save();Path clip=new Path();clip.addCircle(120,116,85,Path.Direction.CW);c.clipPath(clip);
        brush.setShader(new LinearGradient(65,36,167,203,new int[]{0xffbdfff9,0xff52d7ed,0xff3a88ff,0xff5364ef,0xffb999ff},null,Shader.TileMode.CLAMP));
        c.drawPaint(brush);
        glow(c,163,72,78,0xfff0deff,0x00fcbdff);
        glow(c,97,140,82,0xff1357e6,0x001358e7);
        glow(c,52,83,59,0xff93fff4,0x0000ffe7);
        glow(c,156,186,62,0xffde99ff,0x00af68ff);
        // Several fine caustics around one continuous winding surface.
        Path path=new Path();
        for(int i=0;i<112;i++){
            float t=i/111f;
            path.reset();path.moveTo(17,124-58*t);
            path.cubicTo(69,191-111*t,101,43+122*t,161,99+79*t);
            path.cubicTo(201,146+41*t,217,51+68*t,223,36+70*t);
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(i%10==0?.78f:1.55f);
            int scale=(int)(Math.pow(1-t,4)*130+Math.pow(t,4)*67+8);
            brush.setShader(new LinearGradient(40,100,196,132,new int[]{Glass.alpha(0xffbffff8,scale),Glass.alpha(0xff4afffc,scale/4),Glass.alpha(0xffcecaff,scale/2),Glass.alpha(0xfffff6fd,scale)},null,Shader.TileMode.CLAMP));
            c.drawPath(path,brush);
        }
        brush.setStyle(Paint.Style.FILL);
        brush.setShader(new RadialGradient(120,116,85,new int[]{0x00507dff,0x304469cf,0x55eeffff,0x998ae4ff,0xafffffff},new float[]{0,.72f,.918f,.976f,1},Shader.TileMode.CLAMP));
        c.drawPaint(brush);
        c.save();c.rotate(-32,83,61);c.translate(83,61);c.scale(1,.32f);
        glow(c,0,0,45,0xfaffffff,0x00ffffff);c.restore();
        c.save();c.rotate(-31,153,180);c.translate(153,180);c.scale(1,.13f);
        glow(c,0,0,48,0xccffffff,0x00feffff);c.restore();c.restore();
        brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(1.4f);
        brush.setShader(new LinearGradient(60,40,172,201,new int[]{0xf8ffffff,0x585ea6fa,0x80c7d3ff,0xffffffff},null,Shader.TileMode.CLAMP));
        c.drawCircle(120,116,84.9f,brush);
        brush.setShader(null);brush.setStyle(Paint.Style.FILL);
    }
    @Override public void setPressed(boolean value){
        super.setPressed(value);if(!Glass.motion())return;
        animate().scaleX(value?.95f:1f).scaleY(value?.95f:1f).setDuration(value?85:170).start();
    }
    static final float[] levels={7,16,25,15,8};
    @Override protected void onDraw(Canvas c){
        if(lens==null)return;
        float side=Math.min(getWidth(),getHeight());
        c.save();c.translate((getWidth()-side)/2,(getHeight()-side)/2);c.scale(side/240f,side/240f);
        brush.setStyle(Paint.Style.FILL);brush.setColor(0xffffffff);brush.setAlpha(mode==0?163:255);
        rect.set(0,0,240,240);c.drawBitmap(lens,null,rect,brush);brush.setAlpha(255);
        boolean animate=mode>0&&Glass.motion()&&isShown()&&hasWindowFocus();
        double t=animate?android.os.SystemClock.uptimeMillis()*(mode==1?.002:.009):0;
        for(int j=0;j<5;j++){
            float x=120+(j-2)*13;
            float height=levels[j]+(float)Math.sin(t+.97*j)*(animate?(mode==1?1.9f:5):0);
            brush.setColor(0x202448ad);c.drawRoundRect(x-4,118-height,x+4,118+height,4,4,brush);
            brush.setColor(0xf7ffffff);c.drawRoundRect(x-3.8f,116-height,x+3.8f,116+height,4,4,brush);
        }
        c.restore();if(animate)postInvalidateDelayed(mode==1?90:44);
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)invalidate();}
}
