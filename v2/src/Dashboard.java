package io.github.ling.echocheck;

import android.app.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import rikka.shizuku.Shizuku;
import java.util.*;
import static io.github.ling.echocheck.Run.*;

public final class Dashboard extends Activity {
    int INK,TEAL,GREEN,PALE,GRAY,BG,PAPER,DARK,RED;
    Glass g;
    LinearLayout page,root,nav,footer,review,recent;
    ScrollView scroll;
    Button[] tabs=new Button[5];int tab,previous;
    TextView state,body,answerBox,logs,shiz,access,feed,stats,title,liveLabel;
    Button stop,send;CheckBox primary;
    CheckBox continuous;Button idle;
    ImageButton settings;
    EditText address,model,key,prompt,keep;
    CheckBox voice,memory;
    EchoOrb orb;
    Client test;
    boolean pausedUI;
    int px(int i){return Math.round(getResources().getDisplayMetrics().density*i);}
    void pad(View v,int h,int t,int b){v.setPadding(px(h),px(t),px(h),px(b));}
    GradientDrawable shape(int color,int radius){return g.shape(color,radius);}
    void add(LinearLayout p,View v,int gap){
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(-1,-2);a.topMargin=px(gap);p.addView(v,a);
    }
    LinearLayout stack(LinearLayout p,int gap){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);add(p,l,gap);return l;
    }
    LinearLayout box(LinearLayout p,int bg,int gap){
        LinearLayout l=stack(p,gap);g.frost(l,25,false);pad(l,18,17,17);return l;
    }
    LinearLayout list(int gap){
        LinearLayout group=box(page,PAPER,gap);pad(group,14,3,3);return group;
    }
    LinearLayout horizontal(LinearLayout parent,int gap){
        LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);
        add(parent,l,gap);return l;
    }
    TextView inline(LinearLayout row,String s,int size,int color,int weight){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);Glass.font(t,weight==1?550:450);
        t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(t,new LinearLayout.LayoutParams(weight==0?-2:0,-2,weight));return t;
    }
    LinearLayout fold(LinearLayout p,String text,int icon){return fold(p,text,icon,"");}
    LinearLayout fold(LinearLayout p,String text,int icon,String info){
        LinearLayout group=p==page?list(12):p;
        if(group.getChildCount()>0)g.divide(group,45);
        LinearLayout row=horizontal(group,0);row.setMinimumHeight(px(56));row.setBaselineAligned(false);pad(row,3,6,6);
        row.addView(g.badge(icon,32));
        TextView label=inline(row,text,16,INK,1);pad(label,10,2,2);
        TextView summary=inline(row,info,13,GRAY,0);summary.setSingleLine();summary.setMaxWidth(px(106));
        summary.setEllipsize(TextUtils.TruncateAt.END);
        ImageView chevron=new ImageView(this);chevron.setImageDrawable(g.icon(Glass.DOWN,GRAY,16));
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams arrow=new LinearLayout.LayoutParams(px(18),px(24));arrow.setMarginStart(px(6));row.addView(chevron,arrow);
        LinearLayout inner=stack(group,0);inner.setVisibility(View.GONE);pad(inner,3,0,16);
        row.setBackground(g.ripple(null,16));row.setStateDescription("已折叠");inner.setTag(row);
        row.setOnClickListener(v->{
            boolean open=inner.getVisibility()!=View.VISIBLE;
            if(!open)hideKeyboard();
            inner.setVisibility(open?View.VISIBLE:View.GONE);
            summary.setVisibility(open?View.GONE:View.VISIBLE);
            chevron.animate().cancel();chevron.animate().rotation(open?180f:0f).setDuration(Glass.motion()?175:0).start();
            row.setStateDescription(open?"已展开":"已折叠");
            if(open){
                Glass.enter(inner,px(5));
                row.post(()->{
                    if(!row.isAttachedToWindow())return;
                    Rect rect=new Rect();row.getDrawingRect(rect);page.offsetDescendantRectToMyCoords(row,rect);
                    int top=rect.top-scroll.getScrollY();
                    if(top>scroll.getHeight()/3)scroll.smoothScrollTo(0,Math.max(0,rect.top-px(10)));
                });
            }
        });
        return inner;
    }
    void shortcut(LinearLayout row,int icon,String label,View.OnClickListener click){
        LinearLayout cell=new LinearLayout(this);cell.setGravity(Gravity.CENTER);cell.setOrientation(LinearLayout.VERTICAL);
        cell.setBackground(g.ripple(null,18));cell.setOnClickListener(click);pad(cell,2,10,10);
        row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
        cell.addView(g.badge(icon,42));TextView t=tx(cell,label,14,INK,true,7);
        t.setGravity(Gravity.CENTER);t.setIncludeFontPadding(false);
    }
    TextView tx(LinearLayout p,String s,int size,int color,boolean bold,int gap){
        TextView t=new TextView(this);t.setTextSize(size);t.setTextColor(color);t.setText(s);
        Glass.font(t,bold?600:400);t.setLineSpacing(px(size<16?3:4),1);add(p,t,gap);return t;
    }
    Button action(String label,int bg,int color,View.OnClickListener listener){
        Button b=new Button(this);b.setText(label);
        b.setTextColor(bg==TEAL?Color.WHITE:color);b.setTextSize(15);Glass.font(b,550);
        b.setAllCaps(false);b.setMinimumWidth(0);b.setMinWidth(0);b.setMinHeight(px(48));pad(b,9,9,9);b.setStateListAnimator(null);
        b.setBackground(g.ripple(g.shape(bg==TEAL?g.solid:bg,18),18));b.setOnClickListener(listener);return b;
    }
    Button btn(LinearLayout p,String label,int bg,int color,View.OnClickListener listener){
        Button b=action(label,bg,color,listener);add(p,b,10);return b;
    }
    ImageButton glyph(int kind,String label,int tint,View.OnClickListener action){
        ImageButton b=new ImageButton(this);b.setImageDrawable(g.icon(kind,tint,23));b.setContentDescription(label);
        b.setBackground(g.ripple(g.glass(24,false),24));b.setOnClickListener(action);return b;
    }
    LinearLayout pair(LinearLayout p,Button a,Button b){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);add(p,row,10);
        LinearLayout.LayoutParams start=new LinearLayout.LayoutParams(0,-2,1);start.setMarginEnd(px(9));
        row.addView(a,start);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));return row;
    }
    EditText input(LinearLayout p,String label,String hint,String val,int lines,boolean secret){
        if(!label.isEmpty())tx(p,label,14,INK,true,12);
        EditText e=new EditText(this);e.setHint(hint);e.setText(val);e.setTextColor(INK);e.setHintTextColor(GRAY);
        e.setTextSize(15);e.setSingleLine(lines==1);
        e.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)|
            (lines==1?0:InputType.TYPE_TEXT_FLAG_MULTI_LINE));
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(lines>1?2000:1024)});
        StateListDrawable field=new StateListDrawable();GradientDrawable focus=shape(BG,15);focus.setStroke(px(1),TEAL);
        field.addState(new int[]{android.R.attr.state_focused},focus);field.addState(new int[0],shape(BG,15));
        e.setMaxLines(lines);e.setMinHeight(px(49));e.setBackground(field);pad(e,14,11,11);
        e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        add(p,e,6);return e;
    }
    final class Toggle extends Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final CheckBox owner;
        Toggle(CheckBox b){owner=b;setBounds(0,0,px(44),px(26));}
        public int getIntrinsicWidth(){return px(44);}public int getIntrinsicHeight(){return px(26);}
        public boolean isStateful(){return true;}protected boolean onStateChange(int[] s){invalidateSelf();return true;}
        public void draw(Canvas c){
            Rect b=getBounds();boolean on=owner.isChecked();float r=b.height()/2f;
            p.setColor(on?g.solid:(g.night?0xff4b586e:0xffbdc9da));c.drawRoundRect(new RectF(b),r,r,p);
            p.setColor(Color.WHITE);c.drawCircle(on?b.right-r:b.left+r,b.exactCenterY(),r-px(3),p);
        }
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}public void setColorFilter(ColorFilter f){}public void setAlpha(int a){}
    }
    CheckBox option(LinearLayout p,String label,boolean checked){
        CheckBox b=new CheckBox(this);b.setText(label);b.setTextColor(INK);b.setTextSize(15);b.setMinHeight(px(49));
        b.setButtonDrawable((Drawable)null);b.setBackground(g.ripple(null,12));b.setChecked(checked);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        b.setCompoundDrawables(null,null,new Toggle(b),null);b.setCompoundDrawablePadding(px(12));pad(b,2,9,9);add(p,b,4);return b;
    }
    void hideKeyboard(){getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void set(TextView v,String s){if(v!=null&&!s.contentEquals(v.getText()))v.setText(s);}
    final Shizuku.OnRequestPermissionResultListener listener=(r,g)->ui.post(()->{if(g==0)connect(this);else toast("未获得 Shizuku 授权。");refresh();});
    final String[] names={"首页","模型","工具","连接","音色"};
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        g=new Glass(this);INK=g.ink;TEAL=g.accent;GRAY=g.muted;DARK=g.ink;GREEN=g.tint;PALE=g.tint;PAPER=Color.WHITE;RED=g.red;BG=g.field;
        Glass.window(this);load(this);
        FrameLayout stage=new FrameLayout(this);stage.addView(new Glass.Sky(this),new FrameLayout.LayoutParams(-1,-1));
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);stage.addView(root,new FrameLayout.LayoutParams(-1,-1));
        stage.setOnApplyWindowInsetsListener((v,w)->{Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            int extra=Math.max(0,(v.getWidth()-i.left-i.right-px(610))/2);
            root.setPadding(i.left+extra,i.top,i.right+extra,i.bottom);
            if(nav!=null)nav.setVisibility(w.isVisible(WindowInsets.Type.ime())?View.GONE:View.VISIBLE);return w;});
        setContentView(stage);g.bars(getWindow());g.observe(root,null);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);pad(top,21,10,8);
        title=new TextView(this);title.setTextSize(26);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);title.setTextColor(INK);Glass.font(title,650);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        liveLabel=new TextView(this);liveLabel.setTextSize(13);liveLabel.setTextColor(GRAY);pad(liveLabel,11,6,6);liveLabel.setCompoundDrawablePadding(px(6));
        top.addView(liveLabel);
        settings=glyph(Glass.GEAR,"设置与权限",INK,v->{if(tab==5)showPage(previous);else{previous=tab;showPage(5);}});
        top.addView(settings,new LinearLayout.LayoutParams(px(44),px(44)));add(root,top,0);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);pad(page,16,7,16);
        page.setFocusableInTouchMode(true);scroll.addView(page);
        nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER);pad(nav,5,5,5);g.frost(nav,31,false);
        for(int i=0;i<5;i++){
            final int index=i;
            Button tabButton=action(names[i],0,GRAY,v->{if(tab!=index)showPage(index);else scroll.smoothScrollTo(0,0);});
            tabs[i]=tabButton;tabButton.setTextSize(12);tabButton.setGravity(Gravity.CENTER);tabButton.setMinimumWidth(0);
            tabButton.setSingleLine();tabButton.setIncludeFontPadding(false);tabButton.setCompoundDrawablePadding(px(3));pad(tabButton,1,6,6);
            nav.addView(tabButton,new LinearLayout.LayoutParams(0,px(55),1));
        }
        LinearLayout.LayoutParams foot=new LinearLayout.LayoutParams(-1,-2);foot.setMargins(px(16),px(6),px(16),px(10));root.addView(nav,foot);
        Shizuku.addRequestPermissionResultListener(listener);
        if(saved!=null)previous=saved.getInt("prior",0);
        showPage(saved==null?0:saved.getInt("tab",0));
        if(saved!=null)scroll.post(()->scroll.scrollTo(0,saved.getInt("scroll",0)));
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("tab",tab);b.putInt("prior",previous);b.putInt("scroll",scroll.getScrollY());
    }
    @Override public void onBackPressed(){
        if(tab==5)showPage(previous);else if(tab!=0)showPage(0);else super.onBackPressed();
    }
    void showPage(int n){
        hideKeyboard();
        if(test!=null){test.cancel();test=null;}
        if(key!=null)key.setText("");
        tab=n;pack=null;page.removeAllViews();
        title.setText(new String[]{"肥鱼".equals(Identity.nick(this))?"肥鱼助手":Identity.nick(this),"模型","工具","连接","音色","设置"}[n]);
        settings.setContentDescription(n==5?"返回":"设置与权限");
        settings.setImageDrawable(g.icon(n==5?Glass.CLOSE:Glass.GEAR,INK,22));
        liveLabel.setVisibility(n==0?View.VISIBLE:View.GONE);
        for(int i=0;i<5;i++){
            boolean on=i==n;int col=on?TEAL:GRAY;
            tabs[i].setSelected(on);tabs[i].setTextColor(col);tabs[i].setBackground(g.ripple(on?g.shape(PALE,26):null,26));
            tabs[i].setCompoundDrawables(null,g.icon(i,col,22),null,null);
        }
        if(n==0)home();else if(n==1)modelPage();else if(n==2)tools();else if(n==3)connections();else if(n==4)voicesPage();else preferences();
        page.requestFocus();scroll.post(()->scroll.scrollTo(0,0));refresh();Glass.enter(page,px(6));
    }
    TextView statusText,decision,toolsState,pluginState,taskState,engineHint;
    Button onOff,approve,decline;
    long shownUntil=-1;
    void go(String what){
        try{startForegroundService(new Intent(this,Hub.class).setAction(what));}
        catch(Exception e){toast("请在前台重试");}
    }
    void permission(){
        ArrayList<String> list=new ArrayList<>();
        for(String p:new String[]{"android.permission.RECORD_AUDIO","android.permission.POST_NOTIFICATIONS","android.permission.READ_CALENDAR","android.permission.WRITE_CALENDAR"})
            if((Build.VERSION.SDK_INT>=33||!p.endsWith("NOTIFICATIONS"))&&checkSelfPermission(p)!=0)list.add(p);
        if(list.isEmpty()){go("listen");return;}
        requestPermissions(list.toArray(new String[0]),50);
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){
        super.onRequestPermissionsResult(code,p,r);
        if(code==50)ui.postDelayed(()->{if(!isFinishing()&&checkSelfPermission("android.permission.RECORD_AUDIO")==0)go("listen");else go("start");},500);
        if(code==51&&checkSelfPermission("android.permission.RECORD_AUDIO")==0)ui.post(()->{if(!isFinishing()&&!isDestroyed()&&(Hub.live==null||Hub.live.mic==null))go("listen");});
    }
    void home(){
        review=box(page,PAPER,3);review.setVisibility(View.GONE);
        decision=tx(review,"",16,INK,true,0);
        approve=action("核对并确认",TEAL,PAPER,v->{
            Hub h=Hub.live;if(h==null||shownUntil!=h.expires||h.pending.isEmpty())return;
            long which=h.expires;new FrostDialog.Builder(this).setTitle("确认执行？").setMessage(h.pending)
                .setPositiveButton("执行",(d,i)->{if(Hub.live==h&&h.expires==which)h.approve(true);}).setNegativeButton("返回",null).show();
        });
        decline=action("取消",BG,RED,v->{if(Hub.live!=null)Hub.live.approve(false);});
        pair(review,decline,approve);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER);
        panel.setMinimumHeight(px(266));page.addView(panel,new LinearLayout.LayoutParams(-1,-2,1));
        orb=new EchoOrb(this);orb.setOnClickListener(v->{
            if(Hub.live!=null&&Hub.live.mic!=null)Hub.live.activate();else primary.performClick();
        });
        int dimension=Math.min(268,Math.max(156,getResources().getConfiguration().screenHeightDp*30/100));
        orb.setContentDescription("唤醒助手");panel.addView(orb,new LinearLayout.LayoutParams(px(dimension),px(dimension)));
        LinearLayout editWord=horizontal(panel,0);editWord.setGravity(Gravity.CENTER);
        editWord.setMinimumHeight(px(52));editWord.setContentDescription("修改昵称与唤醒语");
        state=inline(editWord,"",28,INK,0);Glass.font(state,600);state.setGravity(Gravity.CENTER);
        state.setCompoundDrawables(null,null,g.icon(Glass.EDIT,GRAY,17),null);state.setCompoundDrawablePadding(px(10));
        state.setSingleLine();state.setEllipsize(TextUtils.TruncateAt.END);state.setBackground(g.ripple(null,20));pad(state,14,5,5);
        state.setOnClickListener(v->{previous=0;editWake=true;showPage(5);});
        LinearLayout controls=box(page,PAPER,6);pad(controls,17,2,3);
        SharedPreferences prefs=Restore.pref(this);
        primary=option(controls,"语音唤醒",Hub.live!=null&&Hub.live.mic!=null);
        primary.setCompoundDrawables(g.icon(Glass.MIC,TEAL,20),null,new Toggle(primary),null);
        primary.setOnClickListener(v->{
            boolean active=Hub.live!=null&&Hub.live.mic!=null;
            primary.setChecked(active);
            if(active){Restore.pref(this).edit().putBoolean("autoWake",false).apply();go("mute");}
            else if(checkSelfPermission("android.permission.RECORD_AUDIO")!=0)requestPermissions(new String[]{"android.permission.RECORD_AUDIO"},51);
            else go("listen");
        });
        g.divide(controls,34);
        LinearLayout talk=horizontal(controls,0);
        TextView contLabel=inline(talk,"连续对话",15,INK,1);
        contLabel.setCompoundDrawables(g.icon(Glass.CHAT,TEAL,20),null,null,null);
        contLabel.setCompoundDrawablePadding(px(12));pad(contLabel,2,10,10);
        contLabel.setMinHeight(px(51));contLabel.setBackground(g.ripple(null,14));
        contLabel.setOnClickListener(v->continuous.performClick());
        idle=action("",0,TEAL,v->{
            int at=java.util.Arrays.binarySearch(Conversation.TIMES,prefs.getInt(Conversation.IDLE,30));
            new FrostDialog.Builder(this).setTitle("空闲多久后收起？").setSymbol(Glass.HISTORY)
                .setSingleChoiceItems(new String[]{"15 秒","30 秒","1 分钟","2 分钟"},at,(dialog,k)->{
                    prefs.edit().putInt(Conversation.IDLE,Conversation.TIMES[k]).apply();
                    Hub h=Hub.live;
                    if(h!=null&&h.chat&&h.chatEnds>0){h.waitForSpeech();if(h.panel.root!=null)h.panel.hold(h.idleMs()+16500);}
                    dialog.dismiss();refresh();
                }).setNegativeButton("取消",null).show();
        });
        idle.setTextSize(13);idle.setMinimumWidth(0);idle.setMinWidth(0);pad(idle,6,6,6);
        idle.setCompoundDrawables(null,null,g.icon(Glass.DOWN,TEAL,14),null);idle.setCompoundDrawablePadding(px(3));
        talk.addView(idle,new LinearLayout.LayoutParams(-2,-2));
        continuous=option(talk,"",prefs.getBoolean(Conversation.ENABLED,false));
        continuous.setContentDescription("连续对话");continuous.setCompoundDrawablePadding(0);pad(continuous,2,8,8);
        continuous.setMinWidth(0);continuous.setMinimumWidth(0);
        continuous.setLayoutParams(new LinearLayout.LayoutParams(px(48),px(52)));
        continuous.setOnCheckedChangeListener((b,on)->{
            if(prefs.getBoolean(Conversation.ENABLED,false)==on)return;
            prefs.edit().putBoolean(Conversation.ENABLED,on).apply();
            if(!on&&Hub.live!=null&&Hub.live.chat)Hub.live.exitChat("CHAT_DISABLED");
            note(on?"CHAT_ENABLED":"CHAT_DISABLED","连续对话设置已更新");
            if(on)toast("每次唤醒可接着说。「结束对话」只收起本轮。");
            refresh();
        });
        recent=box(page,PAPER,8);body=tx(recent,"",14,GRAY,false,0);
        answerBox=tx(recent,"",16,INK,false,6);answerBox.setTextIsSelectable(true);
        stop=btn(recent,"停止并清空本轮",BG,TEAL,v->{cancel();message="已清空会话";refresh();});
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);g.frost(bar,29,false);pad(bar,7,6,6);add(page,bar,12);
        EditText edit=new EditText(this);edit.setTextSize(16);edit.setHint("输入指令或问题");edit.setBackground(null);edit.setHintTextColor(GRAY);
        edit.setTextColor(INK);edit.setSaveEnabled(false);edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        edit.setSingleLine(true);edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        edit.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        pad(edit,13,8,8);bar.addView(edit,new LinearLayout.LayoutParams(0,px(48),1));
        ImageButton sendButton=glyph(Glass.SEND,"执行指令",Color.WHITE,v->{
            String s=edit.getText().toString().trim();if(s.isEmpty()){edit.requestFocus();getSystemService(InputMethodManager.class).showSoftInput(edit,0);return;}
            hideKeyboard();edit.setText("");page.requestFocus();
            if(Hub.live!=null)Hub.live.handle(s,false);else startForegroundService(new Intent(this,Hub.class).setAction("text").putExtra("q",s));
        });
        sendButton.setBackground(g.ripple(g.shape(g.solid,25),25));bar.addView(sendButton,new LinearLayout.LayoutParams(px(46),px(46)));
        edit.setOnEditorActionListener((v,k,e)->{if(k==android.view.inputmethod.EditorInfo.IME_ACTION_SEND){sendButton.performClick();return true;}return false;});
    }
    void widget(){
        try{
            android.appwidget.AppWidgetManager mgr=android.appwidget.AppWidgetManager.getInstance(this);
            if(mgr.isRequestPinAppWidgetSupported()&&mgr.requestPinAppWidget(new ComponentName(this,FinderWidget.class),null,null))return;
        }catch(Exception ignored){}
        toast("请长按桌面，在小组件中选择「肥鱼搜索」。");
    }
    PackManager.Controls pack;
    boolean editWake;
    void preferences(){
        LinearLayout speech=list(3);
        LinearLayout names=fold(speech,"昵称与唤醒语",Glass.VOICE,Listener.word(this));
        if(editWake){((View)names.getTag()).performClick();editWake=false;}
        LinearLayout first=names,second=names;
        if(getResources().getConfiguration().screenWidthDp>=360&&getResources().getConfiguration().fontScale<1.18f){
            LinearLayout line=horizontal(names,0);line.setGravity(Gravity.TOP);
            first=new LinearLayout(this);second=new LinearLayout(this);first.setOrientation(LinearLayout.VERTICAL);second.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,-2,2);a.setMarginEnd(px(10));
            line.addView(first,a);line.addView(second,new LinearLayout.LayoutParams(0,-2,3));
        }
        EditText nickname=input(first,"助手昵称","肥鱼",Identity.nick(this),1,false);
        EditText word=input(second,"唤醒词","2 至 8 个汉字",Listener.word(this),1,false);
        tx(names,"唤醒词用 2 至 8 个汉字。昵称会随普通问答发给模型。",13,GRAY,false,7);
        CheckBox play=option(names,"唤醒后语音回应",Restore.pref(this).getBoolean("spokenWake",true));
        LinearLayout replies=stack(names,0);
        EditText phrase=input(replies,"","每行一句",Identity.replies(this),6,false);
        phrase.setLineSpacing(px(3),1);phrase.setGravity(Gravity.START|Gravity.TOP);
        tx(replies,"每行一句，最多 10 句，每句不超过 12 字。多句随机轮换。",13,GRAY,false,6);
        replies.setVisibility(play.isChecked()?View.VISIBLE:View.GONE);
        play.setOnCheckedChangeListener((v,on)->{replies.setVisibility(on?View.VISIBLE:View.GONE);if(on)Glass.enter(replies,px(3));});
        pair(names,action("示例",BG,TEAL,v->new FrostDialog.Builder(this).setTitle("选择唤醒示例").setSymbol(Glass.VOICE)
            .setItems(new String[]{"肥鱼 · 肥鱼肥鱼 · 多句轮换（默认）","小鱼 · 小鱼同学 · 在呢","小满 · 你好小满 · 请讲"},(dlg,which)->{
                nickname.setText(new String[]{"肥鱼","小鱼","小满"}[which]);
                word.setText(new String[]{"肥鱼肥鱼","小鱼同学","你好小满"}[which]);
                phrase.setText(new String[]{WakeReplies.DEFAULTS,"在呢\n我在听\n你说吧","请讲\n我听着呢\n在呢"}[which]);
                play.setChecked(true);
            }).setNegativeButton("取消",null).show()),
            action("保存",TEAL,PAPER,v->Identity.apply(this,nickname.getText().toString().trim(),word.getText().toString().trim(),!play.isChecked()&&phrase.getText().toString().trim().isEmpty()?Identity.replies(this):phrase.getText().toString().trim(),play.isChecked())));
        LinearLayout accent=fold(speech,"口音与纠错",Glass.MIC);
        pack=new PackManager.Controls(this,accent);
        tx(accent,"口音包用于本机复听，基础纠错和词表可独立使用。",13,GRAY,false,3);
        EditText terms=input(accent,"个人词表","人名、地名等，用逗号分隔",Restore.pref(this).getString(Accent.TERMS,""),2,false);
        tx(accent,"每词 2 至 10 字。仅普通问答会纠错并把问题发给模型。",13,GRAY,false,2);
        btn(accent,"保存词表",PALE,TEAL,v->{
            String raw=terms.getText().toString().trim();
            if(!raw.isEmpty()&&(!raw.matches("[一-龥，,、\\s]+")||raw.split("[，,、\\s]+").length>30)){toast("请填写最多 30 个中文词");return;}
            if(!raw.isEmpty())for(String term:raw.split("[，,、\\s]+"))if(term.length()<2||term.length()>10){toast("每个词请用 2 到 10 个汉字");return;}
            Restore.pref(this).edit().putString(Accent.TERMS,raw).apply();hideKeyboard();toast("个人词表已保存");
        });
        LinearLayout privacy=fold(speech,"语音识屏",Glass.SCAN);
        CheckBox display=option(privacy,"直接回答屏幕问题",Restore.pref(this).getBoolean("directScreen",true));
        display.setOnCheckedChangeListener((v,on)->Restore.pref(this).edit().putBoolean("directScreen",on).apply());
        tx(privacy,"询问当前画面时会将一张截图发给模型。请避开敏感页面，或画圈后只发选区。",14,GRAY,false,6);
        LinearLayout general=list(14);
        LinearLayout main=fold(general,"桌面搜索",Glass.SEARCH);
        CheckBox useDock=option(main,"底栏打开肥鱼搜索",DesktopSearch.enabled(this));
        CheckBox strip=option(main,"原位覆盖与右侧唤醒",useDock.isChecked()&&HomeStrip.selected(this));
        useDock.setOnCheckedChangeListener((v,on)->{
            if(!on)strip.setChecked(false);
            DesktopSearch.set(this,on);
            if(on&&Probe.live==null)toast("请先开启肥鱼助手的无障碍服务");
            else if(on&&!strip.isChecked()&&!linked())toast("请在「连接」中连接 Shizuku");
        });
        strip.setEnabled(Build.VERSION.SDK_INT>=34);
        strip.setOnCheckedChangeListener((v,on)->{
            if(on&&!useDock.isChecked())useDock.setChecked(true);
            HomeStrip.set(this,on);
        });
        tx(main,"请用「经典搜索」。覆盖时点右侧可静音唤醒。关闭覆盖后需 Shizuku，可能短暂显示系统搜索。",14,GRAY,false,4);
        pair(main,action("搜索样式",PALE,TEAL,v->{
            try{startActivity(new Intent("com.miui.home.action.SEARCH_SETTINGS").setPackage(DesktopSearch.HOME));}
            catch(Exception e){toast("请在系统桌面设置中打开搜索栏");}
        }),action("添加小组件",BG,TEAL,v->widget()));
        LinearLayout p=fold(general,"权限与后台",Glass.GEAR);
        tx(p,"麦克风用于本地唤醒，日历用于日程管理。查询结果可能传给 DSH Go 的模型。",14,GRAY,false,0);
        btn(p,"申请权限并开启唤醒",PALE,TEAL,v->permission());
        btn(p,"打开无障碍设置",PALE,TEAL,v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        btn(p,"应用权限与省电策略",BG,TEAL,v->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName()))));
        tx(p,"打开应用自动恢复唤醒，手动暂停后需主动开启。重启后可点通知或打开应用。若打字或圈选打不开，请检查「后台弹出界面」。",13,GRAY,false,9);
        LinearLayout usage=fold(general,"使用与隐私",Glass.SHIELD);
        tx(usage,"说出唤醒词可听到回答。电源键、组件和打字入口只显示文字。也可以点下方输入栏打字，或在屏幕上直接画圈。",14,INK,false,4);
        tx(usage,"持续唤醒会使用麦克风并增加耗电。语音在手机上识别，普通问题发给已配置的模型。画圈后先预览再发送。直接询问当前屏幕时，画面会交给你的模型。",14,GRAY,false,7);
        LinearLayout logPanel=fold(general,"最近活动",Glass.HISTORY);
        logs=tx(logPanel,"",13,GRAY,false,5);
        btn(p,"停止唤醒和 MCP 服务",BG,RED,v->{cancel();stopService(new Intent(this,Hub.class));});
        tx(usage,"允许截屏和录屏，分享前请检查画面中的对话与个人信息。",13,GRAY,false,6);
        tx(page,"肥鱼助手   "+AppVersion.NAME,13,GRAY,false,18).setGravity(Gravity.CENTER);
    }
    void modelPage(){
        LinearLayout p=box(page,PAPER,2);
        tx(p,"OpenAI 兼容接口",18,INK,true,0);
        address=input(p,"Base URL","https://example.org/v1",cfg.base,1,false);
        model=input(p,"模型 ID","服务商提供的模型名称",cfg.model,1,false);
        key=input(p,"API Key",cfg.key.isEmpty()?"可选，输入后加密保存":"已保存，留空沿用原密钥","",1,true);
        feed=tx(p,"更换地址需重填密钥。",13,GRAY,false,8);
        send=action("测试连接",PALE,TEAL,v->testConnection());
        pair(p,send,action("保存并开启",TEAL,PAPER,v->commit(false)));
        btn(p,"只保存，暂不开启",BG,TEAL,v->commit(true));

        LinearLayout opt=fold(page,"回答偏好",Glass.VOICE);
        voice=option(opt,"仅在语音唤醒后朗读回答",cfg.voice);
        memory=option(opt,"附带最近三轮问答",cfg.memory);
        tx(opt,"会话只保留在内存，闲置三分钟或锁屏后清除。语音引擎可能使用网络。",13,GRAY,false,4);
        prompt=input(opt,"系统提示词","可留空",cfg.prompt,5,false);
        btn(opt,"保存全部设置",TEAL,PAPER,v->commit(!cfg.enabled));
        btn(opt,"清除模型与米家配置",BG,RED,v->new FrostDialog.Builder(this)
            .setTitle("清除配置？").setMessage("会暂停分流并删除本应用保存的连接信息。")
            .setNegativeButton("取消",null).setPositiveButton("清除",(dialog,k)->clearConfig()).show());
    }
    void clearConfig(){
        try{remove(this);showPage(0);toast("已清除。");}catch(Exception e){toast("请在应用管理中核对存储。");}
    }
    Config draft()throws Client.Failure {
        Config c=new Config();c.base=address.getText().toString().trim();c.model=model.getText().toString().trim();
        String dest=Client.endpoint(c.base);if(c.model.isEmpty())throw new Client.Failure("请填写模型 ID。");
        c.key=key.getText().toString().trim();
        if(c.key.isEmpty()&&!cfg.key.isEmpty()){
            if(!dest.equals(Client.endpoint(cfg.base)))throw new Client.Failure("地址已变更。请重新输入密钥，无密钥服务请先清除旧配置。");
            c.key=cfg.key;
        }
        c.ha=cfg.ha;c.haKey=cfg.haKey;c.devices=cfg.devices;
        c.memory=memory.isChecked();c.voice=voice.isChecked();c.keep=cfg.keep;c.dsh=cfg.dsh;c.prompt=prompt.getText().toString().trim();return c;
    }
    void commit(boolean pause){
        try{
            Config c=draft();c.enabled=!pause;

            save(this,c);showPage(0);
        }catch(Client.Failure ex){feed.setText(ex.getMessage());toast(ex.getMessage());}
        catch(Exception ex){toast("安全保存失败，配置未生效。");}
    }
    void testConnection(){
        try{
            Config c=draft();hideKeyboard();Client current=new Client();test=current;send.setEnabled(false);
            feed.setText("正在测试…");io.execute(()->{
                String msg;
                try{current.ask(c.base,c.model,c.key,"","请只回复连接成功",Collections.emptyList());msg="连接成功 · 收到有效回复";}catch(Client.Failure ex){msg=ex.getMessage();}
                final String safe=msg;ui.post(()->{if(test==current){send.setEnabled(true);test=null;feed.setText(safe);note(safe.startsWith("连接成功")?"PING_OK":"PING_FAIL","");}});
            });
        }catch(Client.Failure ex){feed.setText(ex.getMessage());}
    }
    void tools(){
        LinearLayout p=box(page,PAPER,2);pad(p,7,5,6);
        LinearLayout upper=horizontal(p,0),lower=horizontal(p,0);
        upper.setBaselineAligned(false);lower.setBaselineAligned(false);
        shortcut(upper,Glass.CAMERA,"拍照提问",v->SelectBox.photo(this,true));
        shortcut(upper,Glass.PHOTO,"相册提问",v->SelectBox.photo(this,false));
        shortcut(upper,Glass.SEARCH,"本机搜索",v->startActivity(new Intent(this,Finder.class)));
        shortcut(lower,Glass.CALENDAR,"系统日历",v->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(""+System.currentTimeMillis()).build()));}catch(Exception e){toast("没有可用的日历界面");}});
        shortcut(lower,Glass.ROOM,"米家",v->{if(active())Hub.live.handle("打开米家",false);});
        shortcut(lower,Glass.FOLDER,"文件检索",v->startActivity(new Intent(this,Library.class)));
        LinearLayout daily=list(14);
        Organizer.page(this,daily);
        LinearLayout notes=fold(daily,"本机记事",Glass.NOTE);
        tx(notes,"说「记一下，周末去图书馆」保存。只保存在本机。",14,GRAY,false,2);
        EditText draft=input(notes,"","输入记事内容","",2,false);
        btn(notes,"保存记事",TEAL,PAPER,v->{
            String t=draft.getText().toString();if(t.trim().isEmpty())return;hideKeyboard();
            io.execute(()->{try{String msg=Memo.remember(this,t);ui.post(()->{draft.setText("");toast(msg);});}
                catch(Exception e){ui.post(()->toast(Hub.error(e)));}});
        });
        btn(notes,"查看、编辑或删除记事",BG,TEAL,v->browseNotes());
        LinearLayout helpGroup=list(14);
        LinearLayout help=fold(helpGroup,"语音指令示例",Glass.CHAT);
        tx(help,"我的屏幕上这个是什么\n开启连续对话\n添加日程明天下午三点开会\n倒计时五分钟\n设置早上七点半的闹钟\n打开蓝牙设置\n查看电量\n暂停播放\n查询米家版本\n搜索文件 报销\n拍照提问\n搜索记事图书馆",15,INK,false,2);
        tx(help,"可说「把明天的会议改到下午四点」「删除明天的会议」。更改和删除须在首页确认。",13,GRAY,false,5);
        LinearLayout diag=fold(helpGroup,"本机自检",Glass.CHECK);
        toolsState=tx(diag,"",14,GRAY,false,6);
        btn(diag,"自检 · 临时日历与本机功能",TEAL,PAPER,v->{if(active())Hub.live.work("VERIFY",()->CheckLocal.run(Hub.live),false);});
        btn(diag,"手电筒自检 · 亮一秒",BG,TEAL,v->Handoff.begin(this,"torchTest","",""));
        btn(diag,"检测应用与模拟灯",PALE,TEAL,v->{if(active())Hub.live.work("CHECK",Hub.live.phone::self,false);});
        btn(diag,"日历自检 · 临时写入并删除",PALE,TEAL,v->{if(active())Hub.live.work("CAL_TEST",Hub.live.phone::selfCalendar,false);});
        LinearLayout x=fold(daily,"米家配置",Glass.ROOM,"Home Assistant");
        tx(x,"需在 Home Assistant 中先集成 Xiaomi Home。可绑定灯、风扇和普通开关。别名以房间名开头，可说「关闭客厅所有灯」「客厅灯亮度调到百分之五十」。不要绑定门锁、加热器等高风险设备。",13,GRAY,false,6);
        EditText url=input(x,"HTTPS 地址","https://ha.example.org",cfg.ha,1,false);
        EditText token=input(x,"长期访问令牌",cfg.haKey.isEmpty()?"仅保存在本机":"已保存，留空沿用","",1,true);
        EditText map=input(x,"设备别名 · 每行一个","客厅灯=light.living_room",cfg.devices,4,false);
        btn(x,"保存米家桥接",TEAL,PAPER,v->{
            try{
                Config c=Config.load(this);
                String addr=url.getText().toString().trim().replaceFirst("/+$","");
                java.net.URI u=new java.net.URI(addr);
                if(!"https".equals(u.getScheme())||u.getHost()==null||!u.getPath().isEmpty()||u.getRawUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null)throw new Exception();
                String k=token.getText().toString().trim();if(k.isEmpty()&&addr.equals(c.ha))k=c.haKey;
                if(k.isEmpty()||k.contains("\n")||k.contains("\r"))throw new Exception();
                c.ha=addr;c.haKey=k;c.devices=map.getText().toString().trim();Phone.devices(c.devices);
                save(this,c);token.setText("");toast("已保存米家配置。");
            }catch(Exception ex){toast(ex instanceof Phone.Problem?ex.getMessage():"请检查地址和令牌。");}
        });
        btn(x,"移除米家配置",BG,RED,v->{try{Config c=Config.load(this);c.ha=c.haKey=c.devices="";save(this,c);showPage(2);}catch(Exception ex){toast("保存失败");}});
    }
    void browseNotes(){
        io.execute(()->{
            try{
                org.json.JSONArray notes=Memo.read(this);int count=notes.length();String[] names=new String[count],keys=new String[count];
                for(int i=0;i<count;i++){
                    org.json.JSONObject n=notes.getJSONObject(count-1-i);
                    names[i]=n.getString("time")+"\n"+n.getString("text");keys[i]=n.getString("id");
                }
                ui.post(()->{
                    if(isFinishing()||isDestroyed()||!Phone.unlocked(this))return;
                    if(count==0){toast("还没有记事。");return;}
                    FrostDialog list=new FrostDialog.Builder(this).setTitle("本机记事").setSymbol(Glass.NOTE).setItems(names,(dialog,i)->{
                        FrostDialog detail=new FrostDialog.Builder(this).setTitle("记事详情").setMessage(names[i])
                          .setNeutralButton("编辑",(d,k)->Organizer.edit(this,notes.optJSONObject(i)))
                          .setPositiveButton("关闭",null).setNegativeButton("删除",(d,j)->{
                            io.execute(()->{try{Memo.remove(this,keys[i]);ui.post(()->toast("已删除"));}catch(Exception e){ui.post(()->toast("未能删除"));}});
                          }).create();
                        detail.show();
                    }).setNegativeButton("完成",null).create();
                    list.show();
                });
            }catch(Exception e){ui.post(()->toast("暂时无法打开本机记事。"));}
        });
    }
    boolean active(){if(Hub.live!=null)return true;go("start");toast("正在启动，请再点一次");return false;}
    TextView voiceState,importStatus;
    Button fishVoice,systemOutput,personalVoice;
    VoiceSample selectedSample;
    EditText transcript;
    void chooseVoice(String id,String system){
        if(Hub.live!=null)Hub.live.clear();
        Restore.pref(this).edit().putString("outputVoice",id).putString("systemVoice",system).apply();
        if(Hub.live!=null)Hub.live.fish.warm();
        note("VOICE_CHANGED","音色已切换");refresh();
    }
    void systemVoice(){
        Hub h=Hub.live;
        if(h==null||!h.ready){go("start");toast("系统引擎正在启动，请稍后再点。");return;}
        ArrayList<String> captions=new ArrayList<>(),ids=new ArrayList<>();
        captions.add("系统中文默认音色");ids.add("");
        Set<android.speech.tts.Voice> available=h.tts.getVoices();
        if(available!=null)for(android.speech.tts.Voice v:available){
            if("zh".equals(v.getLocale().getLanguage())&&ids.size()<48){
                captions.add(v.getName()+(v.isNetworkConnectionRequired()?" · 联网":""));ids.add(v.getName());
            }
        }
        new FrostDialog.Builder(this).setTitle("系统语音引擎").setSymbol(Glass.VOICE).setItems(captions.toArray(new String[0]),(x,i)->chooseVoice(Fish.SYSTEM,ids.get(i))).show();
    }
    void audition(String text){
        if(text.isEmpty())return;
        if(!active())return;
        Hub.live.preview(text);
    }
    void styleSlider(SeekBar b){
        b.setProgressTintList(android.content.res.ColorStateList.valueOf(g.solid));
        b.setThumbTintList(android.content.res.ColorStateList.valueOf(g.night?TEAL:g.solid));
        b.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Glass.alpha(INK,42)));
        b.setMinimumHeight(px(38));pad(b,12,3,3);
    }
    Button voiceOption(LinearLayout group,String name,View.OnClickListener onClick){
        Button b=action(name,0,INK,onClick);pad(b,3,7,7);b.setTextSize(14);
        group.addView(b,new LinearLayout.LayoutParams(0,-2,1));return b;
    }
    void currentVoice(Button b,boolean selected){
        if(b==null||b.getTag()!=null&&b.isSelected()==selected)return;
        b.setTag(true);b.setSelected(selected);b.setTextColor(selected?TEAL:GRAY);
        b.setBackground(g.ripple(shape(selected?(g.night?0xff31415f:Color.WHITE):0,15),15));
        b.setStateDescription(selected?"已选":"未选");
    }
    void voicesPage(){
        LinearLayout p=box(page,PAPER,2);
        LinearLayout heading=horizontal(p,0);inline(heading,"朗读音色",17,INK,1);
        voiceState=inline(heading,"",13,GRAY,0);voiceState.setMaxWidth(px(135));voiceState.setEllipsize(TextUtils.TruncateAt.END);voiceState.setSingleLine();
        LinearLayout selector=horizontal(p,12);selector.setBackground(shape(BG,18));pad(selector,4,4,4);
        selector.setBaselineAligned(false);
        fishVoice=Fish.hasBundle(this)?voiceOption(selector,"大肥鱼",v->chooseVoice(Fish.DEFAULT,"")):null;
        systemOutput=voiceOption(selector,"系统音色",v->systemVoice());
        personalVoice=new java.io.File(getFilesDir(),"custom.pcm").isFile()?voiceOption(selector,"我的音色",v->chooseVoice(Fish.PERSONAL,"")):null;
        LinearLayout q=box(page,PAPER,12);
        LinearLayout demo=horizontal(q,0);inline(demo,"试听",17,INK,1);
        EditText trial=input(q,"","输入想听的话","春风拂过山坡，草地冒出嫩芽。",2,false);
        ImageButton play=glyph(Glass.PLAY,"试听当前音色",Color.WHITE,v->{hideKeyboard();audition(trial.getText().toString().trim());});
        play.setBackground(g.ripple(shape(g.solid,24),24));
        ImageButton halt=glyph(Glass.PAUSE,"停止试听",TEAL,v->{cancel();refresh();});
        halt.setBackground(g.ripple(shape(BG,24),24));
        demo.addView(halt,new LinearLayout.LayoutParams(px(44),px(44)));
        LinearLayout.LayoutParams playPos=new LinearLayout.LayoutParams(px(44),px(44));playPos.setMarginStart(px(8));demo.addView(play,playPos);
        android.content.SharedPreferences pref=Restore.pref(this);
        TextView rate=tx(q,"",14,INK,true,10);
        SeekBar slider=new SeekBar(this);slider.setMax(60);
        styleSlider(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int i,boolean user){set(rate,"朗读语速   "+(i+75)+"%");if(user)pref.edit().putInt("voiceRate",i+75).apply();}
        });slider.setProgress(pref.getInt("voiceRate",100)-75);set(rate,"朗读语速   "+pref.getInt("voiceRate",100)+"%");add(q,slider,8);
        TextView pauseText=tx(q,"句间停顿   "+pref.getInt("voicePause",100)+"%",14,INK,true,9);
        SeekBar gaps=new SeekBar(this);gaps.setMax(80);
        styleSlider(gaps);
        gaps.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int i,boolean user){
                set(pauseText,"句间停顿   "+(60+i)+"%");if(user)pref.edit().putInt("voicePause",60+i).apply();
            }
        });gaps.setProgress(pref.getInt("voicePause",100)-60);add(q,gaps,9);
        LinearLayout sound=list(13);
        LinearLayout options=fold(sound,"朗读选项",Glass.SWITCHES);
        btn(options,"恢复自然语速与停顿",PALE,TEAL,v->{pref.edit().putInt("voiceRate",100).putInt("voicePause",100).apply();slider.setProgress(25);gaps.setProgress(40);});
        CheckBox fast=option(options,"快速合成 · 减少等待，音质可能下降",pref.getInt("quality",4)==2);
        fast.setOnCheckedChangeListener((b,on)->pref.edit().putInt("quality",on?2:4).apply());
        CheckBox stream=option(options,"流式生成 · 离线音色按短句朗读",pref.getBoolean("stream",true));
        stream.setOnCheckedChangeListener((b,on)->pref.edit().putBoolean("stream",on).apply());
        LinearLayout s=fold(sound,"复刻自己的声音",Glass.MIC);
        tx(s,"选择本人或已获授权的 2–12 秒清晰单人语音。推荐 4–8 秒中文，避免音乐、混响和长停顿。手机自动识别文字，保存前请逐字核对。",13,GRAY,false,6);
        btn(s,"选择参考录音",PALE,TEAL,v->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"),705);}catch(Exception e){toast("未找到文件选择器");}});
        importStatus=tx(s,"支持普通 WAV、MP3、M4A 等系统可解码的录音。仅保留一个自定义音色。",13,GRAY,false,7);
        transcript=input(s,"录音原文","选择后自动填写，可手动修正",pref.getString("customText",""),3,false);
        btn(s,"保存并使用我的音色",TEAL,PAPER,v->{
            String t=transcript.getText().toString().trim();
            if(t.isEmpty()||t.length()>180){toast("请核对录音文字，最多 180 字。");return;}
            try{
                if(selectedSample!=null)selectedSample.save(this,t);
                else if(new java.io.File(getFilesDir(),"custom.pcm").isFile())pref.edit().putString("customText",t).apply();
                else{toast("请先选择录音。");return;}
                selectedSample=null;chooseVoice(Fish.PERSONAL,"");showPage(4);toast("已使用新音色。");
            }catch(Exception e){toast("无法保存参考录音。");}
        });
        btn(s,"删除自定义音色",BG,RED,v->new FrostDialog.Builder(this).setTitle("删除本机自定义录音和文字？")
            .setNegativeButton("取消",null).setPositiveButton("删除",(a,b)->{
                if(Fish.PERSONAL.equals(Fish.selected(this)))chooseVoice(Fish.fallback(this),"");
                deleteFile("custom.pcm");pref.edit().remove("customText").apply();selectedSample=null;showPage(4);
            }).show());
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=705||result!=RESULT_OK||data==null||data.getData()==null)return;
        if(tab!=4)showPage(4);selectedSample=null;set(importStatus,"正在本机解码并识别…");transcript.setText("");
        android.net.Uri uri=data.getData();TextView where=importStatus;
        io.execute(()->{
            try{
                VoiceSample sample=VoiceSample.decode(this,uri);sample.transcribe(this);
                ui.post(()->{if(isDestroyed()||where!=importStatus)return;selectedSample=sample;transcript.setText(sample.text);set(importStatus,"已读取录音。请核对原文再保存。");note("SAMPLE_OK","已在手机上读取参考音频");});
            }catch(Throwable e){ui.post(()->set(where,"格式不支持或时长不符，请选择 2–12 秒单人语音。"));}
        });
    }
    void connections(){
        LinearLayout p=box(page,PAPER,2);
        LinearLayout headline=horizontal(p,0);
        headline.addView(g.badge(Glass.LINK,40));
        TextView host=inline(headline,"DSH Go",19,INK,1);pad(host,12,6,6);
        pluginState=inline(headline,"",13,TEAL,0);
        pluginState.setCompoundDrawablePadding(px(6));
        statusText=tx(p,"",14,GRAY,false,13);
        if(Hub.live==null)btn(p,"启动本机 MCP",TEAL,PAPER,v->go("start"));
        LinearLayout tasks=horizontal(p,11);tasks.setMinimumHeight(px(51));pad(tasks,12,7,7);
        tasks.setBackground(g.ripple(shape(BG,16),16));tasks.setOnClickListener(v->TaskBridge.show(this));
        TextView background=inline(tasks,"后台任务",15,INK,1);
        background.setCompoundDrawables(g.icon(Glass.TASK,TEAL,19),null,null,null);
        background.setCompoundDrawablePadding(px(8));
        taskState=inline(tasks,"",13,GRAY,0);taskState.setEllipsize(TextUtils.TruncateAt.END);taskState.setMaxWidth(px(102));taskState.setSingleLine();
        taskState.setCompoundDrawables(null,null,g.icon(Glass.RIGHT,GRAY,15),null);taskState.setCompoundDrawablePadding(px(4));
        CheckBox automatic=option(p,"按需启动本机引擎",Engine.enabled(this));
        engineHint=tx(p,"",13,GRAY,false,1);
        automatic.setOnCheckedChangeListener((button,on)->{
            Restore.pref(this).edit().putBoolean(Engine.PREF,on).apply();Engine.error="";
            if(on){connect(this);Engine.preflight(this);}
            Engine.refresh();refresh();
        });
        Engine.refresh();
        LinearLayout behavior=list(14);
        LinearLayout pairing=fold(behavior,"本机配对",Glass.PHONE);
        tx(pairing,"仅导入本机引擎。配对包含密钥，请勿分享。",13,GRAY,false,3);
        btn(pairing,"生成后台插件",PALE,TEAL,v->io.execute(()->{
            try{if(!DshLink.trusted(this))throw new Exception();BundleFile.export(getApplicationContext(),true);ui.post(()->toast("已写入下载目录，导入后自动清理"));}
            catch(Exception e){note("PACK_FAIL","生成失败");ui.post(()->toast("请确认已安装本机 DSH Go"));}}));
        tx(pairing,"后台任务使用 feiyu-background.tgz，交给 DSH Go 配置的模型处理，可能保留在历史中。",13,GRAY,false,6);
        btn(pairing,"生成本机配对包",PALE,TEAL,v->io.execute(()->{try{BundleFile.export(getApplicationContext());ui.post(()->toast("已生成 echo-phone-2.0.0.tgz"));}catch(Exception e){note("PACK_FAIL","生成失败");ui.post(()->toast("生成失败"));}}));
        btn(pairing,"打开 DSH Go 插件页",PALE,TEAL,v->{try{if(!DshLink.trusted(this))throw new Exception();startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("dshgo://open/plugins")).setPackage(DshLink.PACKAGE));}catch(Exception e){toast("请从 DSH Go 设置中打开插件");}});
        btn(pairing,"删除临时配对包",BG,TEAL,v->io.execute(()->BundleFile.cleanup(getApplicationContext())));
        tx(pairing,"在「插件 → 已安装 → 从本地导入」选择下载目录里的配对包。MCP 工具使用 echo-phone-2.0.0.tgz，导入后请删除。仅监听 127.0.0.1:18766。",13,GRAY,false,7);
        LinearLayout svc=fold(behavior,"无障碍与 Shizuku",Glass.GEAR);
        access=tx(svc,"",14,GRAY,false,5);
        btn(svc,"打开无障碍设置",PALE,TEAL,v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        shiz=tx(svc,"",14,GRAY,false,6);
        btn(svc,"连接 Shizuku",PALE,TEAL,v->{try{if(!auth())Shizuku.requestPermission(31);else connect(this);}catch(Exception e){toast("请先启动 Shizuku");}});
        tx(svc,"无障碍提供实时字幕、识屏和桌面搜索。Shizuku 用于核对桌面窗口。后台任务无需这两项权限。",13,GRAY,false,8);
        LinearLayout w=fold(behavior,"唤醒与分流",Glass.SWITCHES);
        CheckBox panel=option(w,"在其他应用上显示实时字幕",Restore.pref(this).getBoolean("captions",true));
        panel.setOnCheckedChangeListener((b,on)->{Restore.pref(this).edit().putBoolean("captions",on).apply();if(!on&&Hub.live!=null)Hub.live.panel.hide();});
        CheckBox streaming=option(w,"逐字显示模型回答（流式接口）",Restore.pref(this).getBoolean("stream",true));
        streaming.setOnCheckedChangeListener((b,on)->Restore.pref(this).edit().putBoolean("stream",on).apply());
        CheckBox cue=option(w,"语音唤醒未启用回应时用提示音",Restore.pref(this).getBoolean("cue",true));
        cue.setOnCheckedChangeListener((b,on)->Restore.pref(this).edit().putBoolean("cue",on).apply());
        CheckBox delegate=option(w,"复杂任务自动提交给本机 DSH Go",cfg.dsh);
        tx(w,"只有复杂任务才交给已配对的本机插件。结果可在「后台任务」查看。",13,GRAY,false,4);
        keep=input(w,"不发送到模型的保留词","多个词用逗号分隔",cfg.keep,2,false);
        btn(w,"保存分流规则",TEAL,PAPER,v->{try{Config c=Config.load(this);c.keep=keep.getText().toString().trim();c.dsh=delegate.isChecked();save(this,c);toast("已保存");}catch(Exception e){toast("未能保存");}});
    }
    void refresh(){
        if(auth())connect(this);
        Hub h=Hub.live;Listener mic=h==null?null:h.mic;
        String info=h==null||h.server==null?"MCP 未启动":"MCP "+h.server.state+(h.server.listed?"  ·  已发现工具":"")+(h.server.calls>0?"  ·  "+h.server.calls+" 次调用":"");
        if(tab==5){if(pack!=null)pack.refresh();set(logs,report.isEmpty()?"暂无记录":report.trim());return;}
        if(tab==4){
            set(voiceState,h==null?"服务未启动":Fish.offline(this)?h.fish.state:"系统朗读");
            String pick=Fish.selected(this);
            currentVoice(fishVoice,Fish.DEFAULT.equals(pick));currentVoice(systemOutput,Fish.SYSTEM.equals(pick));
            currentVoice(personalVoice,Fish.PERSONAL.equals(pick));return;
        }
        if(tab==3){
            Engine.refresh();
            boolean connected=h!=null&&h.server!=null&&TaskBridge.online()&&!Engine.opening;
            String link=connected?"插件已连接":"插件未连接";
            if(!link.contentEquals(pluginState.getText())){
                set(pluginState,link);
                int color=connected?(g.night?0xff74dfc7:0xff05705f):GRAY;
                pluginState.setTextColor(color);GradientDrawable dot=shape(color,4);dot.setBounds(0,0,px(7),px(7));
                pluginState.setCompoundDrawables(dot,null,null,null);
            }
            set(statusText,Engine.status(this)+"\n"+info);
            set(engineHint,!Engine.enabled(this)?"仅在引擎在线时提交任务。":!linked()?"启动需要已授权的 Shizuku。":!Engine.paired(this)?"请先完成本机配对。":!Engine.error.isEmpty()&&!connected?Engine.error:"仅复杂任务需要时，通过临时副屏启动。系统运行通知保留。");
            set(taskState,TaskBridge.state.replace("DSH Go · ",""));
            set(access,"无障碍 · "+(Probe.live==null?"未连接":"已连接"));set(shiz,"Shizuku · "+(linked()?"已连接":"未连接"));return;}
        if(tab==2){set(toolsState,(h!=null&&h.processing?"正在检查…":answer.isEmpty()?"自检会临时新建隔离日历并删除，不会改动已有日程。":answer));return;}
        if(tab!=0)return;
        continuous.setChecked(Restore.pref(this).getBoolean(Conversation.ENABLED,false));
        idle.setVisibility(continuous.isChecked()?View.VISIBLE:View.GONE);
        int sec=Restore.pref(this).getInt(Conversation.IDLE,30);
        set(idle,(sec>=60?sec/60+" 分钟":sec+" 秒")+"收起");
        set(state,Listener.word(this));

        boolean active=mic!=null;
        String status=!active?"已暂停":h.processing?"思考中":h.speaking?"朗读中":h.greeting?"已唤醒":mic.state;
        if(!status.contentEquals(liveLabel.getText())){
            set(liveLabel,status);
            GradientDrawable indicator=shape(active?(g.night?0xff64e9c9:0xff07987a):GRAY,5);
            indicator.setBounds(0,0,px(7),px(7));liveLabel.setCompoundDrawables(indicator,null,null,null);
        }
        orb.setMode(!active?0:h.processing||h.speaking||h.greeting||status.contains("指令")?2:1);
        primary.setChecked(active);
        primary.setContentDescription(active?"暂停唤醒":"开启语音唤醒");
        boolean visible=h!=null&&!h.pending.isEmpty();
        review.setVisibility(visible?View.VISIBLE:View.GONE);
        if(visible){set(decision,h.pending);shownUntil=h.expires;}
        set(body,message);set(answerBox,answer);answerBox.setVisibility(answer.isEmpty()?View.GONE:View.VISIBLE);
        stop.setVisibility(!answer.isEmpty()||h!=null&&h.processing?View.VISIBLE:View.GONE);
        boolean has=stop.getVisibility()==View.VISIBLE||message.startsWith("输入 ·")||message.startsWith("听到 ·")||message.startsWith("DSH Go")||!loaded;
        recent.setVisibility(has?View.VISIBLE:View.GONE);
    }
    final Runnable tick=new Runnable(){public void run(){refresh();ui.postDelayed(this,650);}};
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus)Restore.visible(this);
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);}
    @Override protected void onResume(){super.onResume();
        if("io.github.ling.echocheck.TASK_REPLY".equals(getIntent().getAction())){
            getIntent().setAction(null);
            ui.post(()->{if(!isFinishing()&&!isDestroyed())TaskBridge.show(this);});
        }
        if(Probe.live!=null)Probe.live.strip.remove();ui.removeCallbacks(tick);ui.post(tick);}
    @Override protected void onPause(){if(Probe.live!=null)Probe.live.strip.request(100);ui.removeCallbacks(tick);super.onPause();}
    @Override protected void onDestroy(){if(test!=null)test.cancel();Shizuku.removeRequestPermissionResultListener(listener);super.onDestroy();}
}
