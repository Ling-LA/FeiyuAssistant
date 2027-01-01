package io.github.ling.echocheck;

import android.content.*;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import static java.nio.charset.StandardCharsets.*;
import static io.github.ling.echocheck.Run.*;

final class BundleFile {
    static SharedPreferences store(Context c){return c.getSharedPreferences("mcp",0);}
    static String token(Context c){return secret(c,"local");}
    static synchronized String secret(Context c,String name){
        String s=store(c).getString(name,null);
        if(s==null){
            byte[] b=new byte[32];new java.security.SecureRandom().nextBytes(b);
            s=Base64.getUrlEncoder().withoutPadding().encodeToString(b);
            if(!store(c).edit().putString(name,s).commit())throw new IllegalStateException();
        }
        return s;
    }
    static void field(byte[] h,int pos,String s){byte[] b=s.getBytes(US_ASCII);System.arraycopy(b,0,h,pos,b.length);}
    static void add(OutputStream out,String name,String data)throws Exception{
        byte[] b=data.getBytes(UTF_8),t=new byte[512];
        field(t,0,"package/"+name);field(t,100,"0000644");field(t,108,"0000000");field(t,116,"0000000");
        field(t,124,String.format(Locale.US,"%011o",b.length));field(t,136,"14600000000");field(t,148,"        ");
        field(t,156,"0");field(t,257,"ustar");field(t,263,"00");
        int sum=0;for(byte a:t)sum+=a&255;field(t,148,String.format(Locale.US,"%06o\0 ",sum));
        out.write(t);out.write(b);out.write(new byte[(512-b.length%512)%512]);
    }
    static void pack(OutputStream out,String key)throws Exception{
        try(GZIPOutputStream zip=new GZIPOutputStream(out)){
            add(zip,"package.json","{\"name\":\"dsh-echo-phone\",\"version\":\"2.0.0\",\"private\":true,\"description\":\"肥鱼助手 · local MCP\",\"type\":\"module\",\"exports\":{\"./package.json\":\"./package.json\",\"./cordis.patch.yml\":\"./cordis.patch.yml\"},\"files\":[\"cordis.patch.yml\",\"README.md\"],\"engines\":{\"dsh\":\">=0.3.0-alpha.1 <0.4.0-0\"},\"dsh\":{\"bundle\":{\"patch\":\"./cordis.patch.yml\"}}}");
            add(zip,"cordis.patch.yml","- insert:\n    - id: mcp-server-echo\n      name: '@deepseek-ai/dsh-mcp-manager/server'\n      config:\n        serverName: echo\n        transport: streamable-http\n        url: http://127.0.0.1:18766/mcp\n        headers:\n          Authorization: 'Bearer "+key+"'\n");
            add(zip,"README.md","# 肥鱼助手\nPrivate loopback pairing for DSH Go. Do not share.\n");zip.write(new byte[1024]);
        }
    }
    static void worker(Context c,OutputStream out)throws Exception{
        try(GZIPOutputStream zip=new GZIPOutputStream(out);InputStream in=c.getAssets().open("feiyu-plugin.mjs")){
            String code=new String(in.readAllBytes(),UTF_8).replace("__FEIYU_LOCAL_KEY__",secret(c,"worker"));
            add(zip,"package.json","{\"name\":\"dsh-feiyu-background\",\"version\":\"1.0.0\",\"private\":true,\"description\":\"肥鱼助手 · 本机后台任务\",\"type\":\"module\",\"main\":\"./index.js\",\"exports\":{\".\":\"./index.js\",\"./package.json\":\"./package.json\",\"./cordis.patch.yml\":\"./cordis.patch.yml\"},\"files\":[\"index.js\",\"cordis.patch.yml\",\"README.md\"],\"engines\":{\"dsh\":\">=0.3.0-alpha.1 <0.4.0-0\"},\"dsh\":{\"bundle\":{\"patch\":\"./cordis.patch.yml\"}}}");
            add(zip,"cordis.patch.yml","- insert:\n    - id: feiyu-background\n      name: dsh-feiyu-background\n");
            add(zip,"index.js",code);
            add(zip,"README.md","# 肥鱼助手\nPaired loopback task worker. Do not share this archive.\n");
            zip.write(new byte[1024]);
        }
    }
    static synchronized void paired(Context c){
        if(store(c).getBoolean("workerExport",false)&&!store(c).getString("uri","").isEmpty())cleanup(c);
    }
    static synchronized void cleanup(Context c){
        String str=store(c).getString("uri","");
        if(str.isEmpty())return;
        try{c.getContentResolver().delete(Uri.parse(str),null,null);store(c).edit().remove("uri").apply();note("PACK_REMOVED","临时配对包已移除");}
        catch(Exception e){note("PACK_KEEP","请在下载中删除配对包");}
    }
    static void export(Context c)throws Exception{export(c,false);}
    static synchronized void export(Context c,boolean worker)throws Exception{
        cleanup(c);ContentResolver db=c.getContentResolver();
        ContentValues cv=new ContentValues();cv.put("_display_name",worker?"feiyu-background.tgz":"echo-phone-2.0.0.tgz");
        cv.put("mime_type","application/octet-stream");cv.put("is_pending",1);
        Uri u=db.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);if(u==null)throw new IOException();
        store(c).edit().putString("uri",u.toString()).putBoolean("workerExport",worker).commit();
        try(OutputStream out=db.openOutputStream(u)){if(worker)worker(c,out);else pack(out,token(c));}
        catch(Exception e){cleanup(c);throw e;}
        cv.clear();cv.put("is_pending",0);db.update(u,cv,null,null);
        note("PACK_OK","配对包已写入下载目录，10 分钟内导入本机 DSH Go");
        ui.postDelayed(()->{if(u.toString().equals(store(c).getString("uri","")))io.execute(()->cleanup(c));},600000);
    }
}
