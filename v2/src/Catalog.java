package io.github.ling.echocheck;

import android.app.job.*;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.os.*;
import android.os.storage.*;
import android.system.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static io.github.ling.echocheck.Run.*;

final class Catalog {
    final Context ctx;
    final SharedPreferences prefs;
    static final int ONCE=8814,PERIODIC=8815;
    static volatile Catalog singleton;
    static synchronized Catalog get(Context c){if(singleton==null)singleton=new Catalog(c.getApplicationContext());return singleton;}
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final AtomicBoolean running=new AtomicBoolean();
    volatile boolean stop,force,erasing,redo;
    volatile String phase="";
    volatile long total,complete,pending,partial,skipped,empty,missed;
    volatile long changed;
    volatile long lastCount;
    private SQLiteDatabase storage;
    Catalog(Context c){
        ctx=c;prefs=ctx.getSharedPreferences("catalog_v1",0);
        filenamesMs=prefs.getLong("namesMs",0);total=prefs.getLong("total",0);complete=prefs.getLong("complete",0);pending=prefs.getLong("pending",0);
        partial=prefs.getLong("partial",0);skipped=prefs.getLong("skipped",0);empty=prefs.getLong("empty",0);missed=prefs.getLong("missed",0);
    }
    boolean allowed(){return Environment.isExternalStorageManager();}
    boolean enabled(){return allowed()&&prefs.getBoolean("enabled",false)&&!erasing;}
    boolean paused(){return prefs.getBoolean("paused",false);}
    File dataFile(){return new File(ctx.getNoBackupFilesDir(),"search-v1.db");}
    synchronized SQLiteDatabase data(){
        if(!enabled())throw new IllegalStateException();
        if(storage!=null&&storage.isOpen())return storage;
        SQLiteDatabase d=SQLiteDatabase.openOrCreateDatabase(dataFile(),null);
        d.enableWriteAheadLogging();try(Cursor c=d.rawQuery("PRAGMA secure_delete=ON",null)){c.moveToFirst();}
        d.execSQL("CREATE TABLE IF NOT EXISTS files(id INTEGER PRIMARY KEY AUTOINCREMENT,path TEXT NOT NULL UNIQUE,name TEXT,leaf INTEGER,parent INTEGER,kind INTEGER,mtime INTEGER,bytes INTEGER,seen INTEGER,state INTEGER)");
        d.execSQL("CREATE INDEX IF NOT EXISTS by_size ON files(kind,bytes)");
        d.execSQL("CREATE INDEX IF NOT EXISTS by_state ON files(state,mtime DESC)");
        d.execSQL("CREATE TABLE IF NOT EXISTS parts(id INTEGER PRIMARY KEY,fileid INTEGER,body TEXT,flat TEXT,place TEXT)");
        d.execSQL("CREATE INDEX IF NOT EXISTS by_file ON parts(fileid)");
        d.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS words USING fts4(terms)");
        d.execSQL("CREATE TRIGGER IF NOT EXISTS drop_terms AFTER DELETE ON parts BEGIN DELETE FROM words WHERE docid=OLD.id; END");
        d.execSQL("CREATE TRIGGER IF NOT EXISTS drop_parts AFTER DELETE ON files BEGIN DELETE FROM parts WHERE fileid=OLD.id; END");
        FileLookup.create(d);Scenes.create(d);storage=d;return d;
    }
    void schedule(boolean one){
        if(!enabled()||paused())return;
        try{
            JobInfo.Builder b=new JobInfo.Builder(one?ONCE:PERIODIC,new ComponentName(ctx,IndexJob.class))
                .setRequiresCharging(true).setRequiresStorageNotLow(true).setPersisted(true);
            if(one)b.setMinimumLatency(45000);else b.setPeriodic(6*3600000L);
            ctx.getSystemService(JobScheduler.class).schedule(b.build());
        }catch(Exception ignored){}
    }
    void start(boolean full,boolean battery){
        if(!allowed()||erasing)return;
        prefs.edit().putBoolean("enabled",true).putBoolean("paused",false).apply();
        if(battery)force=true;
        if(full||watches.isEmpty())redo=true;
        schedule(false);
        if(!running.get())stop=false;
        launch(false,null);
    }
    void resume(){
        if(!enabled()||paused())return;
        if(watches.isEmpty())redo=true;
        schedule(false);launch(false,null);
    }
    void retry(boolean videos){
        if(!enabled()||running.get())return;
        worker.execute(()->{
            try{
                SQLiteDatabase db=data();
                if(videos)db.execSQL("UPDATE files SET state=0 WHERE kind=4 AND state=5 AND bytes>0");
                else db.execSQL("UPDATE files SET state=0 WHERE state=3");
                count(db);ui.post(()->{if(enabled()&&!paused())start(false,false);});
            }catch(Exception e){note("INDEX_RETRY_ERROR","无法更新队列");}
        });
    }
    void pause(){
        stopWatching();prefs.edit().putBoolean("paused",true).apply();stop=true;force=false;
        JobScheduler j=ctx.getSystemService(JobScheduler.class);j.cancel(ONCE);j.cancel(PERIODIC);
    }
    void erase(){
        erasing=true;pause();prefs.edit().putBoolean("enabled",false).apply();changed++;
        worker.execute(()->{
            synchronized(this){
                if(storage!=null){storage.close();storage=null;}
                SQLiteDatabase.deleteDatabase(dataFile());prefs.edit().clear().commit();
                identical.clear();filenamesMs=0;total=complete=partial=skipped=empty=missed=pending=0;phase="";redo=false;erasing=false;changed++;
            }
            note("INDEX_REMOVED","文件索引已清除，原文件不变");
        });
    }
    volatile int thermal,batteryTemp;
    volatile boolean plugged;
    volatile long powerChecked;
    synchronized void refreshPower(){
        if(powerChecked>0&&now()-powerChecked<2500)return;
        Intent b=ctx.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        plugged=b!=null?b.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0:ctx.getSystemService(BatteryManager.class).isCharging();
        batteryTemp=b==null?0:b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,0);
        thermal=ctx.getSystemService(PowerManager.class).getCurrentThermalStatus();
        powerChecked=now();
    }
    void powerChanged(boolean connected){
        powerChecked=0;
        if(!connected)force=false;
        else ui.postDelayed(()->{if(enabled()&&!paused()&&!running.get())launch(false,null);},1500);
    }
    boolean charging(){refreshPower();return plugged;}
    boolean live(){return !stop&&enabled()&&!paused()&&!Thread.currentThread().isInterrupted();}
    boolean ready(){
        if(interruptIndex||!live())return false;
        refreshPower();
        return (force||plugged)&&thermal<PowerManager.THERMAL_STATUS_SEVERE&&batteryTemp<415;
    }
    void check()throws InterruptedException{
        if(!ready()||redo)throw new InterruptedException();
        Hub h=Hub.live;
        while(h!=null&&!h.dead&&(h.processing||h.greeting||h.speaking||now()<h.captureUntil)){
            Thread.sleep(240);if(!ready()||redo)throw new InterruptedException();
        }
    }
    boolean launch(boolean full,Runnable end){
        if(!enabled()||paused()||!running.compareAndSet(false,true))return false;
        stop=false;
        worker.execute(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            boolean retry=false;
            try{
                SQLiteDatabase db=data();
                do{
                    boolean rescan=full||redo||filenamesMs==0||System.currentTimeMillis()-prefs.getLong("scanned",0)>6*3600000L;
                    redo=false;
                    if(rescan)scan(db);else installWatchers(db);
                    applyUpdates(db);
                    count(db);if(!live())break;
                    if(pending>0&&ready()&&!redo)digest(db);
                    if(prefs.getBoolean("objects",false)&&ready()&&!redo&&Scenes.pending(db))Scenes.process(this,db);
                    count(db);
                    fullDone();
                    if(prefs.getBoolean("objects",false)&&Scenes.pending(db)&&!ready())phase="本机识物等待电源或降温";
                }while(live()&&redo);
                retry=pending>0||redo||prefs.getBoolean("objects",false)&&Scenes.pending(db);
            }catch(InterruptedException|ExecutionException x){if(!phase.startsWith("剩余空间")&&!paused())fullDone();if(x instanceof ExecutionException&&!(x.getCause() instanceof InterruptedException)){phase="解析中断，可重新扫描";note("INDEX_ERROR_"+x.getCause().getClass().getSimpleName().toUpperCase(Locale.ROOT),"");}retry=true;}
            catch(Throwable x){phase="索引中断，可点重新扫描";note("CATALOG_ERROR_"+x.getClass().getSimpleName().toUpperCase(Locale.ROOT),"索引遇到问题");retry=true;}
            finally{
                if(retry&&live()&&ctx.getSystemService(JobScheduler.class).getPendingJob(ONCE)==null)schedule(true);
                running.set(false);force=false;changed++;
                if(end!=null)ui.post(end);
                if(!changes.isEmpty()&&live())ui.postDelayed(reload,900);
                if(redo&&enabled()&&!paused()&&!erasing)launch(false,null);
            }
        });
        return true;
    }
    void fullDone(){
        phase=pending==0?"本轮扫描结束":!charging()&&!force?"等待接通电源继续":thermal>=PowerManager.THERMAL_STATUS_SEVERE||batteryTemp>=415?"等待设备降温后继续":"待继续提取正文";
        note("FILES_"+total+"_DONE_"+complete+"_LEFT_"+pending+"_PART_"+partial+"_FAIL_"+skipped+"_NO_TEXT_"+empty+"_DENIED_"+missed,"");
    }
    String status(){
        if(erasing)return "正在清除本机索引";
        if(!allowed())return "尚未获得所有文件访问权限";
        if(!enabled())return "尚未开启本地文件检索";
        String s=paused()?"已暂停":phase.isEmpty()?"等待扫描":phase;
        String head=filenamesMs>0&&!phase.startsWith("正在扫描")?"文件名和路径  "+total+" 项  ·  "+String.format(Locale.ROOT,"%.2f 秒",filenamesMs/1000f)+"\n":"已扫描 "+total+" 项\n";
        if(slots>0&&!paused()&&readCount>0&&now()-indexStart>2000)s="本地提取  ·  "+String.format(Locale.ROOT,"%.1f 项/秒",1000.0*readCount/(now()-indexStart));
        return head+s+"\n有正文 "+complete+"   待处理 "+pending+"   未读出文字 "+empty+
            "\n部分读取 "+partial+"   解析失败 "+skipped+"   无法访问 "+missed;
    }
    ArrayList<File> roots(){
        ArrayList<File> r=new ArrayList<>();
        for(StorageVolume v:ctx.getSystemService(StorageManager.class).getStorageVolumes()){
            File root=v.getDirectory();
            if(root!=null&&(Environment.MEDIA_MOUNTED.equals(v.getState())||Environment.MEDIA_MOUNTED_READ_ONLY.equals(v.getState())))r.add(root);
        }
        if(r.isEmpty())r.add(Environment.getExternalStorageDirectory());
        return r;
    }
    boolean usable(File f){
        if(!enabled())return false;
        try{
            if(!f.getCanonicalFile().equals(f.getAbsoluteFile())||!f.canRead())return false;
            for(File root:roots())if(f.getPath().startsWith(root.getPath()+"/")){
                String rel=f.getPath().substring(root.getPath().length()+1).toLowerCase(Locale.ROOT);
                return !rel.equals("android/data")&&!rel.equals("android/obb")&&!rel.startsWith("android/data/")&&!rel.startsWith("android/obb/");
            }
        }catch(IOException ignored){}
        return false;
    }
    long num(SQLiteDatabase d,String sql){return DatabaseUtils.longForQuery(d,sql,null);}
    synchronized void count(SQLiteDatabase db){
        long[] sums=new long[6];long all=0;
        try(Cursor c=db.rawQuery("SELECT state,count(*) FROM files GROUP BY state",null)){
            while(c.moveToNext()){long n=c.getLong(1);all+=n;int k=c.getInt(0);if(k>=0&&k<6)sums[k]=n;}
        }
        total=all;pending=sums[0];complete=sums[1];partial=sums[2];skipped=sums[3];empty=sums[4];lastCount=now();
        prefs.edit().putLong("total",total).putLong("pending",pending).putLong("complete",complete).putLong("partial",partial)
            .putLong("skipped",skipped).putLong("empty",empty).putLong("missed",missed).apply();changed++;
    }
    final ConcurrentHashMap<String,FileObserver> watches=new ConcurrentHashMap<>();
    final Set<String> changes=ConcurrentHashMap.newKeySet();
    final Runnable reload=()->{if(!changes.isEmpty()&&enabled()&&!paused())launch(false,null);};
    void watch(File dir){
        if(watches.size()>=1024||watches.containsKey(dir.getPath()))return;
        try{
            FileObserver obs=new FileObserver(dir,FileObserver.CREATE|FileObserver.CLOSE_WRITE|FileObserver.MOVED_FROM|FileObserver.MOVED_TO|FileObserver.DELETE){
                public void onEvent(int code,String path){
                    if(path==null||path.contains("/")||stop||erasing)return;
                    File f=new File(dir,path);
                    if(f.getPath().endsWith("/Android/data")||f.getPath().endsWith("/Android/obb"))return;
                    if(changes.size()<2000)changes.add(f.getPath());else redo=true;
                    ui.removeCallbacks(reload);ui.postDelayed(reload,1250);
                }
            };
            if(watches.putIfAbsent(dir.getPath(),obs)==null)obs.startWatching();
        }catch(Exception ignored){}
    }
    void stopWatching(){
        ui.removeCallbacks(reload);for(FileObserver a:watches.values())a.stopWatching();watches.clear();changes.clear();
    }
    void installWatchers(SQLiteDatabase d){
        if(!watches.isEmpty())return;
        for(File r:roots())watch(r);
        try(Cursor c=d.rawQuery("SELECT path FROM files WHERE kind=5 ORDER BY length(path),mtime DESC LIMIT 1024",null)){
            while(c.moveToNext()&&live())watch(new File(c.getString(0)));
        }
    }
    static SQLiteStatement writer(SQLiteDatabase d){
        return d.compileStatement("INSERT INTO files(path,name,leaf,parent,kind,mtime,bytes,seen,state) VALUES(?,?,?,?,?,?,?,?,?)");
    }
    void putFile(SQLiteDatabase d,SQLiteStatement insert,File f,boolean dir,StructStat st,long t,long parent){
        String name=f.getName(),path=f.getAbsolutePath();int k=dir?5:SearchText.kind(name);
        insert.bindString(1,path);insert.bindString(2,name);
        insert.bindLong(3,FileLookup.label(d,name));insert.bindLong(4,parent);
        insert.bindLong(5,k);insert.bindLong(6,st.st_mtime*1000);insert.bindLong(7,st.st_size);insert.bindLong(8,t);
        insert.bindLong(9,st.st_size>0&&k!=5&&SearchText.extract(k,path)?0:5);insert.executeInsert();
    }
    void applyUpdates(SQLiteDatabase d){
        if(changes.isEmpty()||!live())return;
        try(SQLiteStatement insert=writer(d)){
            String[] paths=changes.toArray(new String[0]);d.beginTransactionNonExclusive();
            try{
                for(String path:paths){
                    if(!live())break;
                    if(!changes.remove(path))continue;
                    File f=new File(path);
                    boolean exists=f.exists();
                    if(!exists||f.isDirectory()){
                        d.delete("files","path=? OR (path>=? AND path<?)",new String[]{path,path+"/",path+"0"});
                        if(exists&&usable(f))redo=true;
                    }else if(usable(f))try{
                        StructStat st=Os.lstat(path);
                        if(!OsConstants.S_ISREG(st.st_mode))continue;
                        d.delete("files","path=?",new String[]{path});
                        putFile(d,insert,f,false,st,System.currentTimeMillis(),FileLookup.label(d,f.getParent()));
                    }catch(ErrnoException ignored){}
                }
                d.setTransactionSuccessful();
            }finally{d.endTransaction();}
            changed++;note("FILES_DELTA_"+paths.length,"");
        }
    }
    void scan(SQLiteDatabase d)throws Exception{
        long startMs=now();boolean fresh=num(d,"SELECT count(*) FROM files")==0;
        phase="正在扫描文件名与路径";long t=System.currentTimeMillis(),n=0;missed=0;
        ArrayDeque<File> dirs=new ArrayDeque<>(roots());
        note("CATALOG_SCAN","正在建立共享文件索引");
        SQLiteStatement insert=writer(d);
        SQLiteStatement touch=d.compileStatement("UPDATE files SET seen=? WHERE id=?");
        d.beginTransactionNonExclusive();
        try{
            while(!dirs.isEmpty()&&live()){
                File parent=dirs.removeFirst();File[] fs=parent.listFiles();
                if(fs==null){missed++;continue;}
                watch(parent);long parentId=FileLookup.label(d,parent.getAbsolutePath());
                for(File f:fs){
                    if(stop||erasing)break;
                    String path=f.getAbsolutePath();
                    if(path.endsWith("/Android/data")||path.endsWith("/Android/obb")){missed++;continue;}
                    StructStat st;
                    try{st=Os.lstat(path);}catch(Exception e){missed++;continue;}
                    boolean dir=OsConstants.S_ISDIR(st.st_mode);
                    if(!dir&&!OsConstants.S_ISREG(st.st_mode))continue;
                    if(dir)dirs.addLast(f);
                    long modified=st.st_mtime*1000;
                    n++;long old=-1;boolean unchanged=false;
                    if(!fresh)try(Cursor c=d.rawQuery("SELECT id,mtime,bytes,kind FROM files WHERE path=?",new String[]{path})){
                        if(c.moveToFirst()){old=c.getLong(0);unchanged=dir?c.getInt(3)==5:c.getLong(1)==modified&&c.getLong(2)==st.st_size&&c.getInt(3)!=5;}
                    }
                    if(unchanged){touch.bindLong(1,t);touch.bindLong(2,old);touch.executeUpdateDelete();}
                    else{
                        if(old!=-1)d.delete("files","id=?",new String[]{""+old});
                        putFile(d,insert,f,dir,st,t,parentId);
                    }
                    if(n%3500==0)note("INDEX_SCANNED_"+n,"");
                    if(n%350==0){
                        d.setTransactionSuccessful();d.endTransaction();total=n;changed++;
                        d.beginTransactionNonExclusive();
                        if(!live())break;
                    }
                }
            }
            if(live()&&n>0){
                d.delete("files","seen<>?",new String[]{""+t});
                d.execSQL("DELETE FROM labels WHERE id NOT IN (SELECT leaf FROM files UNION SELECT parent FROM files)");
                filenamesMs=now()-startMs;prefs.edit().putLong("scanned",t).putLong("namesMs",filenamesMs).apply();
            }
            d.setTransactionSuccessful();
        }finally{d.endTransaction();insert.close();touch.close();}
        note("FILES_SCAN_"+n+"_DENIED_"+missed+"_MS_"+(now()-startMs),"本次扫描 "+n+" 个文件和目录");
    }
    static final class Source {
        long id,bytes,mtime;int kind;File file;
        Source(Cursor c){id=c.getLong(0);file=new File(c.getString(1));kind=c.getInt(2);bytes=c.getLong(3);mtime=c.getLong(4);}
    }
    final Set<Long> busyIds=new HashSet<>();
    volatile boolean interruptIndex;
    volatile long indexStart,readCount;
    volatile int slots;
    long lastReport;
    volatile long filenamesMs;
    final long[] processed=new long[5];
    synchronized Source take(SQLiteDatabase db,int lane){
        int[] kinds=lane==0?new int[]{1,2}:lane==1?new int[]{3,4,1,2}:new int[]{2,1};
        for(int k:kinds){
            try(Cursor c=db.rawQuery("SELECT id,path,kind,bytes,mtime FROM files WHERE state=0 AND kind=? ORDER BY mtime DESC LIMIT 6",new String[]{""+k})){
                while(c.moveToNext())if(busyIds.add(c.getLong(0)))return new Source(c);
            }
        }
        return null;
    }
    synchronized void reportProgress(boolean done){
        long t=now();
        if(done||t-lastReport>=30000){
            note("CONTENT_MS_"+(t-indexStart)+"_READ_"+readCount+"_DOC_"+processed[1]+"_PIC_"+processed[2]+"_AUDIO_"+(processed[3]+processed[4])+"_REUSED_"+reused.get()+"_LEFT_"+pending,"");
            lastReport=t;
            prefs.edit().putLong("complete",complete).putLong("pending",pending).putLong("partial",partial).putLong("empty",empty).putLong("skipped",skipped).apply();
        }
        if(t-lastCount>=4500){lastCount=t;changed++;}
    }
    synchronized void mark(SQLiteDatabase d,Source s,int status){
        if(d.update("files",state(status),"id=?",new String[]{""+s.id})==0){
            d.delete("parts","fileid=?",new String[]{""+s.id});return;
        }
        pending=Math.max(0,pending-1);if(status==1)complete++;else if(status==2)partial++;else if(status==3)skipped++;else empty++;
        processed[s.kind]++;readCount++;reportProgress(false);
    }
    ContentValues state(int code){ContentValues values=new ContentValues();values.put("state",code);return values;}
    // Only compare small media with a size collision. Never read every large item twice.
    final ConcurrentHashMap<String,Long> identical=new ConcurrentHashMap<>();
    final AtomicLong reused=new AtomicLong();
    String duplicateKey(SQLiteDatabase d,Source s)throws Exception{
        if((s.kind!=2&&s.kind!=3)||s.bytes>8L*1024*1024)return null;
        if(DatabaseUtils.longForQuery(d,"SELECT EXISTS(SELECT 1 FROM files WHERE kind=? AND bytes=? AND id<>? LIMIT 1)",
            new String[]{""+s.kind,""+s.bytes,""+s.id})==0)return null;
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        byte[] b=new byte[65536];int n;
        try(InputStream stream=new FileInputStream(s.file)){
            long bytes=0;
            while((n=stream.read(b))>0){bytes+=n;if(bytes>s.bytes)return null;md.update(b,0,n);}
            if(bytes!=s.bytes)return null;
        }finally{Arrays.fill(b,(byte)0);}
        return s.kind+":"+android.util.Base64.encodeToString(md.digest(),android.util.Base64.NO_WRAP);
    }
    boolean reuse(SQLiteDatabase d,Long from,Sink sink)throws Exception{
        if(from==null||from==sink.file)return false;
        try(Cursor c=d.rawQuery("SELECT body,place FROM parts WHERE place NOT IN ('手动标签','识物推测') AND fileid IN (SELECT id FROM files WHERE id=? AND state=1) ORDER BY id",new String[]{""+from})){
            while(c.moveToNext())sink.write(c.getString(0),c.getString(1));
        }
        if(sink.written==0)return false;
        reused.incrementAndGet();
        return true;
    }
    void lane(SQLiteDatabase d,int id)throws Exception{
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        Extract ex=new Extract(this);
        try{
            while(ready()&&!redo&&!interruptIndex){
                if(ctx.getNoBackupFilesDir().getUsableSpace()<2147483648L){phase="剩余空间不足，已停止提取";interruptIndex=true;break;}
                Hub h=Hub.live;
                if(h!=null&&(h.greeting||h.speaking||h.processing||h.editing||now()<h.captureUntil)){Thread.sleep(320);continue;}
                if(id>=2&&(thermal>=PowerManager.THERMAL_STATUS_MODERATE||batteryTemp>=390))break;
                Source s=take(d,id);if(s==null)break;
                try{
                    int status=3;String key=null;Sink sink=new Sink(this,d,s.id);
                    d.delete("parts","fileid=? AND place NOT IN ('手动标签','识物推测')",new String[]{""+s.id});
                    try{
                        if(usable(s.file)){
                            try{key=duplicateKey(d,s);}catch(IOException ignored){}
                            if(key==null||!reuse(d,identical.get(key),sink))ex.run(s,sink);
                            status=sink.partial?2:sink.written>0?1:4;
                        }
                    }catch(InterruptedException e){throw e;}
                    catch(Exception|OutOfMemoryError ignored){status=sink.written>0?2:3;}
                    check();
                    if(!s.file.exists()||s.file.length()!=s.bytes||s.file.lastModified()/1000!=s.mtime/1000){status=3;d.delete("parts","fileid=?",new String[]{""+s.id});}
                    mark(d,s,status);
                    if(key!=null&&status==1&&identical.size()<32000)identical.put(key,s.id);
                }finally{synchronized(this){busyIds.remove(s.id);}}
            }
        }finally{ex.close();}
    }
    void digest(SQLiteDatabase d)throws Exception{
        phase="本地提取 · 文件名已可搜";
        int n=Math.max(2,Math.min(4,Runtime.getRuntime().availableProcessors()/2));
        slots=n;indexStart=lastReport=now();readCount=0;reused.set(0);Arrays.fill(processed,0);interruptIndex=false;
        ExecutorService pool=Executors.newFixedThreadPool(n);
        ArrayList<Future<?>> tasks=new ArrayList<>();
        note("CONTENT_LANES_"+n+"_LEFT_"+pending,"");
        try{
            for(int i=0;i<n;i++){
                final int id=i;
                tasks.add(pool.submit(()->{lane(d,id);return null;}));
            }
            pool.shutdown();
            while(!pool.awaitTermination(1200,TimeUnit.MILLISECONDS)){
                if(live()&&!redo&&!changes.isEmpty()){applyUpdates(d);count(d);}
                reportProgress(false);
                for(Future<?> f:tasks)if(f.isDone()&&!f.isCancelled())f.get();
            }
            for(Future<?> f:tasks)f.get();
        }finally{
            interruptIndex=true;
            pool.shutdownNow();
            while(!pool.awaitTermination(800,TimeUnit.MILLISECONDS)){}
            slots=0;busyIds.clear();interruptIndex=false;reportProgress(true);
        }
        if(phase.startsWith("剩余空间不足"))throw new InterruptedException();
    }
    static final class Sink {
        final Catalog catalog;final SQLiteDatabase d;final long file;int written;boolean partial;
        Sink(Catalog c,SQLiteDatabase db,long id){catalog=c;d=db;file=id;}
        void write(String s,String loc)throws Exception{
            if(s==null||s.trim().isEmpty())return;
            for(int pos=0;pos<s.length();pos+=8000){
                catalog.check();String raw=s.substring(pos,Math.min(pos+8192,s.length())).replace('\0',' ').trim();
                String key=SearchText.keys(raw);if(key.isEmpty())continue;
                String terms=SearchText.grams(key,false);
                d.beginTransactionNonExclusive();
                try{
                    ContentValues val=new ContentValues();val.put("fileid",file);val.put("body",raw);val.put("flat",key);val.put("place",loc);
                    long id=d.insertOrThrow("parts",null,val);
                    d.execSQL("INSERT INTO words(docid,terms) VALUES(?,?)",new Object[]{id,terms});
                    d.setTransactionSuccessful();written++;
                }finally{d.endTransaction();}
            }
        }
    }
}
