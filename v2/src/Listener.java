package io.github.ling.echocheck;

import android.media.*;
import android.os.*;
import android.content.*;
import android.icu.text.Transliterator;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.util.*;
import java.nio.file.Files;
import static io.github.ling.echocheck.Run.*;

/** One thread owns the native decoders and microphone. No audio files or network I/O. */
final class Listener implements Runnable {
    static final int RATE=16000, BLOCK=1280;
    final Hub hub;
    volatile boolean stop,cancelCapture,reloadWord;
    final java.util.concurrent.atomic.AtomicReference<Session> requested=new java.util.concurrent.atomic.AtomicReference<>();
    volatile String state="正在加载本地语音";
    volatile long pauseUntil;
    Listener(Hub h){hub=h;}
    static String word(Context c){return c.getSharedPreferences("v2",0).getString("word","肥鱼肥鱼");}
    static String sequence(Context c,String w)throws Exception {
        if(!w.matches("[\\u4e00-\\u9fa5]{2,8}"))throw new Exception();
        Set<String> tokens=new HashSet<>();
        try(BufferedReader br=new BufferedReader(new InputStreamReader(c.getAssets().open("kw/tokens.txt")))){
            String s;while((s=br.readLine())!=null)tokens.add(s.split(" ")[0]);
        }
        Transliterator py=Transliterator.getInstance("Han-Latin");
        StringBuilder b=new StringBuilder();
        for(int i=0;i<w.length();i++){
            String p=py.transliterate(w.substring(i,i+1)).trim().toLowerCase(Locale.ROOT);
            if(w.charAt(i)=='肥')p="féi";if(w.charAt(i)=='鱼')p="yú";
            String onset=p.replaceFirst("^((?:zh|ch|sh|[bpmfdtnlgkhjqxrzcswy])?).*$","$1");
            String end=p.substring(onset.length());
            if(!onset.isEmpty()){if(!tokens.contains(onset))throw new Exception();b.append(onset).append(' ');}
            if(!tokens.contains(end))throw new Exception();
            b.append(end).append(' ');
        }
        return b+"@"+w+"\n"+(w.equals("肥鱼肥鱼")?"f ēi y ú f ēi y ú @飞鱼飞鱼\nf éi y ǔ f éi y ǔ @肥雨肥雨\n":"");
    }
    KeywordSpotter init()throws Exception{
        File folder=new File(hub.getFilesDir(),"kw2");folder.mkdirs();
        for(String name:new String[]{"encoder.onnx","decoder.onnx","joiner.onnx","tokens.txt"}){
            File dest=new File(folder,name);
            if(!dest.exists())try(InputStream src=hub.getAssets().open("kw/"+name)){
                File tmp=new File(folder,name+".part");
                Files.copy(src,tmp.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                if(!tmp.renameTo(dest))throw new IOException();
            }
        }
        String dir=folder.getAbsolutePath()+"/";
        Files.write(new File(folder,"words.txt").toPath(),sequence(hub,word(hub)).getBytes("UTF-8"));
        KeywordSpotterConfig k=new KeywordSpotterConfig();
        k.getModelConfig().getTransducer().setEncoder(dir+"encoder.onnx");
        k.getModelConfig().getTransducer().setDecoder(dir+"decoder.onnx");
        k.getModelConfig().getTransducer().setJoiner(dir+"joiner.onnx");
        k.getModelConfig().setTokens(dir+"tokens.txt");k.getModelConfig().setNumThreads(1);
        k.getModelConfig().setModelType("zipformer2");
        k.setKeywordsFile(dir+"words.txt");k.setKeywordsScore(2.4f);
        k.setKeywordsThreshold(.085f);k.setNumTrailingBlanks(1);
        return new KeywordSpotter(null,k);
    }
    OfflineRecognizer asr(){
        OfflineRecognizerConfig a=new OfflineRecognizerConfig();
        a.getModelConfig().getParaformer().setModel("asr/model.int8.onnx");
        a.getModelConfig().setTokens("asr/tokens.txt");
        a.getModelConfig().setModelType("paraformer");a.getModelConfig().setNumThreads(3);
        return new OfflineRecognizer(hub.getAssets(),a);
    }
    OfflineRecognizer advanced(){
        OfflineRecognizerConfig a=new OfflineRecognizerConfig();
        a.getModelConfig().getSenseVoice().setModel("sense/model.int8.onnx");
        a.getModelConfig().getSenseVoice().setLanguage("zh");
        a.getModelConfig().getSenseVoice().setUseInverseTextNormalization(false);
        a.getModelConfig().setTokens("sense/tokens.txt");
        a.getModelConfig().setNumThreads(3);
        return new OfflineRecognizer(hub.getAssets(),a);
    }
    String transcribe(OfflineRecognizer engine,float[] samples,int count){
        OfflineStream st=engine.createStream();
        try{st.acceptWaveform(Arrays.copyOf(Arrays.copyOf(samples,count),count+2400),RATE);engine.decode(st);
            return engine.getResult(st).getText().replaceAll("\\s+","").trim();
        }finally{st.release();}
    }
    static String sounds(String word){
        if(!word.matches("[\\u4e00-\\u9fa5]{2,8}"))return "";
        String t=Transliterator.getInstance("Han-Latin").transliterate(word);
        return java.text.Normalizer.normalize(t,java.text.Normalizer.Form.NFD).toLowerCase(Locale.ROOT).replaceAll("[^a-z]","");
    }
    static boolean dedicatedExit(KeywordSpotter spot,float[] samples,int length){
        OnlineStream check=null;
        try{
            check=spot.createStream("j ié sh ù d uì h uà @结束对话");
            if(check.getPtr()==0)return false;
            check.acceptWaveform(Arrays.copyOf(samples,length+RATE/4),RATE);
            while(spot.isReady(check)){
                spot.decode(check);
                if("结束对话".equals(spot.getResult(check).getKeyword()))return true;
            }
        }catch(RuntimeException e){note("CHAT_KEY_SKIP","");}
        finally{if(check!=null&&check.getPtr()!=0)check.release();}
        return false;
    }
    void post(String q,Session captured){ui.post(()->{if(!stop&&!cancelCapture&&!hub.editing&&hub.mic==this)hub.captured(q,captured);});}
    @Override public void run(){
        PowerManager.WakeLock lock=hub.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Echo:Wake");
        AudioRecord rec=null;OfflineRecognizer asr=null,finalAsr=null;KeywordSpotter kws=null;OnlineStream online=null;
        String stage="KWS";
        try{
            lock.acquire();kws=init();online=kws.createStream("");
            if(online.getPtr()==0)throw new IOException();
            stage="ASR";asr=asr();stage="SENSE";finalAsr=advanced();note("SENSE_READY","本地中文识别就绪");
            stage="AUDIO";
            int min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,RATE,AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,Math.max(min*4,RATE*2));
            rec.startRecording();
            if(rec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException();
            note("MIC_READY","本地唤醒与识别就绪");
            short[] pcm=new short[BLOCK];float[] f=new float[BLOCK],buf=new float[RATE*16];
            Session capture=null;
            int n=-1,speech=0,quiet=0,zeros=0;double noise=65;
            float[] candidate=new float[BLOCK*38],lead=new float[BLOCK*3];
            int total=0,tail=0,words=0;long lastCheck=0;String word=word(hub),target=sounds(word);
            state="等待唤醒";stage="STREAM";
            while(!stop){
                if(reloadWord&&n<0&&!hub.greeting&&!hub.speaking&&!hub.processing&&requested.get()==null){
                    reloadWord=false;
                    String next=word(hub);
                    try{
                        KeywordSpotter updated=init();
                        OnlineStream stream=updated.createStream("");
                        if(stream.getPtr()==0){updated.release();throw new IOException();}
                        online.release();kws.release();kws=updated;online=stream;
                        word=next;target=sounds(next);total=tail=words=0;Arrays.fill(candidate,0);
                        note("IDENTITY_READY","新唤醒词已生效");
                        ui.post(()->{if(!hub.dead&&hub.mic==this)hub.foreground(true);});
                    }catch(Throwable error){
                        if(next.equals(word(hub)))Restore.pref(hub).edit().putString("word",word).apply();
                        note("IDENTITY_FAILED","载入失败，沿用原唤醒词");
                    }
                }
                int r=rec.read(pcm,0,BLOCK,AudioRecord.READ_BLOCKING);
                if(r<=0)throw new IOException();
                if(r!=BLOCK)continue;
                if(cancelCapture){cancelCapture=false;Arrays.fill(buf,0);n=-1;kws.reset(online);pauseUntil=now()+650;}
                if(n>=0&&capture!=hub.turn&&!hub.greeting){n=-1;Arrays.fill(buf,0);}
                if(n>=0&&(hub.greeting||now()-hub.greetingDone<80))continue;
                if((hub.speaking||hub.processing)&&!hub.editing&&n<0&&hub.turn.source==Session.Source.KEYWORD&&Restore.pref(hub).getBoolean("interrupt",false)){
                    for(int i=0;i<r;i++)f[i]=pcm[i]/32768f;
                    online.acceptWaveform(f,RATE);
                    while(kws.isReady(online)){
                        kws.decode(online);
                        if(!kws.getResult(online).getKeyword().isEmpty()){
                            kws.reset(online);Session previous=hub.turn;
                            ui.post(()->{
                                if(!stop&&!hub.dead&&hub.turn==previous&&(hub.speaking||hub.processing)){
                                    hub.rearm(previous,true);
                                }
                            });break;
                        }
                    }
                    total=tail=words=0;continue;
                }
                if(now()<pauseUntil||hub.speaking||hub.processing||hub.editing){n=-1;total=tail=words=0;Arrays.fill(lead,0);continue;}
                double sum=0;for(int i=0;i<r;i++){f[i]=pcm[i]/32768f;sum+=pcm[i]*(double)pcm[i];}
                double rms=Math.sqrt(sum/r);
                zeros=rms==0?zeros+1:0;
                if(zeros==55){state="麦克风静音或被占用";note("MIC_SILENT","请检查麦克风开关或占用");}
                if(zeros==0&&n<0)state="等待唤醒";
                if(requested.get()!=null&&n>=0){n=-1;Arrays.fill(buf,0);}
                if(n<0){
                    if(rms<Math.max(300,noise*1.7))noise=Math.min(550,noise*.96+.04*rms);
                    Session prior=hub.turn,request=requested.getAndSet(null);
                    if(request!=null&&request!=prior)continue;
                    boolean wake=request!=null,follow=wake&&request.follow;
                    online.acceptWaveform(f,RATE);
                    while(!wake&&kws.isReady(online)){
                        kws.decode(online);
                        if(!kws.getResult(online).getKeyword().isEmpty())wake=true;
                    }
                    if(!wake){
                        boolean loud=rms>=Math.max(50,noise*1.8);
                        if(total==0&&loud){System.arraycopy(lead,0,candidate,0,lead.length);total=lead.length;}
                        System.arraycopy(lead,BLOCK,lead,0,lead.length-BLOCK);
                        System.arraycopy(f,0,lead,lead.length-BLOCK,BLOCK);
                        if(total!=0){
                            System.arraycopy(f,0,candidate,total,BLOCK);total+=BLOCK;
                            if(loud){words++;tail=0;}else tail++;
                            if(tail>=5||total>=candidate.length){
                                if(words>=4&&now()-lastCheck>800){
                                    lastCheck=now();
                                    String heard=transcribe(asr,candidate,total);
                                    if(heard.length()==word.length()&&(heard.equals(word)||!target.isEmpty()&&sounds(heard).equals(target)))wake=true;
                                    if(wake)note("WAKE_PHONETIC","");
                                }
                                Arrays.fill(candidate,0);total=words=tail=0;
                            }
                        }
                    }
                    if(!wake)continue;
                    Arrays.fill(candidate,0);Arrays.fill(lead,0);total=words=tail=0;
                    kws.reset(online);
                    if(prior!=hub.turn||requested.get()!=null||cancelCapture||hub.editing)continue;
                    final Session accepted=request!=null?request:Session.start(Session.Source.KEYWORD);
                    capture=accepted;hub.greeting=true;
                    Accent.warm(hub);
                    ui.post(()->hub.respond(this,prior,accepted));state="请说指令";
                    note(accepted.silent()?"WAKE_QUIET":"WAKE","已唤醒，请说指令");
                    n=0;speech=quiet=0;
                    if(follow){System.arraycopy(f,0,buf,0,BLOCK);n=BLOCK;}
                    continue;
                }
                final Session active=capture;
                System.arraycopy(f,0,buf,n,BLOCK);n+=BLOCK;
                if(speech>=3&&n%(BLOCK*11)==0&&quiet<6&&n<=8*RATE){
                    String part=transcribe(asr,buf,n);
                    if(!part.isEmpty())ui.post(()->{if(!stop&&!hub.dead&&hub.turn==active){hub.panel.listening(part);note("CAPTION_PART","");}});
                }
                if(n>2*BLOCK&&rms>Math.max(65,noise*1.8)){speech++;quiet=0;}else quiet++;
                if(speech<2&&hub.chat&&!Conversation.expired(now(),hub.chatEnds,false)){
                    // Keep pre-roll bounded while waiting, even for a two-minute idle choice.
                    if(n>=BLOCK*15){System.arraycopy(buf,n-BLOCK*4,buf,0,BLOCK*4);n=BLOCK*4;}
                    if(quiet>=5)speech=0;
                    continue;
                }
                if(speech<2&&!hub.chat&&n<RATE*6)continue;
                if(speech>=2&&quiet<(hub.chat?6:12)&&n+BLOCK<=buf.length)continue;
                state="正在识别";String text="";
                if(speech>=2){
                    String sense=transcribe(finalAsr,buf,n).replaceAll("<\\|[^>]*\\|>","").replaceAll("^[，。！？,!?、 ]+|[，。！？,!?、 ]+$","").trim();
                    String fast=transcribe(asr,buf,n);
                    // Repeated wake phrases must never be run through the question router.
                    String wakeSense=WakeNames.afterWake(sense,word,Accent::syllable);
                    String wakeFast=WakeNames.afterWake(fast,word,Accent::syllable);
                    if(("".equals(wakeSense)&&(fast.isEmpty()||"".equals(wakeFast)))||
                       ("".equals(wakeFast)&&sense.isEmpty())){
                        Arrays.fill(buf,0);n=-1;kws.reset(online);pauseUntil=now()+150;
                        post(word,active);state="等待唤醒";continue;
                    }
                    boolean certain=SpeechReview.same(fast,sense)&&SpeechReview.simple(sense);
                    String nano="";
                    if(!certain&&!stop&&active==hub.turn&&Accent.enabled(hub)&&(!fast.isEmpty()||!sense.isEmpty())){
                        state="正在复核发音";nano=Accent.decode(hub,buf,n,false);
                    }
                    if(stop||active!=hub.turn||cancelCapture){Arrays.fill(buf,0);n=-1;continue;}
                    String leadText=nano.isEmpty()?sense.isEmpty()?fast:sense:nano;
                    boolean confirmation=hub.chat&&!certain&&n<=RATE*5&&SpeechReview.nearStop(SpeechReview.normalize(leadText),Accent::syllable)
                        &&dedicatedExit(kws,buf,n);
                    SpeechReview.Decision picked=SpeechReview.resolve(sense,fast,nano,hub.chat,confirmation,Accent::syllable);
                    note("HEARD_"+picked.code,"");
                    text=picked.text;
                    if(picked.clarify){
                        Arrays.fill(buf,0);n=-1;kws.reset(online);pauseUntil=now()+450;
                        ui.post(()->{if(!stop&&active==hub.turn&&hub.chat)hub.confirmExit(active);});
                        continue;
                    }
                }
                Arrays.fill(buf,0);n=-1;kws.reset(online);pauseUntil=now()+600;
                note(text.isEmpty()?"ASR_EMPTY":"ASR_OK",text.isEmpty()?"未听到清晰指令":"识别完成");
                if(!text.isEmpty())post(text,active);else ui.post(()->{if(!stop&&active==hub.turn)hub.silence();});
                state="等待唤醒";
            }
        }catch(Throwable e){note("MIC_FAIL_"+stage+"_"+e.getClass().getSimpleName().toUpperCase(Locale.ROOT),"本地语音启动失败 · "+stage);}
        finally{
            Accent.stop();
            if(rec!=null){try{rec.stop();}catch(Exception ignored){}rec.release();}
            if(online!=null)online.release();if(kws!=null)kws.release();if(asr!=null)asr.release();if(finalAsr!=null)finalAsr.release();
            if(lock.isHeld())lock.release();
            ui.post(()->hub.ended(this));
        }
    }
}
