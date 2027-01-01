package io.github.ling.echocheck;

import org.json.*;
import java.util.*;
import java.util.regex.*;
import static io.github.ling.echocheck.Run.*;

final class HomeExtra {
    static boolean handle(Hub h,String n,boolean voice){
        Matcher m=Pattern.compile("^(?:将|把)?(.{1,25}?)(?:的)?(亮度|风速)(?:调到|调成|设为|设置为|调整到|调至)(?:百分之)?([零一二两三四五六七八九十百0-9]+)%?$").matcher(n);
        if(m.matches()){
            h.work("HOME_LEVEL",()->run(h,Phone.obj("action",m.group(2).equals("亮度")?"brightness":"speed","alias",m.group(1)).put("level",IntentWords.number(m.group(3))),false),voice);
            return true;
        }
        Matcher group=Pattern.compile("^(?:把)?(打开|关闭|关掉)(.{1,12}?)(?:的)?(?:全部|所有)(灯|风扇)$").matcher(n);
        if(group.matches()){
            h.work("HOME_GROUP",()->run(h,Phone.obj("action",group.group(1).equals("打开")?"room_on":"room_off","alias",group.group(2),"kind",group.group(3)),false),voice);
            return true;
        }
        return false;
    }
    static String run(Hub h,JSONObject args,boolean approved)throws Exception{
        String name=args.getString("alias"),mode=args.getString("action");
        Map<String,String> map=Phone.devices(cfg.devices);
        if(mode.equals("brightness")||mode.equals("speed")){
            int percent=args.getInt("level");String id=map.get(name);boolean light=mode.equals("brightness");
            if(id==null||!id.startsWith(light?"light.":"fan.")||percent<1||percent>100)throw new Phone.Problem("请核对设备别名、类型与 1 到 100 的百分比。");
            if(!approved)return h.confirm(name+(light?"亮度":"风速")+" · "+percent+"%","local_home",args.put("_id",id));
            if(!id.equals(args.getString("_id")))throw new Phone.Problem("设备绑定已更改。");
            Config c=cfg;
            if(c.haKey.isEmpty()||c.ha.isEmpty())throw new Phone.Problem("请先配置 Home Assistant。");
            Phone.request(c,light?"/api/services/light/turn_on":"/api/services/fan/set_percentage",
                Phone.obj("entity_id",id).put(light?"brightness_pct":"percentage",percent).toString());
            Thread.sleep(600);
            JSONObject state=new JSONObject(Phone.request(c,"/api/states/"+id,null));
            int observed=state.getJSONObject("attributes").optInt(light?"brightness":"percentage",-1);
            if(observed<0)return "已请求调整，设备没有返回百分比。";
            int actual=light?Math.round(observed*100f/255f):observed;
            return name+"当前为百分之"+actual;
        }
        if(!mode.matches("room_on|room_off")||name.length()<2||!args.optString("kind").matches("灯|风扇"))throw new Phone.Problem("请指定房间和灯或风扇。");
        Map<String,String> selected=new TreeMap<>();
        for(Map.Entry<String,String> row:map.entrySet())
            if(row.getKey().startsWith(name)&&row.getValue().startsWith(args.getString("kind").equals("灯")?"light.":"fan."))selected.put(row.getKey(),row.getValue());
        if(selected.isEmpty()||selected.size()>10)throw new Phone.Problem("请检查房间前缀，单次可控 1 到 10 台设备。");
        String action=mode.equals("room_on")?"on":"off";
        if(!approved)return h.confirm((action.equals("on")?"打开":"关闭")+" · "+String.join("、",selected.keySet()),"local_home",args.put("_group",selected.toString()));
        if(!selected.toString().equals(args.optString("_group")))throw new Phone.Problem("房间设备已变化，请重新请求。");
        StringJoiner out=new StringJoiner("。");
        for(String alias:selected.keySet()){
            if(!Phone.unlocked(h)||!selected.get(alias).equals(Phone.devices(cfg.devices).get(alias)))break;
            try{out.add(h.phone.home(action,alias,true,false));}catch(Exception e){out.add(alias+"未确认");}
        }
        return out.toString();
    }
}
