package io.github.ling.echocheck;

import java.io.BufferedReader;
import java.io.IOException;

/** Use the first display's focus metadata only. Fail closed on missing or ambiguous data. */
final class DockFocus {
    static boolean matches(BufferedReader in)throws IOException{
        return matches(in,true);
    }
    static boolean matches(BufferedReader in,boolean search)throws IOException{
        return focused(in)==(search?7:8);
    }
    static int focused(BufferedReader in)throws IOException{
        Integer overlay=null;Boolean home=null;
        for(int n=0;n<160;n++){
            String row=in.readLine();if(row==null)break;
            String line=row.trim();
            if(line.startsWith("mCurrentFocus=")){
                if(!line.startsWith("mCurrentFocus=Window{"))return 0;
                overlay=line.endsWith(" u0 LauncherOverlayWindow:com.android.quicksearchbox}")?7:
                    line.endsWith(" u0 com.miui.home/com.miui.home.launcher.Launcher}")?8:0;
            }else if(line.startsWith("mFocusedApp=")){
                home=line.startsWith("mFocusedApp=ActivityRecord{")&&line.contains(" u0 com.miui.home/.launcher.Launcher ");
            }
            if(overlay!=null&&home!=null)return home?overlay:0;
        }
        return 0;
    }
}
