package io.github.ling.echocheck;

import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Paired loopback RPC. The MCP bearer never grants access to this channel. */
final class LocalLink {
    static final LinkedHashMap<String,Long> seen=new LinkedHashMap<>();
    static synchronized void acceptOnce(String iv,long time)throws Exception{
        long now=System.currentTimeMillis();
        if(time<now-30000||time>now+30000||seen.containsKey(iv))throw new SecurityException();
        seen.values().removeIf(t->t<now-30000);
        if(seen.size()>=256)throw new SecurityException();
        seen.put(iv,time);
    }
    static String call(Hub hub,JSONObject wire)throws Exception{
        String key=BundleFile.store(hub).getString("worker","");
        if(key.isEmpty())throw new SecurityException();
        SecretKeySpec sk=new SecretKeySpec(Base64.getUrlDecoder().decode(key),"AES");
        Base64.Decoder dec=Base64.getDecoder();Base64.Encoder enc=Base64.getEncoder();
        byte[] iv=dec.decode(wire.getString("iv"));
        if(iv.length!=12)throw new SecurityException();
        String nonce=enc.encodeToString(iv);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,sk,new GCMParameterSpec(128,iv));
        c.updateAAD("feiyu/request/v1".getBytes(UTF_8));
        JSONObject q=new JSONObject(new String(c.doFinal(dec.decode(wire.getString("data"))),UTF_8));
        acceptOnce(nonce,q.getLong("time"));
        BundleFile.paired(hub);
        JSONObject result=TaskBridge.exchange(hub,q);
        c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,sk);
        c.updateAAD(("feiyu/reply/v1/"+nonce).getBytes(UTF_8));
        return Phone.obj("iv",enc.encodeToString(c.getIV()),"data",enc.encodeToString(c.doFinal(result.toString().getBytes(UTF_8)))).toString();
    }
}
