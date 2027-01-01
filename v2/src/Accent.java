package io.github.ling.echocheck;

import android.content.*;
import android.icu.text.Transliterator;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.*;
import static io.github.ling.echocheck.Run.*;

/** Isolate the larger recognizer on one worker. Neither raw nor recognized speech is logged. */
final class Accent {
    static final String ON="localAccent",TERMS="personalTerms";
    private static final ScheduledThreadPoolExecutor worker=new ScheduledThreadPoolExecutor(1);
    private static OfflineRecognizer model;
    private static ScheduledFuture<?> unload;
    private static long retryAfter;
    private static final Map<Character,String> syllables=new HashMap<>();
    private static Transliterator han;
    static boolean enabled(Context c){return Restore.pref(c).getBoolean(ON,false)&&PackManager.ready(c);}
    static synchronized String syllable(char letter){
        if(letter<0x4e00||letter>0x9fa5)return "";
        if(han==null)han=Transliterator.getInstance("Han-Latin");
        return syllables.computeIfAbsent(letter,key->Normalizer.normalize(han.transliterate(String.valueOf(key)),
            Normalizer.Form.NFD).toLowerCase(Locale.ROOT).replaceAll("[^a-z]",""));
    }
    static String vocab(Context c,String input){
        String terms=Restore.pref(c).getString(TERMS,"");
        try{return SpeechReview.terms(input,terms,Accent::syllable);}catch(RuntimeException e){return input;}
    }
    private static void release(){
        if(unload!=null)unload.cancel(false);
        if(model!=null){model.release();model=null;note("ACCENT_RELEASE","");}
    }
    static void stop(){worker.execute(Accent::release);}
    private static void ensure(Context c){
        if(!enabled(c)||now()<retryAfter)return;
        if(model==null){
            long start=now();
            try{
                String folder=PackManager.dir(c).getAbsolutePath()+"/";
                OfflineRecognizerConfig cfg=new OfflineRecognizerConfig();
                OfflineFunAsrNanoModelConfig opt=cfg.getModelConfig().getFunasrNano();
                opt.setEncoderAdaptor(folder+"encoder_adaptor.int8.onnx");
                opt.setLlm(folder+"llm.int8.onnx");
                opt.setEmbedding(folder+"embedding.int8.onnx");
                opt.setTokenizer(folder+"Qwen3-0.6B");opt.setMaxNewTokens(120);
                cfg.getModelConfig().setTokens("");cfg.getModelConfig().setNumThreads(4);
                model=new OfflineRecognizer(null,cfg);
                note("ACCENT_READY_"+(now()-start),"已加载本地口音识别");
            }catch(Throwable e){
                retryAfter=now()+60000;note("ACCENT_UNAVAILABLE","口音引擎暂不可用，使用轻量识别");return;
            }
        }
        if(unload!=null)unload.cancel(false);
        unload=worker.schedule(Accent::release,2,TimeUnit.MINUTES);
    }
    static void warm(Context c){
        Context app=c.getApplicationContext();
        if(enabled(app))worker.execute(()->ensure(app));
    }
    static String decode(Context c,float[] samples,int size,boolean test){
        if(!enabled(c))return "";
        Context app=c.getApplicationContext();
        float[] buf=Arrays.copyOf(samples,size);
        long begin=now();
        Future<String> job=worker.submit(()->{
            OfflineStream stream=null;
            try{
                ensure(app);if(model==null||!enabled(app)||now()-begin>(test?18000:5000))return "";
                stream=model.createStream();
                stream.acceptWaveform(buf,16000);model.decode(stream);
                String t=model.getResult(stream).getText().trim().replaceAll("<\\|[^>]*\\|>","")
                    .replaceFirst("^语音转写[：:]","").replaceAll("^[，。！？,!?、 ]+|[，。！？,!?、 ]+$","").trim();
                if(t.isEmpty()||t.length()>Math.max(16,size/800+5)||t.matches(".*(.{2,6})\\1{4,}.*"))return "";
                note((test?"ACCENT_SAMPLE_":"ACCENT_DECODE_")+(now()-begin),"");
                return t;
            }catch(Throwable e){note("ACCENT_ERROR","口音复核暂未完成");return "";}
            finally{Arrays.fill(buf,0f);if(stream!=null)stream.release();}
        });
        try{return job.get(test?22:6,TimeUnit.SECONDS);}
        catch(Exception e){job.cancel(false);note("ACCENT_TIMEOUT","口音复核超时，保留轻量结果");return "";}
    }
    static void check(Context c)throws Exception{
        if(!enabled(c))return;
        if(!Fish.hasBundle(c)){
            if(!worker.submit(()->{ensure(c);return model!=null;}).get(22,TimeUnit.SECONDS))
                throw new Phone.Problem("口音模型加载失败，请稍后重试。");
            note("CHECK_ACCENT_LOAD","口音模型已加载，通用版未附语音样本");return;
        }
        float[] clip=Fish.pcm(c.getAssets().open("fish/ref.pcm"));
        float[] mono=new float[clip.length*2/3];
        for(int i=0;i<mono.length;i++)mono[i]=(clip[i*3/2]+clip[Math.min(clip.length-1,i*3/2+1)])*.5f;
        String out=Router.normalize(decode(c,mono,mono.length,true));
        if(!out.contains("数字生命")&&!out.contains("选择空间"))throw new Phone.Problem("离线口音模型未通过样本复核，请稍后重试。");
        note("CHECK_ACCENT","口音模型已识别本机参考语音");
    }
}
