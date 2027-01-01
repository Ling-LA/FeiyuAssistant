package io.github.ling.echocheck;

import android.app.job.*;

public final class IndexJob extends JobService {
    private volatile JobParameters current;
    @Override public boolean onStartJob(JobParameters params){
        Catalog c=Catalog.get(this);
        if(current!=null||!c.enabled()||c.paused())return false;
        current=params;
        boolean active=c.launch(params.getJobId()==Catalog.PERIODIC,()->{
            if(current==params){current=null;jobFinished(params,false);
                if(c.pending>0&&!c.paused())c.schedule(true);}
        });
        if(!active)current=null;return active;
    }
    @Override public boolean onStopJob(JobParameters params){
        Catalog c=Catalog.get(this);
        if(params==current){current=null;if(!c.force)c.stop=true;}
        return c.enabled()&&!c.paused();
    }
}
