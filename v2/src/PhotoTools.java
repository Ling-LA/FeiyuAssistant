package io.github.ling.echocheck;

import android.graphics.*;
import android.widget.*;
import static io.github.ling.echocheck.Run.*;

final class PhotoTools {
    static Bitmap transform(Bitmap input,int operation){
        if(operation==3){
            Bitmap out=Bitmap.createBitmap(input.getWidth(),input.getHeight(),Bitmap.Config.ARGB_8888);
            ColorMatrix color=new ColorMatrix();color.setSaturation(0);
            Paint p=new Paint();p.setColorFilter(new ColorMatrixColorFilter(color));
            new Canvas(out).drawBitmap(input,0,0,p);return out;
        }
        Matrix matrix=new Matrix();
        if(operation==2)matrix.setScale(-1,1);else matrix.setRotate(operation==1?90:-90);
        return Bitmap.createBitmap(input,0,0,input.getWidth(),input.getHeight(),matrix,true);
    }
    static void attach(SelectBox a,Bitmap source,ImageView preview){
        LinearLayout bar=a.buttons(a.sheet);
        a.place(bar,a.button("编辑",false,v->new FrostDialog.Builder(a).setTitle("编辑当前预览").setSymbol(Glass.EDIT)
            .setItems(new String[]{"向左旋转","向右旋转","水平镜像","黑白","还原"},(dlg,op)->{
                if(a.cut==null||a.sent||!Phone.unlocked(a))return;
                try{a.cut=op==4?source:transform(a.cut,op);preview.setImageBitmap(a.cut);}
                catch(RuntimeException|OutOfMemoryError e){Toast.makeText(a,"图片处理失败，请换一张小图。",Toast.LENGTH_SHORT).show();}
            }).show()),1);
        a.place(bar,a.button("另存副本",false,v->{
            Bitmap b=a.cut;if(b==null||!Phone.unlocked(a))return;
            new FrostDialog.Builder(a).setTitle("保存到相册？").setMessage("另存当前预览图（"+b.getWidth()+" × "+b.getHeight()+"），保留原图。")
                .setNegativeButton("取消",null).setPositiveButton("保存",(d,i)->PhoneSave.copy(a,"png","image/png",out->{
                    if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new java.io.IOException();
                })).show();
        }),1);
    }
}
