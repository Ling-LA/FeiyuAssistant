package io.github.ling.echocheck;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
public final class FinderWidget extends AppWidgetProvider {
    static Intent voice(Context c){return new Intent(c,Main.class).setAction(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION);}
    @Override public void onUpdate(Context c,AppWidgetManager am,int[] ids){
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        String pkg=c.getPackageName();
        RemoteViews v=new RemoteViews(pkg,c.getResources().getIdentifier("finder_widget","layout",pkg));
        Intent input=new Intent(c,Finder.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_NO_ANIMATION);
        v.setOnClickPendingIntent(c.getResources().getIdentifier("finder_text","id",pkg),PendingIntent.getActivity(c,72,input,flags));
        v.setOnClickPendingIntent(c.getResources().getIdentifier("finder_voice","id",pkg),PendingIntent.getActivity(c,73,voice(c),flags));
        am.updateAppWidget(ids,v);
        Run.note("WIDGET_READY","");
    }
}
