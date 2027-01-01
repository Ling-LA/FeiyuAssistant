package io.github.ling.echocheck;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.security.KeyStore;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

final class Config {
    static final String ALIAS="io.github.ling.echocheck.config.v1";
    String base="",model="",key="",keep="",prompt="回答简明自然，适合语音朗读。使用提问者的语言。不要假装执行手机或家居操作。";
    String ha="",haKey="",devices="";
    boolean voice=true,memory=false,enabled=false,dsh=true;
    boolean configured(){return !base.isEmpty()&&!model.isEmpty();}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("echo_private",Context.MODE_PRIVATE);}
    static SecretKey secret(boolean create)throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
        if(!create)throw new IllegalStateException();
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return gen.generateKey();
    }
    static Config load(Context c)throws Exception{
        SharedPreferences p=prefs(c);Config cfg=new Config();
        if(!p.contains("data"))return cfg;
        Cipher cp=Cipher.getInstance("AES/GCM/NoPadding");
        cp.init(Cipher.DECRYPT_MODE,secret(false),new GCMParameterSpec(128,Base64.decode(p.getString("iv",""),Base64.NO_WRAP)));
        JSONObject data=new JSONObject(new String(cp.doFinal(Base64.decode(p.getString("data",""),Base64.NO_WRAP)),StandardCharsets.UTF_8));
        cfg.base=data.getString("base");cfg.model=data.getString("model");cfg.key=data.getString("key");
        cfg.prompt=data.getString("prompt");cfg.keep=data.optString("keep","");cfg.voice=data.optBoolean("voice",true);
        cfg.memory=data.optBoolean("memory",false);cfg.enabled=data.optBoolean("enabled",false);
        cfg.dsh=data.optBoolean("dsh",true);
        cfg.ha=data.optString("ha","");cfg.haKey=data.optString("haKey","");cfg.devices=data.optString("devices","");
        return cfg;
    }
    void save(Context c)throws Exception{
        JSONObject d=new JSONObject().put("base",base).put("model",model).put("key",key)
            .put("prompt",prompt).put("keep",keep).put("voice",voice).put("memory",memory).put("enabled",enabled).put("dsh",dsh).put("ha",ha).put("haKey",haKey).put("devices",devices);
        Cipher cp=Cipher.getInstance("AES/GCM/NoPadding");
        cp.init(Cipher.ENCRYPT_MODE,secret(true));
        byte[] enc=cp.doFinal(d.toString().getBytes(StandardCharsets.UTF_8));
        if(!prefs(c).edit().putString("iv",Base64.encodeToString(cp.getIV(),Base64.NO_WRAP))
           .putString("data",Base64.encodeToString(enc,Base64.NO_WRAP)).commit())throw new IllegalStateException();
    }
    static void erase(Context c)throws Exception{
        prefs(c).edit().clear().commit();
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(ALIAS);
    }
}
