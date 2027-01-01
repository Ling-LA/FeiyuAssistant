package io.github.ling.echocheck;

import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;
import org.json.*;
import android.content.*;
final class Weather {
    static JSONObject fetch(String address)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
        try{
            c.setConnectTimeout(5000);c.setReadTimeout(6500);c.setInstanceFollowRedirects(false);
            if(c.getResponseCode()!=200)throw new IOException();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))>0){out.write(b,0,n);if(out.size()>192000)throw new IOException();}
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{c.disconnect();}
    }
    static String condition(int n){
        return n==0?"晴":n<=2?"多云":n==3?"阴":n<50?"有雾":n<70?"有雨":n<80?"有雪":n<85?"阵雨":n<90?"阵雪":"雷雨";
    }
    static String report(JSONObject data,String label,int day)throws Exception{
        JSONObject d=data.getJSONObject("daily");
        return label+"，"+new String[]{"今天","明天","后天"}[day]+condition(d.getJSONArray("weather_code").getInt(day))+
            "，"+Math.round(d.getJSONArray("temperature_2m_min").getDouble(day))+" 到 "+Math.round(d.getJSONArray("temperature_2m_max").getDouble(day))+
            " 摄氏度，降水概率 "+d.getJSONArray("precipitation_probability_max").optInt(day,0)+"%。";
    }
    static String manual(Context c,String raw)throws Exception{
        String name=raw.replaceAll("^(请问|帮我|查询|查一下|看看|查看|告诉我|查查|查|请|预报)+","").replaceAll("今天|明天|后天|现在|今早|明早|今晚|明晚","")
            .replaceFirst("(的)?(天气|气温|会不会下雨|会下雨|有没有雨|下雨|冷不冷|温度).*","").trim();
        if(name.matches("这里|本地|当地|我这|外面|当前|这边|我们这|我这里|所在城市"))name="";
        if(name.isEmpty())name=Restore.pref(c).getString("weather_city","");
        if(name.isEmpty())throw new Phone.Problem("请在工具里设置城市，或说「成都明天天气」。只查询所说的城市。");
        if(!name.matches("[\\p{IsHan}a-zA-Z]{2,14}"))throw new Phone.Problem("请说清城市和日期。");
        int day=raw.contains("明")?1:raw.contains("后天")?2:0;
        try{
            String encoded=URLEncoder.encode(name,"UTF-8");
            JSONObject geo=fetch("https://geocoding-api.open-meteo.com/v1/search?count=1&language=zh&name="+encoded);
            if(!geo.has("results"))throw new Phone.Problem("没有查到该城市，请尝试市名或区县名。");
            JSONObject city=geo.getJSONArray("results").getJSONObject(0);
            double lat=city.getDouble("latitude"),lon=city.getDouble("longitude");
            String label=city.optString("name",name);
            JSONObject data=fetch("https://api.open-meteo.com/v1/forecast?timezone=auto&forecast_days=3&latitude="+lat+"&longitude="+lon+
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max");
            return report(data,label,day)+"\n来源 · Open-Meteo";
        }catch(Phone.Problem e){throw e;}catch(Exception e){throw new Phone.Problem("无法连接天气服务，请稍后再试。");}
    }
}
