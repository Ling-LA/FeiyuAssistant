package io.github.ling.echocheck;

import android.content.*;
import android.net.Uri;
import android.media.*;
import android.os.SystemClock;
import java.io.*;
import java.nio.*;
import com.k2fsa.sherpa.onnx.*;

final class VoiceSample {
    final byte[] pcm;
    String text="";
    VoiceSample(byte[] p){pcm=p;}
    static VoiceSample decode(Context c,Uri uri)throws Exception{
        MediaExtractor ex=new MediaExtractor();MediaCodec codec=null;
        try{
            ex.setDataSource(c,uri,null);MediaFormat form=null;
            for(int i=0;i<ex.getTrackCount();i++){
                MediaFormat f=ex.getTrackFormat(i);
                if(f.getString(MediaFormat.KEY_MIME).startsWith("audio/")){ex.selectTrack(i);form=f;break;}
            }
            if(form==null)throw new IOException();
            int hz=form.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=form.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            if(hz<8000||hz>192000||channels<1||channels>2)throw new IOException();
            String mime=form.getString(MediaFormat.KEY_MIME);
            boolean raw="audio/raw".equals(mime);
            int encoding=form.getInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            if(raw){
                ByteBuffer tmp=ByteBuffer.allocateDirect(524288);
                while(b.size()<=hz*channels*26){
                    tmp.clear();int n=ex.readSampleData(tmp,0);if(n<0)break;
                    byte[] chunk=new byte[n];tmp.position(0);tmp.get(chunk);b.write(chunk);if(!ex.advance())break;
                }
            }else{
                codec=MediaCodec.createDecoderByType(mime);codec.configure(form,null,null,0);codec.start();
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                long limit=SystemClock.elapsedRealtime()+12000;boolean eof=false;
                while(SystemClock.elapsedRealtime()<limit&&b.size()<=hz*channels*26){
                    if(!eof){
                        int j=codec.dequeueInputBuffer(10000);
                        if(j>=0){ByteBuffer in=codec.getInputBuffer(j);in.clear();int n=ex.readSampleData(in,0);
                            if(n<0){codec.queueInputBuffer(j,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);eof=true;}
                            else{codec.queueInputBuffer(j,0,n,ex.getSampleTime(),0);ex.advance();}
                        }
                    }
                    int k=codec.dequeueOutputBuffer(info,10000);
                    if(k==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                        MediaFormat out=codec.getOutputFormat();hz=out.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=out.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        encoding=out.getInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
                        if(hz<8000||hz>192000||channels<1||channels>2)throw new IOException();
                    }else if(k>=0){
                        ByteBuffer buf=codec.getOutputBuffer(k);byte[] chunk=new byte[info.size];buf.position(info.offset);buf.get(chunk);b.write(chunk);
                        codec.releaseOutputBuffer(k,false);
                        if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                    }
                }
            }
            if(encoding!=AudioFormat.ENCODING_PCM_16BIT)throw new IOException();
            ShortBuffer src=ByteBuffer.wrap(b.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            int length=src.remaining()/channels;
            if(length<hz*2||length>hz*12)throw new IOException();
            int count=(int)(length*24000L/hz);ByteBuffer out=ByteBuffer.allocate(count*2).order(ByteOrder.LITTLE_ENDIAN);
            double energy=0;
            for(int i=0;i<count;i++){
                double pos=i*hz/24000.0;int j=(int)pos;double f=pos-j;double sample=0;
                for(int k=0;k<channels;k++)sample+=src.get(j*channels+k)*(1-f)+src.get(Math.min(length-1,j+1)*channels+k)*f;
                sample/=channels;out.putShort((short)Math.round(sample));energy+=sample*sample;
            }
            if(energy/count<2500)throw new IOException();
            return new VoiceSample(out.array());
        }finally{if(codec!=null)codec.release();ex.release();}
    }
    void transcribe(Context c){
        OfflineRecognizer r=null;OfflineStream s=null;
        try{
            OfflineRecognizerConfig a=new OfflineRecognizerConfig();
            a.getModelConfig().getParaformer().setModel("asr/model.int8.onnx");
            a.getModelConfig().setTokens("asr/tokens.txt");a.getModelConfig().setModelType("paraformer");a.getModelConfig().setNumThreads(2);
            r=new OfflineRecognizer(c.getAssets(),a);s=r.createStream();
            s.acceptWaveform(Fish.pcm(new ByteArrayInputStream(pcm)),24000);
            r.decode(s);text=r.getResult(s).getText().trim();
        }catch(Throwable ignored){}
        finally{if(s!=null)s.release();if(r!=null)r.release();}
    }
    void save(Context c,String transcript)throws Exception{
        File tmp=new File(c.getFilesDir(),"new-voice.pcm");
        try(FileOutputStream f=new FileOutputStream(tmp)){f.write(pcm);}
        if(!tmp.renameTo(new File(c.getFilesDir(),"custom.pcm")))throw new IOException();
        Restore.pref(c).edit().putString("customText",transcript).apply();
    }
}
