package io.github.ling.echocheck;

import android.app.*;
import android.content.*;
import android.os.*;
import android.net.Uri;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.database.Cursor;
import android.widget.*;
import android.view.WindowManager;

public final class Handoff extends Activity {
    String action,target,body;
    static void begin(Context c,String action,String who,String value){
        try{
            c.startActivity(new Intent(c,Handoff.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("action",action).putExtra("target",who).putExtra("body",value));
        }catch(RuntimeException x){Toast.makeText(c,"请先允许后台弹出界面",Toast.LENGTH_SHORT).show();}
    }
    void end(String t){Toast.makeText(this,t,Toast.LENGTH_LONG).show();finish();}
    public void onCreate(Bundle b){
        super.onCreate(b);
        if(!io.github.ling.echocheck.Phone.unlocked(this)){finish();return;}
        action=getIntent().getStringExtra("action");target=getIntent().getStringExtra("target");body=getIntent().getStringExtra("body");
        if(action==null||b!=null){finish();return;}
        if(action.equals("bluetooth")){
            if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)!=0)
                requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT},3);
            else enableBluetooth();
            return;
        }
        if(action.startsWith("torch")||action.equals("photo")){
            if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0)requestPermissions(new String[]{android.Manifest.permission.CAMERA},1);
            else accepted();
            return;
        }
        if(!action.equals("dial")&&!action.equals("sms")){finish();return;}
        if(target.matches("[+]?[0-9]{3,18}")){review(target,"");return;}
        new FrostDialog.Builder(this).setTitle("请核对联系人 · "+target).setMessage("在系统联系人中选定号码，肥鱼只读取你选择的这一项。")
            .setNegativeButton("取消",(d,w)->finish()).setPositiveButton("选择号码",(d,w)->{
                try{startActivityForResult(new Intent(Intent.ACTION_PICK,Phone.CONTENT_URI),2);}catch(Exception e){end("没有可用的联系人选择器");}
            }).setOnCancelListener(d->finish()).show();
    }
    public void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=2||result!=RESULT_OK||data==null||data.getData()==null||!io.github.ling.echocheck.Phone.unlocked(this)){finish();return;}
        try(Cursor c=getContentResolver().query(data.getData(),new String[]{Phone.NUMBER,Phone.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()){String n=c.getString(0).replaceAll("[() -]","");
                if(n.matches("[+]?[0-9]{3,18}")){review(n,c.getString(1));return;}}
        }catch(Exception ignored){}
        end("无法取得选中的号码");
    }
    void review(String number,String name){
        boolean sms=action.equals("sms");
        FrostDialog d=new FrostDialog.Builder(this).setTitle(sms?"短信草稿":"核对号码")
            .setMessage(name+"  "+number+"\n"+body+"\n\n"+(sms?"仅打开短信编辑页，发送需本人操作。":"仅打开拨号盘，拨打需本人操作。"))
            .setPositiveButton(sms?"打开短信":"打开拨号盘",(v,i)->{
                if(!io.github.ling.echocheck.Phone.unlocked(this)){finish();return;}
                try{
                    Intent intent=sms?new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",number,null)).putExtra("sms_body",body)
                        :new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",number,null));
                    startActivity(intent);finish();
                }catch(Exception ex){end("没有可用的应用");}
            }).setNegativeButton("取消",(v,i)->finish()).setOnCancelListener(v->finish()).create();
        d.show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(grants.length==0||grants[0]!=0){end("没有获得授权，操作未执行");return;}
        if(code==3)enableBluetooth();else if(code==1)accepted();
    }
    void enableBluetooth(){
        try{startActivity(new Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE));finish();}
        catch(Exception e){end("请在系统蓝牙设置中开启");}
    }
    void accepted(){
        if(!io.github.ling.echocheck.Phone.unlocked(this)){finish();return;}
        if(action.equals("torchTest")){new TorchTest(this).start();finish();return;}
        if(action.equals("photo")){SelectBox.photo(this,true);finish();return;}
        try{end(Extras.torch(this,action.equals("torchOn")));}catch(Exception ex){end("闪光灯不可用，操作未完成");}
    }
}
