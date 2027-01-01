package io.github.ling.echocheck;

import android.content.*;
import android.provider.MediaStore;
import android.net.Uri;
import android.widget.Toast;
import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import static io.github.ling.echocheck.Run.*;

final class PhoneSave {
    interface Writer{void write(OutputStream out)throws Exception;}
    static void copy(Context context,String ext,String mime,Writer body){
        if(!Phone.unlocked(context))return;
        Context c=context.getApplicationContext();
        io.execute(()->{
            boolean picture=mime.startsWith("image/");
            ContentResolver r=c.getContentResolver();
            Uri u=null;
            String name="Feiyu-"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmssSSS"))+"."+ext;
            String dir=(picture?"Pictures":"Download")+"/肥鱼助手/";
            try{
                if(!Phone.unlocked(c))return;
                ContentValues values=new ContentValues();
                values.put("_display_name",name);values.put("mime_type",mime);
                values.put("relative_path",dir);values.put("is_pending",1);
                u=r.insert(picture?MediaStore.Images.Media.EXTERNAL_CONTENT_URI:MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
                if(u==null)throw new IOException();
                try(OutputStream stream=r.openOutputStream(u)){if(stream==null)throw new IOException();body.write(stream);}
                values.clear();values.put("is_pending",0);
                if(r.update(u,values,null,null)!=1)throw new IOException();
                ui.post(()->Toast.makeText(c,"已另存到 "+dir+name,Toast.LENGTH_LONG).show());
                note("EXPORT_OK","副本已保存");
            }catch(Exception e){
                if(u!=null)try{r.delete(u,null,null);}catch(Exception ignored){}
                ui.post(()->Toast.makeText(c,"保存失败，请检查可用空间。",Toast.LENGTH_LONG).show());
            }
        });
    }
}
