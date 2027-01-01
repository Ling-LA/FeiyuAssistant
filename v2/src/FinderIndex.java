package io.github.ling.echocheck;

import android.content.*;
import android.content.pm.*;
import android.icu.text.Transliterator;
import android.os.*;
import android.provider.Settings;
import java.util.*;
import java.util.concurrent.*;
import java.text.Normalizer;
import static io.github.ling.echocheck.Run.*;

/** Memory-only index. No telemetry, web suggestions, or query history. */
final class FinderIndex {
    static final int APP=0,SETTING=1,COMMAND=2;
    static final class Item {
        final String name,n,py,initials,action,aliases;
        final int kind;
        final ComponentName app;
        Item(String s,int k,String value,String tags,ComponentName a,Transliterator latin){
            name=s;n=norm(s);kind=k;app=a;action=value;
            String converted=Normalizer.normalize(latin.transliterate(s),Normalizer.Form.NFD).replaceAll("\\p{M}","");
            py=norm(converted);StringBuilder abbr=new StringBuilder();
            for(String word:converted.split("[^A-Za-z0-9]+"))if(!word.isEmpty())abbr.append(word.charAt(0));
            initials=norm(abbr.toString());aliases=norm(tags);
        }
        int score(String q){
            if(q.equals(n))return 0;
            if(q.equals(py))return 1;
            if(n.startsWith(q))return 2;
            if(py.startsWith(q))return 3;
            if(initials.equals(q))return 4;
            if(initials.startsWith(q))return 5;
            if(n.contains(q))return 6;
            if(aliases.contains(q))return 7;
            if(q.length()>=2&&py.contains(q))return 8;
            if(q.length()>=3&&initials.contains(q))return 9;
            if(q.length()>=4&&q.length()<28&&near(py,q))return 10;
            return 99;
        }
    }
    static String norm(String text){return Normalizer.normalize(text,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
    static boolean near(String a,String b){
        if(Math.abs(a.length()-b.length())>1)return false;
        int i=0,j=0,errors=0;while(i<a.length()&&j<b.length()){
            if(a.charAt(i)==b.charAt(j)){i++;j++;continue;}
            if(++errors>1)return false;
            if(a.length()>=b.length())i++;if(a.length()<=b.length())j++;
        }
        return errors+a.length()-i+b.length()-j<=1;
    }
    static volatile List<Item> entries=Collections.emptyList();
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static volatile long indexed;
    static void load(Context c,Runnable then){
        Context ctx=c.getApplicationContext();
        worker.execute(()->{
            if(entries.isEmpty()||now()-indexed>60000)try{
                long t=now();List<Item> result=new ArrayList<>();
                Transliterator py=Transliterator.getInstance("Han-Latin");
                String[][] data={
                    {"无线网络",Settings.ACTION_WIFI_SETTINGS,"wifi wlan 无线局域网 wi-fi"},
                    {"蓝牙",Settings.ACTION_BLUETOOTH_SETTINGS,"bluetooth"},
                    {"显示与亮度",Settings.ACTION_DISPLAY_SETTINGS,"屏幕 深色 护眼"},
                    {"声音与振动",Settings.ACTION_SOUND_SETTINGS,"音量 铃声 静音 震动"},
                    {"应用管理",Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,"软件 卸载"},
                    {"默认数字助理",Settings.ACTION_VOICE_INPUT_SETTINGS,"语音助手 小爱"},
                    {"无障碍",Settings.ACTION_ACCESSIBILITY_SETTINGS,"辅助功能"},
                    {"通知管理","android.settings.NOTIFICATION_SETTINGS","消息"},
                    {"电池与省电",Settings.ACTION_BATTERY_SAVER_SETTINGS,"节电 续航"},
                    {"存储空间",Settings.ACTION_INTERNAL_STORAGE_SETTINGS,"内存"},
                    {"日期与时间",Settings.ACTION_DATE_SETTINGS,"时区"},
                    {"定位服务",Settings.ACTION_LOCATION_SOURCE_SETTINGS,"位置 gps"},
                    {"系统设置",Settings.ACTION_SETTINGS,"设置"}
                };
                for(String[] row:data)result.add(new Item(row[0],SETTING,row[1],row[2],null,py));
                String[][] commands={{"现在几点","报时 时间"},{"今天的日程","日历 行程 安排"},{"明天的日程","明日安排"},{"打开米家","家居"},{"查询米家设备","智能家居"},{"查询米家版本","应用信息"},{"唤醒肥鱼","助手 语音 唤醒肥鱼助手 唤醒回声"},{"拍照提问","相机"},{"相册提问","图片"},{"查看电量","电池"},{"最近记事","笔记"},{"开启连续对话","陪伴模式"},{"打开闹钟","时钟"}};
                for(String[] row:commands)result.add(new Item(row[0],COMMAND,row[0],row[1],null,py));
                LinkedHashMap<String,String> apps=new LinkedHashMap<>();
                try{
                    for(LauncherActivityInfo ai:ctx.getSystemService(LauncherApps.class).getActivityList(null,android.os.Process.myUserHandle()))
                        apps.put(ai.getComponentName().flattenToString(),ai.getLabel().toString());
                }catch(Exception ignored){}
                try{
                    PackageManager pm=ctx.getPackageManager();
                    for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
                        String id=new ComponentName(r.activityInfo.packageName,r.activityInfo.name).flattenToString();
                        if(!apps.containsKey(id))apps.put(id,r.loadLabel(pm).toString());
                    }
                }catch(Exception ignored){}
                for(Map.Entry<String,String> app:apps.entrySet())try{
                    ComponentName cn=ComponentName.unflattenFromString(app.getKey());String pkg=cn.getPackageName();
                    String synonym=pkg.equals("com.xiaomi.smarthome")?"mijia mihome 米家 智能家居":pkg.equals("com.tencent.mm")?"微信 weixin wechat":pkg.equals("com.eg.android.AlipayGphone")?"支付宝 alipay zfb":pkg.equals(DshLink.PACKAGE)?"任务助手 dshgo":pkg.equals(ctx.getPackageName())?"肥鱼 肥鱼助手 feiyu fyzs 回声助手 echo hszs":"";
                    result.add(new Item(app.getValue(),APP,pkg,synonym,cn,py));
                }catch(Exception ignored){}
                entries=Collections.unmodifiableList(result);indexed=now();note("INDEX_"+apps.size()+"_MS_"+(now()-t),"");
            }catch(Exception e){note("INDEX_UNAVAILABLE","搜索索引暂不可用");}
            if(then!=null)ui.post(then);
        });
    }
    static List<Item> find(String q){
        String k=norm(q);List<Item> all=entries;
        if(k.isEmpty()||k.length()>50)return Collections.emptyList();
        List<Item> found=new ArrayList<>();IdentityHashMap<Item,Integer> scores=new IdentityHashMap<>();
        for(Item a:all){int score=a.score(k);if(score<99){scores.put(a,score*1000+a.kind*100+Math.min(99,a.n.length()));found.add(a);}}
        found.sort(Comparator.comparingInt(scores::get));
        return found.subList(0,Math.min(24,found.size()));
    }
}
