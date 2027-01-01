package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.os.*;
import android.net.Uri;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import static io.github.ling.echocheck.Run.*;

public final class Library extends Activity {
    Glass g;Catalog cat;
    LinearLayout sheet,metrics,advanced,operations;TextView progress,phase,info,names,found,backlog,manage;
    Button allow,pause,rescan,nowButton,erase,retry,frames,objects;
    int dp(int v){return g.dp(v);}
    void add(View v,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(gap);sheet.addView(v,p);}
    TextView text(String s,int size,int color,int gap){
        TextView v=new TextView(this);v.setTextSize(size);v.setTextColor(color);v.setText(s);v.setLineSpacing(dp(4),1);add(v,gap);return v;
    }
    Button button(String label,int type,View.OnClickListener click){
        Button v=new Button(this);v.setAllCaps(false);v.setText(label);v.setTextSize(15);v.setMinHeight(dp(49));
        v.setTextColor(type==1?Color.WHITE:type==2?g.red:g.accent);
        v.setBackground(g.ripple(g.shape(type==1?g.solid:g.tint,18),18));v.setStateListAnimator(null);v.setOnClickListener(click);add(v,10);return v;
    }
    LinearLayout card(LinearLayout parent){
        LinearLayout block=new LinearLayout(this);block.setOrientation(LinearLayout.VERTICAL);
        g.frost(block,23,false);block.setPadding(dp(17),dp(13),dp(17),dp(14));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);
        parent.addView(block,lp);return block;
    }
    TextView count(String caption){
        LinearLayout unit=new LinearLayout(this);unit.setOrientation(LinearLayout.VERTICAL);
        metrics.addView(unit,new LinearLayout.LayoutParams(0,-2,1));
        TextView value=new TextView(this);value.setGravity(Gravity.CENTER);Glass.font(value,620);
        value.setTextColor(g.ink);value.setMaxLines(1);value.setAutoSizeTextTypeUniformWithConfiguration(12,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        unit.addView(value,new LinearLayout.LayoutParams(-1,dp(36)));
        TextView label=new TextView(this);label.setText(caption);label.setTextColor(g.muted);label.setTextSize(13);
        label.setGravity(Gravity.CENTER);unit.addView(label,new LinearLayout.LayoutParams(-1,-2));return value;
    }
    void two(Button a,Button b){
        sheet.removeView(a);sheet.removeView(b);
        LinearLayout row=new LinearLayout(this);row.setBaselineAligned(false);add(row,16);
        row.addView(a,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMarginStart(dp(9));row.addView(b,lp);
    }
    void fold(boolean open){
        advanced.setVisibility(open?View.VISIBLE:View.GONE);
        manage.setCompoundDrawables(g.icon(Glass.SWITCHES,g.accent,20),null,g.icon(open?Glass.UP:Glass.DOWN,g.muted,16),null);
        manage.setStateDescription(open?"已展开":"已折叠");
        if(open)Glass.enter(advanced,dp(4));
    }
    public void onCreate(Bundle b){
        super.onCreate(b);
        g=new Glass(this);cat=Catalog.get(this);Glass.window(this);
        FrameLayout stage=new FrameLayout(this);stage.addView(new Glass.Sky(this),new FrameLayout.LayoutParams(-1,-1));
        ScrollView scroll=new ScrollView(this);stage.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);scroll.addView(box);
        box.setOnApplyWindowInsetsListener((v,i)->{Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            int side=Math.max(dp(16),(v.getWidth()-dp(570))/2);v.setPadding(in.left+side,in.top+dp(15),in.right+side,in.bottom+dp(30));return i;});
        TextView title=new TextView(this);title.setText("文件检索");title.setTextColor(g.ink);title.setTextSize(24);Glass.font(title,600);
        title.setCompoundDrawables(g.icon(Glass.BACK,g.ink,22),null,null,null);title.setCompoundDrawablePadding(dp(10));
        title.setPadding(0,dp(7),0,dp(6));title.setOnClickListener(v->finish());box.addView(title);
        sheet=card(box);
        setContentView(stage);g.bars(getWindow());g.observe(stage,null);Glass.enter(box,dp(5));
        phase=text("",16,g.ink,1);Glass.font(phase,580);
        phase.setCompoundDrawables(g.icon(Glass.FOLDER,g.accent,22),null,null,null);phase.setCompoundDrawablePadding(dp(10));
        metrics=new LinearLayout(this);metrics.setBaselineAligned(false);add(metrics,13);
        names=count("文件与路径");found=count("含正文");backlog=count("待处理");
        info=text("本机索引不会上传文件。充电时自动提取文档、图片和录音中的文字。",13,g.muted,13);
        allow=button("开启文件检索",1,v->{
            if(cat.allowed()){cat.start(true,false);update();return;}
            cat.prefs.edit().putBoolean("requested",true).apply();
            try{startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())));}
            catch(Exception e){startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));}
        });
        Button search=button("搜索本机文件",1,v->startActivity(new Intent(this,Finder.class).putExtra("files",true)));
        pause=button("暂停索引",0,v->{if(cat.paused())cat.start(false,false);else cat.pause();update();});
        two(search,pause);
        operations=sheet=card(box);
        nowButton=button("现在处理正文",0,v->{cat.start(false,true);update();});
        objects=button("开启本机识物",0,v->{
            if(cat.prefs.getBoolean("objects",false)){cat.prefs.edit().putBoolean("objects",false).apply();update();return;}
            new FrostDialog.Builder(this).setTitle("本机识物")
              .setMessage("接通电源时为图片和视频代表帧生成标签，不上传。可能误判，不识别具体身份。关闭只停止新识别，清除索引可删除标签。")
              .setPositiveButton("开启",(d,i)->{cat.prefs.edit().putBoolean("objects",true).apply();cat.start(false,false);update();}).setNegativeButton("取消",null).show();
        });
        frames=button("提取视频抽帧文字",0,v->new FrostDialog.Builder(this).setTitle("本机抽帧识字")
            .setMessage("对当前未处理的视频抽取最多三帧识别文字，可能耗费电量和空间。不会上传视频。")
            .setPositiveButton("加入队列",(a,i)->cat.retry(true)).setNegativeButton("取消",null).show());
        sheet=card(box);sheet.setPadding(dp(17),dp(4),dp(17),dp(4));
        manage=text("索引管理",16,g.ink,0);Glass.font(manage,540);manage.setCompoundDrawablePadding(dp(10));
        manage.setMinHeight(dp(51));manage.setGravity(Gravity.CENTER_VERTICAL);manage.setBackground(g.ripple(null,16));
        advanced=new LinearLayout(this);advanced.setOrientation(LinearLayout.VERTICAL);add(advanced,0);advanced.setPadding(0,0,0,dp(12));
        sheet=advanced;fold(false);manage.setOnClickListener(v->fold(advanced.getVisibility()!=View.VISIBLE));
        progress=text("",13,g.muted,4);
        rescan=button("重新扫描文件",0,v->{cat.start(true,false);update();});
        retry=button("重试解析失败项",0,v->{cat.retry(false);update();});
        text("支持文本、现代 Office 格式、PDF 和电子书。大文件可能只读取部分内容，受保护文件及私有目录可能无法检索。搜索「回收站」可找回收站内已索引的文件。",13,g.muted,14);
        text("处理图片与录音会增加耗电。清除索引将移除提取的内容，保留原文件。",13,g.muted,9);
        erase=button("关闭并清除索引",2,v->new FrostDialog.Builder(this).setTitle("清除本机搜索索引？").setMessage("原文件不会被更改。")
            .setPositiveButton("清除",(a,x)->{cat.erase();update();}).setNegativeButton("取消",null).show());
    }
    void visible(View v,boolean show){v.setVisibility(show?View.VISIBLE:View.GONE);}
    void update(){
        boolean on=cat.enabled();String s=cat.status();if(!s.contentEquals(progress.getText()))progress.setText(s);
        visible(metrics,on&&!cat.erasing);
        String[] lines=s.split("\\n");
        phase.setText(lines.length>1?lines[1]:lines[0]);
        if(on){
            java.text.NumberFormat nf=java.text.NumberFormat.getIntegerInstance(java.util.Locale.CHINA);
            names.setText(nf.format(cat.total));found.setText(nf.format(cat.complete));backlog.setText(nf.format(cat.pending));
        }
        visible(allow,!on&&!cat.erasing);visible(pause,on);visible(rescan,on&&!cat.paused()&&!cat.phase.startsWith("正在扫描")&&!cat.redo);
        visible(nowButton,on&&!cat.charging()&&!cat.paused()&&!cat.force);
        visible(objects,on&&!cat.paused());objects.setText(cat.prefs.getBoolean("objects",false)?"停止本机识物":"开启本机识物");
        visible(retry,on&&cat.skipped>0&&!cat.running.get()&&!cat.paused());
        visible(frames,on&&!cat.running.get()&&!cat.paused());
        visible(operations,objects.getVisibility()==View.VISIBLE||frames.getVisibility()==View.VISIBLE||nowButton.getVisibility()==View.VISIBLE);
        visible(erase,on||cat.prefs.getBoolean("enabled",false));
        pause.setText(cat.paused()?"继续索引":"暂停索引");
    }
    final Runnable tick=new Runnable(){public void run(){update();ui.postDelayed(this,1800);}};
    @Override protected void onResume(){
        super.onResume();
        if(cat.allowed()&&cat.prefs.getBoolean("requested",false)){
            cat.prefs.edit().remove("requested").apply();cat.start(true,false);
        }else if(cat.enabled()&&!cat.paused()&&!cat.running.get()&&cat.pending>0&&cat.charging())cat.resume();
        ui.removeCallbacks(tick);tick.run();
    }
    @Override protected void onPause(){ui.removeCallbacks(tick);super.onPause();}
}
