package io.github.ling.echocheck;

import android.content.*;
import android.os.*;
import android.provider.*;
import android.net.Uri;
import android.media.AudioManager;
import android.hardware.camera2.*;
import java.util.*;
import java.util.regex.*;
import static io.github.ling.echocheck.Run.*;

final class Extras {
    static boolean handle(Hub h,String q,String n,boolean voice){
        if(n.matches("(查看|检查|查询)?(本机引擎|任务助手|dshgo|dsh|任务引擎)(的)?(运行|连接)?状态|本机引擎在线吗|任务助手在线吗")){
            h.work("ENGINE_CHECK",()->Engine.describe(h),voice);return true;
        }
        if(n.startsWith("交给任务助手")||n.startsWith("交给dsh")||n.startsWith("复杂任务"))return false;
        if(n.matches("朗读下一段|继续朗读|再读一段|停止朗读|暂停朗读")){h.readMore(n.contains("停止")||n.contains("暂停"));return true;}
        String type=Documents.request(n);
        if(type!=null){
            h.chat=false;h.panel.hide();
            h.work("FILE_QA",()->h.phone.launch(new Intent(h,Finder.class).putExtra("files",true).putExtra("query",type).putExtra("question",q)),false);
            return true;
        }
        if(n.matches("(这页|这个页面|当前页面|屏幕)?(收藏一下|记下来|保存到记事|存入记事)|(?:把)?(这页|这个页面|当前页面|屏幕)(记下来|存起来|记一下|收藏)|收藏当前页面|记住这一页|朗读屏幕|朗读当前页面|翻译当前页面|翻译屏幕")){
            h.captureText=n.startsWith("朗读")?"read":n.startsWith("翻译")?"translate":"save";
            h.currentScreen(q);return true;
        }
        if(n.matches("查看任务进度|查看任务结果|查看任务回执")){
            h.work("RESULT",()->TaskBridge.state+"\n"+TaskBridge.report,voice);return true;
        }
        if(n.matches("停止等待任务|停止任务回传|取消等待任务|取消后台任务|停止后台任务|取消本机任务|取消当前任务")){
            TaskBridge.cancel();h.work("CANCEL_WAIT",()->TaskBridge.state,voice);return true;
        }
        if(Routines.handle(h,n,voice))return true;
        if(n.matches("(?:查一下|查查|查询|看看|请问|查看)?[\\p{IsHan}a-z]{0,12}(?:天气|气温|会不会下雨|会下雨|下雨|有没有雨)(?:预报|怎么样|如何|是多少|多少度|怎样|多少|好吗|呢|吗|啊|情况|好不好)?")){
            if(!Restore.pref(h).getBoolean("weather_allowed",false)){
                h.work("WEATHER_APP",()->{
                    try{h.phone.apps("open","天气",false);return "已请求打开系统天气。要直接回答，请在工具里开启天气查询。";}
                    catch(Exception ignored){return "请在工具里开启城市天气查询。";}
                },voice);return true;
            }
            h.work("WEATHER",()->Weather.manual(h,n),voice);return true;
        }
        Matcher light=Pattern.compile("^(打开|开启|关掉|关闭|开|关)(手电筒|闪光灯)$").matcher(n);
        if(light.matches()){
            boolean on=!light.group(1).startsWith("关");
            if(h.checkSelfPermission(android.Manifest.permission.CAMERA)!=0){
                h.panel.hide();Handoff.begin(h,on?"torchOn":"torchOff","","");return true;
            }
            h.work("TORCH",()->torch(h,on),voice);return true;
        }
        Matcher level=Pattern.compile("^(?:把|将)?(屏幕亮度|亮度|媒体音量|音量)(?:设为|调到|调成|调至|设置为|调整到|设置)?(?:百分之)?([零〇一二两三四五六七八九十百0-9]+)%?$").matcher(n);
        if(level.matches()){
            int amount=IntentWords.number(level.group(2));
            h.work("LEVEL",()->{
                if(amount<0||amount>100)return "请说 0 至 100 的百分比。";
                if(level.group(1).contains("亮度")){
                    if(!Settings.System.canWrite(h)){
                        h.phone.launch(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+h.getPackageName())));
                        return "请允许修改系统设置后重试，当前亮度未改变。";
                    }
                    if(amount<3)return "为确保看得清，请使用至少百分之三的亮度。";
                    int raw=Math.round(255*amount/100f);
                    ContentResolver cr=h.getContentResolver();
                    if(Settings.System.getInt(cr,Settings.System.SCREEN_BRIGHTNESS_MODE,0)==1)return "正使用自动亮度。请先手动关闭自动亮度，再指定固定亮度。";
                    boolean ok=Settings.System.putInt(cr,Settings.System.SCREEN_BRIGHTNESS,raw);
                    return ok&&Settings.System.getInt(cr,Settings.System.SCREEN_BRIGHTNESS,-1)==raw?"系统亮度设置已调到百分之"+amount:"系统未确认亮度变化。";
                }
                AudioManager a=h.getSystemService(AudioManager.class);int k=AudioManager.STREAM_MUSIC;
                int steps=Math.round(a.getStreamMaxVolume(k)*amount/100f);
                if(steps>a.getStreamVolume(k)&&amount>70){h.phone.launch(new Intent(Settings.ACTION_SOUND_SETTINGS));return "较高音量请在设置中确认。";}
                a.setStreamVolume(k,steps,AudioManager.FLAG_SHOW_UI);
                return "当前媒体音量为 "+a.getStreamVolume(k)+" / "+a.getStreamMaxVolume(k);
            },false);return true;
        }
        Matcher call=Pattern.compile("^(?:打电话给|拨打|呼叫|给)(.+?)(?:打电话|拨电话)$|^(?:打电话给|拨打|呼叫)(.+)$").matcher(n);
        Matcher sms=Pattern.compile("^(?:发短信给|给)([^，,:： ]{1,26}?)(?:发送短信|发短信|发一条短信|发个短信|[，,:： ])+[，,:： ]*(.*)$").matcher(q.replaceFirst("^(请帮我|请|帮我)",""));
        if(call.matches()||sms.matches()){
            boolean text=sms.matches();
            String name=text?sms.group(1):call.group(1)==null?call.group(2):call.group(1);
            h.chat=false;h.panel.hide();Handoff.begin(h,text?"sms":"dial",name,text?sms.group(2):"");return true;
        }
        Matcher media=Pattern.compile("^(?:播放歌曲|播放音乐|播放|听一首|来一首|我想听)(.{1,50})$").matcher(n);
        if(media.matches()&&!n.matches(".*(上一首|下一首|视频|音乐$|录音|暂停|继续).*")){
            String wanted=media.group(1);
            h.work("PLAY_QUERY",()->{h.phone.launch(new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(android.app.SearchManager.QUERY,wanted));return "已交给音乐应用，是否播放以播放器为准。";},false);return true;
        }
        if(n.matches("编辑照片|编辑图片|修图|调整图片|照片编辑")){
            h.panel.hide();SelectBox.photo(h, false);return true;
        }
        if(n.matches("打开扫码|打开扫一扫|扫一扫|打开扫描")){
            h.work("SCAN",()->h.phone.launch(h.getPackageManager().getLaunchIntentForPackage("com.xiaomi.scanner")),false);return true;
        }
        if(n.matches("拍视频|打开录像|打开录像模式|打开视频拍摄|打开拍照模式|打开相机")){
            h.work("CAMERA",()->h.phone.launch(new Intent(n.contains("录像")||n.contains("视频")?MediaStore.INTENT_ACTION_VIDEO_CAMERA:MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),false);return true;
        }
        if(n.matches("打开蓝牙|开启蓝牙|开蓝牙")){
            h.panel.hide();Handoff.begin(h,"bluetooth","","");return true;
        }
        if(n.matches("(打开|开启|关闭|关掉|切换)(wifi|无线网络)")){
            h.work("WIFI",()->{h.phone.launch(new Intent(Settings.Panel.ACTION_WIFI));return "请在系统面板核对无线网络开关。";},voice);return true;
        }
        if(HomeExtra.handle(h,n,voice))return true;
        return false;
    }
    static String torch(Context c,boolean on)throws Exception{
        CameraManager m=c.getSystemService(CameraManager.class);
        for(String id:m.getCameraIdList()){
            CameraCharacteristics info=m.getCameraCharacteristics(id);
            if(Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))&&Objects.equals(info.get(CameraCharacteristics.LENS_FACING),CameraCharacteristics.LENS_FACING_BACK)){
                m.setTorchMode(id,on);return on?"已打开手电筒。":"已关闭手电筒。";
            }
        }
        throw new Phone.Problem("没有找到可用的后置闪光灯。");
    }
}
