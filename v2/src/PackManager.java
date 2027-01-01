package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static io.github.ling.echocheck.Run.*;

/** No manifest receiver, job or wake action starts a transfer. Only the confirmation button can. */
final class PackManager {
    static final ExecutorService downloads=Executors.newSingleThreadExecutor();
    static volatile boolean running,pause,removing;
    static volatile String error="";
    static volatile int step;
    static volatile long bytes;
    static File root(Context c){return new File(c.getNoBackupFilesDir(),"accent-20251230");}
    static File archive(Context c){return new File(root(c),"model.tar.bz2.part");}
    static File dir(Context c){return new File(root(c),"ready");}
    static boolean ready(Context c){return PackArchive.complete(dir(c));}
    static boolean partial(Context c){return archive(c).exists()||new File(root(c),"extract").exists();}
    static void progress(int stage,long amount)throws IOException{
        if(pause)throw new InterruptedIOException();
        step=stage;bytes=amount;
    }
    static synchronized void start(Context context){
        Context c=context.getApplicationContext();
        if(running||ready(c))return;
        running=true;pause=removing=false;error="";step=0;bytes=archive(c).length();
        downloads.execute(()->{
            File zip=archive(c);
            try{
                if(!root(c).isDirectory()&&!root(c).mkdirs())throw new IOException();
                PackArchive.remove(new File(root(c),"extract"));
                if(root(c).getUsableSpace()<PackArchive.SIZE+PackArchive.INSTALLED+120000000L-zip.length()){
                    error="可用空间不足，请预留约 2 GB";return;
                }
                int attempts=0;
                while(true){
                    try{
                        PackArchive.fetch(zip,PackArchive.LINKS[attempts],PackManager::progress);
                        PackArchive.install(zip,dir(c),PackManager::progress);
                        break;
                    }catch(Exception e){
                        if(pause)throw e;
                        if(e instanceof PackArchive.Invalid){
                            PackArchive.erase(zip);
                            if(step==2)throw e;
                        }else if(step!=0)throw e;
                        if(++attempts>=PackArchive.LINKS.length)throw e;
                    }
                }
                Restore.pref(c).edit().putBoolean(Accent.ON,true).apply();
                if(!zip.delete())note("PACK_CACHE","可在删除口音模型时清理压缩包");
                note("ACCENT_INSTALLED","地方口音包已安装并启用");
            }catch(Exception ex){
                if(pause)error="已暂停";
                else if(ex instanceof PackArchive.Invalid)error="文件校验失败，请重新下载";
                else error=step==2?"解压未完成，请检查空间后重试":"连接中断，请检查网络后继续";
            }finally{
                try{PackArchive.remove(new File(root(c),"extract"));}catch(Exception ignored){}
                running=false;
            }
        });
    }
    static synchronized void remove(Context context){
        if(running)return;
        Context c=context.getApplicationContext();
        running=removing=true;error="";
        Restore.pref(c).edit().putBoolean(Accent.ON,false).apply();
        Accent.stop();
        downloads.execute(()->{
            try{
                PackArchive.remove(dir(c));PackArchive.remove(new File(root(c),"extract"));PackArchive.erase(archive(c));
                note("ACCENT_REMOVED","已清理可选口音包");
            }catch(Exception ex){error="删除未完成，请重试";}
            finally{removing=false;running=false;}
        });
    }
    static final class Controls {
        final Dashboard a;
        final Button get,delete;
        final CheckBox enabled;
        final TextView line;
        final ProgressBar progress;
        Controls(Dashboard a,LinearLayout p){
            this.a=a;
            LinearLayout info=a.horizontal(p,2);
            info.setMinimumHeight(a.px(50));
            line=a.inline(info,"",14,a.GRAY,1);line.setPadding(0,0,a.px(5),0);

            progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
            progress.setMax(1000);a.add(p,progress,5);
            enabled=a.option(p,"地方口音增强",Accent.enabled(a));
            enabled.setOnCheckedChangeListener((button,on)->{
                if(running||!ready(a)||Accent.enabled(a)==on)return;
                Restore.pref(a).edit().putBoolean(Accent.ON,on).apply();if(!on)Accent.stop();
            });
            get=a.action("下载",a.PALE,a.TEAL,v->{
                if(running){if(!removing)pause=true;return;}
                if(ready(a))return;
                new FrostDialog.Builder(a).setTitle("下载并启用地方口音增强？").setSymbol(Glass.DOWNLOAD)
                    .setMessage("FunASR Nano · 约 842 MB，安装后约 1.01 GB。解压时请预留约 2 GB。\n\n从 ModelScope 或 GitHub 下载。建议连接 Wi-Fi，移动网络会消耗流量。识别在本机完成，可随时暂停或删除。")
                    .setNegativeButton("取消",null).setPositiveButton("下载并启用",(d,i)->{start(a);refresh();}).show();
            });
            get.setTextSize(14);a.pad(get,12,6,6);
            get.setCompoundDrawables(a.g.icon(Glass.DOWNLOAD,a.TEAL,17),null,null,null);
            get.setCompoundDrawablePadding(a.px(4));info.addView(get,new LinearLayout.LayoutParams(-2,-2));
            delete=a.btn(p,"删除口音模型",a.BG,a.RED,v->{
                if(running)return;
                new FrostDialog.Builder(a).setTitle(ready(a)?"删除口音模型？":"清理未完成的下载？")
                    .setMessage("保留基础语音识别、个人词表、唤醒词和音色。")
                    .setNegativeButton("取消",null).setPositiveButton("删除",(d,i)->{remove(a);refresh();}).show();
            });
            refresh();
        }
        void refresh(){
            boolean busy=running,ok=!busy&&ready(a),part=!busy&&partial(a);
            enabled.setVisibility(ok?View.VISIBLE:View.GONE);
            if(ok)enabled.setChecked(Accent.enabled(a));
            get.setVisibility(ok||removing?View.GONE:View.VISIBLE);
            delete.setVisibility(!busy&&(ok||part)?View.VISIBLE:View.GONE);
            a.set(delete,ok?"删除口音模型":"清理已下载文件");
            int phase=step;long b=bytes;
            progress.setVisibility(busy&&!removing?View.VISIBLE:View.GONE);
            String label;
            if(busy){
                long total=phase==2?PackArchive.INSTALLED:PackArchive.SIZE;
                int value=(int)Math.min(1000,b*1000/total);progress.setProgress(value);
                label=removing?"正在清理":pause?"正在暂停…":new String[]{"正在下载","校验文件","安装模型"}[phase]+" · "+value/10+"%";
                a.set(get,"暂停");get.setContentDescription("暂停下载");get.setEnabled(!pause);
            }else{
                get.setEnabled(true);
                label=ok?"口音模型 · 已安装 1.01 GB":"口音模型 · 842 MB";
                if(!error.isEmpty())label+="\n"+error;
                if(part&&!ok)label+=" · 已下载 "+archive(a).length()/1000000+" MB";
                a.set(get,part?"继续":"下载");get.setContentDescription(part?"继续安装":"下载口音模型");
            }
            a.set(line,label);
        }
    }
}
