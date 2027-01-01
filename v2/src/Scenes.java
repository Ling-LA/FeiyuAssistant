package io.github.ling.echocheck;

import android.content.*;
import android.graphics.*;
import android.media.*;
import android.database.*;
import android.database.sqlite.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import org.tensorflow.lite.Interpreter;
import static io.github.ling.echocheck.Run.*;

final class Scenes implements AutoCloseable {
    final Interpreter model;
    final ArrayList<String> labels=new ArrayList<>();
    final int side;
    final boolean signed,outSigned;
    final ByteBuffer frame,results;
    Scenes(Context c)throws Exception{
        try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getAssets().open("scene-labels.txt"),"UTF-8"))){
            for(String l;(l=r.readLine())!=null;)labels.add(l);
        }
        ByteBuffer data;
        try(InputStream in=c.getAssets().open("scene.tflite")){
            byte[] bytes=in.readAllBytes();data=ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());
            data.put(bytes);data.rewind();
        }
        model=new Interpreter(data,new Interpreter.Options().setNumThreads(1));
        model.allocateTensors();
        int[] shape=model.getInputTensor(0).shape();side=shape[1];
        signed=model.getInputTensor(0).dataType().name().equals("INT8");
        outSigned=model.getOutputTensor(0).dataType().name().equals("INT8");
        if(shape.length!=4||shape[2]!=side||model.getInputTensor(0).numBytes()!=side*side*3||model.getOutputTensor(0).numBytes()!=labels.size())throw new IOException("model shape");
        frame=ByteBuffer.allocateDirect(side*side*3).order(ByteOrder.nativeOrder());
        results=ByteBuffer.allocateDirect(labels.size()).order(ByteOrder.nativeOrder());
    }
    public void close(){model.close();}
    static String tag(int n){
        if(n<8||n>=389&&n<=397)return "鱼 海洋 动物";
        if(n>=7&&n<=24||n>=80&&n<=100||n>=127&&n<=146)return "鸟 动物";
        if(n>=151&&n<=268)return "狗 小狗 宠物 犬";
        if(n>=281&&n<=285)return "猫 小猫 宠物";
        if(n>=277&&n<=280)return "狐狸 动物";
        if(n>=294&&n<=297)return "熊 动物";
        if(n>=321&&n<=326)return "蝴蝶 昆虫";
        if(n>=922&&n<=969)return "美食 食物 "+(n>=948&&n<=957?"水果 ":"")+(n==963?"披萨":n==949?"草莓":n==950?"橙子":"");
        if(n>=984&&n<=986)return "花 鲜花";
        switch(n){
            case 330:return "兔子";case 335:return "松鼠";case 385:case 386:return "大象";
            case 387:case 388:return "熊猫 动物";case 402:case 546:return "吉他 乐器";
            case 404:return "飞机 客机";case 414:return "背包 书包";case 417:return "气球";
            case 429:return "棒球";case 430:return "篮球";case 805:return "足球";
            case 444:case 671:return "自行车 单车";case 453:case 454:case 917:case 921:return "书 书籍";
            case 466:case 565:case 705:return "火车 高铁";case 468:case 609:case 817:case 436:return "汽车 车";
            case 483:return "城堡 建筑";case 487:return "手机";case 497:case 668:return "建筑";
            case 508:return "电脑 键盘";case 527:case 620:case 664:case 681:case 782:return "电脑 屏幕";
            case 650:return "麦克风";case 654:case 779:case 874:return "公交车 巴士";
            case 732:case 759:return "相机";case 762:return "餐厅 饭店";case 821:case 839:return "桥 大桥";
            case 970:return "高山 雪山";case 972:return "山 崖";case 973:return "海底 珊瑚";
            case 975:return "湖边 湖泊 水面";case 976:case 977:case 978:return "海边 沙滩 海滩 大海";
            case 979:return "山谷 山";case 980:return "火山";case 982:return "婚礼 新郎";
            default:return "";
        }
    }
    String classify(Bitmap bitmap){
        Bitmap b=Bitmap.createScaledBitmap(bitmap,side,side,true);
        int[] pixels=new int[side*side];b.getPixels(pixels,0,side,0,0,side,side);
        if(bitmap!=b)b.recycle();
        frame.clear();results.clear();int shift=signed?128:0;
        for(int color:pixels)for(int n=16;n>=0;n-=8)frame.put((byte)(((color>>n)&255)-shift));
        frame.rewind();model.run(frame,results);
        int[] top={-1,-1,-1},value={-1,-1,-1};
        for(int i=0;i<labels.size();i++){
            int v=outSigned?results.get(i)+128:results.get(i)&255;
            for(int j=0;j<3;j++)if(v>value[j]){
                for(int k=2;k>j;k--){top[k]=top[k-1];value[k]=value[k-1];}
                top[j]=i;value[j]=v;break;
            }
        }
        LinkedHashSet<String> words=new LinkedHashSet<>();
        for(int j=0;j<3;j++)if(value[j]>=(j==0?22:32)){words.add(tag(top[j]));words.add(labels.get(top[j]));}
        return String.join(" ",words).trim();
    }
    String label(Catalog.Source s)throws Exception{
        Bitmap bmp;
        if(s.kind==4){
            MediaMetadataRetriever r=new MediaMetadataRetriever();
            try{
                r.setDataSource(s.file.getPath());
                long ms=Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                bmp=r.getScaledFrameAtTime(ms*500,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,side,side);
            }finally{r.release();}
        }else bmp=ImageDecoder.decodeBitmap(ImageDecoder.createSource(s.file),(d,info,src)->{
            d.setTargetSize(side,side);d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        if(bmp==null)throw new IOException();
        try{return classify(bmp);}finally{bmp.recycle();}
    }
    static void create(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS visuals(fileid INTEGER PRIMARY KEY,state INTEGER)");
        db.execSQL("CREATE TRIGGER IF NOT EXISTS remove_visual AFTER DELETE ON files BEGIN DELETE FROM visuals WHERE fileid=OLD.id; END");
    }
    static boolean pending(SQLiteDatabase db){
        return DatabaseUtils.longForQuery(db,"SELECT EXISTS(SELECT 1 FROM files WHERE kind IN (2,4) AND bytes>0 AND id NOT IN (SELECT fileid FROM visuals))",null)>0;
    }
    static void process(Catalog cat,SQLiteDatabase db)throws Exception{
        cat.phase="正在本机识别照片和视频";
        int done=0,tagged=0;
        long t=now();
        try(Scenes scenes=new Scenes(cat.ctx)){
            while(cat.ready()&&!cat.redo&&cat.prefs.getBoolean("objects",false)){
                if(!cat.changes.isEmpty()){cat.applyUpdates(db);cat.count(db);}
                List<Catalog.Source> rows=new ArrayList<>();
                try(Cursor c=db.rawQuery("SELECT id,path,kind,bytes,mtime FROM files WHERE kind IN (2,4) AND bytes>0 AND id NOT IN (SELECT fileid FROM visuals) ORDER BY mtime DESC LIMIT 96",null)){
                    while(c.moveToNext())rows.add(new Catalog.Source(c));
                }
                if(rows.isEmpty())break;
                for(Catalog.Source s:rows){
                    cat.check();if(!cat.prefs.getBoolean("objects",false))return;
                    int state=0;
                    try{
                        if(!cat.usable(s.file))throw new IOException();
                        String text=scenes.label(s);
                        if(s.file.length()!=s.bytes||s.file.lastModified()/1000!=s.mtime/1000)throw new IOException();
                        if(!text.isEmpty()){
                            db.delete("parts","fileid=? AND place='识物推测'",new String[]{""+s.id});
                            new Catalog.Sink(cat,db,s.id).write(text,"识物推测");state=1;tagged++;
                        }
                    }catch(InterruptedException x){throw x;}catch(Exception e){state=2;}
                    db.execSQL("INSERT OR REPLACE INTO visuals(fileid,state) VALUES(?,?)",new Object[]{s.id,state});
                    done++;
                    if(done%25==0||done==1){
                        cat.phase="本机识物 · 本轮 "+done+" 项";cat.changed++;
                        if(now()-t>20000||done==1){t=now();note("SCENES_"+done+"_LABELED_"+tagged,"");}
                    }
                    if(cat.batteryTemp>=380)Thread.sleep(160);
                }
            }
        }
        note("SCENES_FINISHED_"+done+"_LABELED_"+tagged,"");
    }
}
