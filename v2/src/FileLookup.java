package io.github.ling.echocheck;

import android.database.*;
import android.content.ContentValues;
import android.database.sqlite.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class FileLookup {
    static final int PAGE=36;
    static final String cols="f.id,f.path,f.name,f.kind,f.bytes,f.mtime";
    static final class Hit {
        final long id,bytes,mtime;
        final String path,name;
        int kind;
        String place="",excerpt="";
        Hit(Cursor c){id=c.getLong(0);path=c.getString(1);name=c.getString(2);kind=c.getInt(3);bytes=c.getLong(4);mtime=c.getLong(5);}
    }
    static final class Term {
        final String normalized,path;
        final boolean trash;
        final long after,before;
        final int kind;
        Term(String raw){
            String query=SearchText.fold(raw);
            trash=query.equals("回收站")||query.startsWith("回收站 ")||query.contains("/.globaltrash")||query.contains("/.trash");
            if(query.equals("回收站")||query.startsWith("回收站 "))query=query.substring(3).trim();
            int k=-1;int space=query.indexOf(' ');
            String first=space<0?query:query.substring(0,space);
            k=SearchText.filter(first);
            if(k>=0&&space>=0)query=query.substring(space+1).trim();else if(k>=0)query="";
            if(first.equals("文件")&&space>0)query=query.substring(space+1).trim();
            DateFilter date=new DateFilter(query,java.time.LocalDate.now());after=date.after;before=date.before;
            query=date.term;
            if(k<0&&after>0){
                int sp=query.indexOf(' ');int cat=SearchText.filter(sp<0?query:query.substring(0,sp));
                if(cat>=0){k=cat;query=sp<0?"":query.substring(sp+1);}
            }
            normalized=SearchText.keys(query);kind=k;
            path=query.contains("/")||normalized.isEmpty()&&!query.isEmpty()?query:"";
        }
    }
    static void create(SQLiteDatabase d){
        d.execSQL("CREATE TABLE IF NOT EXISTS labels(id INTEGER PRIMARY KEY, val TEXT UNIQUE, flat TEXT NOT NULL)");
        d.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS tags USING fts4(terms)");
        d.execSQL("CREATE INDEX IF NOT EXISTS by_leaf ON files(leaf)");
        d.execSQL("CREATE INDEX IF NOT EXISTS by_parent ON files(parent)");
        d.execSQL("CREATE INDEX IF NOT EXISTS by_kind ON files(kind,state,mtime DESC)");
        d.execSQL("CREATE TRIGGER IF NOT EXISTS drop_tags AFTER DELETE ON labels BEGIN DELETE FROM tags WHERE docid=OLD.id; END");
    }
    static long label(SQLiteDatabase db,String key){
        try(Cursor c=db.rawQuery("SELECT id FROM labels WHERE val=?",new String[]{key})){if(c.moveToFirst())return c.getLong(0);}
        ContentValues v=new ContentValues();String flat=SearchText.keys(key);v.put("val",key);v.put("flat",flat);
        long id=db.insertOrThrow("labels",null,v);
        db.execSQL("INSERT INTO tags(docid,terms) VALUES(?,?)",new Object[]{id,SearchText.grams(flat,false)});return id;
    }
    static String labelFilter(Term q,ArrayList<String> args){
        String where="";
        if(q.normalized.length()>=2){
            args.add(SearchText.grams(q.normalized,true));
            where="id IN (SELECT docid FROM tags WHERE terms MATCH ?) AND ";
        }
        args.add(q.normalized);return "SELECT id FROM labels WHERE "+where+"instr(flat,?)>0";
    }
    static List<Hit> find(Catalog cat,Term q,boolean body,int offset,CancellationSignal kill){
        List<Hit> items=new ArrayList<>();
        if(!cat.enabled()||body&&!q.path.isEmpty()||q.normalized.isEmpty()&&(body||q.kind<0&&q.path.isEmpty()&&!q.trash&&q.after==0))return items;
        SQLiteDatabase db=cat.data();
        String bin="(instr(f.path||'/', '/.globalTrash/')>0 OR instr(f.path||'/', '/.Trash/')>0 OR instr(f.path||'/', '/.trash/')>0 OR instr(f.path, '/.trashed-')>0)";
        String type=(q.kind<0?"":" AND f.kind="+q.kind)+(q.trash?" AND ":" AND NOT ")+bin;
        if(q.after>0)type+=" AND f.mtime>="+q.after+" AND f.mtime<"+q.before;
        ArrayList<String> args=new ArrayList<>();
        String sql;
        if(body){
            String match="";
            if(q.normalized.length()>=2){
                match="p.id IN (SELECT docid FROM words WHERE terms MATCH ?) AND ";args.add(SearchText.grams(q.normalized,true));
            }
            args.add(q.normalized);
            sql="SELECT "+cols+",p.body,p.place FROM parts p JOIN files f ON f.id=p.fileid WHERE "+match+
                "instr(p.flat,?)>0 AND (f.state IN(1,2) OR p.place IN ('手动标签','识物推测'))"+type+" GROUP BY f.id ORDER BY f.mtime DESC";
        }else if(!q.path.isEmpty()){
            args.add(q.path);
            sql="SELECT "+cols+" FROM files f WHERE instr(lower(f.path),?)>0"+type+" ORDER BY f.mtime DESC";
        }else if(q.normalized.isEmpty()){
            sql="SELECT "+cols+" FROM files f WHERE 1=1"+type+" ORDER BY f.mtime DESC";
        }else{
            String filter=labelFilter(q,args);
            sql="WITH hits AS ("+filter+"), found AS (SELECT id,0 priority FROM files WHERE leaf IN hits UNION ALL SELECT id,1 priority FROM files WHERE parent IN hits) "+
                "SELECT "+cols+" FROM found h JOIN files f ON h.id=f.id JOIN labels n ON f.leaf=n.id WHERE 1=1"+type+" GROUP BY f.id "+
                "ORDER BY min(h.priority),CASE WHEN n.flat=? THEN 0 WHEN instr(n.flat,?)=1 THEN 1 ELSE 2 END, f.mtime DESC";
            args.add(q.normalized);args.add(q.normalized);
        }
        sql+=" LIMIT "+(PAGE+1)+" OFFSET "+Math.max(0,offset);
        try(Cursor c=db.rawQuery(sql,args.toArray(new String[0]),kill)){
            while(c.moveToNext()){
                kill.throwIfCanceled();Hit h=new Hit(c);
                if(body){
                    String t=c.getString(6).replaceAll("[\\p{Cc}\\s]+"," ");h.place=c.getString(7);
                    int ix=SearchText.fold(t).indexOf(q.normalized);
                    int start=Math.max(0,Math.min(t.length(),ix-30));
                    h.excerpt=(start>0?"…":"")+t.substring(start,Math.min(t.length(),start+155))+(t.length()>start+155?"…":"");
                }
                items.add(h);
            }
        }
        return items;
    }
}
