package io.github.ling.echocheck;

import org.apache.tools.bzip2.CBZip2InputStream;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

final class PackArchive {
    static final long SIZE=841730611L, INSTALLED=1010070962L;
    static final String BASE="sherpa-onnx-funasr-nano-int8-2025-12-30";
    static final String SHA="eb43d7ccc2e86b243f6a03b7df361033dda66db9523d1a92bf6aca2b50c9476b";
    static final String[] LINKS={"https://modelscope.cn/models/csukuangfj/asr-models/resolve/master/"+BASE+".tar.bz2",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/"+BASE+".tar.bz2"};
    static final String[] PARTS={"embedding.int8.onnx","encoder_adaptor.int8.onnx","llm.int8.onnx",
        "Qwen3-0.6B/merges.txt","Qwen3-0.6B/tokenizer.json","Qwen3-0.6B/vocab.json"};
    static final long[] SIZES={155583106,238277200,600339316,1671853,11422654,2776833};
    interface Progress {void update(int stage,long bytes)throws IOException;}
    static class Invalid extends IOException{}
    static boolean complete(File base){
        for(int i=0;i<PARTS.length;i++)if(new File(base,PARTS[i]).length()!=SIZES[i])return false;
        return true;
    }
    static void remove(File dir)throws IOException{
        for(String part:PARTS)erase(new File(dir,part));
        erase(new File(dir,"Qwen3-0.6B"));erase(dir);
    }
    static void erase(File file)throws IOException{if(file.exists()&&!file.delete())throw new IOException();}
    static void fetch(File archive,String source,Progress progress)throws IOException{
        long offset=archive.length();
        if(offset==SIZE)return;
        if(offset>SIZE)throw new Invalid();
        URL url=new URL(source);
        for(int tries=0;tries<8;tries++){
            if(!url.getProtocol().equals("https")||url.getUserInfo()!=null)throw new IOException();
            HttpURLConnection http=(HttpURLConnection)url.openConnection();
            try{
                http.setInstanceFollowRedirects(false);http.setUseCaches(false);
                http.setConnectTimeout(13000);http.setReadTimeout(18000);
                http.setRequestProperty("Accept-Encoding","identity");
                if(offset>0)http.setRequestProperty("Range","bytes="+offset+"-");
                progress.update(0,offset);
                int status=http.getResponseCode();
                if(status>=300&&status<400){
                    String dest=http.getHeaderField("Location");if(dest==null)throw new IOException();
                    url=new URL(url,dest);continue;
                }
                if(status==206){
                    String range=http.getHeaderField("Content-Range");
                    if(range==null||!range.startsWith("bytes "+offset+"-")||!range.endsWith("/"+SIZE))throw new IOException();
                }else if(status==200)offset=0;
                else throw new IOException();
                if(http.getContentType()!=null&&http.getContentType().startsWith("text/"))throw new IOException();
                if(http.getContentLengthLong()>0&&http.getContentLengthLong()!=SIZE-offset)throw new IOException();
                try(InputStream input=new BufferedInputStream(http.getInputStream(),65536);
                    FileOutputStream out=new FileOutputStream(archive,offset>0)){
                    if(offset==0){
                        int first=input.read(),second=input.read(),third=input.read();
                        if(first!='B'||second!='Z'||third!='h')throw new IOException();
                        out.write(first);out.write(second);out.write(third);offset=3;
                    }
                    byte[] b=new byte[65536];int n;
                    while((n=input.read(b))!=-1){
                        if(offset+n>SIZE)throw new Invalid();
                        out.write(b,0,n);offset+=n;progress.update(0,offset);
                    }
                }
                if(offset!=SIZE)throw new EOFException();
                return;
            }finally{http.disconnect();}
        }
        throw new IOException();
    }
    static void verify(File archive,Progress progress)throws Exception{
        if(archive.length()!=SIZE)throw new Invalid();
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(archive)){
            byte[] b=new byte[131072];int n;long total=0;
            while((n=in.read(b))!=-1){md.update(b,0,n);total+=n;progress.update(1,total);}
        }
        StringBuilder hash=new StringBuilder();
        for(byte v:md.digest())hash.append(String.format(Locale.ROOT,"%02x",v&255));
        if(!hash.toString().equals(SHA))throw new Invalid();
    }
    static String field(byte[] b,int from,int max){
        int i=from;while(i<from+max&&b[i]!=0)i++;
        return new String(b,from,i-from,StandardCharsets.US_ASCII).trim();
    }
    // Never construct a path from tar data. Extract only the six known regular files.
    static void install(File archive,File destination,Progress progress)throws Exception{
        verify(archive,progress);
        File temp=new File(destination.getParentFile(),"extract");
        remove(temp);
        if(!new File(temp,"Qwen3-0.6B").mkdirs())throw new IOException();
        Set<Integer> seen=new HashSet<>();
        try(BufferedInputStream raw=new BufferedInputStream(new FileInputStream(archive),262144)){
            if(raw.read()!='B'||raw.read()!='Z')throw new Invalid();
            try(DataInputStream in=new DataInputStream(new CBZip2InputStream(raw))){
                byte[] header=new byte[512],buffer=new byte[131072];long total=0,limit=0;
                while(true){
                    in.readFully(header);
                    if(header[0]==0)break;
                    long size=Long.parseLong(field(header,124,12),8);limit+=size;
                    if(size<0||limit>1250000000L)throw new Invalid();
                    String item=field(header,0,100);int idx=-1;
                    for(int j=0;j<PARTS.length;j++)if(item.equals(BASE+"/"+PARTS[j]))idx=j;
                    if(idx>=0&&((header[156]!='0'&&header[156]!=0)||size!=SIZES[idx]||!seen.add(idx)))throw new Invalid();
                    try(OutputStream out=idx<0?null:new FileOutputStream(new File(temp,PARTS[idx]))){
                        for(long left=size;left>0;){
                            int n=(int)Math.min(buffer.length,left);in.readFully(buffer,0,n);left-=n;
                            if(out!=null){out.write(buffer,0,n);total+=n;}
                            progress.update(2,total);
                        }
                    }
                    in.readFully(buffer,0,(int)((512-size%512)%512));
                }
            }
        }
        if(!complete(temp))throw new Invalid();
        progress.update(2,INSTALLED);
        if(destination.exists())remove(destination);
        if(!temp.renameTo(destination))throw new IOException();
    }
}
