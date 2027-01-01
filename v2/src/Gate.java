package io.github.ling.echocheck;

import android.os.*;
import java.io.*;
import java.util.concurrent.TimeUnit;


public final class Gate extends Binder {
    private int app=-1;
    static final int ENGINE_STATUS=9,ENGINE_WAKE=10,ENGINE_TEST=11;
    static final String APP_ID="io.github.ling.echocheck";
    static final String DISPLAY_NAME="Feiyu local engine";
    private static int engineStatus()throws Exception{
        java.lang.Process pr=new ProcessBuilder("/system/bin/dumpsys","-t","2","activity","services",DshLink.PACKAGE).start();
        try(BufferedReader br=new BufferedReader(new InputStreamReader(pr.getInputStream()))){
            int result=EngineState.service(br);
            return pr.waitFor(1,TimeUnit.SECONDS)&&pr.exitValue()==0?result:EngineState.UNKNOWN;
        }finally{pr.destroy();}
    }
    // Only the public launcher of the paired package, on our own private display.
    // There is no generic command, component, query text, URI or shell input channel.
    private static int launchOn(int display,boolean testOnly)throws Exception{
        if(display<=0)return -2;
        java.lang.Process verify=new ProcessBuilder("/system/bin/dumpsys","-t","2","display").start();
        boolean valid=false;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(verify.getInputStream()))){
            String ln;
            while((ln=r.readLine())!=null){
                if(ln.contains("DisplayInfo{\""+DISPLAY_NAME+"\", displayId "+display+",")&&
                    ln.contains("FLAG_PRIVATE")&&ln.contains(APP_ID)){valid=true;break;}
            }
        }finally{verify.destroy();}
        if(!valid)return -3;
        if(testOnly)return 1;
        // The public launcher alias varies with the chosen DSH icon. Resolve it explicitly:
        // package-only MAIN fails Android's default-only resolution on this ROM.
        String launcher=null;
        java.lang.Process query=new ProcessBuilder("/system/bin/cmd","package","resolve-activity","--brief","--user","current",
            "-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-p",DshLink.PACKAGE).start();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(query.getInputStream()))){
            String ln;
            while((ln=r.readLine())!=null){
                if(ln.startsWith(DshLink.PACKAGE+"/.Launcher")&&ln.substring(DshLink.PACKAGE.length()+2).matches("Launcher(MistAlt|Mist|Night|Frost|Ink)"))
                    launcher=ln;
            }
        }finally{query.destroy();}
        if(launcher==null)return -8;
        java.lang.Process app=new ProcessBuilder("/system/bin/am","start","-W","--user","current",
            "--display",String.valueOf(display),"-f","0x18810000",
            "-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-n",launcher)
            .redirectErrorStream(true).start();
        try{
            if(!app.waitFor(12,TimeUnit.SECONDS))return -4;
            boolean ok=false;
            try(BufferedReader r=new BufferedReader(new InputStreamReader(app.getInputStream()))){
                String line;while((line=r.readLine())!=null){
                    if(line.startsWith("Status: ok"))ok=true;
                    if(line.startsWith("Error:")||line.contains("SecurityException")||line.contains("Permission Denial"))return -5;
                }
            }
            return ok&&app.exitValue()==0?1:-6;
        }finally{app.destroy();}
    }
    static final String DESC="io.github.ling.echocheck.Status";
    public Gate(){attachInterface(null,DESC);}
    private static int uid(String pkg) throws Exception {
        java.lang.Process pr=new ProcessBuilder("/system/bin/pm","list","packages","-U",pkg).start();
        try(BufferedReader br=new BufferedReader(new InputStreamReader(pr.getInputStream()))){
            String line,prefix="package:"+pkg+" uid:";
            while((line=br.readLine())!=null)if(line.startsWith(prefix))return Integer.parseInt(line.substring(prefix.length()).trim());
            return -1;
        }finally{pr.destroy();}
    }
    @Override protected boolean onTransact(int what, Parcel d, Parcel out, int flags) throws RemoteException {
        if(what==16777115){ System.exit(0); return true; }
        if(what!=1 && what!=7 && what!=8 && what!=ENGINE_STATUS && what!=ENGINE_WAKE && what!=ENGINE_TEST) return super.onTransact(what,d,out,flags);
        d.enforceInterface(DESC);
        int code=0;
        try {
            if(app<0)app=uid("io.github.ling.echocheck");
            if(app<0||Binder.getCallingUid()!=app)throw new SecurityException();
            if(what==ENGINE_STATUS||what==ENGINE_WAKE||what==ENGINE_TEST){
                if(android.os.Process.myUid()!=2000)throw new SecurityException();
                code=what==ENGINE_STATUS?engineStatus():launchOn(d.readInt(),what==ENGINE_TEST);
            }else if((what==7||what==8)&&android.os.Process.myUid()==2000){
                // A fixed read-only check. Only a boolean match leaves the service.
                ProcessBuilder check=new ProcessBuilder("/system/bin/dumpsys","-t","1","window","displays");
                java.lang.Process pr=check.start();
                try(BufferedReader br=new BufferedReader(new InputStreamReader(pr.getInputStream()))){
                    code=DockFocus.focused(br);
                }finally{pr.destroy();}
            }else if(android.os.Process.myUid()==2000)code=1;
        }catch(Exception ignored){code=-1;}
        out.writeNoException();out.writeInt(code);return true;
    }
    static int call(IBinder b,int what){return call(b,what,0);}
    static int call(IBinder b,int what,int displayId){
        if(b==null)return -1;
        Parcel a=Parcel.obtain(),r=Parcel.obtain();
        try {a.writeInterfaceToken(DESC);if(what==ENGINE_WAKE||what==ENGINE_TEST)a.writeInt(displayId);if(!b.transact(what,a,r,0))return -1;r.readException();return r.readInt();}
        catch(Exception e){return -1;}
        finally {a.recycle();r.recycle();}
    }
}
