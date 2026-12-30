package com.mashrafe.socialtracker;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.util.List;

/** Home widget: grand total followers + today's change.
 *  Tap body opens app; "+ Count" opens add-count flow. */
public class SocialWidget extends AppWidgetProvider {
    public static final String EXTRA_ADD_COUNT="add_count";

    @Override public void onUpdate(Context ctx,AppWidgetManager mgr,int[] ids){
        try{
            int[] mine=mgr.getAppWidgetIds(
                new ComponentName(ctx,SocialWidget.class));
            java.util.Set<Integer> own=new java.util.HashSet<>();
            for(int id:mine) own.add(id);
            boolean any=false;
            for(int id:ids) if(own.contains(id)){ any=true; break; }
            if(!any) return;
        }catch(Exception ignored){ return; }
        updateAll(ctx);
    }

    public static void updateAll(Context ctx){
        if(ctx==null) return;
        final Context app=ctx.getApplicationContext();
        new Thread(()->{
            try{
                AppWidgetManager mgr=AppWidgetManager.getInstance(app);
                int[] ids=mgr.getAppWidgetIds(
                    new ComponentName(app,SocialWidget.class));
                if(ids.length==0) return;
                long total=0,today=0; boolean anyToday=false;
                for(Db.Account a:Db.get(app).accounts()){
                    List<Db.Entry> es=Db.get(app).entries(a.id);
                    total+=Db.current(es);
                    long tc=Db.todayChange(es);
                    if(tc!=Long.MIN_VALUE){ today+=tc; anyToday=true; }
                }
                boolean bn=Prefs.bn(app);
                for(int id:ids){
                    RemoteViews v=new RemoteViews(app.getPackageName(),
                        R.layout.widget_social);
                    v.setTextViewText(R.id.widget_title,
                        bn?"মোট Followers":"Total Followers");
                    v.setTextViewText(R.id.widget_total,Prefs.fmt(app,total));
                    String ch=anyToday?Prefs.signed(app,today):"—";
                    v.setTextViewText(R.id.widget_change,
                        (bn?"আজ ":"Today ")+ch);
                    v.setTextViewText(R.id.widget_add,"+ Count");
                    Intent open=new Intent(app,MainActivity.class);
                    open.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                        |Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    v.setOnClickPendingIntent(R.id.widget_root,
                        PendingIntent.getActivity(app,7301,open,
                            PendingIntent.FLAG_UPDATE_CURRENT
                            |PendingIntent.FLAG_IMMUTABLE));
                    Intent add=new Intent(app,MainActivity.class);
                    add.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                        |Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    add.putExtra(EXTRA_ADD_COUNT,true);
                    v.setOnClickPendingIntent(R.id.widget_add,
                        PendingIntent.getActivity(app,7302,add,
                            PendingIntent.FLAG_UPDATE_CURRENT
                            |PendingIntent.FLAG_IMMUTABLE));
                    mgr.updateAppWidget(id,v);
                }
            }catch(Exception ignored){}
        },"widget").start();
    }
}
