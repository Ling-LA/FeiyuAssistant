package io.github.ling.echocheck;

import android.app.*;
import android.database.*;
import android.database.sqlite.*;
import android.widget.*;
import android.content.*;
import android.view.*;
import java.io.File;
import static io.github.ling.echocheck.Run.*;

final class MediaTags {
    static void guess(Finder a,FileLookup.Hit hit){
        io.execute(()->{
            try(Scenes scene=new Scenes(a)){
                String text="";
                try(Cursor c=a.catalog.data().rawQuery("SELECT id,path,kind,bytes,mtime FROM files WHERE id=?",new String[]{""+hit.id})){
                    if(c.moveToFirst()){
                        Catalog.Source item=new Catalog.Source(c);
                        if(!a.catalog.usable(item.file)||!Phone.unlocked(a))throw new Exception();
                        text=scene.label(item);
                    }
                }
                String result=text.trim().isEmpty()?"没有把握辨认这张图片。":text;
                ui.post(()->{if(!a.isFinishing()&&Phone.unlocked(a))Organizer.safe(new FrostDialog.Builder(a).setTitle("本机推测 · 仅供参考").setMessage(result)
                  .setNegativeButton("关闭",null).setPositiveButton("编辑标签",(d,i)->edit(a,hit)));});
            }catch(Throwable error){ui.post(()->Toast.makeText(a,"无法识别这张图片",Toast.LENGTH_SHORT).show());}
        });
    }
    static void edit(Finder a,FileLookup.Hit hit){
        io.execute(()->{
            try{
                String text="";
                try(Cursor c=a.catalog.data().rawQuery("SELECT body FROM parts WHERE fileid=? AND place='手动标签' LIMIT 1",new String[]{""+hit.id})){
                    if(c.moveToFirst())text=c.getString(0);
                }
                String old=text;
                ui.post(()->{
                    if(a.isFinishing()||!Phone.unlocked(a))return;
                    EditText e=new EditText(a);e.setText(old);e.setSaveEnabled(false);e.setHint("例如 海边 家人 青岛");e.setMaxLines(4);
                    Organizer.safe(new FrostDialog.Builder(a).setTitle("本机检索标签").setView(e)
                        .setMessage("只写入搜索索引，清空索引或文件变化后标签会被移除。")
                        .setNegativeButton("取消",null).setPositiveButton("保存",(x,y)->{
                            String s=e.getText().toString().trim();
                            if(s.length()>250){Toast.makeText(a,"请使用 250 字以内的标签",Toast.LENGTH_SHORT).show();return;}
                            io.execute(()->save(a,hit,s));
                        }));
                });
            }catch(Exception ex){error(a);}
        });
    }
    static void error(Finder a){ui.post(()->Toast.makeText(a,"无法修改标签，请重试",Toast.LENGTH_SHORT).show());}
    static void save(Finder a,FileLookup.Hit hit,String text){
        try{
            File f=new File(hit.path);if(!Phone.unlocked(a)||!a.catalog.usable(f)||f.length()!=hit.bytes||f.lastModified()/1000!=hit.mtime/1000)throw new Exception();
            SQLiteDatabase db=a.catalog.data();
            db.beginTransactionNonExclusive();
            try{
                if(DatabaseUtils.longForQuery(db,"SELECT count(*) FROM files WHERE id=? AND path=?",new String[]{""+hit.id,hit.path})!=1)throw new Exception();
                db.delete("parts","fileid=? AND place='手动标签'",new String[]{""+hit.id});
                String key=SearchText.keys(text);
                if(!key.isEmpty()){
                    ContentValues v=new ContentValues();v.put("fileid",hit.id);v.put("body",text);v.put("flat",key);v.put("place","手动标签");
                    long id=db.insertOrThrow("parts",null,v);
                    db.execSQL("INSERT INTO words(docid,terms) VALUES(?,?)",new Object[]{id,SearchText.grams(key,false)});
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            a.catalog.changed++;
            ui.post(()->{if(!a.isFinishing()){Toast.makeText(a,"已保存到本机",Toast.LENGTH_SHORT).show();a.update();}});
        }catch(Exception e){error(a);}
    }
}
