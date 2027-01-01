package io.github.ling.echocheck;

import android.os.CancellationSignal;
import org.json.*;
import java.util.*;
import static io.github.ling.echocheck.Run.*;

/** Two-step MCP reads. The paired client receives no matches before on-device approval. */
final class Shares {
    private static String token="",owner="",value="";
    private static long end;
    static synchronized void clear(){token=owner=value="";end=0;}
    static String access(Hub h,String name,JSONObject p,boolean approved)throws Exception{
        String action=p.optString("action",""),query=p.optString("query","").trim();
        if(!Phone.unlocked(h))throw new Phone.Problem("请先解锁。");
        if(action.equals("collect")&&!approved){
            synchronized(Shares.class){
                if(now()>end){clear();throw new Phone.Problem("未获授权或请求已过期。");}
                if(token.isEmpty()||!owner.equals(name)||!token.equals(p.optString("ticket")))throw new Phone.Problem("回执无效。");
                if(value.isEmpty())return "等待机主确认，暂时不要重复调用。";
                String data=value;clear();return data;
            }
        }
        if(!action.equals("search")||query.length()<2||query.length()>64||query.matches(".*[\\p{Cc}].*"))
            throw new Phone.Problem("请输入 2 到 64 字的查找词。");
        boolean files=name.equals("echo_files");
        if(!approved){
            String id=UUID.randomUUID().toString();
            JSONObject saved=Phone.obj("action","search","query",query,"ticket",id);
            String msg=h.confirm("允许已配对的 DSH Go 读取"+(files?"最多五个文件名及匹配摘要":"最多三条记事的文字")+"？可能发送给其模型。\n关键词 · "+query,name,saved);
            synchronized(Shares.class){token=id;owner=name;value="";end=now()+135000;}
            return msg+" 确认后仅用 collect 取一次。ticket="+id;
        }
        String data;
        if(!files)data=Memo.find(h,query);
        else{
            Catalog c=Catalog.get(h);if(!c.enabled())throw new Phone.Problem("文件检索未开启。");
            LinkedHashMap<Long,String> hits=new LinkedHashMap<>();
            for(boolean body:new boolean[]{true,false})for(FileLookup.Hit hit:FileLookup.find(c,new FileLookup.Term(query),body,0,new CancellationSignal())){
                if(hits.size()>=5)break;
                hits.putIfAbsent(hit.id,hit.name+" "+hit.place+" "+hit.excerpt);
            }
            data=hits.isEmpty()?"未找到匹配。":String.join("\n",hits.values());
        }
        synchronized(Shares.class){
            if(!Phone.unlocked(h)||now()>end||!token.equals(p.optString("ticket")))throw new Phone.Problem("请重新请求。");
            value=data.substring(0,Math.min(2500,data.length()));end=now()+60000;
        }
        return "已允许 DSH Go 在一分钟内读取这一次结果。";
    }
}
