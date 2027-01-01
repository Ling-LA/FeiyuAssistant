package io.github.ling.echocheck;

import android.app.Activity;
import android.content.Intent;

/** Only reachable from the user tapping the recovery notification. */
public final class Resume extends Activity {
    boolean once;
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(!focus||once)return;once=true;
        if(Restore.enabled(this)&&Restore.pref(this).getBoolean("listening",false)&&checkSelfPermission("android.permission.RECORD_AUDIO")==0){
            startForegroundService(new Intent(this,Hub.class).setAction("listen"));
        }else startActivity(new Intent(this,Dashboard.class));
        finish();
    }
}
