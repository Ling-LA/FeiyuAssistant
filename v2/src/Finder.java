package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static io.github.ling.echocheck.Run.*;

public final class Finder extends Activity {
    static volatile boolean visible;
    static volatile long closedAt;
    ImageButton voice;
    Glass g;
    LinearLayout root,rows,actions;
    ScrollView list;
    EditText field;
    TextView empty;
    boolean ending,filesOnly,fromSystemBar;
    Catalog catalog;
    CancellationSignal cancellation;
    LinearLayout names,textMatches;
    boolean hasResults;
    long revision;
    static final ExecutorService lookups=Executors.newFixedThreadPool(2);
    long id,start;
    String rendered="";
    static final android.util.LruCache<String,Drawable.ConstantState> icons=new android.util.LruCache<>(40);
    int d(int n){return g.dp(n);}
    TextView text(String label,int color,int size){
        TextView v=new TextView(this);v.setText(label);v.setTextSize(size);v.setTextColor(color);
        Glass.font(v,500);v.setGravity(Gravity.CENTER_VERTICAL);v.setMaxLines(1);v.setEllipsize(TextUtils.TruncateAt.END);return v;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);g=new Glass(this);Glass.window(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        fromSystemBar=getIntent().getBooleanExtra("dock",false)||getIntent().getBooleanExtra("direct",false);
        FrameLayout layer=new FrameLayout(this);
        if(fromSystemBar){
            // A solid first frame prevents the OEM search underneath from showing through.
            int bg=g.night?0xff101929:0xffeaf1ff;
            getWindow().setBackgroundDrawable(new ColorDrawable(bg));
            layer.setBackgroundColor(bg);
            layer.addView(new Glass.Sky(this),new FrameLayout.LayoutParams(-1,-1));
        }else layer.setBackgroundColor(g.night?0x88070917:0x5092acc6);
        layer.setOnClickListener(v->finish());root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams fl=new FrameLayout.LayoutParams(-1,-1,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        layer.addView(root,fl);
        root.setOnApplyWindowInsetsListener((v,w)->{Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            int h=Math.max(d(13),(v.getWidth()-d(585))/2);v.setPadding(h+i.left,i.top+d(10),h+i.right,i.bottom+d(8));return w;});
        setContentView(layer);g.bars(getWindow());g.editorBlur(getWindow(),fromSystemBar);g.observe(root,()->g.editorBlur(getWindow(),fromSystemBar));
        LinearLayout bar=new LinearLayout(this);g.frost(bar,30,true);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(d(17),0,d(5),0);
        ImageView magnify=new ImageView(this);magnify.setImageDrawable(g.icon(20,g.muted,22));bar.addView(magnify,new LinearLayout.LayoutParams(d(23),d(23)));
        catalog=Catalog.get(this);filesOnly=getIntent().getBooleanExtra("files",false);
        if(Hub.live!=null)Hub.live.quietInput(Session.Source.TEXT);
        field=new EditText(this);field.setHint(filesOnly?"搜索文件名、路径和正文":"肥鱼搜索");field.setTextSize(16);field.setTextColor(g.ink);field.setHintTextColor(g.muted);
        field.setBackground(null);field.setSingleLine(true);field.setSaveEnabled(false);field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);field.setPadding(d(9),0,d(4),0);
        bar.addView(field,new LinearLayout.LayoutParams(0,d(56),1));
        voice=new ImageButton(this);voice.setContentDescription("静音唤醒肥鱼");
        voice.setImageDrawable(g.icon(Glass.VOICE,g.accent,24));voice.setBackground(g.ripple(null,24));
        voice.setSoundEffectsEnabled(false);voice.setOnClickListener(v->launch(FinderWidget.voice(this)));
        bar.addView(voice,new LinearLayout.LayoutParams(d(45),d(47)));
        ImageButton end=new ImageButton(this);end.setContentDescription("关闭搜索");end.setImageDrawable(g.icon(Glass.CLOSE,g.muted,22));end.setBackground(g.ripple(null,24));
        end.setOnClickListener(v->{if(field.length()>0)field.setText("");else finish();});bar.addView(end,new LinearLayout.LayoutParams(d(47),d(47)));
        root.addView(bar);rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);rows.setPadding(d(7),d(6),d(7),d(6));
        list=new ScrollView(this);list.addView(rows,new ScrollView.LayoutParams(-1,-2));list.setVerticalScrollBarEnabled(false);
        g.frost(list,23,true);list.setClipToOutline(true);LinearLayout.LayoutParams ll=new LinearLayout.LayoutParams(-1,-2);
        ll.topMargin=d(10);root.addView(list,ll);
        actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams al=new LinearLayout.LayoutParams(-1,d(52));al.topMargin=d(10);root.addView(actions,1,al);
        // Keep explicit web and assistant actions reachable even with the IME up.
        actionRow();
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int j,int k){}
            public void afterTextChanged(Editable s){}
            public void onTextChanged(CharSequence s,int i,int j,int k){update();}
        });
        field.setOnEditorActionListener((v,a,e)->{
            if(a==EditorInfo.IME_ACTION_SEARCH||e!=null&&e.getKeyCode()==KeyEvent.KEYCODE_ENTER&&e.getAction()==KeyEvent.ACTION_UP){
                if(rendered.equals(input())&&rows.getChildCount()>0&&rows.getChildAt(0).getTag() instanceof FinderIndex.Item)rows.getChildAt(0).performClick();
                return true;
            }return false;
        });
        if(!fromSystemBar&&!getIntent().getBooleanExtra("direct",false))Glass.enter(root,d(5));field.requestFocus();field.postDelayed(()->{if(!isFinishing())getSystemService(InputMethodManager.class).showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);},fromSystemBar?55:120);
        String requested=getIntent().getStringExtra("query");if(requested!=null){field.setText(requested);field.setSelection(field.length());}
        update();FinderIndex.load(this,()->{if(!isDestroyed()&&!ending)update();});
    }
    void actionRow(){
        actions.removeAllViews();
        addAction(filesOnly?"全部":"文件",Glass.TOOLS,()->{
            if(!catalog.enabled()){startActivity(new Intent(this,Library.class));return;}
            filesOnly=!filesOnly;field.setHint(filesOnly?"文件名、路径或内容":"肥鱼搜索");actionRow();update();
        });
        if(filesOnly){
            addAction("索引",Glass.GEAR,()->startActivity(new Intent(this,Library.class)));
            addAction("清空",Glass.CLOSE,()->field.setText(""));
        }else{addAction("网页搜索",20,()->web());addAction("问"+Identity.nick(this),Glass.VOICE,()->ask());}
    }
    void addAction(String s,int icon,Runnable r){
        TextView v=text(s,g.accent,14);v.setCompoundDrawables(g.icon(icon,g.accent,20),null,null,null);v.setCompoundDrawablePadding(d(7));v.setGravity(Gravity.CENTER);
        v.setPadding(d(8),0,d(8),0);v.setBackground(g.ripple(g.glass(25,true),25));v.setOnClickListener(x->r.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(actions.getChildCount()>0)lp.leftMargin=d(9);actions.addView(v,lp);
    }
    String input(){return field.getText().toString().trim();}
    final Runnable revisit=new Runnable(){public void run(){
        if(ending||isFinishing())return;
        if(!catalog.enabled()&&names!=null){update();}
        else if(!hasResults&&(filesOnly||names!=null)&&revision!=catalog.changed&&list.getScrollY()==0&&!input().isEmpty())update();
        ui.postDelayed(this,2400);
    }};
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)Restore.visible(this);}
    @Override protected void onResume(){super.onResume();visible=true;if(Probe.live!=null)Probe.live.strip.remove();if(getIntent().getBooleanExtra("dock",false))note("DOCK_FINDER","");ui.removeCallbacks(revisit);ui.postDelayed(revisit,2200);}
    @Override protected void onPause(){if(Probe.live!=null)Probe.live.strip.request(180);closedAt=SystemClock.uptimeMillis();visible=false;ui.removeCallbacks(revisit);super.onPause();}
    void update(){
        String q=input();long ticket=++id;start=now();revision=catalog.changed;
        if(cancellation!=null)cancellation.cancel();
        cancellation=new CancellationSignal();hasResults=false;names=textMatches=null;
        rows.removeAllViews();list.scrollTo(0,0);rendered=q;
        voice.setVisibility(!filesOnly&&q.isEmpty()?View.VISIBLE:View.GONE);
        actions.setVisibility(q.isEmpty()&&!filesOnly?View.GONE:View.VISIBLE);
        if(q.isEmpty()){
            if(filesOnly){
                list.setVisibility(View.VISIBLE);
                section(rows,catalog.enabled()?catalog.status():"请先开启文件检索",()->startActivity(new Intent(this,Library.class)));
                for(String type:new String[]{"文档","图片","录音","视频","文件夹","压缩包"})section(rows,type,()->field.setText(type));
            }else list.setVisibility(View.GONE);
            return;
        }
        final boolean only=filesOnly;
        io.execute(()->{List<FinderIndex.Item> matches=only?Collections.emptyList():FinderIndex.find(q);ui.post(()->{
            if(ticket!=id||ending||isFinishing()||isDestroyed())return;
            list.setVisibility(View.VISIBLE);
            for(FinderIndex.Item item:matches)row(item);
            if(catalog.enabled()){
                names=group();textMatches=group();
                FileLookup.Term term=new FileLookup.Term(q);
                section(names,"正在检索文件…",null);
                loadHits(names,term,false,0,ticket,cancellation);
                ui.postDelayed(()->{if(id==ticket&&!ending&&textMatches!=null)loadHits(textMatches,term,true,0,ticket,cancellation);},100);
            }else if(matches.isEmpty()){
                section(rows,FinderIndex.entries.isEmpty()?"正在准备本机搜索…":"没有匹配的结果",null);
                section(rows,"开启本机文件检索",()->startActivity(new Intent(this,Library.class)));
            }
            note("SEARCH_MS_"+(now()-start)+"_N_"+matches.size(),"");
        });});
    }
    LinearLayout group(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);rows.addView(l,new LinearLayout.LayoutParams(-1,-2));return l;
    }
    TextView section(LinearLayout l,String msg,Runnable click){
        TextView v=text(msg,click==null?g.muted:g.accent,14);v.setPadding(d(10),d(7),d(8),d(7));v.setMinHeight(d(44));v.setMaxLines(3);
        if(click!=null){v.setOnClickListener(x->click.run());v.setBackground(g.ripple(null,15));}
        l.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;
    }
    void loadHits(LinearLayout l,FileLookup.Term term,boolean content,int offset,long ticket,CancellationSignal sig){
        lookups.execute(()->{
            if(sig.isCanceled())return;
            long started=now();
            try{
                List<FileLookup.Hit> found=FileLookup.find(catalog,term,content,offset,sig);
                ui.post(()->{
                    if(ticket!=id||ending||isFinishing()||sig.isCanceled()||!catalog.enabled())return;
                    if(offset==0)l.removeAllViews();
                    if(found.isEmpty()){
                        if(!content&&rows.getChildCount()==2&&!hasResults) section(l,catalog.paused()?"暂无匹配，索引已暂停":catalog.pending>0||catalog.running.get()?"暂无匹配，部分正文尚未处理":"没有匹配的文件",null);
                        return;
                    }
                    if(content&&!hasResults&&names!=null&&names.getChildCount()==1&&names.getChildAt(0) instanceof TextView&&!((TextView)names.getChildAt(0)).getText().toString().startsWith("正在"))names.removeAllViews();
                    hasResults=true;
                    if(offset==0)section(l,(content?"文件内容":"文件名与路径")+(term.after!=0?" · 按修改时间筛选":""),null);
                    for(int i=0;i<Math.min(found.size(),FileLookup.PAGE);i++)fileRow(l,found.get(i));
                    if(found.size()>FileLookup.PAGE){
                        TextView more=section(l,"查看更多",null);more.setTextColor(g.accent);
                        more.setOnClickListener(v->{l.removeView(more);loadHits(l,term,content,offset+FileLookup.PAGE,ticket,sig);});
                    }
                    note((content?"BODY_HITS_":"NAME_HITS_")+found.size()+"_MS_"+(now()-started),"");
                });
            }catch(OperationCanceledException ignored){}
            catch(Exception e){note("FILE_READ_ERR_"+e.getClass().getSimpleName().toUpperCase(Locale.ROOT),"");
                ui.post(()->{if(ticket==id&&!ending){l.removeAllViews();section(l,"索引不可用，查看状态",()->startActivity(new Intent(this,Library.class)));}});}
        });
    }
    void fileRow(LinearLayout group,FileLookup.Hit hit){
        LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(d(10),d(10),d(10),d(10));item.setBackground(g.ripple(null,16));
        item.addView(text(hit.name,g.ink,16));String info=hit.place.isEmpty()?SearchText.TYPES[hit.kind]+" · "+new java.io.File(hit.path).getParent():hit.place+" · "+hit.excerpt;
        TextView sub=text(info,g.muted,13);sub.setMaxLines(2);item.addView(sub);
        item.setOnClickListener(v->inspect(hit));
        group.addView(item,new LinearLayout.LayoutParams(-1,-2));
    }
    void inspect(FileLookup.Hit hit){
        if(!catalog.enabled()||!Phone.unlocked(this))return;
        java.io.File f=new java.io.File(hit.path);
        if(!f.exists()||!catalog.usable(f)){Toast.makeText(this,"文件已移动或不可用，请重新扫描",Toast.LENGTH_SHORT).show();return;}
        String detail=hit.path+"\n"+android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",hit.mtime)
            +(hit.kind==5?"":" · "+android.text.format.Formatter.formatFileSize(this,hit.bytes))+(hit.place.isEmpty()?"":"\n\n"+hit.place+"\n"+hit.excerpt);
        FrostDialog.Builder builder=new FrostDialog.Builder(this).setTitle(hit.name).setMessage(detail).setNegativeButton("关闭",null)
            .setNeutralButton("复制路径",(a,i)->getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("文件路径",hit.path)));
        if(hit.kind>=1&&hit.kind<=4){
            LinearLayout extras=new LinearLayout(this);extras.setOrientation(LinearLayout.VERTICAL);
            Button doc=new Button(this);doc.setText("问这份文件 · 预览片段");
            extras.addView(doc);builder.setView(extras);
            if(hit.kind==2){
                Button vision=new Button(this);vision.setText("查看本机识物结果");vision.setOnClickListener(v->MediaTags.guess(this,hit));extras.addView(vision);
            }
            if(hit.kind==2||hit.kind==4){
                Button tag=new Button(this);tag.setText("添加或编辑人物、地点、内容标签");tag.setOnClickListener(v->MediaTags.edit(this,hit));extras.addView(tag);
            }
            doc.setOnClickListener(v->{
                String q=getIntent().getStringExtra("question");
                Documents.preview(this,hit,q==null?"请概括内容并注明依据。":q,false);
            });
        }
        if(hit.kind!=5)builder.setPositiveButton("打开文件",(a,i)->{
            Uri uri=OpenFile.uri(hit);
            Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,OpenFile.mime(hit.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            launch(Intent.createChooser(view,"选择打开方式"));
        });
        FrostDialog dialog=builder.create();dialog.show();
    }
    void row(FinderIndex.Item item){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(d(9),0,d(10),0);r.setTag(item);
        r.setBackground(g.ripple(null,17));ImageView ic=new ImageView(this);
        ic.setImageDrawable(g.icon(item.kind==0?Glass.TOOLS:item.kind==1?Glass.GEAR:Glass.VOICE,g.accent,24));
        r.addView(ic,new LinearLayout.LayoutParams(d(32),d(32)));
        if(item.app!=null){
            String key=item.app.flattenToString();Drawable.ConstantState cache=icons.get(key);
            if(cache!=null)ic.setImageDrawable(cache.newDrawable(getResources()));
            else FinderIndex.worker.execute(()->{
                try{Drawable icon=getPackageManager().getActivityIcon(item.app);
                    if(icon.getConstantState()!=null)icons.put(key,icon.getConstantState());
                    ui.post(()->{if(!ending&&ic.isAttachedToWindow())ic.setImageDrawable(icon);});}catch(Exception ignored){}
            });
        }
        TextView name=text(item.name,g.ink,16);name.setPadding(d(13),0,d(6),0);r.addView(name,new LinearLayout.LayoutParams(0,-1,1));
        r.addView(text(new String[]{"应用","设置","指令"}[item.kind],g.muted,13));
        r.setOnClickListener(v->{if(rendered.equals(input()))open(item);});
        rows.addView(r,new LinearLayout.LayoutParams(-1,d(56)));
    }
    void open(FinderIndex.Item item){
        if(item.kind==FinderIndex.COMMAND){if(item.action.equals("唤醒肥鱼"))launch(FinderWidget.voice(this));else submit(item.action);return;}
        Intent i=item.kind==FinderIndex.APP?Intent.makeMainActivity(item.app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED):new Intent(item.action);
        launch(i);
    }
    void launch(Intent i){
        try{startActivity(i);finish();}catch(Exception e){Toast.makeText(this,"该入口暂不可用",Toast.LENGTH_SHORT).show();FinderIndex.indexed=0;}
    }
    void web(){
        String s=input();if(s.isEmpty())return;
        try{startActivity(new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY,s));finish();}
        catch(ActivityNotFoundException e){launch(new Intent(Intent.ACTION_VIEW,Uri.parse("https://cn.bing.com/search?q="+Uri.encode(s))));}
    }
    void ask(){if(!input().isEmpty())submit(input());}
    void submit(String text){
        if(!Phone.unlocked(this))return;
        if(Hub.live==null)startForegroundService(new Intent(this,Hub.class).setAction("start"));
        finish();ui.postDelayed(()->{Hub h=Hub.live;if(h!=null&&Phone.unlocked(h)){
            h.panel.show();h.handle(text,true);
        }},260);
    }
    @Override public void finish(){
        if(ending)return;ending=true;if(cancellation!=null)cancellation.cancel();
        if(root!=null){getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);Glass.exit(root,()->super.finish());}
        else super.finish();
    }
    @Override public void onStop(){super.onStop();if(!ending){ending=true;super.finish();}}
}
