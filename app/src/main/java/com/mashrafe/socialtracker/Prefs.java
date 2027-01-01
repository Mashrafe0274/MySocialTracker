package com.mashrafe.socialtracker;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/** Settings + notifications + alarm scheduling. */
public class Prefs {
    public static SharedPreferences sp(Context c){
        return c.getSharedPreferences("settings",Context.MODE_PRIVATE);
    }
    public static boolean bn(Context c){ return sp(c).getBoolean("bn",true); }
    public static String theme(Context c){ return sp(c).getString("theme","dark"); }
    public static int accent(Context c){ return sp(c).getInt("accent",0); }
    /** Auto-refresh interval minutes; 0 = off. Default 60. */
    public static int refreshMinutes(Context c){
        return sp(c).getInt("refresh_min",60);
    }
    public static boolean autoUpdate(Context c){
        return sp(c).getBoolean("auto_update",true);
    }
    public static String profileName(Context c){
        return sp(c).getString("profile_name","");
    }
    public static String profileBio(Context c){
        return sp(c).getString("profile_bio","");
    }

    // ---------- formatting ----------
    private static final String[] BN_DIGITS={"০","১","২","৩","৪","৫","৬","৭","৮","৯"};
    public static String num(Context c,String s){
        if(!bn(c)||s==null) return s;
        StringBuilder sb=new StringBuilder();
        for(char ch:s.toCharArray())
            sb.append(ch>='0'&&ch<='9'?BN_DIGITS[ch-'0']:String.valueOf(ch));
        return sb.toString();
    }
    /** Full number with commas: 12,345 */
    public static String fmt(Context c,long v){
        return num(c,String.format(Locale.US,"%,d",v));
    }
    /** Compact: 12.3K / 1.23M */
    public static String compact(Context c,long v){
        long a=Math.abs(v); String s;
        // promote after rounding: 999,999 -> 1M, never "1000K"
        if(a<1000) s=String.valueOf(v);
        else if(a<999950L) s=trim(v/1000.0)+"K";
        else if(a<999950000L) s=trim(v/1000000.0)+"M";
        else s=trim(v/1000000000.0)+"B";
        return num(c,s);
    }
    private static String trim(double d){
        String s=String.format(Locale.US,"%.2f",d);
        if(s.contains(".")) s=s.replaceAll("0+$","").replaceAll("\\.$","");
        return s;
    }
    /** Signed change: +1,234 / -56 / 0 ; unknown -> — */
    public static String signed(Context c,long v){
        if(v==Long.MIN_VALUE) return "—";
        if(v>0) return "+"+fmt(c,v);
        if(v<0) return "-"+fmt(c,-v);
        return num(c,"0");
    }
    public static String dateLabel(Context c,String yyyyMmDd){
        long ms=Db.parseDate(yyyyMmDd);
        if(ms==0) return yyyyMmDd;
        String s=new SimpleDateFormat("d MMM yyyy",
            bn(c)?new Locale("bn","BD"):Locale.ENGLISH).format(new Date(ms));
        return num(c,s);
    }
    public static String timeLabel(Context c,long ms){
        if(ms<=0) return bn(c)?"কখনো নয়":"never";
        String s=new SimpleDateFormat("d MMM, h:mm a",
            bn(c)?new Locale("bn","BD"):Locale.ENGLISH).format(new Date(ms));
        return num(c,s);
    }

    // ---------- notifications ----------
    public static final String CH_CHANGES="follower_changes";
    public static final String CH_UPDATES="app_updates";
    public static void ensureChannels(Context c){
        NotificationManager nm=(NotificationManager)
            c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null) return;
        // create or rename so channel names follow the app language
        NotificationChannel ch=new NotificationChannel(CH_CHANGES,
            bn(c)?"Follower পরিবর্তন":"Follower changes",
            NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(ch);
        NotificationChannel up=new NotificationChannel(CH_UPDATES,
            bn(c)?"App Update":"App updates",
            NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(up);
    }
    public static void notify(Context c,String channel,int id,
                              String title,String body){
        if(!canNotify(c)) return; // permission off: stay silent, no crash
        try{
            ensureChannels(c);
            Intent open=new Intent(c,MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                |Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi=PendingIntent.getActivity(c,id,open,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(c,channel)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi).setAutoCancel(true).build();
            NotificationManager nm=(NotificationManager)
                c.getSystemService(Context.NOTIFICATION_SERVICE);
            if(nm!=null) nm.notify(id,n);
        }catch(Exception ignored){}
    }

    // ---------- alarms ----------
    /** (Re)schedule background follower refresh + update checks. */
    public static void scheduleAll(Context c){
        scheduleFetch(c); scheduleUpdate(c); scheduleBackup(c);
    }
    /** Next 9:00 pm Asia/Dhaka (today if still ahead, else tomorrow). */
    public static long nextBackupAt(){
        Calendar cal=Calendar.getInstance(
            TimeZone.getTimeZone("Asia/Dhaka"));
        cal.set(Calendar.HOUR_OF_DAY,21);
        cal.set(Calendar.MINUTE,0);
        cal.set(Calendar.SECOND,0);
        cal.set(Calendar.MILLISECOND,0);
        if(cal.getTimeInMillis()<=System.currentTimeMillis())
            cal.add(Calendar.DAY_OF_YEAR,1);
        return cal.getTimeInMillis();
    }
    public static boolean canExactAlarm(Context c){
        if(Build.VERSION.SDK_INT<31) return true;
        AlarmManager am=(AlarmManager)
            c.getSystemService(Context.ALARM_SERVICE);
        return am!=null&&am.canScheduleExactAlarms();
    }
    /** Daily auto backup at 9:00 pm Asia/Dhaka — fires with the app
     *  closed; exact when the system allows it, otherwise the
     *  closest inexact window (Settings shows a warning then). */
    public static void scheduleBackup(Context c){
        AlarmManager am=(AlarmManager)
            c.getSystemService(Context.ALARM_SERVICE);
        if(am==null) return;
        PendingIntent pi=PendingIntent.getBroadcast(c,7103,
            new Intent(c,Receivers.Backup.class),
            PendingIntent.FLAG_UPDATE_CURRENT
                |PendingIntent.FLAG_IMMUTABLE);
        long at=nextBackupAt();
        try{
            if(canExactAlarm(c))
                am.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,at,pi);
            else
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);
        }catch(Exception e){
            try{ am.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,at,pi); }
            catch(Exception ignored){}
        }
    }
    public static void scheduleFetch(Context c){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(am==null) return;
        int mins=refreshMinutes(c);
        PendingIntent fetchPi=PendingIntent.getBroadcast(c,7101,
            new Intent(c,Receivers.Fetch.class),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        if(mins>0){
            long at=System.currentTimeMillis()+mins*60000L;
            try{ am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,fetchPi); }
            catch(Exception e){ am.set(AlarmManager.RTC_WAKEUP,at,fetchPi); }
        }else am.cancel(fetchPi);
    }
    public static void scheduleUpdate(Context c){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(am==null) return;
        PendingIntent updPi=PendingIntent.getBroadcast(c,7102,
            new Intent(c,Receivers.Update.class),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        if(autoUpdate(c)){
            long at=System.currentTimeMillis()+15*60000L;
            try{ am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,updPi); }
            catch(Exception e){ am.set(AlarmManager.RTC_WAKEUP,at,updPi); }
        }else am.cancel(updPi);
    }
    public static boolean canNotify(Context c){
        if(Build.VERSION.SDK_INT<33) return true;
        return c.checkSelfPermission(
            android.Manifest.permission.POST_NOTIFICATIONS)
            ==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
}
