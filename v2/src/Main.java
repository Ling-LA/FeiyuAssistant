package io.github.ling.echocheck;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** No UI, never the settings task. Keep the existing launcher shortcut and assistant component. */
public final class Main extends Activity {
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        String action=getIntent().getAction();
        try{
            if(Intent.ACTION_ASSIST.equals(action)){
                Run.note("ASSIST_INTENT","收到系统助理请求");
                Hub h=Hub.live;
                if(h!=null&&h.mic!=null)h.activate();
                else if(checkSelfPermission("android.permission.RECORD_AUDIO")==0&&Phone.unlocked(this))
                    startForegroundService(new Intent(this,Hub.class).setAction("assist"));
                else android.widget.Toast.makeText(this,"请先解锁并在肥鱼助手中启用麦克风。",android.widget.Toast.LENGTH_SHORT).show();
            }else{
                startActivity(new Intent(this,Dashboard.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
            }
        }catch(RuntimeException e){Run.note("ASSIST_DENIED","请在肥鱼助手中开启服务");}
        finally{finish();overridePendingTransition(0,0);}
    }
}
