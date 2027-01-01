package io.github.ling.echocheck;

import java.io.*;

/** Distinguish a running engine from DSH's remote, companion and access services. */
final class EngineState {
    static final int UNKNOWN=-1,STOPPED=0,RUNNING=1,STARTING=2,DORMANT=3;
    static final long RECENT=22_000L, START_TIMEOUT=45_000L, CLAIM_TIMEOUT=15_000L, COOLDOWN=45_000L;
    static int service(BufferedReader input)throws IOException{
        boolean header=false,found=false,inside=false;
        int result=STOPPED;
        for(String s;(s=input.readLine())!=null;){
            String line=s.trim();
            if(line.startsWith("ACTIVITY MANAGER SERVICES"))header=true;
            if(line.contains("Permission Denial")||line.contains("DUMP TIMEOUT")||line.contains("DUMP FAILED"))return UNKNOWN;
            if(line.startsWith("* ServiceRecord{")){
                inside=line.contains(" io.github.ccch1mneyyy.dsh_app/.runtime.DshService ")||
                       line.contains(" io.github.ccch1mneyyy.dsh_app/io.github.ccch1mneyyy.dsh_app.runtime.DshService ");
                if(inside)found=true;
            }else if(inside&&line.startsWith("isForeground=true"))result=RUNNING;
        }
        if(!header)return UNKNOWN;
        return found&&result==STOPPED?STARTING:result;
    }
    static boolean recent(long stamp,long now){return stamp>0&&now>=stamp&&now-stamp<RECENT;}
    static boolean canLaunch(int status,boolean enabled,boolean paired,boolean unlocked,boolean linked,
                             boolean live,long previous,long now){
        return (status==STOPPED||status==DORMANT)&&enabled&&paired&&unlocked&&linked&&!live&&
            (previous==0||now-previous>=COOLDOWN);
    }
}
