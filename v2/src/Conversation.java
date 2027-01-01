package io.github.ling.echocheck;

/** Preferences control future wakes. Ending one conversation never changes them. */
final class Conversation {
    static final String ENABLED="handsFree", IDLE="handsFreeIdle";
    static final int[] TIMES={15,30,60,120};
    static long waitMs(int seconds){
        for(int item:TIMES)if(item==seconds)return item*1000L;
        return 30000;
    }
    static boolean enable(String n){
        return n.matches("(打开|开启|进入|开始|保持|启用)(常驻)?(连续对话|连续对话模式|陪伴模式)");
    }
    static boolean disable(String n){
        return n.matches("(好了|好的|请|那就|现在|帮我)?(关闭|禁用|关掉|取消)(常驻)?(连续对话|连续对话模式|陪伴模式)(吧|了|啦|啊|谢谢)?");
    }
    static boolean end(String n){
        return n.matches("(好了|好的|请|那就|现在|帮我)?(结束|停止|关闭|退出)(本次|当前|这次|本轮)?(对话|连续对话|连续对话模式|陪伴模式|聊天)(吧|了|啦|啊|谢谢)?|不用了|再见|停一下|结束对话谢谢|结束会话|挂断对话");
    }
    static boolean quickEnd(String n){
        if(n.isEmpty()||disable(n)||enable(n))return false;
        return end(n)||n.matches("结束|退出|退下|拜拜|就这样|可以了|结束通话|挂断|不用再听了|停止聆听|别听了");
    }
    static boolean expired(long now,long deadline,boolean speech){
        return !speech&&deadline!=0&&now>=deadline;
    }
}
