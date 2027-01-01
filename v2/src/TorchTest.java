package io.github.ling.echocheck;

import android.content.*;
import android.hardware.camera2.*;
import android.widget.Toast;
import static io.github.ling.echocheck.Run.*;

final class TorchTest extends CameraManager.TorchCallback {
    private final Context c;
    private final CameraManager cam;
    private String id;
    private boolean requested,seen,off,closed;
    private final Runnable extinguish=()->turnOff();
    private final Runnable deadline=()->{
        if(requested)turnOff();
        if(!closed)end("TORCH_UNCHECKED","无法自动核对，请检查手电筒状态");
    };
    TorchTest(Context ctx){c=ctx.getApplicationContext();cam=c.getSystemService(CameraManager.class);}
    void start(){
        try{
            for(String n:cam.getCameraIdList()){
                CameraCharacteristics info=cam.getCameraCharacteristics(n);
                if(Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))&&Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(info.get(CameraCharacteristics.LENS_FACING))){id=n;break;}
            }
            if(id==null)throw new Exception();
            cam.registerTorchCallback(this,ui);ui.postDelayed(deadline,3700);
        }catch(Exception e){end("TORCH_NOT_READY","闪光灯暂不可用");}
    }
    void turnOff(){
        if(closed||!requested)return;
        try{off=true;cam.setTorchMode(id,false);}catch(Exception ignored){}
    }
    @Override public void onTorchModeChanged(String cameraId,boolean enabled){
        if(closed||!cameraId.equals(id))return;
        if(!requested){
            if(enabled){end("TORCH_PRE_ON","手电筒已开启，未改变原状态");return;}
            try{
                requested=true;ui.postDelayed(extinguish,950);
                cam.setTorchMode(id,true);
            }catch(Exception x){turnOff();end("TORCH_UNAVAILABLE","闪光灯不可用");}
        }else if(enabled){seen=true;note("TORCH_ON_CONFIRMED","监测到手电筒亮起");}
        else if(off||seen)end(seen?"TORCH_OFF_CONFIRMED":"TORCH_UNCHECKED",seen?"手电筒已亮起并恢复关闭":"没有观察到亮灯");
    }
    void end(String code,String msg){
        if(closed)return;closed=true;ui.removeCallbacks(deadline);ui.removeCallbacks(extinguish);
        try{cam.unregisterTorchCallback(this);}catch(Exception ignored){}
        note(code,msg);Toast.makeText(c,msg,Toast.LENGTH_SHORT).show();
    }
}
