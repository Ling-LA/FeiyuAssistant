package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import org.json.*;
import java.util.*;
import static io.github.ling.echocheck.Run.*;

final class Organizer {
    static FrostDialog safe(FrostDialog.Builder b){
        FrostDialog a=b.create();a.show();return a;
    }
    static void page(Dashboard a,LinearLayout group){
        LinearLayout p=a.fold(group,"提醒与技能",Glass.TASK);
        a.pair(p,a.action("我的待办",a.PALE,a.TEAL,v->tasks(a)),a.action("自定义技能",a.PALE,a.TEAL,v->skills(a)));
        a.btn(p,"后台任务与重试",a.BG,a.TEAL,v->TaskBridge.show(a));
        a.tx(p,"试试「每周五下午四点提醒我交周报」。请在首页确认操作。",14,a.GRAY,false,6);
        if(!Tasks.exact(a)&&Build.VERSION.SDK_INT>=31){
            a.btn(p,"允许准时提醒",a.BG,a.TEAL,v->{
                try{a.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+a.getPackageName())));}
                catch(Exception e){a.toast("请在特殊权限中查找闹钟和提醒");}
            });
            a.tx(p,"未授权时按系统普通提醒调度，可能延后。",13,a.GRAY,false,3);
        }
        LinearLayout x=a.fold(group,"生活服务与偏好",Glass.SWITCHES);
        SharedPreferences prefs=Restore.pref(a);
        EditText city=a.input(x,"天气城市","例如 成都",prefs.getString("weather_city",""),1,false);
        CheckBox grant=a.option(x,"允许城市天气查询",prefs.getBoolean("weather_allowed",false));
        a.tx(x,"启用后，所说或保存的城市名交给 Open-Meteo 查询，不读取 GPS。关闭时使用系统天气。",13,a.GRAY,false,3);
        CheckBox memory=a.option(x,"在模型问答中使用选定偏好",prefs.getBoolean("use_preferences",false));
        a.tx(x,"只有在记事详情中单独勾选的偏好才随普通问题发送给当前模型。",13,a.GRAY,false,3);
        CheckBox interrupt=a.option(x,"朗读时可用唤醒词打断",prefs.getBoolean("interrupt",false));
        a.tx(x,"在朗读中说出当前唤醒词可换话题。外放较大时可能误识别。",13,a.GRAY,false,3);
        a.btn(x,"保存生活服务设置",a.PALE,a.TEAL,v->{
            String c=city.getText().toString().trim();
            if(!c.isEmpty()&&!c.matches("[\\p{IsHan}a-zA-Z]{2,14}")){a.toast("请输入城市名");return;}
            prefs.edit().putString("weather_city",c).putBoolean("weather_allowed",grant.isChecked())
                .putBoolean("use_preferences",memory.isChecked()).putBoolean("interrupt",interrupt.isChecked()).apply();
            a.hideKeyboard();a.toast("已保存");
        });
    }
    static void edit(Dashboard a,JSONObject row){
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(a.px(18),0,a.px(18),0);
        EditText e=new EditText(a);e.setText(row.optString("text"));e.setMaxLines(7);e.setSaveEnabled(false);box.addView(e);
        CheckBox pin=new CheckBox(a);pin.setText("用作长期偏好，启用后发给模型");pin.setChecked(row.optBoolean("preference"));box.addView(pin);
        FrostDialog d=safe(new FrostDialog.Builder(a).setView(box).setTitle("编辑记事").setNegativeButton("取消",null).setPositiveButton("保存",null));
        d.getButton(-1).setOnClickListener(v->{
            try{Memo.edit(a,row.getString("id"),e.getText().toString(),pin.isChecked());d.dismiss();a.toast("已更新");}
            catch(Exception x){a.toast(Hub.error(x));}
        });
    }
    static void tasks(Dashboard a){
        try{
            JSONArray rows=Tasks.read(a);String[] titles=new String[rows.length()];
            for(int j=0;j<titles.length;j++)titles[j]=Tasks.description(rows.getJSONObject(j));
            FrostDialog.Builder b=new FrostDialog.Builder(a).setTitle("待办与定时任务").setSymbol(Glass.CALENDAR).setNegativeButton("返回",null);
            if(titles.length==0)b.setMessage("暂无待办。可在首页输入「添加待办 整理书桌」。");
            else b.setItems(titles,(d,k)->safe(new FrostDialog.Builder(a).setTitle("完成并移除？").setMessage(titles[k])
                .setNegativeButton("返回",null).setPositiveButton("完成",(x,i)->{
                    try{a.toast(Tasks.change(a,Phone.obj("action","remove","id",rows.getJSONObject(k).getString("id"))));}
                    catch(Exception e){a.toast(Hub.error(e));}
                })));
            safe(b);
        }catch(Exception e){a.toast(Hub.error(e));}
    }
    static void skills(Dashboard a){
        try{
            JSONArray rows=Memo.load(a,Routines.DB);String[] names=new String[rows.length()];
            for(int j=0;j<names.length;j++)names[j]=rows.getJSONObject(j).getString("name")+" · "+rows.getJSONObject(j).getString("job");
            FrostDialog.Builder b=new FrostDialog.Builder(a).setTitle("本机技能").setSymbol(Glass.TOOLS).setNegativeButton("返回",null)
                .setPositiveButton("新建",(d,w)->newSkill(a,rows));
            if(names.length==0)b.setMessage("选择动作组合成技能，如「早报」。在首页说「运行技能早报」或「每天早上八点执行技能早报」。定时版本仅输出非隐私信息。");
            else b.setItems(names,(d,k)->safe(new FrostDialog.Builder(a).setTitle(names[k]).setMessage("定时任务保存创建时的动作。删除技能后，请在待办里单独移除已有的定时任务。")
                .setPositiveButton("运行",(y,j)->{if(a.active())Hub.live.handle("执行技能"+rows.optJSONObject(k).optString("name"),false);})
                .setNegativeButton("关闭",null).setNeutralButton("删除",(y,j)->{
                    try{rows.remove(k);Memo.store(a,Routines.DB,rows);a.toast("已移除技能");}catch(Exception e){a.toast(Hub.error(e));}
                })));
            safe(b);
        }catch(Exception e){a.toast(Hub.error(e));}
    }
    static void newSkill(Dashboard a,JSONArray rows){
        EditText t=new EditText(a);t.setHint("技能名，例如 早报");t.setSaveEnabled(false);
        boolean[] checked=new boolean[Routines.ITEMS.length];
        FrostDialog d=safe(new FrostDialog.Builder(a).setTitle("选择要执行的动作").setSymbol(Glass.TASK).setView(t)
            .setMultiChoiceItems(Routines.ITEMS,checked,(x,k,c)->checked[k]=c).setPositiveButton("保存",null).setNegativeButton("返回",null));
        d.getButton(-1).setOnClickListener(v->{
            try{
                String n=Router.normalize(t.getText().toString());StringJoiner job=new StringJoiner("、");
                for(int i=0;i<checked.length;i++)if(checked[i])job.add(Routines.ITEMS[i]);
                if(n.isEmpty()||n.length()>16||job.length()==0){a.toast("请填写短名称并选择动作");return;}
                for(int k=0;k<rows.length();k++)if(rows.getJSONObject(k).getString("name").equals(n)){a.toast("名称已存在");return;}
                rows.put(Phone.obj("name",n,"job",job.toString()));Memo.store(a,Routines.DB,rows);d.dismiss();a.toast("可说「运行技能"+n+"」");
            }catch(Exception e){a.toast(Hub.error(e));}
        });
    }
}
