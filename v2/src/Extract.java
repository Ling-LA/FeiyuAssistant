package io.github.ling.echocheck;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.media.*;
import android.os.*;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;
import org.xmlpull.v1.*;

final class Extract {
    final Catalog catalog;
    OfflineRecognizer asr;
    com.googlecode.tesseract.android.TessBaseAPI reader;
    String readBitmap(Bitmap bitmap)throws Exception{
        if(reader==null)reader=SelectBox.openOcr(catalog.ctx);
        try{reader.setImage(bitmap);return reader.getUTF8Text().trim();}
        finally{reader.clear();}
    }
    final float[] samples=new float[16000*18];
    int filled,segment;
    long at;
    Extract(Catalog c){catalog=c;}
    void close(){if(reader!=null)reader.recycle();reader=null;if(asr!=null)asr.release();asr=null;Arrays.fill(samples,0);}
    void run(Catalog.Source source,Catalog.Sink target)throws Exception{
        File f=source.file;String x=SearchText.ext(f.getName());
        if(source.kind==2){
            Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(f),(decoder,info,src)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                float k=Math.min(1,1650f/Math.max(w,h));decoder.setTargetSize(Math.max(1,Math.round(w*k)),Math.max(1,Math.round(h*k)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
            try{target.write(readBitmap(b),"图片文字");}finally{b.recycle();}
        }else if(source.kind==4&&!SearchText.extract(4,f.getPath()))video(f,target);
        else if(source.kind==3||source.kind==4)audio(f,target);
        else if(x.equals("pdf"))pdf(f,target);
        else if(x.matches("docx|xlsx|pptx|odt|odp|ods|epub"))office(f,x,target);
        else try(InputStream src=new BufferedInputStream(new FileInputStream(f))){
            Charset cs=StandardCharsets.UTF_8;src.mark(8195);
            byte[] header=new byte[8192];int got=src.read(header);src.reset();
            if(got>=2&&header[0]==-1&&header[1]==-2)cs=StandardCharsets.UTF_16LE;
            else if(got>=2&&header[0]==-2&&header[1]==-1)cs=StandardCharsets.UTF_16BE;
            else if(got>0&&cs.newDecoder().decode(ByteBuffer.wrap(header,0,got),CharBuffer.allocate(8192),false).isError())cs=Charset.forName("GB18030");
            read(src,cs,x.matches("html?|xhtml|xml"),target,"正文");
        }
    }
    void read(InputStream input,Charset charset,boolean markup,Catalog.Sink out,String place)throws Exception{
        Reader r=new InputStreamReader(input,charset);
        char[] temp=new char[8192];int n;String carry="";
        while((n=r.read(temp))>0){
            catalog.check();String s=carry+new String(temp,0,n);
            carry=s.substring(Math.max(0,s.length()-180));
            if(markup)s=s.replaceAll("<[^>]{0,1500}>"," ").replace("&nbsp;"," ").replace("&amp;","&");
            out.write(s,place);if(out.written>4096){out.partial=true;return;}
        }
    }
    static final class Bounded extends FilterInputStream{
        long remain;
        Bounded(InputStream i,long cap){super(i);remain=cap;}
        public int read()throws IOException{if(remain--<=0)throw new IOException();return super.read();}
        public int read(byte[] a,int p,int len)throws IOException{
            if(remain<=0)throw new IOException();int n=super.read(a,p,(int)Math.min(remain,len));
            if(n>0)remain-=n;return n;
        }
    }
    void office(File f,String ext,Catalog.Sink out)throws Exception{
        long budget=96L<<20;
        try(ZipFile z=new ZipFile(f)){
            Enumeration<? extends ZipEntry> it=z.entries();
            while(it.hasMoreElements()){
                catalog.check();ZipEntry e=it.nextElement();
                String name=e.getName().toLowerCase(Locale.ROOT);
                if(e.isDirectory()||!(name.matches("word/(document|header\\d+|footer\\d+|comments|footnotes|endnotes)\\.xml|ppt/(slides/slide|notesslides/notesslide)\\d+\\.xml|xl/(sharedstrings|worksheets/sheet\\d+)\\.xml|content\\.xml")
                    ||(ext.equals("epub")&&name.matches(".*\\.x?html?"))))continue;
                if(e.getSize()<0||budget<e.getSize()){out.partial=true;continue;}
                budget-=e.getSize();
                try(InputStream in=new Bounded(z.getInputStream(e),e.getSize()+1024)){
                    if(ext.equals("epub")){read(in,StandardCharsets.UTF_8,true,out,"电子书");continue;}
                    XmlPullParser p=android.util.Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);p.setInput(in,null);
                    StringBuilder b=new StringBuilder();
                    for(int type=p.getEventType();type!=XmlPullParser.END_DOCUMENT;type=p.next()){
                        if(type==XmlPullParser.TEXT&&!p.isWhitespace())b.append(p.getText());
                        if(type==XmlPullParser.END_TAG&&p.getName().matches("p|row|c|si|table-cell"))b.append(' ');
                        if(b.length()>8192){out.write(b.toString(),"正文");b.delete(0,b.length()-160);}
                    }
                    out.write(b.toString(),"正文");
                }
            }
        }
    }
    void pdf(File f,Catalog.Sink out)throws Exception{
        try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer pdf=new PdfRenderer(fd)){
            for(int index=0;index<pdf.getPageCount();index++){
                catalog.check();
                try(PdfRenderer.Page page=pdf.openPage(index)){
                    StringBuilder b=new StringBuilder();
                    if(Build.VERSION.SDK_INT>=35)for(android.graphics.pdf.content.PdfPageTextContent row:page.getTextContents())b.append(row.getText()).append('\n');
                    if(b.toString().trim().length()<5){
                        int w=page.getWidth(),h=page.getHeight();float k=1600f/Math.max(w,h);
                        Bitmap bmp=Bitmap.createBitmap(Math.max(1,Math.round(w*k)),Math.max(1,Math.round(h*k)),Bitmap.Config.ARGB_8888);
                        try{bmp.eraseColor(Color.WHITE);page.render(bmp,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                            b.append(readBitmap(bmp));}finally{bmp.recycle();}
                    }
                    out.write(b.toString(),"第 "+(index+1)+" 页");
                }
            }
        }
    }
    void recognize(Catalog.Sink out)throws Exception{
        if(filled<1600)return;catalog.check();
        if(asr==null){
            OfflineRecognizerConfig a=new OfflineRecognizerConfig();
            a.getModelConfig().getParaformer().setModel("asr/model.int8.onnx");
            a.getModelConfig().setTokens("asr/tokens.txt");a.getModelConfig().setModelType("paraformer");a.getModelConfig().setNumThreads(1);
            asr=new OfflineRecognizer(catalog.ctx.getAssets(),a);
        }
        OfflineStream s=asr.createStream();
        try{
            s.acceptWaveform(Arrays.copyOf(samples,filled),16000);asr.decode(s);
            long sec=at/16000;
            String text=asr.getResult(s).getText().trim();
            out.write(text,String.format(Locale.ROOT,"录音 %02d:%02d",sec/60,sec%60));
        }finally{s.release();}
        int overlap=Math.min(8000,filled);at+=filled-overlap;
        System.arraycopy(samples,filled-overlap,samples,0,overlap);filled=overlap;segment++;
    }
    long phase;
    void push(ByteBuffer buf,int hz,int ch,int enc,Catalog.Sink out)throws Exception{
        if(ch<1||ch>8||hz<8000||hz>384000)throw new IOException();
        buf.order(ByteOrder.LITTLE_ENDIAN);
        int per=enc==AudioFormat.ENCODING_PCM_FLOAT?4:enc==AudioFormat.ENCODING_PCM_16BIT?2:0;
        if(per==0)throw new IOException();
        while(buf.remaining()>=ch*per){
            float sum=0;for(int i=0;i<ch;i++)sum+=(per==4?buf.getFloat():buf.getShort()/32768f);
            phase+=16000;
            while(phase>=hz){
                phase-=hz;samples[filled++]=sum/ch;if(filled==samples.length)recognize(out);
            }
        }
    }
    void video(File f,Catalog.Sink out)throws Exception{
        MediaMetadataRetriever meta=new MediaMetadataRetriever();
        try{
            meta.setDataSource(f.getAbsolutePath());
            long ms=Long.parseLong(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            int w=Integer.parseInt(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h=Integer.parseInt(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            float scale=Math.min(1,1152f/Math.max(w,h));int frames=ms<3000?1:3;
            for(int i=0;i<frames;i++){
                catalog.check();long point=ms*(2*i+1)/(2*frames);
                Bitmap bmp=meta.getScaledFrameAtTime(point*1000,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
                if(bmp!=null)try{out.write(readBitmap(bmp),"视频约 "+(point/1000)+" 秒");}finally{bmp.recycle();}
            }
        }finally{meta.release();}
    }
    void audio(File f,Catalog.Sink out)throws Exception{
        MediaExtractor ex=new MediaExtractor();MediaCodec decoder=null;filled=segment=0;phase=at=0;
        try{
            ex.setDataSource(f.getPath());MediaFormat fmt=null;
            for(int i=0;i<ex.getTrackCount();i++){
                MediaFormat track=ex.getTrackFormat(i);
                if(track.getString(MediaFormat.KEY_MIME).startsWith("audio/")){fmt=track;ex.selectTrack(i);break;}
            }
            if(fmt==null)throw new IOException();
            String mime=fmt.getString(MediaFormat.KEY_MIME);
            int hz=fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE),ch=fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            int enc=fmt.getInteger(MediaFormat.KEY_PCM_ENCODING,2);
            if(mime.equals("audio/raw")){
                ByteBuffer buf=ByteBuffer.allocateDirect(1048576);
                do{catalog.check();buf.clear();int n=ex.readSampleData(buf,0);if(n<=0)break;
                    buf.position(0);buf.limit(n);push(buf,hz,ch,enc,out);
                }while(ex.advance());
            }else{
                decoder=MediaCodec.createDecoderByType(mime);decoder.configure(fmt,null,null,0);decoder.start();
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();boolean eof=false;
                long last=SystemClock.elapsedRealtime();int loops=0;
                while(true){
                    if((loops++&63)==0)catalog.check();
                    if(SystemClock.elapsedRealtime()-last>18000)throw new IOException();
                    if(!eof){
                        int j=decoder.dequeueInputBuffer(3000);
                        if(j>=0){
                            ByteBuffer b=decoder.getInputBuffer(j);b.clear();int n=ex.readSampleData(b,0);
                            if(n<0){eof=true;decoder.queueInputBuffer(j,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);}
                            else{decoder.queueInputBuffer(j,0,n,ex.getSampleTime(),0);ex.advance();}
                        }
                    }
                    int k=decoder.dequeueOutputBuffer(info,6000);
                    if(k==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                        MediaFormat m=decoder.getOutputFormat();
                        hz=m.getInteger(MediaFormat.KEY_SAMPLE_RATE);ch=m.getInteger(MediaFormat.KEY_CHANNEL_COUNT);enc=m.getInteger(MediaFormat.KEY_PCM_ENCODING,2);
                    }else if(k>=0){
                        try{
                            if(info.size>0){ByteBuffer b=decoder.getOutputBuffer(k);b.position(info.offset);b.limit(info.offset+info.size);push(b,hz,ch,enc,out);}
                        }finally{decoder.releaseOutputBuffer(k,false);}
                        last=SystemClock.elapsedRealtime();if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                    }
                }
            }
            if(segment==0||filled>8500)recognize(out);
        }finally{if(decoder!=null)decoder.release();ex.release();Arrays.fill(samples,0);}
    }
}
