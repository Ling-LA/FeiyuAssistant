package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Shared presentation for Feiyu-owned dialogs. Permission and other system UI remain native. */
final class FrostDialog extends Dialog {
    static final class Builder {
        final Context host;
        CharSequence title="",message="";
        String[] items;
        int selected=-1;
        boolean single;
        boolean[] checks;
        View view;
        int symbol=-1;
        DialogInterface.OnClickListener choose;
        DialogInterface.OnMultiChoiceClickListener multiple;
        DialogInterface.OnCancelListener canceled;
        final Map<Integer,CharSequence> actions=new HashMap<>();
        final Map<Integer,DialogInterface.OnClickListener> listeners=new HashMap<>();
        Builder(Context host){this.host=host;}
        Builder setTitle(CharSequence s){title=s;return this;}
        Builder setSymbol(int id){symbol=id;return this;}
        Builder setMessage(CharSequence s){message=s;return this;}
        Builder setView(View v){view=v;return this;}
        Builder setItems(String[] data,DialogInterface.OnClickListener cb){items=data;choose=cb;return this;}
        Builder setSingleChoiceItems(String[] data,int pos,DialogInterface.OnClickListener cb){
            single=true;selected=pos;return setItems(data,cb);
        }
        Builder setMultiChoiceItems(String[] data,boolean[] initial,DialogInterface.OnMultiChoiceClickListener cb){
            items=data;checks=initial;multiple=cb;return this;
        }
        Builder setOnCancelListener(DialogInterface.OnCancelListener cb){canceled=cb;return this;}
        Builder button(int which,CharSequence label,DialogInterface.OnClickListener cb){
            actions.put(which,label);listeners.put(which,cb);return this;
        }
        Builder setNegativeButton(CharSequence label,DialogInterface.OnClickListener cb){return button(BUTTON_NEGATIVE,label,cb);}
        Builder setNeutralButton(CharSequence label,DialogInterface.OnClickListener cb){return button(BUTTON_NEUTRAL,label,cb);}
        Builder setPositiveButton(CharSequence label,DialogInterface.OnClickListener cb){return button(BUTTON_POSITIVE,label,cb);}
        FrostDialog create(){return new FrostDialog(this);}
        FrostDialog show(){FrostDialog d=create();d.show();return d;}
    }
    final Builder spec;
    final Glass g;
    final Map<Integer,Button> actions=new HashMap<>();
    Button getButton(int which){return actions.get(which);}
    int d(float v){return g.dp(v);}
    FrostDialog(Builder b){
        super(b.host,Glass.dark(b.host)?android.R.style.Theme_Material_Dialog_NoActionBar:
            android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        spec=b;g=new Glass(b.host);
        setCanceledOnTouchOutside(true);
        if(b.canceled!=null)setOnCancelListener(b.canceled);
    }
    private LinearLayout.LayoutParams row(int margin){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=d(margin);return lp;
    }
    private TextView label(CharSequence s,int size,int weight,int color){
        TextView t=new TextView(getContext());t.setText(s);Glass.font(t,weight);
        t.setTextColor(color);t.setTextSize(size);t.setLineSpacing(d(3),1);return t;
    }
    private void field(View v){
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;group.setPadding(0,0,0,0);
            for(int i=0;i<group.getChildCount();i++)field(group.getChildAt(i));
        }else if(v instanceof TextView){
            TextView t=(TextView)v;t.setTextColor(g.ink);t.setHintTextColor(g.muted);t.setTextSize(15);
            t.setPadding(d(12),d(9),d(12),d(9));
            if(t instanceof EditText){
                t.setBackground(g.shape(g.field,15));t.setMinHeight(d(48));
                t.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            }else if(t instanceof Button&&!(t instanceof CompoundButton)){
                t.setBackground(g.ripple(g.shape(g.tint,16),16));t.setMinHeight(d(48));
                t.setAllCaps(false);t.setTextColor(g.accent);t.setStateListAnimator(null);
            }
            if(t.getLayoutParams() instanceof LinearLayout.LayoutParams)((LinearLayout.LayoutParams)t.getLayoutParams()).topMargin=d(5);
        }
    }
    private final class Choices extends BaseAdapter {
        @Override public int getCount(){return spec.items.length;}
        @Override public String getItem(int i){return spec.items[i];}
        @Override public long getItemId(int i){return i;}
        @Override public View getView(int index,View old,ViewGroup parent){
            CheckedTextView item=old instanceof CheckedTextView?(CheckedTextView)old:new CheckedTextView(getContext());
            boolean radio=spec.single||spec.checks!=null;
            boolean on=spec.checks==null?index==spec.selected:spec.checks[index];
            item.setText(getItem(index));item.setTextSize(16);item.setTextColor(on?g.accent:g.ink);
            item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);item.setMinHeight(d(52));
            item.setLineSpacing(d(3),1);item.setPadding(d(16),d(10),d(15),d(10));
            Glass.font(item,on?620:450);item.setChecked(on);item.setCompoundDrawablePadding(d(12));
            item.setBackground(g.ripple(g.shape(on?g.tint:0,17),17));
            item.setCompoundDrawables(null,null,on?g.icon(Glass.CHECK,g.accent,21):
                radio?null:g.icon(Glass.RIGHT,g.muted,16),null);
            if(radio)item.setStateDescription(on?"已选中":"未选中");
            return item;
        }
    }
    private View content(){
        if(spec.items!=null){
            ListView list=new ListView(getContext()){
                @Override protected void onMeasure(int w,int h){
                    if(MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED)h=MeasureSpec.makeMeasureSpec(d(440),MeasureSpec.AT_MOST);
                    super.onMeasure(w,h);
                }
            };
            list.setSelector(new ColorDrawable(Color.TRANSPARENT));list.setDivider(new ColorDrawable(Color.TRANSPARENT));
            list.setDividerHeight(d(2));list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
            list.setVerticalScrollBarEnabled(true);list.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
            Choices data=new Choices();list.setAdapter(data);
            list.setOnItemClickListener((parent,cell,k,id)->{
                if(spec.checks!=null){
                    spec.checks[k]=!spec.checks[k];
                    if(spec.multiple!=null)spec.multiple.onClick(this,k,spec.checks[k]);
                    data.notifyDataSetChanged();
                }else{
                    if(spec.single)spec.selected=k;
                    if(spec.choose!=null)spec.choose.onClick(this,k);
                    if(isShowing())dismiss();
                }
            });
            return list;
        }
        ScrollView scroll=new ScrollView(getContext());scroll.setFillViewport(false);
        LinearLayout body=new LinearLayout(getContext());body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(d(7),0,d(7),d(3));scroll.addView(body);
        if(!TextUtils.isEmpty(spec.message)){
            TextView msg=label(spec.message,15,420,g.ink);
            msg.setPadding(d(3),d(2),d(3),d(6));body.addView(msg,row(0));
        }
        if(spec.view!=null){field(spec.view);body.addView(spec.view,row(3));}
        return scroll;
    }
    private Button action(int id){
        CharSequence s=spec.actions.get(id);boolean yes=id==BUTTON_POSITIVE;
        boolean danger=s.toString().matches(".*(删除|移除|清除|停止任务).*");
        Button b=new Button(getContext());b.setAllCaps(false);b.setMinHeight(d(49));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setStateListAnimator(null);b.setPadding(d(6),d(9),d(6),d(9));
        b.setText(s);b.setTextSize(16);Glass.font(b,550);
        b.setBackground(g.ripple(g.shape(yes&&!danger?g.solid:danger?Glass.alpha(g.red,28):g.field,21),21));
        b.setTextColor(danger?g.red:yes?Color.WHITE:g.accent);
        b.setOnClickListener(v->{
            DialogInterface.OnClickListener cb=spec.listeners.get(id);
            if(cb!=null)cb.onClick(this,id);
            if(isShowing())dismiss();
        });
        actions.put(id,b);return b;
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        Window w=getWindow();w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(g.night?.37f:.21f);w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        WindowManager.LayoutParams attr=w.getAttributes();
        attr.y=d(13);
        attr.windowAnimations=Glass.motion()?getContext().getResources().getIdentifier("EchoFade","style",getContext().getPackageName()):0;
        w.setAttributes(attr);
        Rect screen=g.wm.getCurrentWindowMetrics().getBounds();
        int height=Math.round(screen.height()*.82f);
        LinearLayout panel=new LinearLayout(getContext()){
            @Override protected void onMeasure(int width,int vh){
                int limit=MeasureSpec.getMode(vh)==MeasureSpec.UNSPECIFIED?height:Math.min(height,MeasureSpec.getSize(vh));
                super.onMeasure(width,MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST));
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(d(14),d(12),d(14),d(14));
        panel.setBackground(g.glass(30,true));panel.setClipToOutline(true);panel.setFocusableInTouchMode(true);
        TextView title=label(spec.title,19,620,g.ink);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);title.setPadding(d(10),d(8),d(10),d(8));
        title.setAccessibilityHeading(true);title.setMinHeight(d(46));
        if(spec.symbol>=0){title.setCompoundDrawables(g.icon(spec.symbol,g.accent,22),null,null,null);title.setCompoundDrawablePadding(d(10));}
        panel.addView(title,row(0));
        if(spec.items!=null&&spec.view!=null){field(spec.view);panel.addView(spec.view,row(5));}
        LinearLayout.LayoutParams area=row(7);area.weight=1;
        panel.addView(content(),area);
        LinearLayout foot=new LinearLayout(getContext());foot.setBaselineAligned(false);
        boolean vertical=spec.actions.size()>2||getContext().getResources().getConfiguration().fontScale>=1.35f;
        foot.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        int[] order=vertical?new int[]{BUTTON_POSITIVE,BUTTON_NEUTRAL,BUTTON_NEGATIVE}:
            new int[]{BUTTON_NEGATIVE,BUTTON_NEUTRAL,BUTTON_POSITIVE};
        for(int id:order)if(spec.actions.containsKey(id)){
            LinearLayout.LayoutParams p=vertical?row(foot.getChildCount()==0?0:7):new LinearLayout.LayoutParams(0,-2,1);
            if(!vertical&&foot.getChildCount()!=0)p.setMarginStart(d(9));
            foot.addView(action(id),p);
        }
        if(foot.getChildCount()>0)panel.addView(foot,row(12));
        setContentView(panel);
        g.observe(panel,()->g.editorBlur(w,false));g.editorBlur(w,false);
        w.setLayout(Math.min(d(510),screen.width()-d(26)),WindowManager.LayoutParams.WRAP_CONTENT);
        panel.requestFocus();Glass.enter(panel,d(8));
    }
}
