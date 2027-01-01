package io.github.ling.echocheck;

import android.content.Context;

final class Identity {
    static String nick(Context c){return Restore.pref(c).getString("assistantName","肥鱼");}
    static String replies(Context c){
        String raw=Restore.pref(c).getString("wakeReplies",null);
        if(raw!=null)return raw;
        String old=Restore.pref(c).getString("wakeAnswer","我在");
        if(!old.equals("我在"))return old;
        java.util.List<String> items=WakeReplies.parse(WakeReplies.DEFAULTS);
        items.removeIf(s->Router.normalize(s).contains(Listener.word(c)));
        return String.join("\n",items);
    }
    static String prompt(Context c){
        String n=nick(c);
        return "肥鱼".equals(n)?"":"\n用户为你设置的昵称是「"+n+"」。只有被问到名字时才需要说明。";
    }
    static void apply(Dashboard a,String name,String word,String reply,boolean spoken){
        java.util.List<String> items=WakeReplies.parse(reply);
        String error=WakeReplies.validate(name,word,items);
        if(error!=null){a.toast(error);return;}
        boolean changed=!word.equals(Listener.word(a));
        try{Listener.sequence(a,word);}
        catch(Exception e){a.toast("唤醒词中有本地模型不支持的发音，请换成常用汉字。");return;}
        Restore.pref(a).edit().putString("assistantName",name).putString("word",word)
            .putString("wakeReplies",String.join("\n",items)).remove("wakeAnswer").putBoolean("spokenWake",spoken).apply();
        Hub h=Hub.live;
        if(h!=null&&!h.dead){
            h.fish.prepareGreeting();
            if(changed&&h.mic!=null&&!h.mic.stop)h.mic.reloadWord=true;
        }
        a.hideKeyboard();a.showPage(0);a.toast("已保存 · "+name+"，唤醒词「"+word+"」");
        Run.note("IDENTITY_SAVED","已保存昵称和唤醒设置");
    }
}
