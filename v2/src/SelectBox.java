package io.github.ling.echocheck;

import android.app.*;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.*;
import android.text.*;
import android.widget.*;
import android.accessibilityservice.AccessibilityService;
import android.hardware.HardwareBuffer;
import android.provider.Settings;
import java.util.*;
import java.io.*;
import java.nio.file.Files;
import com.googlecode.tesseract.android.TessBaseAPI;
import static io.github.ling.echocheck.Run.*;

/** User-invoked, single frame. A circle only submits a cropped preview. Explicit screen questions use the configured model. */
public final class SelectBox extends Activity {
    static Bitmap pending;
    static int generation;
    int DARK,MINT,INK,PALE;
    Glass g;
    static float[] pendingPath;
    boolean exiting,marking;
    void palette(){g=new Glass(this);DARK=g.ink;MINT=g.solid;INK=g.ink;PALE=g.tint;}
    static boolean permitted(Context c){
        try{
            String who=Settings.Secure.getString(c.getContentResolver(),"assistant");
            return who!=null&&who.startsWith(c.getPackageName()+"/")&&Phone.unlocked(c)
                &&Settings.Secure.getInt(c.getContentResolver(),"assist_structure_enabled",1)==1
                &&Settings.Secure.getInt(c.getContentResolver(),"assist_screenshot_enabled",1)==1;
        }catch(Exception ignored){return false;}
    }
    static void fail(Hub h,String msg){
        pendingPath=null;pending=null;h.editing=false;note("SCREEN_FAIL",msg);
        if(!h.dead){h.panel.show();h.panel.render("肥鱼助手","",msg,4800);}
    }
    static void begin(Hub h,boolean screen){begin(h,screen,null);}
    static void begin(Hub h,boolean screen,float[] path){
        if(!Phone.unlocked(h)||h.dead||h.editing)return;
        if(h.mic!=null)h.mic.cancelCapture=true;
        pendingPath=path;h.editing=true;cancel();int ticket=++generation;
        if(screen&&!permitted(h)){fail(h,"请确认默认数字助理及「使用屏幕和应用数据」已开启。");return;}
        ui.postDelayed(()->{
            if(ticket!=generation||h.dead)return;
            Probe p=Probe.live;
            if(p==null||!Phone.unlocked(h)){fail(h,"请解锁并开启肥鱼助手无障碍服务。");return;}
            if(!screen){open(h,p,null,ticket);return;}
            try{
                note("SCREEN_REQUEST","已按要求读取当前画面");
                p.takeScreenshot(Display.DEFAULT_DISPLAY,p.getMainExecutor(),new AccessibilityService.TakeScreenshotCallback(){
                    public void onSuccess(AccessibilityService.ScreenshotResult s){
                        try(HardwareBuffer buffer=s.getHardwareBuffer()){
                            if(h.dead||ticket!=generation)return;
                            if(!permitted(p)){fail(h,"未获得当前画面。");return;}
                            Bitmap b=Bitmap.wrapHardwareBuffer(buffer,s.getColorSpace());
                            if(b==null)throw new IOException();
                            Bitmap frame=b.copy(Bitmap.Config.ARGB_8888,false);b.recycle();
                            if(frame==null)throw new IOException();
                            open(h,p,frame,ticket);
                        }catch(Exception e){fail(h,"此画面不支持识别。");}
                    }
                    public void onFailure(int code){if(ticket==generation)fail(h,"无法读取此页面，请检查页面保护与权限。");}
                });
            }catch(Exception e){fail(h,"识屏权限不可用，请重新检查无障碍服务。");}
        },screen?360:80);
        ui.postDelayed(()->{if(generation==ticket&&h.editing){generation++;fail(h,"请在应用详情 → 权限管理 → 其他权限，允许「后台弹出界面」。");}},5200);
    }
    static void open(Hub h,Probe p,Bitmap b,int ticket){
        if(ticket!=generation||h.dead)return;
        pending=b;
        try{p.startActivity(new Intent(p,SelectBox.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS).putExtra("id",ticket).putExtra("screen",b!=null));}
        catch(Exception e){fail(h,"请允许肥鱼助手在后台打开界面。");}
    }
    static void photo(Context c,boolean camera){
        if(camera&&c.checkSelfPermission(android.Manifest.permission.CAMERA)!=0){Handoff.begin(c,"photo","","");return;}
        try{
            if(Hub.live==null)c.startForegroundService(new Intent(c,Hub.class).setAction("start"));
            Intent i=new Intent(c,SelectBox.class).addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS|Intent.FLAG_ACTIVITY_NEW_TASK);
            i.putExtra("id",++generation).putExtra("pick",camera?1:2);
            (Probe.live==null?c:Probe.live).startActivity(i);
        }catch(Exception e){Toast.makeText(c,"请在工具页重新打开。",Toast.LENGTH_SHORT).show();}
    }
    boolean picking;
    Hub hub;
    LinearLayout root,sheet;
    FrameLayout frame;
    EditText query,quote;
    TextView status;
    Bitmap cut;
    boolean sent;
    int d(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    GradientDrawable bg(int c,int r){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(d(r));return g;}
    TextView label(String s,int size,int col,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(col);t.setTextSize(size);t.setLineSpacing(d(2),1);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);t.setPadding(d(4),d(6),d(4),d(6));return t;
    }
    Button button(String text,boolean active,View.OnClickListener listener){
        Button b=new Button(this);b.setText(text);b.setTextSize(15);b.setAllCaps(false);b.setTextColor(active?Color.WHITE:INK);
        b.setPadding(d(7),d(6),d(7),d(6));b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(d(45));b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(g.ripple(bg(active?MINT:PALE,19),19));
        b.setOnClickListener(listener);return b;
    }
    LinearLayout buttons(LinearLayout p){
        LinearLayout row=new LinearLayout(this);row.setPadding(0,d(9),0,0);p.addView(row,new LinearLayout.LayoutParams(-1,-2));return row;
    }
    void place(LinearLayout row,View b,int weight){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,weight);lp.setMargins(d(3),0,d(3),0);row.addView(b,lp);
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);palette();Glass.window(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        hub=Hub.live;
        if(hub==null||!Phone.unlocked(this)||getIntent().getIntExtra("id",-1)!=generation){finish();return;}
        generation++;
        frame=new FrameLayout(this);frame.setBackgroundColor(0x23061022);setContentView(frame);g.bars(getWindow());g.observe(frame,()->g.editorBlur(getWindow(),marking));
        int pick=getIntent().getIntExtra("pick",0);
        if(pick!=0){
            hub.quietInput(Session.Source.REGION);hub.editing=true;picking=true;
            try{startActivityForResult(pick==1?new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE):
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),pick);}
            catch(Exception ex){Toast.makeText(this,"无法打开相机或相册。",Toast.LENGTH_SHORT).show();finish();}
            return;
        }
        Bitmap b=pending;pending=null;
        if(b==null&&getIntent().getBooleanExtra("screen",false)){finish();return;}
        if(b==null)editor(null,null);else select(b);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);picking=false;
        if(result!=RESULT_OK||data==null||!Phone.unlocked(this)){finish();return;}
        if(request==1){
            Object bitmap=data.getExtras()==null?null:data.getExtras().get("data");
            if(bitmap instanceof Bitmap){editor((Bitmap)bitmap,null);note("CAMERA_PREVIEW","照片已就绪，确认后才发送");}else finish();
        }else if(request==2&&data.getData()!=null){
            layout();sheet.addView(label("正在读取图片…",15,INK,false));
            io.execute(()->{
                try{
                    ImageDecoder.Source src=ImageDecoder.createSource(getContentResolver(),data.getData());
                    Bitmap pic=ImageDecoder.decodeBitmap(src,(decoder,info,s)->{
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                        float k=Math.min(1f,1680f/Math.max(w,h));decoder.setTargetSize(Math.max(1,(int)(k*w)),Math.max(1,(int)(k*h)));
                    });
                    ui.post(()->{if(!exiting&&!isDestroyed()&&Phone.unlocked(this)){editor(pic,null);note("PHOTO_PREVIEW","图片已就绪，确认后才发送");}});
                }catch(Exception e){ui.post(()->{Toast.makeText(this,"无法读取图片。",Toast.LENGTH_SHORT).show();finish();});}
            });
        }else finish();
    }
    void layout(){
        marking=false;g.editorBlur(getWindow(),false);frame.removeAllViews();
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.BOTTOM);
        frame.addView(root,new FrameLayout.LayoutParams(-1,-1));
        root.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+d(10),i.top+d(10),i.right+d(10),i.bottom+d(12));return w;
        });root.requestApplyInsets();
        ScrollView scroll=new ScrollView(this);g.frost(scroll,27,true);scroll.setFillViewport(false);
        Glass.enter(root,d(8));root.addView(scroll,new LinearLayout.LayoutParams(-1,-2));sheet=new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);sheet.setPadding(d(15),d(10),d(15),d(15));scroll.addView(sheet,new ScrollView.LayoutParams(-1,-2));
    }
    EditText field(String hint,int lines){
        EditText e=new EditText(this);e.setHint(hint);e.setTextSize(16);e.setTextColor(INK);e.setHintTextColor(g.muted);
        e.setBackground(bg(g.field,15));e.setPadding(d(12),d(10),d(12),d(10));e.setMinHeight(d(50));
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|(lines>1?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));
        e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);e.setMaxLines(lines);
        e.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_SEND);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(lines>1?3500:1200)});
        sheet.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;
    }
    void editor(Bitmap image,String text){
        layout();boolean ocr=text!=null;cut=image;
        boolean plain=!ocr&&image==null;
        if(plain){
            sheet.setPadding(d(12),d(6),d(6),d(6));
            TextView top=label("  "+Identity.nick(this)+" · 等待输入",15,INK,true);
            top.setCompoundDrawables(g.icon(Glass.VOICE,g.accent,24),null,g.icon(Glass.CLOSE,g.muted,20),null);
            top.setCompoundDrawablePadding(d(9));top.setGravity(Gravity.CENTER);top.setPadding(d(17),0,d(15),0);
            top.setOnClickListener(v->finish());top.setContentDescription(Identity.nick(this)+"，等待输入，点按关闭");
            g.frost(top,28,true);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,d(54),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            lp.topMargin=d(56);frame.addView(top,lp);Glass.enter(top,-d(4));
            frame.setOnClickListener(v->finish());
        }else sheet.addView(label(ocr?"文字预览":"图片预览",18,INK,true));
        if(image!=null){
            ImageView preview=new ImageView(this);preview.setImageBitmap(image);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            sheet.addView(preview,new LinearLayout.LayoutParams(-1,d(142)));
            sheet.addView(label("点击发送后才把预览图交给你的模型。",13,INK,false));
            PhotoTools.attach(this,image,preview);
        }
        if(ocr){
            quote=field("没有识别到文字，可重新圈选或改用图片",6);quote.setText(text);
            sheet.addView(label("本地提取，可修改。发送前请核对并移除私密信息。",13,INK,false));
        }
        if(ocr){
            LinearLayout quick=buttons(sheet);
            place(quick,button("存记事",false,v->{
                try{String msg=Memo.remember(this,quote.getText().toString());Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();finish();}
                catch(Exception ex){Toast.makeText(this,Hub.error(ex),Toast.LENGTH_LONG).show();}
            }),1);
            place(quick,button("导航",false,v->{String s=quote.getText().toString().trim();
                if(s.isEmpty()||s.length()>120){quote.setError("请只留下要导航的地址");return;}
                try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("geo:0,0?q="+android.net.Uri.encode(s))));finish();}catch(Exception e){quote.setError("请安装地图应用");}
            }),1);
            place(quick,button("日程",false,v->{
                String s=quote.getText().toString().trim();
                if(s.isEmpty()||s.length()>180){quote.setError("请留下时间和事项");return;}
                String cmd="添加日程"+s;AgendaWords r=AgendaWords.parse(cmd,java.time.LocalDateTime.now());
                if(r==null||!r.error.isEmpty()||r.at==null){quote.setError("请按「明天下午三点开会」整理文字");return;}
                hub.editing=false;finish();ui.postDelayed(()->{if(!hub.dead&&Phone.unlocked(hub)){hub.panel.show();hub.handle(cmd,true);}},300);
            }),1);
        }
        query=field(image==null&&!ocr?"输入指令或问题":"想问什么？",1);
        if(ocr)query.setText("请解释选中的文字");if(image!=null)query.setText("请描述这张图的内容");
        if(plain){
            sheet.removeView(query);LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);sheet.addView(line);
            query.setBackground(null);query.setTextSize(16);query.setMinHeight(d(45));query.setHint("问"+Identity.nick(this)+"…");
            query.setPadding(d(9),d(7),d(7),d(7));line.addView(query,new LinearLayout.LayoutParams(0,-2,1));
            ImageButton send=new ImageButton(this);send.setImageDrawable(g.icon(Glass.SEND,Color.WHITE,23));send.setContentDescription("发送");
            send.setOnClickListener(v->submit());send.setBackground(g.ripple(bg(g.solid,25),25));line.addView(send,new LinearLayout.LayoutParams(d(46),d(46)));
        }else{
        LinearLayout row=buttons(sheet);
        place(row,button("取消",false,v->finish()),2);
        if(ocr)place(row,button("复制",false,v->{
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("肥鱼识屏",quote.getText().toString()));
            finish();}),2);
        place(row,button(image!=null?"发送图片":ocr?"发送文字":"发送",true,v->submit()),3);
        }
        query.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_SEND){submit();return true;}return false;});
        if(!ocr&&image==null){query.requestFocus();query.postDelayed(()->getSystemService(InputMethodManager.class).showSoftInput(query,InputMethodManager.SHOW_IMPLICIT),290);}
        note(ocr?"OCR_EDITOR":image!=null?"IMAGE_PREVIEW":"TEXT_EDITOR","已进入输入预览");
    }
    void submit(){
        String q=query.getText().toString().trim();String excerpt=quote==null?null:quote.getText().toString().trim();
        if(sent||q.isEmpty()||hub==null||hub.dead||!Phone.unlocked(this))return;
        if(excerpt!=null&&excerpt.isEmpty()){quote.setError("没有可发送的文字");return;}
        if((excerpt!=null||cut!=null)&&!permitted(this)){finish();return;}
        Bitmap picture=cut;sent=true;hub.editing=false;finish();
        ui.postDelayed(()->{
            if(hub.dead||!Phone.unlocked(hub))return;
            hub.panel.show();
            if(picture!=null||excerpt!=null)hub.askScreen(q,excerpt,picture);
            else {note("KEYBOARD_SUBMIT","已提交文字");hub.handle(q,true);}
        },310);
    }
    @Override public void finish(){
        if(exiting)return;exiting=true;
        if(frame!=null&&frame.isAttachedToWindow()){
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(frame.getWindowToken(),0);
            Glass.exit(frame,()->super.finish());
        }else super.finish();
    }
    @Override protected void onStop(){super.onStop();if(!picking&&!isFinishing())finish();}
    @Override protected void onDestroy(){if(hub!=null)hub.editing=false;cut=null;super.onDestroy();}
    final class Pad extends View {
        Bitmap base;
        Path path=new Path();Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        boolean started,closed;
        int count;
        RectF box=new RectF();
        Pad(Bitmap b){super(SelectBox.this);base=b;setContentDescription("用手指画圈选择屏幕区域");}
        void reset(){path.reset();started=closed=false;count=0;invalidate();}
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),hh=getHeight();
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
            c.drawBitmap(base,null,new Rect(0,0,w,hh),paint);
            c.save();if(closed)c.clipOutPath(path);c.drawColor(0x78051319);c.restore();
            if(started){
                paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(d(6));paint.setColor(0x90073732);c.drawPath(path,paint);
                paint.setStrokeWidth(d(3));paint.setShader(new LinearGradient(0,0,getWidth(),getHeight(),0xff6afff1,0xffb5a4ff,Shader.TileMode.CLAMP));c.drawPath(path,paint);
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(e.getPointerCount()!=1)return true;
            float x=e.getX(),y=e.getY();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:reset();started=true;path.moveTo(x,y);break;
                case MotionEvent.ACTION_MOVE:
                    for(int i=0;i<e.getHistorySize();i++)path.lineTo(e.getHistoricalX(i),e.getHistoricalY(i));
                    path.lineTo(x,y);count++;break;
                case MotionEvent.ACTION_UP:
                    path.lineTo(x,y);path.close();path.computeBounds(box,true);
                    closed=count>=3&&box.width()>d(10)&&box.height()>d(10);
                    if(!closed){reset();status.setText("圈选范围太小，请重新画圈");}
                    else{status.setText("已圈选 · 可直接重画");note("CIRCLE_OK","已选择屏幕局部");}
                    break;
                case MotionEvent.ACTION_CANCEL:reset();break;
            }
            invalidate();return true;
        }
        Bitmap crop(){
            if(!closed||!permitted(SelectBox.this))return null;
            float ratio=Math.min(base.getWidth()/(float)getWidth(),1800f/Math.max(box.width(),box.height()));
            if(ratio<=0)return null;
            Bitmap out=Bitmap.createBitmap(Math.max(1,Math.round(box.width()*ratio)),Math.max(1,Math.round(box.height()*ratio)),Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(out);c.drawColor(Color.WHITE);c.scale(ratio,ratio);c.translate(-box.left,-box.top);
            c.clipPath(path);c.drawBitmap(base,null,new Rect(0,0,getWidth(),getHeight()),new Paint(Paint.FILTER_BITMAP_FLAG));
            return out;
        }
    }
    void select(Bitmap b){
        marking=true;g.editorBlur(getWindow(),true);Pad pad=new Pad(b);frame.addView(pad,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout bar=new LinearLayout(this);bar.setOrientation(LinearLayout.VERTICAL);bar.setPadding(d(10),d(4),d(10),d(10));g.frost(bar,24,true);
        status=label("在屏幕上画圈",14,INK,true);bar.addView(status);
        LinearLayout row=buttons(bar);
        place(row,button("取消",false,v->finish()),2);
        place(row,button("重画",false,v->{pad.reset();status.setText("重新圈选");}),2);
        place(row,button("提取文字",false,v->{Bitmap area=pad.crop();if(area!=null)recognize(area);else status.setText("请先画圈");}),3);
        place(row,button("问图片",true,v->{Bitmap area=pad.crop();if(area!=null)editor(area,null);else status.setText("请先画圈");}),3);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);lp.setMargins(d(10),0,d(10),d(34));frame.addView(bar,lp);
        status.setOnClickListener(v->{lp.gravity=lp.gravity==Gravity.BOTTOM?Gravity.TOP:Gravity.BOTTOM;lp.topMargin=d(58);bar.setLayoutParams(lp);});
        float[] points=pendingPath;pendingPath=null;
        if(points!=null&&points.length>=8){
            pad.post(()->{
                int[] offset=new int[2];pad.getLocationOnScreen(offset);
                pad.path.moveTo(points[0]-offset[0],points[1]-offset[1]);
                for(int i=2;i+1<points.length;i+=2)pad.path.lineTo(points[i]-offset[0],points[i+1]-offset[1]);
                pad.path.close();pad.path.computeBounds(pad.box,true);
                pad.started=pad.closed=true;pad.invalidate();status.setText("已圈选 · 可直接重画");
                if(pad.box.bottom>pad.getHeight()-d(168)&&pad.box.top>d(180)){lp.gravity=Gravity.TOP;lp.topMargin=d(55);bar.setLayoutParams(lp);}
                note("CIRCLE_RESTORED","已载入圈选范围");
            });
        }
        Glass.enter(bar,d(7));note("CIRCLE_READY","请画圈，点标题切换工具栏位置");
    }
    static synchronized TessBaseAPI openOcr(Context c)throws IOException{
                File dir=new File(c.getFilesDir(),"tessdata");dir.mkdirs();
                for(String name:new String[]{"chi_sim.traineddata","eng.traineddata"}){
                    File file=new File(dir,name);
                    if(!file.exists())try(InputStream is=c.getAssets().open("tessdata/"+name)){
                        File tmp=new File(dir,name+".part");
                        Files.copy(is,tmp.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        if(!tmp.renameTo(file))throw new IOException();
                    }
                }
                TessBaseAPI api=new TessBaseAPI();
                try{
                    if(!api.init(c.getFilesDir().getAbsolutePath()+"/","chi_sim+eng"))throw new IOException();
                    api.setPageSegMode(6);return api;
                }catch(IOException|RuntimeException e){api.recycle();throw e;}
    }
    static String readText(Context c,Bitmap area){
            String value="";
            try{
                TessBaseAPI api=openOcr(c);
                try{
                    api.setImage(area);value=api.getUTF8Text().trim();
                    note(value.isEmpty()?"OCR_EMPTY":"OCR_OK","本地提取结束");
                }finally{api.recycle();}
            }catch(Throwable e){note("OCR_FAIL","离线识别不可用");}
            return value;
    }
    void recognize(Bitmap area){
        layout();sheet.addView(label("肥鱼助手 · 正在本地提取文字…",17,INK,true));
        io.execute(()->{
            String t=readText(this,area);
            ui.post(()->{if(!isFinishing()&&!isDestroyed()&&Phone.unlocked(this))editor(null,t);});
        });
    }
}
