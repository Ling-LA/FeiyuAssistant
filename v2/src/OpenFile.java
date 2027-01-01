package io.github.ling.echocheck;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;

/** Only user-selected rows get a temporary read grant. No directory grants. */
public final class OpenFile extends ContentProvider {
    static final String AUTH="io.github.ling.echocheck.open";
    static Uri uri(FileLookup.Hit h){return new Uri.Builder().scheme("content").authority(AUTH).appendPath(""+h.id).appendPath(h.name).build();}
    static String mime(String name){
        String m=MimeTypeMap.getSingleton().getMimeTypeFromExtension(SearchText.ext(name));
        if(m==null&&SearchText.document(SearchText.ext(name)))m="text/plain";
        return m==null?"application/octet-stream":m;
    }
    private File resolve(Uri uri)throws FileNotFoundException{
        if(uri.getPathSegments().size()!=2||!AUTH.equals(uri.getAuthority()))throw new FileNotFoundException();
        long token=Binder.clearCallingIdentity();
        try{
            Catalog cat=Catalog.get(getContext());
            if(!cat.enabled()||!Phone.unlocked(getContext()))throw new FileNotFoundException();
            try(Cursor c=cat.data().rawQuery("SELECT path,bytes,mtime FROM files WHERE id=? AND name=? AND kind<>5",
                new String[]{uri.getPathSegments().get(0),uri.getLastPathSegment()})){
                if(c.moveToFirst()){
                    File f=new File(c.getString(0));
                    if(cat.usable(f)&&f.isFile()&&f.length()==c.getLong(1)&&f.lastModified()/1000==c.getLong(2)/1000)return f;
                }
            }
        }catch(RuntimeException ignored){}finally{Binder.restoreCallingIdentity(token);}
        throw new FileNotFoundException();
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri u){return mime(u.getLastPathSegment()==null?"":u.getLastPathSegment());}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        File f=resolve(u);long token=Binder.clearCallingIdentity();
        try{return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);}finally{Binder.restoreCallingIdentity(token);}
    }
    @Override public Cursor query(Uri u,String[] columns,String selection,String[] args,String sort){
        try{
            File f=resolve(u);
            if(columns==null)columns=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
            MatrixCursor c=new MatrixCursor(columns);MatrixCursor.RowBuilder row=c.newRow();
            for(String name:columns){
                if(OpenableColumns.DISPLAY_NAME.equals(name))row.add(f.getName());
                else if(OpenableColumns.SIZE.equals(name))row.add(f.length());else row.add(null);
            }
            return c;
        }catch(Exception ignored){return null;}
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String a,String[] b){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String a,String[] b){throw new UnsupportedOperationException();}
}
