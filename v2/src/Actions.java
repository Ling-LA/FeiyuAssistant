package io.github.ling.echocheck;

import android.content.*;
import android.provider.*;
import android.media.*;
import android.view.KeyEvent;
import android.os.*;
import android.net.Uri;
import java.util.*;
import java.util.regex.*;

final class Actions {
    static final Map<String,String> screens=new LinkedHashMap<>();
    static {
        screens.put("蓝牙设置",Settings.ACTION_BLUETOOTH_SETTINGS);
        screens.put("无线网络设置",Settings.ACTION_WIFI_SETTINGS);
        screens.put("wifi设置",Settings.ACTION_WIFI_SETTINGS);
        screens.put("亮度设置",Settings.ACTION_DISPLAY_SETTINGS);
        screens.put("显示设置",Settings.ACTION_DISPLAY_SETTINGS);
        screens.put("声音设置",Settings.ACTION_SOUND_SETTINGS);
        screens.put("音量设置",Settings.ACTION_SOUND_SETTINGS);
        screens.put("通知设置","android.settings.NOTIFICATION_SETTINGS");
        screens.put("省电设置",Settings.ACTION_BATTERY_SAVER_SETTINGS);
        screens.put("定位设置",Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        screens.put("飞行模式设置",Settings.ACTION_AIRPLANE_MODE_SETTINGS);
        screens.put("应用管理",Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS);
        screens.put("无障碍设置",Settings.ACTION_ACCESSIBILITY_SETTINGS);
        screens.put("设置",Settings.ACTION_SETTINGS);
        screens.put("系统设置",Settings.ACTION_SETTINGS);
        screens.put("闹钟",AlarmClock.ACTION_SHOW_ALARMS);
    }
    static boolean handle(Hub h,String q,String n,boolean voice){
        if(n.matches("(打开|进入|查看)?(电量|电池电量|手机电量|还剩多少电|手机还剩多少电|电量还有多少|手机还有多少电|剩余电量|现在电量|电量还剩多少)(是多少|有多少|多少|还有多少|啊|了)?")){
            h.work("BATTERY",()->{
                BatteryManager b=h.getSystemService(BatteryManager.class);int p=b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                if(p<0||p>100)throw new Phone.Problem("电量暂时无法读取。");
                return "电量百分之"+p+(b.isCharging()?"，正在充电。":"。");
            },voice);return true;
        }
        String target=n.replaceFirst("^(打开|进入|调出|查看)","");
        if(screens.containsKey(target)){
            h.work("SETTING",()->h.phone.launch(new Intent(screens.get(target))),voice);return true;
        }
        if(n.matches("(开启|关闭|打开|关掉|切换)(wifi|无线网络|蓝牙|飞行模式|定位)")){
            String k=n.replaceFirst("^(开启|关闭|打开|关掉|切换)","")+"设置";
            h.work("NETWORK",()->{h.phone.launch(new Intent(screens.get(k)));return "请在系统设置中确认开关。";},voice);return true;
        }
        if(n.matches("(调节|调整|设置)(屏幕)?亮度")){
            h.work("DISPLAY",()->h.phone.launch(new Intent(Settings.ACTION_DISPLAY_SETTINGS)),voice);return true;
        }
        int sec=IntentWords.timer(n);
        if(sec>0){
            h.work("TIMER",()->{h.phone.launch(new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH,sec).putExtra(AlarmClock.EXTRA_SKIP_UI,false));return "请核对系统计时器。";},voice);return true;
        }
        int[] alarm=IntentWords.alarm(n);
        if(alarm!=null){
            h.work("ALARM",()->{h.phone.launch(new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR,alarm[0])
                .putExtra(AlarmClock.EXTRA_MINUTES,alarm[1]).putExtra(AlarmClock.EXTRA_SKIP_UI,false));return "请核对系统闹钟。";},voice);return true;
        }
        if(n.matches("暂停播放|暂停音乐|继续播放|播放音乐|继续音乐|上一首|下一首|下一曲|上一曲|切歌")){
            int code=n.startsWith("暂停")?KeyEvent.KEYCODE_MEDIA_PAUSE:n.startsWith("上")?KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                n.startsWith("下")||n.equals("切歌")?KeyEvent.KEYCODE_MEDIA_NEXT:KeyEvent.KEYCODE_MEDIA_PLAY;
            h.work("PLAYBACK",()->{
                AudioManager a=h.getSystemService(AudioManager.class);
                a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
                return "已发送播放控制。";
            },false);return true;
        }
        if(n.matches("调高媒体音量|调低媒体音量|媒体音量加一格|媒体音量减一格|调大音量|调小音量|音量大一点|音量小一点")){
            int dir=n.matches(".*(调高|调大|加一格|大一点).*")?AudioManager.ADJUST_RAISE:AudioManager.ADJUST_LOWER;
            h.work("VOLUME",()->{
                h.getSystemService(AudioManager.class).adjustStreamVolume(AudioManager.STREAM_MUSIC,dir,AudioManager.FLAG_SHOW_UI);
                return "已请求调整媒体音量。";},false);return true;
        }
        if(n.matches("拍照提问|拍照识别|拍照问答|拍照问肥鱼助手|拍照问肥鱼|拍照问回声|看一下相册图片|相册提问|图片提问|选择图片")){
            h.clear();SelectBox.photo(h,n.startsWith("拍照"));return true;
        }
        if(n.matches("返回桌面|回到桌面|回桌面|回到主屏幕")){
            h.work("HOME",()->h.phone.launch(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)),false);return true;
        }
        Matcher m=Pattern.compile("^(?:请|帮我|请帮我)?(?:记一下|记住|记下来|帮我记|记一笔)[，,。 ：:、]*(.+)$").matcher(q.trim());
        if(m.matches()){String t=m.group(1);h.work("MEMO_SAVE",()->Memo.remember(h,t),voice);return true;}
        if(n.matches("(最近|查看|查询|看看|我的|查看我的|我最近)?(记事|本机记事|记了什么|记住了什么|你记住了什么)")){
            h.work("MEMO_READ",()->Memo.find(h,""),voice);return true;
        }
        if(n.matches("(查找|搜索|查询)记事.+")){
            h.work("MEMO_FIND",()->Memo.find(h,n.substring(4)),voice);return true;
        }
        if(n.matches("导航到.{2,50}|带我去.{2,50}")){
            h.work("MAP",()->h.phone.launch(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q="+Uri.encode(n.substring(3))))),false);return true;
        }
        return false;
    }
}
