package io.github.ling.echocheck;

import android.content.*;
import android.media.*;
import android.os.*;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import static io.github.ling.echocheck.Run.*;

/** Single-owner native engine, independently cancellable playback, no network. */
final class Fish {
    static final String DEFAULT="fish",PERSONAL="local",SYSTEM="system";
    static final int RATE=24000;
    static final String REF="我认为数字生命还应该拥有一定的选择空间。";
    private static volatile Boolean bundled;
    static boolean hasBundle(Context c){
        Boolean ready=bundled;
        if(ready==null){
            try(InputStream ref=c.getAssets().open("fish/ref.pcm");InputStream wake=c.getAssets().open("fish/wake.pcm")){
                ready=ref.read()>=0&&wake.read()>=0;
            }catch(IOException ignored){ready=false;}
            bundled=ready;
        }
        return ready;
    }
    static String fallback(Context c){return hasBundle(c)?DEFAULT:SYSTEM;}
    static String selected(Context c){
        String choice=Restore.pref(c).getString("outputVoice",fallback(c));
        if(PERSONAL.equals(choice))return new File(c.getFilesDir(),"custom.pcm").isFile()?PERSONAL:fallback(c);
        if(SYSTEM.equals(choice))return SYSTEM;
        return fallback(c);
    }
    static boolean offline(Context c){return !SYSTEM.equals(selected(c));}
    static float speed(Context c){return Restore.pref(c).getInt("voiceRate",100)/100f;}
    static String label(Context c){String id=selected(c);return SYSTEM.equals(id)?"手机系统":PERSONAL.equals(id)?"我的音色":"大肥鱼";}
    final Hub h;
    final ExecutorService synthesis=Executors.newSingleThreadExecutor(),player=Executors.newSingleThreadExecutor();
    OfflineTts engine;
    volatile int serial;
    volatile String state="待命";
    volatile boolean closed;
    volatile AudioTrack track;
    Phrases phrases;
    String current;
    int count;
    volatile boolean played;
    long lastSpoken;
    int requestedGap;
    static int quietEdge(float[] x,boolean leading){
        int max=Math.min(x.length/2,24000);
        for(int i=0;i+240<=max;i+=240){
            float sum=0;for(int j=0;j<240;j++){
                float v=x[leading?i+j:x.length-i-j-1];sum+=v*v;
            }
            if(sum>.020f)return i/24;
        }
        return max/24;
    }
    static int after(String s){
        if(s.endsWith("\n"))return 395;
        if(s.matches(".*[？?！!]$"))return 300;
        if(s.matches(".*[。.;；]$"))return 255;
        if(s.matches(".*[，,、：:]$"))return 130;
        return 60;
    }
    long start;
    float[] reference;
    String referenceText;
    final Object guard=new Object();
    Fish(Hub hub){h=hub;}
    boolean active(int t){return !closed&&serial==t&&h.turn.playback();}
    static float[] pcm(InputStream source)throws Exception{
        byte[] bytes;
        try(InputStream s=source;ByteArrayOutputStream b=new ByteArrayOutputStream()){
            byte[] a=new byte[8192];int n;
            while((n=s.read(a))!=-1){b.write(a,0,n);if(b.size()>RATE*28)throw new IOException();}
            bytes=b.toByteArray();
        }
        ShortBuffer sb=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        float[] v=new float[sb.remaining()];for(int i=0;i<v.length;i++)v[i]=sb.get()/32768f;return v;
    }
    void init()throws Exception{
        if(engine!=null)return;
        state="正在准备离线模型";note("VOICE_LOAD","正在准备手机离线合成");
        File dir=new File(h.getFilesDir(),"zipvoice-1");
        File flag=new File(dir,".complete");
        if(!flag.isFile()){
            dir.mkdirs();
            try(ZipInputStream z=new ZipInputStream(h.getAssets().open("fish/voice.zip"))){
                byte[] b=new byte[65536];ZipEntry ent;
                while((ent=z.getNextEntry())!=null){
                    File out=new File(dir,ent.getName());
                    if(!out.getCanonicalPath().startsWith(dir.getCanonicalPath()+File.separator))throw new IOException();
                    if(ent.isDirectory()){out.mkdirs();continue;}
                    out.getParentFile().mkdirs();
                    try(OutputStream dst=new FileOutputStream(out)){int n;while((n=z.read(b))!=-1)dst.write(b,0,n);}
                }
            }
            if(!new File(dir,"decoder.int8.onnx").isFile())throw new IOException();flag.createNewFile();
        }
        String base=dir.getAbsolutePath()+"/";
        OfflineTtsConfig config=new OfflineTtsConfig();
        config.getModel().setNumThreads(3);config.getModel().setProvider("cpu");
        OfflineTtsZipVoiceModelConfig z=config.getModel().getZipvoice();
        z.setEncoder(base+"encoder.int8.onnx");z.setDecoder(base+"decoder.int8.onnx");
        z.setTokens(base+"tokens.txt");z.setLexicon(base+"lexicon.txt");
        z.setVocoder(base+"vocos_24khz.onnx");z.setDataDir(base+"espeak-ng-data");
        z.setFeatScale(.1f);z.setTShift(.5f);z.setTargetRms(.1f);z.setGuidanceScale(1);
        config.setMaxNumSentences(1);
        OfflineTts loaded=new OfflineTts(null,config);
        if(loaded.sampleRate()!=RATE){loaded.release();throw new IOException();}
        engine=loaded;state="离线合成就绪";note("VOICE_READY","离线音色已就绪");
    }
    void warm(){
        if(closed||!offline(h))return;
        synthesis.execute(()->{try{init();}catch(Throwable e){state="模型不可用";note("VOICE_LOAD_FAIL","离线模型不可用");}});
        prepareGreeting();
    }
    void stop(){
        serial++;phrases=null;current=null;count=0;
        synchronized(guard){AudioTrack t=track;if(t!=null)try{t.pause();t.flush();}catch(Exception ignored){}}
        if(!closed)state="待命";
    }
    void close(){
        stop();closed=true;
        synthesis.execute(()->{if(engine!=null)engine.release();engine=null;reference=null;});
        synthesis.shutdown();player.shutdown();
    }
    void play(float[] src,int t,float rate)throws Exception{
        if(!active(t)||src.length==0)return;
        AudioFormat fmt=new AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
        AudioTrack a=new AudioTrack.Builder().setAudioFormat(fmt).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setBufferSizeInBytes(Math.max(24000,AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT)*2))
            .setTransferMode(AudioTrack.MODE_STREAM).build();
        try{
            synchronized(guard){
                if(!active(t))return;track=a;
                if(Math.abs(rate-1)>.01)try{a.setPlaybackParams(new PlaybackParams().allowDefaults().setPitch(1).setSpeed(rate));}catch(Exception ignored){}
                a.play();
            }
            short[] b=new short[2400];int sent=0;long deadline=now()+5000+src.length*1800L/RATE;
            while(active(t)&&sent<src.length&&now()<deadline){
                int len=Math.min(src.length-sent,b.length);for(int i=0;i<len;i++)b[i]=(short)Math.max(-32767,Math.min(32767,Math.round(src[sent+i]*32767)));
                int r=a.write(b,0,len,AudioTrack.WRITE_NON_BLOCKING);
                if(r<0)throw new IOException();if(r==0)Thread.sleep(18);sent+=r;
            }
            while(active(t)&&a.getPlaybackHeadPosition()<sent&&now()<deadline)Thread.sleep(18);
            if(active(t)&&a.getPlaybackHeadPosition()<sent-240)throw new IOException();
        }finally{
            synchronized(guard){if(track==a)track=null;try{a.stop();}catch(Exception ignored){}a.release();}
        }
    }
    private final ConcurrentHashMap<String,float[]> replies=new ConcurrentHashMap<>();
    private volatile int generation;
    boolean prepared(String phrase){
        return !offline(h)||DEFAULT.equals(selected(h))&&phrase.equals("我在")||replies.containsKey(phrase);
    }
    void prepareGreeting(){
        int token=++generation;replies.clear();
        String voice=selected(h);
        if(closed||!offline(h)||!Restore.pref(h).getBoolean("spokenWake",true))return;
        List<String> names=WakeReplies.parse(Identity.replies(h));
        if(DEFAULT.equals(voice))names.remove("我在");
        prepareNext(names,voice,token,0);
    }
    private void prepareNext(List<String> names,String voice,int token,int i){
        if(i>=names.size()||closed||token!=generation)return;
        if(h.processing||h.speaking||h.greeting){
            ui.postDelayed(()->prepareNext(names,voice,token,i),650);return;
        }
        String reply=names.get(i);
        synthesis.execute(()->{
            try{
                if(closed||token!=generation)return;
                init();
                boolean own=PERSONAL.equals(voice);
                float[] ref=pcm(own?new FileInputStream(new File(h.getFilesDir(),"custom.pcm")):h.getAssets().open("fish/ref.pcm"));
                GenerationConfig opt=new GenerationConfig();
                opt.setReferenceAudio(ref);opt.setReferenceSampleRate(RATE);
                opt.setReferenceText(own?Restore.pref(h).getString("customText",""):REF);
                opt.setNumSteps(Restore.pref(h).getInt("quality",4));opt.setSpeed(speed(h));opt.setSilenceScale(.90f);
                GeneratedAudio a=engine.generateWithConfig(Phrases.numerals(reply)+(reply.matches(".*[。！？.!?]$")?"":"。"),opt);
                float[] wave=a.getSamples();
                if(a.getSampleRate()!=RATE||wave==null||wave.length<RATE/6||wave.length>RATE*6)throw new IOException();
                if(!closed&&token==generation){
                    replies.put(reply,wave);
                    note("REPLY_READY_"+i,"");
                }
            }catch(Throwable e){if(token==generation)note("IDENTITY_VOICE_FAIL","部分唤醒回应将使用系统语音");}
            finally{ui.postDelayed(()->prepareNext(names,voice,token,i+1),150);}
        });
    }
    void greeting(String id,String reply){
        if(!h.turn.greeting())return;
        stop();int t=serial;
        player.execute(()->{
            try{
                float[] wave=replies.get(reply);
                if(DEFAULT.equals(selected(h))&&reply.equals("我在"))wave=pcm(h.getAssets().open("fish/wake.pcm"));
                else if(wave==null)throw new IOException();
                if(!active(t))return;
                note("FISH_GREET","播放离线唤醒回应");play(wave,t,1);
                ui.post(()->{if(active(t))h.endVoice(id,true);});
            }catch(Throwable ex){ui.post(()->{if(active(t))h.systemGreeting(id);});}
        });
    }
    void startTurn(){
        stop();played=false;phrases=new Phrases();current="f-"+UUID.randomUUID();
        h.utterance=current;h.speaking=true;start=now();state="等待第一句";int t=serial;
        String id=current;ui.postDelayed(()->{if(active(t)&&id.equals(h.utterance)){stop();h.endVoice(id,false);}},240000);
        String selected=selected(h);
        synthesis.execute(()->{
            try{
                if(!active(t))return;
                init();
                if(PERSONAL.equals(selected)){
                    reference=pcm(new FileInputStream(new File(h.getFilesDir(),"custom.pcm")));
                    referenceText=Restore.pref(h).getString("customText","");
                }else{
                    reference=pcm(h.getAssets().open("fish/ref.pcm"));referenceText=REF;
                }
                if(referenceText.isEmpty()||reference.length<RATE*2)throw new IOException();
            }catch(Throwable e){failed(t,e);}
        });
    }
    void failed(int t,Throwable e){
        ui.post(()->{
            if(!active(t))return;
            String id=current;int sent=count;stop();state="离线合成失败";note("FISH_FAIL_"+e.getClass().getSimpleName().toUpperCase(Locale.ROOT),"离线合成失败");
            if(h.client!=null){h.skipVoice=true;h.speaking=false;h.utterance="";return;}
            if(!played&&h.ready)h.systemSpeak(answer);else h.endVoice(id,false);
        });
    }
    void feed(String full,boolean last){
        if(!h.turn.playback()||closed||full==null||full.isEmpty()||!offline(h))return;
        if(phrases==null)startTurn();
        int t=serial;String id=current;
        phrases.feed(full,last,part->{
            final int i=++count;
            final int steps=Restore.pref(h).getInt("quality",4);
            final float rate=speed(h);
            final float pause=Restore.pref(h).getInt("voicePause",100)/100f;
            synthesis.execute(()->{
                if(!active(t))return;
                try{
                    long ts=now();state="正在合成第 "+i+" 句";
                    note(i==1?"FISH_FIRST":"FISH_NEXT","");
                    GenerationConfig cfg=new GenerationConfig();
                    cfg.setNumSteps(steps);cfg.setSpeed(rate);cfg.setSilenceScale(pause);
                    Map<String,String> pacing=new HashMap<>();pacing.put("min_words_in_sentence","12");pacing.put("max_words_in_sentence","38");cfg.setExtra(pacing);cfg.setReferenceSampleRate(RATE);
                    cfg.setReferenceText(referenceText);cfg.setReferenceAudio(reference);
                    String content=Phrases.numerals(part.trim());
                    if(!content.matches(".*[。！？，；!?.,]$"))content+="。";
                    GeneratedAudio generated=engine.generateWithConfig(content,cfg);
                    float[] wave=generated.getSamples();
                    if(wave==null||wave.length<RATE/6||generated.getSampleRate()!=RATE)throw new IOException();
                    double sum=0;for(float n:wave)sum+=n*n;
                    if(!Double.isFinite(sum)||sum/wave.length<.000001)throw new IOException();
                    if(!active(t))return;
                    // Keep quiet consonants intact, leave headroom and avoid clicks on chunk boundaries.
                    float peak=.001f;
                    for(float x:wave)peak=Math.max(peak,Math.abs(x));
                    float scale=Math.min(1f,.925f/peak);
                    for(int k=0;k<wave.length;k++)
                        wave[k]*=scale*Math.min(1f,Math.min(k/65f,(wave.length-1-k)/165f));
                    note("FISH_RENDER_"+(now()-ts)+"_MS_"+(wave.length/24)+"_AUDIO","");
                    player.execute(()->{
                        if(!active(t))return;
                        try{
                            if(i>1){
                                long needed=requestedGap-(now()-lastSpoken)-quietEdge(wave,true);
                                if(needed>0)Thread.sleep(Math.min(480,needed));
                                if(!active(t))return;
                            }
                            played=true;state="正在朗读第 "+i+" 句";note(i==1?"FISH_PLAY":"FISH_MORE",i==1?label(h)+" · 开始朗读":"");
                            play(wave,t,1f);
                            lastSpoken=now()-quietEdge(wave,false);requestedGap=Math.round(after(part)*pause);
                        }catch(Throwable e){failed(t,e);}
                    });
                }catch(Throwable e){failed(t,e);}
            });
        });
        if(last){
            phrases=null;final int total=count;
            synthesis.execute(()->{if(active(t))player.execute(()->ui.post(()->{
                if(active(t)){state=total>0?"播放完成":"无可朗读的内容";h.endVoice(id,total>0);}
            }));});
        }
    }
}
