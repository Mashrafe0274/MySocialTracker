package com.mashrafe.socialtracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.List;

/** Background receivers: boot reschedule, periodic public-count
 *  refresh (join/leave notification), periodic update check. */
public class Receivers {

    public static class Boot extends BroadcastReceiver{
        @Override public void onReceive(Context c,Intent i){
            Prefs.scheduleAll(c);
            SocialWidget.updateAll(c);
        }
    }

    public static class Fetch extends BroadcastReceiver{
        @Override public void onReceive(Context c,Intent i){
            final PendingResult pr=goAsync();
            final Context app=c.getApplicationContext();
            new Thread(()->{
                try{
                    Fetcher.useXPublicApi=Prefs.sp(app)
                        .getBoolean("x_public_api",true);
                    List<String> changes=Fetcher.refreshAll(app,null);
                    Prefs.sp(app).edit()
                        .putLong("last_bg_refresh",System.currentTimeMillis())
                        .apply();
                    if(!changes.isEmpty()){
                        boolean bn=Prefs.bn(app);
                        StringBuilder sb=new StringBuilder();
                        for(String s:changes){
                            if(sb.length()>0) sb.append("\n");
                            sb.append(s);
                        }
                        Prefs.notify(app,Prefs.CH_CHANGES,7201,
                            bn?"Followers পরিবর্তন হয়েছে 📈"
                              :"Followers changed 📈",
                            sb.toString());
                    }
                    SocialWidget.updateAll(app);
                }catch(Exception ignored){}
                finally{
                    Prefs.scheduleFetch(app); // chain next run
                    try{ pr.finish(); }catch(Exception ignored){}
                }
            },"bg-fetch").start();
        }
    }

    /** Daily 9:00 pm (Asia/Dhaka) auto backup. Runs with the app
     *  closed, posts NO notification, then re-arms for tomorrow. */
    public static class Backup extends BroadcastReceiver{
        @Override public void onReceive(Context c,Intent i){
            final PendingResult pr=goAsync();
            final Context app=c.getApplicationContext();
            new Thread(()->{
                try{ BackupManager.writeBackup(app); }
                catch(Exception ignored){}
                finally{
                    Prefs.scheduleBackup(app); // tomorrow 9:00 pm
                    try{ pr.finish(); }catch(Exception ignored){}
                }
            },"daily-backup").start();
        }
    }

    public static class Update extends BroadcastReceiver{
        @Override public void onReceive(Context c,Intent i){
            final PendingResult pr=goAsync();
            final Context app=c.getApplicationContext();
            new Thread(()->{
                try{ UpdateChecker.check(app,false,null); }
                catch(Exception ignored){}
                finally{
                    Prefs.scheduleUpdate(app);
                    try{ pr.finish(); }catch(Exception ignored){}
                }
            },"bg-update").start();
        }
    }
}
