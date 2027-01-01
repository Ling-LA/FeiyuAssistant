package io.github.ling.echocheck;

import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Client {
    static final class Failure extends Exception{
        Failure(String safe){super(safe);}
    }
    static String endpoint(String raw)throws Failure{
        try{
            String s=raw.trim().replaceFirst("/+$","");
            URI u=new URI(s);
            if(u.getHost()==null||u.getPort()>65535||u.getPort()==0||u.getRawUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null)throw new Exception();
            if(!("https".equalsIgnoreCase(u.getScheme())||("http".equalsIgnoreCase(u.getScheme())&&("127.0.0.1".equals(u.getHost())||"localhost".equals(u.getHost())))))throw new Exception();
            if(s.endsWith("/chat/completions"))return s;
            return s+(u.getPath()==null||u.getPath().isEmpty()?"/v1":"")+"/chat/completions";
        }catch(Exception e){throw new Failure("请使用 HTTPS 接口地址。仅本机 127.0.0.1 和 localhost 支持 HTTP。");}
    }
    static String parse(String data)throws Exception{
        JSONObject message=new JSONObject(data).getJSONArray("choices").getJSONObject(0).getJSONObject("message");
        Object content=message.opt("content");
        StringBuilder buf=new StringBuilder();
        if(content instanceof String)buf.append(content);
        else if(content instanceof JSONArray){
            JSONArray blocks=(JSONArray)content;
            for(int i=0;i<blocks.length();i++){
                JSONObject o=blocks.optJSONObject(i);
                if(o!=null&&"text".equals(o.optString("type")))buf.append(o.optString("text",""));
            }
        }
        String s=buf.toString().replaceAll("(?is)<think>.*?(?:</think>|$)","").trim();
        if(s.isEmpty())throw new Failure("接口没有返回可读的正文，请核对模型。");
        return s.substring(0,Math.min(9000,s.length()));
    }
    String jpeg;
    java.util.function.Consumer<String> partial;
    static String visible(String text){
        String s=text.replaceAll("(?is)<think>.*?(?:</think>|$)","").trim();
        int lt=s.lastIndexOf('<');
        if(lt>=0&&s.indexOf('>',lt)<0)s=s.substring(0,lt);
        return s.substring(0,Math.min(9000,s.length()));
    }
    String stream(InputStream src)throws Exception{
        StringBuilder content=new StringBuilder();long last=0;int bytes=0;
        try(BufferedReader br=new BufferedReader(new InputStreamReader(src,StandardCharsets.UTF_8))){
            String line;
            while((line=br.readLine())!=null){
                if(stopped)throw new Failure("已停止。");
                if((bytes+=line.length())>1048576)throw new Failure("接口返回内容过大。");
                if(!line.startsWith("data:"))continue;
                String data=line.substring(5).trim();
                if(data.equals("[DONE]"))break;
                if(data.isEmpty())continue;
                JSONObject part=new JSONObject(data);
                if(part.has("error"))throw new Failure("服务商中断了生成。");
                JSONArray choices=part.optJSONArray("choices");
                if(choices==null||choices.length()==0)continue;
                JSONObject choice=choices.getJSONObject(0);
                JSONObject delta=choice.optJSONObject("delta");if(delta==null)delta=choice.optJSONObject("message");
                if(delta==null||!(delta.opt("content") instanceof String))continue;
                content.append(delta.getString("content"));
                long t=System.nanoTime();
                if(partial!=null&&(t-last>75000000L||delta.getString("content").matches("(?s).*[。！？；!?，\\n].*"))){
                    last=t;String display=visible(content.toString());if(!display.isEmpty())partial.accept(display);
                }
            }
        }
        String out=visible(content.toString());
        if(out.isEmpty())throw new Failure("未收到文字，请在连接页关闭流式回答再试。");
        return out;
    }
    private volatile HttpURLConnection active;
    private volatile boolean stopped;
    void cancel(){
        stopped=true;HttpURLConnection c=active;
        if(c!=null)new Thread(c::disconnect,"StopRequest").start();
    }
    String ask(String address,String model,String key,String prompt,String question,List<String[]> recent)throws Failure{
        if(model.trim().isEmpty())throw new Failure("请填写模型名称。");
        if(key.contains("\r")||key.contains("\n"))throw new Failure("密钥中不能有换行。");
        HttpURLConnection c=null;
        try{
            String url=endpoint(address);
            JSONArray messages=new JSONArray();
            if(!prompt.isEmpty())messages.put(new JSONObject().put("role","system").put("content",prompt));
            for(String[] pair:recent){
                messages.put(new JSONObject().put("role","user").put("content",pair[0]));
                messages.put(new JSONObject().put("role","assistant").put("content",pair[1]));
            }
            Object payload=question;
            if(jpeg!=null){
                payload=new JSONArray().put(new JSONObject().put("type","text").put("text",question))
                 .put(new JSONObject().put("type","image_url").put("image_url",new JSONObject().put("url","data:image/jpeg;base64,"+jpeg)));
                jpeg=null;
            }
            messages.put(new JSONObject().put("role","user").put("content",payload));
            byte[] post=new JSONObject().put("model",model).put("messages",messages).put("stream",partial!=null).toString().getBytes(StandardCharsets.UTF_8);
            c=(HttpURLConnection)URI.create(url).toURL().openConnection();
            active=c;
            if(stopped)throw new Failure("已停止。");
            c.setUseCaches(false);c.setConnectTimeout(7000);c.setReadTimeout(27000);
            c.setInstanceFollowRedirects(false);c.setDoOutput(true);c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type","application/json; charset=utf-8");
            c.setRequestProperty("Accept",partial==null?"application/json":"text/event-stream, application/json");
            c.setRequestProperty("Cache-Control","no-store");
            if(!key.isEmpty())c.setRequestProperty("Authorization","Bearer "+key);
            c.setFixedLengthStreamingMode(post.length);
            if(stopped)throw new Failure("已停止。");
            try(OutputStream os=c.getOutputStream()){os.write(post);}
            int code=c.getResponseCode();
            if(code!=200){
                String why=code==401||code==403?"请核对 API Key 与模型权限。":code==404?"请核对接口路径或模型名。":code==429?"请求受限，请检查额度或稍后重试。":code/100==3?"不跟随重定向，请填最终地址。":"请核对模型和服务状态。";
                throw new Failure("HTTP "+code+" · "+why);
            }
            if(c.getContentType()!=null&&c.getContentType().toLowerCase(Locale.ROOT).contains("text/event-stream"))return stream(c.getInputStream());
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){
                    if(stopped)throw new Failure("已停止。");
                    if(bytes.size()+n>1024*1024)throw new Failure("接口返回内容过大。");
                    bytes.write(buf,0,n);
                }
            }
            return parse(bytes.toString("UTF-8"));
        }catch(Failure e){throw e;}
        catch(SocketTimeoutException e){throw new Failure("模型响应超时，请稍后重试。");}
        catch(javax.net.ssl.SSLException e){throw new Failure("TLS 连接失败，请检查服务证书。");}
        catch(JSONException e){throw new Failure("请使用兼容 Chat Completions 的接口。");}
        catch(Exception e){throw new Failure("无法连接模型，请检查网络和接口地址。");}
        finally{active=null;if(c!=null)c.disconnect();}
    }
}
