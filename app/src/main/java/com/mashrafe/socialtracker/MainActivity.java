package com.mashrafe.socialtracker;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * My Social Tracker v2.5 — manual + public auto-fetch follower tracking
 * for Telegram / X / YouTube / Facebook / Instagram / TikTok / Other.
 * Emerald + gold family (like My Expense / My Step Counter), original
 * layout. Bangla/English, Dark/Mid/Light, every control functional.
 */
public class MainActivity extends Activity {
    // ---------- palette ----------
    static class Pal{
        int bg,surface,surface2,text,muted,gold,green,red,border,accent,accentDark;
    }
    Pal pal; boolean bn;
    static final int[] ACCENTS={0xFF0E7A4A,0xFFB8912A,0xFF0E9594,0xFFD97706};
    static final String[] ACCENT_NAMES={"Emerald","Gold","Teal","Amber"};

    void loadPal(){
        bn=Prefs.bn(this);
        pal=new Pal();
        String th=Prefs.theme(this);
        if("light".equals(th)){
            pal.bg=0xFFF4F7EC; pal.surface=0xFFFFFFFF; pal.surface2=0xFFEAF3E2;
            pal.text=0xFF123524; pal.muted=0xFF5C6B4A; pal.gold=0xFF9A7B12;
            pal.green=0xFF0E7A4A; pal.red=0xFFC62828; pal.border=0xFFD5E3C8;
        }else if("mid".equals(th)){
            // clearly lighter/brighter than Dark so the change is obvious
            pal.bg=0xFF1A5C3A; pal.surface=0xFF25734B; pal.surface2=0xFF2F8A5E;
            pal.text=0xFFFFFDF2; pal.muted=0xFFE2F0D8; pal.gold=0xFFF0D27A;
            pal.green=0xFF7DFFB0; pal.red=0xFFFF9E94; pal.border=0xFF46A173;
        }else{ // dark emerald
            pal.bg=0xFF02140C; pal.surface=0xFF0A2E1F; pal.surface2=0xFF0F3D29;
            pal.text=0xFFFFF8E7; pal.muted=0xFFC9BFA3; pal.gold=0xFFE8C766;
            pal.green=0xFF2FBF71; pal.red=0xFFFF6B6B; pal.border=0xFF1E5C3F;
        }
        pal.accent=ACCENTS[Math.max(0,Math.min(3,Prefs.accent(this)))];
        pal.accentDark=blend(pal.accent,0xFF000000,0.35f);
        // Accent must be visible on EVERY screen, not only buttons:
        // tint backgrounds/cards/borders toward it and use a readable
        // accent shade for headings/links/selected states (pal.gold
        // is the heading/link colour used across all screens).
        boolean light="light".equals(th);
        pal.bg=blend(pal.bg,pal.accent,light?0.07f:0.12f);
        pal.surface=blend(pal.surface,pal.accent,light?0.05f:0.10f);
        pal.surface2=blend(pal.surface2,pal.accent,light?0.10f:0.16f);
        pal.border=blend(pal.border,pal.accent,0.55f);
        pal.gold=light?blend(pal.accent,0xFF000000,0.18f)
                      :blend(pal.accent,0xFFFFFFFF,0.45f);
    }
    static int blend(int a,int b,float f){
        int r=Math.round(Color.red(a)+(Color.red(b)-Color.red(a))*f);
        int g=Math.round(Color.green(a)+(Color.green(b)-Color.green(a))*f);
        int bl=Math.round(Color.blue(a)+(Color.blue(b)-Color.blue(a))*f);
        return Color.rgb(r,g,bl);
    }
    String t(String bnText,String enText){ return bn?bnText:enText; }

    // ---------- state ----------
    static final int TAB_HOME=0,TAB_ACCOUNTS=1,TAB_STATS=2,TAB_PROFILE=3;
    static final int SCR_MAIN=0,SCR_DETAIL=1,SCR_FORM=2,SCR_FEATURES=3,
        SCR_PRIVACY=4,SCR_DEV=5,SCR_PROFILE_EDIT=7;
    int tab=TAB_HOME, screen=SCR_MAIN;
    // Back navigation (v2.0, predictive-back fix v2.1): every
    // visible page change is remembered in navTrack() at the end
    // of rebuild() — bottom tab, Home platform tab, Detail, Form,
    // Profile/Settings (Profile tab), Profile Edit, Developer
    // Info, Features, Privacy, Welcome pages and Lock Setup all
    // push the page they came from — so Back (system button/
    // gesture and the header arrow) returns to the exact
    // PREVIOUS page. In-page changes (form platform/category,
    // account filter/sort, graph range, compare pick) keep the
    // same Nav identity and correctly push nothing.
    // The app exits only with an empty history at the true Home
    // root (SCR_MAIN + TAB_HOME + platform "All"); with no
    // history elsewhere Back steps toward Home (sub-screen ->
    // its tab -> Home -> All) without pushing. The only other
    // exits are the locked screen and the first-install
    // welcome's first page, which must never fall through into
    // the app; Back on the splash only skips the splash.
    // REPLACE transitions (navReplaceOnce, documented — returning
    // would be wrong): account Form Save -> Detail, Profile Edit
    // Save -> Profile, account Delete -> tab list, Backup
    // Restore -> Home, Unlock (stack also cleared), Lock Setup
    // done/cancel/No-lock, Welcome Intro finish (intro entries
    // also purged), and a Detail whose account no longer exists
    // -> its tab list. Every other transition pushes.
    // Predictive back (Android 13+): the manifest sets
    // enableOnBackInvokedCallback=true, so the system no longer
    // calls onBackPressed() for the gesture/button — without a
    // registered OnBackInvokedCallback the system just exits
    // (the v2.0 bug). registerPredictiveBack() below routes it
    // into the same onBackPressed() logic.
    static class Nav{
        int tab,screen,welcomePage,lockMode;
        long detailId,editingId;
        String platformTab;
        boolean same(Nav o){
            return o!=null&&tab==o.tab&&screen==o.screen
                &&welcomePage==o.welcomePage&&lockMode==o.lockMode
                &&detailId==o.detailId&&editingId==o.editingId
                &&platformTab.equals(o.platformTab);
        }
    }
    final List<Nav> navStack=new ArrayList<>();
    Nav navShown=null;
    boolean navBackOnce=false,navReplaceOnce=false;
    Nav navNow(){
        Nav n=new Nav();
        n.tab=tab; n.screen=screen;
        // Only fields that identify the visible page count, so a
        // stale detail/editing id never makes the same page look
        // like a different one (which would waste a Back press).
        n.platformTab=(screen==SCR_MAIN&&tab==TAB_HOME)
            ?platformTab:"All";
        n.detailId=screen==SCR_DETAIL?detailId:-1;
        n.editingId=screen==SCR_FORM?editingId:-1;
        n.welcomePage=screen==SCR_WELCOME?welcomePage:0;
        n.lockMode=screen==SCR_LOCK_SETUP?lockSetupMode:0;
        return n;
    }
    void navApply(Nav n){
        tab=n.tab; screen=n.screen;
        if(screen==SCR_MAIN&&tab==TAB_HOME) platformTab=n.platformTab;
        if(screen==SCR_DETAIL) detailId=n.detailId;
        if(screen==SCR_FORM) editingId=n.editingId;
        if(screen==SCR_WELCOME) welcomePage=n.welcomePage;
        if(screen==SCR_LOCK_SETUP) lockSetupMode=n.lockMode;
    }
    /** Called at the end of rebuild(): if the visible page changed,
     *  remember the page we came from (unless this move WAS Back,
     *  or a replace-style transition like Save/Delete/Unlock). */
    void navTrack(){
        Nav now=navNow();
        boolean back=navBackOnce,replace=navReplaceOnce;
        navBackOnce=false; navReplaceOnce=false;
        if(navShown==null||now.same(navShown)){ navShown=now; return; }
        if(now.screen==SCR_LOCK){
            navStack.clear(); // locked: no way back into the app
        }else if(back){
            // e.g. welcome swipe/dot to an earlier page: truncate
            // the stack back to that page — drop its stacked copy
            // AND anything stacked above it (dot jump over pages),
            // so the next Back continues from there instead of
            // resurfacing a page in between.
            for(int i=navStack.size()-1;i>=0;i--){
                if(navStack.get(i).same(now)){
                    while(navStack.size()>i)
                        navStack.remove(navStack.size()-1);
                    break;
                }
            }
        }else if(!replace){
            if(navStack.isEmpty()
                    ||!navStack.get(navStack.size()-1).same(navShown))
                navStack.add(navShown);
            if(navStack.size()>60) navStack.remove(0);
        }
        navShown=now;
    }
    String platformTab="All", catFilter="All", searchQuery="";
    int sortMode=0; // 0 followers,1 name,2 today change
    long detailId=-1, editingId=-1;
    List<Db.Account> accounts=new ArrayList<>();
    Map<Long,List<Db.Entry>> entriesMap=new HashMap<>();
    FrameLayout root;
    LinearLayout accountsListBox;
    int graphRange=30; // 1 today,7 week,30 month,0 all
    long compareA=-1,compareB=-1;
    int historyShown=60;
    String dbError="";
    int savedScrollY=0;
    boolean suppressAutoBackupOnce=false;
    Fetcher.CancelToken refreshToken;
    final Handler ui=new Handler(Looper.getMainLooper());

    // Held as Object so no API-33 type is in a field signature
    // (class must load cleanly on minSdk 26..32, where the
    // manifest flag is ignored and onBackPressed() still runs).
    Object predictiveBackCallback=null;
    void registerPredictiveBack(){
        if(Build.VERSION.SDK_INT<33) return;
        android.window.OnBackInvokedCallback cb=
            new android.window.OnBackInvokedCallback(){
                @Override public void onBackInvoked(){
                    // Same logic as button/header arrow. Calling
                    // the method directly does not re-dispatch
                    // through the system, so no recursion; the
                    // super.onBackPressed() exit paths inside
                    // still finish the activity.
                    onBackPressed();
                }
            };
        predictiveBackCallback=cb;
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            cb);
    }
    void unregisterPredictiveBack(){
        if(Build.VERSION.SDK_INT<33||predictiveBackCallback==null)
            return;
        getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
            (android.window.OnBackInvokedCallback)
                predictiveBackCallback);
        predictiveBackCallback=null;
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        // Before splash/first page, so Back anywhere (splash
        // included) reaches onBackPressed() on Android 13+.
        registerPredictiveBack();
        loadPal();
        Fetcher.useXPublicApi=Prefs.sp(this)
            .getBoolean("x_public_api",true);
        if(b!=null){
            tab=b.getInt("tab",TAB_HOME); screen=b.getInt("screen",SCR_MAIN);
            platformTab=b.getString("platformTab","All");
            catFilter=b.getString("catFilter","All");
            searchQuery=b.getString("searchQuery","");
            sortMode=b.getInt("sortMode",0);
            detailId=b.getLong("detailId",-1);
            editingId=b.getLong("editingId",-1);
            graphRange=b.getInt("graphRange",30);
            compareA=b.getLong("compareA",-1);
            compareB=b.getLong("compareB",-1);
            welcomePage=b.getInt("welcomePage",0);
            if(screen==SCR_LOCK_SETUP) lockSetupMode=b.getInt("lockMode",0);
            formPlatform=b.getString("formPlatform","Telegram");
            formCategory=b.getString("formCategory",Db.PERSONAL);
            for(String k:new String[]{"link","name","username","goal",
                    "init","value","imageUrl"}){
                String v=b.getString("fd_"+k,null);
                if(v!=null) formDraft.put(k,v);
            }
            // never restore past a lock
            if(lockIsSet()&&Prefs.sp(this)
                    .getBoolean("welcome_seen",false)) screen=SCR_LOCK;
        }
        if(!Prefs.sp(this).getBoolean("welcome_seen",false)){
            screen=6; // SCR_WELCOME (declared below)
            welcomeFirstInstall=true;
        }else if(lockIsSet()){
            screen=8; // SCR_LOCK — existing installs: only if user set it
        }
        Prefs.ensureChannels(this);
        Prefs.scheduleAll(this);
        // Existing flow first (first-install Welcome Intro, else
        // Password Lock if set, else Home) — built underneath, then
        // the Welcome splash covers it on every app open. Nothing
        // (permission dialog, widget action, update popup) may pop
        // over the splash: those wait in afterSplashAction.
        rebuild();
        repairAccountsOnce();
        final Intent openIntent=getIntent();
        afterSplashAction=()->{
            if(Build.VERSION.SDK_INT>=33&&!Prefs.canNotify(this)
                    &&!Prefs.sp(this).getBoolean("notif_asked",false)){
                Prefs.sp(this).edit().putBoolean("notif_asked",true).apply();
                requestPermissions(new String[]{
                    android.Manifest.permission.POST_NOTIFICATIONS},501);
            }
            handleIntent(openIntent);
            // Pending update popup (once per version per dismissal).
            String pending=UpdateChecker.pendingVersion(this);
            if(screen!=8&&screen!=6&&!pending.isEmpty()&&!pending.equals(
                    Prefs.sp(this).getString("dismissed_version","")))
                ui.postDelayed(()->showUpdatePopup(),800);
            else if(Prefs.autoUpdate(this)){
                long last=Prefs.sp(this).getLong("last_update_check",0);
                if(System.currentTimeMillis()-last>15*60000L)
                    UpdateChecker.check(this,false,(status,msg)->{
                        if("update".equals(status))
                            ui.post(this::showUpdatePopup);
                    });
            }
        };
        showSplash();
    }
    @Override protected void onNewIntent(Intent i){
        super.onNewIntent(i); setIntent(i); rebuild();
        if(splashShowing) runAfterSplash(()->handleIntent(i));
        else handleIntent(i);
    }
    @Override protected void onDestroy(){
        unregisterPredictiveBack();
        if(splashAnim!=null){
            splashAnim.removeAllListeners(); splashAnim.cancel();
            splashAnim=null;
        }
        splashShowing=false; splashOverlay=null;
        super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putInt("tab",tab); b.putInt("screen",screen);
        b.putString("platformTab",platformTab);
        b.putString("catFilter",catFilter);
        b.putString("searchQuery",searchQuery);
        b.putInt("sortMode",sortMode);
        b.putLong("detailId",detailId); b.putLong("editingId",editingId);
        b.putInt("graphRange",graphRange);
        b.putLong("compareA",compareA); b.putLong("compareB",compareB);
        b.putInt("welcomePage",welcomePage);
        b.putInt("lockMode",lockSetupMode);
        if(screen==SCR_FORM){
            saveFormDraft();
            for(Map.Entry<String,String> e:formDraft.entrySet())
                b.putString("fd_"+e.getKey(),e.getValue());
            b.putString("formPlatform",formPlatform);
            b.putString("formCategory",formCategory);
        }
        if(screen==SCR_PROFILE_EDIT) captureProfileDraft();
    }
    @Override protected void onPause(){
        super.onPause();
        pausedAt=System.currentTimeMillis();
        // keep typed values across the onResume rebuild
        if(screen==SCR_PROFILE_EDIT) captureProfileDraft();
        if(screen==SCR_FORM) saveFormDraft();
    }
    @Override protected void onResume(){
        super.onResume();
        // auto-lock after the chosen time away (not set = never)
        if(suppressAutoLockOnce) suppressAutoLockOnce=false;
        else if(lockIsSet()&&screen!=SCR_LOCK&&screen!=SCR_WELCOME
                &&lockTimeoutMinutes()>0&&pausedAt>0
                &&System.currentTimeMillis()-pausedAt
                    >lockTimeoutMinutes()*60000L){
            screen=SCR_LOCK; navStack.clear();
        }
        if(root!=null) rebuild();
        // Update popup resume: if a newer version is pending and
        // the user did not tap Later for it, show the popup again
        // when returning to the app (never over splash/lock/intro,
        // never twice — showUpdatePopup guards duplicates).
        if(!splashShowing&&screen!=SCR_LOCK&&screen!=SCR_WELCOME){
            String pending=UpdateChecker.pendingVersion(this);
            if(!pending.isEmpty()&&!pending.equals(
                    Prefs.sp(this).getString("dismissed_version","")))
                ui.postDelayed(this::showUpdatePopup,600);
        }
    }
    static boolean repairDone=false;
    /** Once per app open: accounts saved with a guessed name or no
     *  picture (or no count yet) are repaired from the real public
     *  page in the background — exact name, picture and count. */
    void repairAccountsOnce(){
        if(repairDone) return; repairDone=true;
        if(Fetcher.isRefreshing()) return;
        new Thread(()->{
            boolean changed=false;
            for(Db.Account a:Db.get(this).accounts()){
                String h=Fetcher.handle(a.platform,a.username);
                if(h.isEmpty()||!Fetcher.attemptable(a.platform)) continue;
                boolean guessName=a.name.equals(Fetcher.prettyName(h));
                boolean noPic=a.imageUrl==null||a.imageUrl.isEmpty();
                boolean noCount=Db.get(this).entries(a.id).isEmpty();
                if(!guessName&&!noPic&&!noCount) continue;
                Fetcher.LinkInfo li=new Fetcher.LinkInfo();
                li.isLink=true; li.platform=a.platform; li.username=h;
                li.url="";
                Fetcher.fetchLinkInfo(li);
                boolean ch=false;
                if(guessName&&!li.name.isEmpty()){ a.name=li.name; ch=true; }
                if(noPic&&!li.imageUrl.isEmpty()){
                    a.imageUrl=li.imageUrl; ch=true;
                }
                if(ch){ Db.get(this).updateAccount(a); changed=true; }
                if(noCount&&li.count>=0){
                    Db.get(this).upsertEntry(a.id,Db.today(),li.count,"auto");
                    a.lastUpdated=System.currentTimeMillis();
                    a.lastSource=a.platform+" public page"
                        +(li.countApprox?" (approx)":"");
                    Db.get(this).updateAccount(a);
                    changed=true;
                }
            }
            if(changed) ui.post(()->{ dataChanged(); rebuild(); });
        },"repair-accounts").start();
    }
    void handleIntent(Intent i){
        if(screen!=8&&i!=null&&i.getBooleanExtra(SocialWidget.EXTRA_ADD_COUNT,false)){
            i.removeExtra(SocialWidget.EXTRA_ADD_COUNT);
            ui.postDelayed(this::pickAccountForCount,300);
        }
    }
    @Override public void onBackPressed(){
        if(splashShowing){ finishSplash(); return; } // skip splash
        if(screen==SCR_LOCK){ super.onBackPressed(); return; }
        if(screen==SCR_LOCK_SETUP&&lockSetupMode==0){
            afterLockSetupDone(); return; // back = No lock
        }
        if(screen==SCR_WELCOME&&welcomeFirstInstall
                &&welcomePage==0){
            super.onBackPressed(); return; // root: never skip intro
        }
        // Previous page first, however deep the visit went.
        Nav cur=navNow();
        while(!navStack.isEmpty()){
            Nav prev=navStack.remove(navStack.size()-1);
            if(prev.same(cur)||prev.screen==SCR_LOCK) continue;
            if(prev.screen==SCR_DETAIL){
                boolean exists=false;
                for(Db.Account a:accounts)
                    if(a.id==prev.detailId){ exists=true; break; }
                if(!exists) continue; // deleted since: skip it
            }
            navBackOnce=true; navApply(prev); rebuild(); return;
        }
        // No history (fresh start / restored state): step toward
        // Home, and exit only once Home itself is showing.
        navBackOnce=true;
        if(screen!=SCR_MAIN){ screen=SCR_MAIN; rebuild(); }
        else if(tab!=TAB_HOME){ tab=TAB_HOME; rebuild(); }
        else if(!"All".equals(platformTab)){
            platformTab="All"; rebuild();
        }else super.onBackPressed();
    }

    void loadData(){
        try{
            accounts=Db.get(this).accounts();
            entriesMap=Db.get(this).allEntries();
            dbError="";
        }catch(Exception e){
            // never pretend the database is empty
            accounts=new ArrayList<>(); entriesMap=new HashMap<>();
            dbError=t("⚠️ Data পড়া যায়নি — App বন্ধ করে আবার খুলুন। "
                +"Backup Restore করার আগে সাবধান।",
                "⚠️ Could not read your data — restart the app. "
                +"Be careful before restoring a backup.");
        }
    }
    List<Db.Entry> es(Db.Account a){
        List<Db.Entry> l=entriesMap.get(a.id);
        return l==null?Collections.emptyList():l;
    }
    void dataChanged(){
        SocialWidget.updateAll(this);
        if(suppressAutoBackupOnce){ suppressAutoBackupOnce=false; return; }
        if(!dbError.isEmpty()) return; // never back up an unread DB
        autoBackupToFolder(); // simple: chosen folder stays up to date
    }
    /** Milestone + sudden-change alerts after a manual count. */
    void checkCountAlerts(Db.Account a,long prev,long cur){
        if(prev<0||cur==prev) return;
        for(long m:Db.crossedMilestones(prev,cur)){
            java.util.Set<String> seen=new java.util.HashSet<>(
                Prefs.sp(this).getStringSet("milestones_seen",
                    java.util.Collections.emptySet()));
            if(seen.add(a.id+":"+m)){
                Prefs.sp(this).edit()
                    .putStringSet("milestones_seen",seen).apply();
                String msg="🏆 "+a.name+" ("+a.platform+") "
                    +Prefs.compact(this,m)
                    +t(" Milestone পূর্ণ হয়েছে! 🎉",
                       " milestone reached! 🎉");
                toast(msg);
                Prefs.notify(this,Prefs.CH_CHANGES,
                    7300+(int)(a.id%500),t("Milestone! 🏆","Milestone! 🏆"),msg);
            }
        }
        long d=cur-prev;
        if(prev>0&&Math.abs(d)>=50&&Math.abs(d)*100>=prev*10){
            String msg=(d>0?"⚡📈 ":"⚡📉 ")+a.name+" ("+a.platform+") "
                +changeText(d)+" → "+Prefs.fmt(this,cur);
            Prefs.notify(this,Prefs.CH_CHANGES,7350+(int)(a.id%500),
                t("হঠাৎ বড় পরিবর্তন ⚡","Sudden big change ⚡"),msg);
        }
    }

    // ---------- small UI helpers ----------
    int dp(float v){ return Math.round(v*getResources().getDisplayMetrics().density); }
    LinearLayout col(){ LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout row(){ LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    LinearLayout.LayoutParams lp(int w,int h){
        return new LinearLayout.LayoutParams(w,h); }
    LinearLayout.LayoutParams lpW(float weight){
        return new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT,weight); }
    TextView tv(String s,float size,int color,boolean bold){
        TextView v=new TextView(this); v.setText(s); v.setTextSize(size);
        v.setTextColor(color);
        if(bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    GradientDrawable roundBg(int color,float radius,int strokeColor){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius));
        if(strokeColor!=0) g.setStroke(dp(1),strokeColor);
        return g;
    }
    LinearLayout card(){
        LinearLayout c=col();
        c.setBackground(roundBg(pal.surface,18,pal.border));
        c.setPadding(dp(16),dp(14),dp(16),dp(14));
        LinearLayout.LayoutParams p=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(14),dp(6),dp(14),dp(6)); c.setLayoutParams(p);
        return c;
    }
    TextView section(String s){
        TextView v=tv(s,16,pal.gold,true);
        LinearLayout.LayoutParams p=lp(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(18),dp(14),dp(14),dp(2)); v.setLayoutParams(p);
        return v;
    }
    Button btn(String s,int bg,int fg){
        Button b=new Button(this); b.setText(s); b.setAllCaps(false);
        b.setTextColor(fg); b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(roundBg(bg,14,0));
        b.setPadding(dp(16),dp(10),dp(16),dp(10));
        b.setStateListAnimator(null);
        return b;
    }
    Button primaryBtn(String s){ return btn(s,pal.accent,Color.WHITE); }
    Button ghostBtn(String s){ return btn(s,pal.surface2,pal.text); }
    TextView chip(String s,boolean selected){
        TextView v=tv(s,13,selected?Color.WHITE:pal.text,selected);
        v.setGravity(Gravity.CENTER); v.setMinHeight(dp(40));
        v.setPadding(dp(14),dp(8),dp(14),dp(8));
        v.setBackground(roundBg(selected?pal.accent:pal.surface2,20,
            selected?0:pal.border));
        LinearLayout.LayoutParams p=lp(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(4),dp(4),dp(4),dp(4)); v.setLayoutParams(p);
        v.setClickable(true);
        return v;
    }
    EditText input(String hint,String value,int inputType){
        EditText e=new EditText(this);
        e.setHint(hint); e.setText(value==null?"":value);
        e.setHintTextColor(pal.muted); e.setTextColor(pal.text);
        e.setTextSize(15); e.setInputType(inputType);
        e.setBackground(roundBg(pal.surface2,12,pal.border));
        e.setPadding(dp(14),dp(12),dp(14),dp(12));
        LinearLayout.LayoutParams p=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0,dp(4),0,dp(8)); e.setLayoutParams(p);
        return e;
    }
    View spacer(int h){ View v=new View(this);
        v.setLayoutParams(lp(1,dp(h))); return v; }
    void toast(String s){ Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    AlertDialog.Builder dlg(){
        return new AlertDialog.Builder(this,
            "light".equals(Prefs.theme(this))
                ?R.style.DialogProLight:R.style.DialogPro);
    }
    void confirm(String title,String msg,Runnable yes){
        dlg().setTitle(title).setMessage(msg)
            .setPositiveButton(t("হ্যাঁ","Yes"),(d,w)->yes.run())
            .setNegativeButton(t("না","No"),null).show();
    }
    int changeColor(long v){
        if(v==Long.MIN_VALUE||v==0) return pal.muted;
        return v>0?pal.green:pal.red;
    }
    String changeText(long v){
        if(v==Long.MIN_VALUE) return "—";
        return (v>0?"▲ ":v<0?"▼ ":"")+Prefs.signed(this,v);
    }
    TextView badge(String s,int bg,int fg){
        TextView v=tv(s,10,fg,true);
        v.setSingleLine(true); v.setGravity(Gravity.CENTER);
        v.setMinWidth(dp(52));
        v.setPadding(dp(8),dp(3),dp(8),dp(3));
        v.setBackground(roundBg(bg,10,0));
        LinearLayout.LayoutParams p=lp(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(4),0,0,0); v.setLayoutParams(p);
        return v;
    }

    // ---------- shell ----------
    void rebuild(){
        loadPal(); loadData();
        // Detail of an account that no longer exists (deleted /
        // restored away / stale restored state): land on its tab
        // list as a REPLACE transition, with header and bottom
        // nav built for that page — never stack the dead Detail.
        if(screen==SCR_DETAIL){
            boolean exists=false;
            for(Db.Account a:accounts)
                if(a.id==detailId){ exists=true; break; }
            if(!exists){ screen=SCR_MAIN; navReplaceOnce=true; }
        }
        // Persistent host: replacing the whole content view flashed
        // the dark window background; the splash overlay (if any)
        // must also survive rebuilds underneath it.
        if(root==null){
            root=new FrameLayout(this);
            setContentView(root);
        }else{
            for(int i=root.getChildCount()-1;i>=0;i--){
                View ch=root.getChildAt(i);
                if(ch!=splashOverlay) root.removeViewAt(i);
            }
        }
        root.setBackgroundColor(pal.bg);
        LinearLayout shell=col();
        boolean bare=screen==SCR_WELCOME||screen==SCR_LOCK
            ||(screen==SCR_LOCK_SETUP&&lockSetupMode==0);
        if(!bare) shell.addView(header());
        else shell.addView(spacer(24));
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content=col();
        content.setPadding(0,dp(4),0,dp(16));
        if(!dbError.isEmpty()){
            LinearLayout ec=card();
            ec.addView(tv(dbError,13,pal.red,true));
            content.addView(ec);
        }
        switch(screen){
            case SCR_WELCOME: buildWelcome(content); break;
            case SCR_DETAIL: buildDetail(content); break;
            case SCR_FORM: buildForm(content); break;
            case SCR_FEATURES: buildFeatures(content); break;
            case SCR_PRIVACY: buildPrivacy(content); break;
            case SCR_DEV: buildDev(content); break;
            case SCR_PROFILE_EDIT: buildProfileEdit(content); break;
            case SCR_LOCK: buildLock(content); break;
            case SCR_LOCK_SETUP: buildLockSetup(content); break;
            default:
                if(tab==TAB_HOME) buildHome(content);
                else if(tab==TAB_ACCOUNTS) buildAccounts(content);
                else if(tab==TAB_STATS) buildStats(content);
                else buildProfile(content);
        }
        scroll.addView(content);
        // pull-to-refresh on Home (main screen only)
        if(screen==SCR_MAIN&&tab==TAB_HOME){
            final float[] downY={-1}; final boolean[] fired={false};
            scroll.setOnTouchListener((v,ev)->{
                if(ev.getAction()==android.view.MotionEvent.ACTION_DOWN){
                    downY[0]=ev.getY(); fired[0]=false;
                }else if(ev.getAction()
                        ==android.view.MotionEvent.ACTION_MOVE
                        &&downY[0]>=0&&scroll.getScrollY()<=0
                        &&ev.getY()-downY[0]>dp(110)&&!fired[0]){
                    fired[0]=true;
                    refreshAllUi(null);
                }else if(ev.getAction()
                        ==android.view.MotionEvent.ACTION_UP
                        ||ev.getAction()
                        ==android.view.MotionEvent.ACTION_CANCEL){
                    downY[0]=-1;
                }
                return false;
            });
        }
        shell.addView(scroll,new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,0,1f));
        if(!bare) shell.addView(bottomNav());
        root.addView(shell,new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        if(splashOverlay!=null){
            if(splashOverlay.getParent()!=null)
                ((ViewGroup)splashOverlay.getParent())
                    .removeView(splashOverlay);
            root.addView(splashOverlay,new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if(screen==SCR_LOCK)
            getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE);
        // status bar follows theme
        getWindow().setStatusBarColor(pal.bg);
        getWindow().setNavigationBarColor(pal.bg);
        if("light".equals(Prefs.theme(this)))
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        else getWindow().getDecorView().setSystemUiVisibility(0);
        navTrack();
    }

    View header(){
        LinearLayout h=row();
        h.setPadding(dp(14),dp(12),dp(10),dp(8));
        GradientDrawable g=new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{pal.surface,pal.bg});
        h.setBackground(g);
        if(screen!=SCR_MAIN){
            TextView back=tv("←",24,pal.gold,true);
            back.setGravity(Gravity.CENTER);
            back.setMinWidth(dp(48)); back.setMinHeight(dp(48));
            back.setContentDescription(t("পিছনে","Back"));
            back.setPadding(dp(4),0,dp(12),0); back.setClickable(true);
            back.setOnClickListener(v->onBackPressed());
            h.addView(back);
        }else{
            Views.Logo logo=new Views.Logo(this,"Other");
            logo.setLayoutParams(lp(dp(40),dp(40)));
            h.addView(logo);
        }
        LinearLayout titles=col();
        titles.setPadding(dp(10),0,0,0);
        String title=screen==SCR_DETAIL?t("Account বিবরণ","Account Details")
            :screen==SCR_FORM?(editingId>0?t("Account Edit","Edit Account")
                                          :t("নতুন Account","New Account"))
            :screen==SCR_FEATURES?t("সব Feature","All Features")
            :screen==SCR_PRIVACY?"Privacy Policy"
            :screen==SCR_DEV?"Developer Info"
            :screen==SCR_PROFILE_EDIT?t("Profile Edit","Edit Profile")
            :screen==SCR_LOCK_SETUP?"Password Lock"
            :"My Social Tracker";
        titles.addView(tv(title,19,pal.text,true));
        titles.addView(tv(t("সব Followers এক জায়গায়","All your followers, one place"),
            12,pal.muted,false));
        h.addView(titles,lpW(1f));
        // refresh all (auto-fetch)
        TextView refresh=tv("⟳",24,pal.gold,true);
        refresh.setGravity(Gravity.CENTER);
        refresh.setMinWidth(dp(48)); refresh.setMinHeight(dp(48));
        refresh.setPadding(dp(10),dp(4),dp(10),dp(4)); refresh.setClickable(true);
        refresh.setContentDescription(t("এখন Refresh","Refresh now"));
        refresh.setOnClickListener(v->refreshAllUi(null));
        h.addView(refresh);
        TextView search=tv("🔍",19,pal.text,false);
        search.setGravity(Gravity.CENTER);
        search.setMinWidth(dp(48)); search.setMinHeight(dp(48));
        search.setContentDescription(t("খুঁজুন","Search"));
        search.setPadding(dp(8),dp(4),dp(8),dp(4)); search.setClickable(true);
        search.setOnClickListener(v->{ tab=TAB_ACCOUNTS; screen=SCR_MAIN; rebuild(); });
        h.addView(search);
        // profile icon (photo if set) -> tap opens Profile
        View profIcon=headerProfileIcon();
        profIcon.setClickable(true);
        profIcon.setContentDescription("Profile");
        profIcon.setOnClickListener(v->{
            tab=TAB_PROFILE; screen=SCR_MAIN; rebuild(); });
        h.addView(profIcon);
        return h;
    }

    View headerProfileIcon(){
        File f=new File(getFilesDir(),"profile.jpg");
        if(f.exists()){
            ImageView iv=avatarView(36);
            LinearLayout.LayoutParams p=lp(dp(36),dp(36));
            p.setMargins(dp(6),0,dp(2),0); iv.setLayoutParams(p);
            return iv;
        }
        TextView tvIcon=tv("👤",17,pal.gold,false);
        tvIcon.setGravity(Gravity.CENTER);
        tvIcon.setBackground(roundBg(pal.surface2,18,pal.gold));
        LinearLayout.LayoutParams p=lp(dp(36),dp(36));
        p.setMargins(dp(6),0,dp(2),0); tvIcon.setLayoutParams(p);
        return tvIcon;
    }

    View bottomNav(){
        LinearLayout nav=row();
        nav.setBackground(roundBg(pal.surface,0,pal.border));
        nav.setPadding(dp(6),dp(6),dp(6),dp(8));
        String[] icons={"🏠","👥","＋","📊","👤"};
        String[] labels={t("Home","Home"),t("Accounts","Accounts"),"",
            t("Stats","Stats"),t("Profile","Profile")};
        int[] tabs={TAB_HOME,TAB_ACCOUNTS,-1,TAB_STATS,TAB_PROFILE};
        for(int i=0;i<5;i++){
            final int idx=i;
            if(i==2){
                TextView plus=tv("＋",26,Color.WHITE,true);
                plus.setGravity(Gravity.CENTER);
                plus.setBackground(roundBg(pal.accent,26,pal.gold));
                LinearLayout.LayoutParams p=lp(dp(54),dp(54));
                p.setMargins(dp(6),0,dp(6),0); plus.setLayoutParams(p);
                plus.setClickable(true);
                plus.setOnClickListener(v->showAddMenu());
                nav.addView(plus);
                continue;
            }
            LinearLayout item=col();
            item.setGravity(Gravity.CENTER);
            boolean sel=screen==SCR_MAIN&&tab==tabs[i];
            TextView ic=tv(icons[i],20,sel?pal.gold:pal.muted,false);
            ic.setGravity(Gravity.CENTER);
            TextView lb=tv(labels[i],11,sel?pal.gold:pal.muted,sel);
            lb.setGravity(Gravity.CENTER);
            item.addView(ic); item.addView(lb);
            item.setPadding(0,dp(4),0,dp(2));
            if(sel) item.setBackground(roundBg(pal.surface2,14,0));
            item.setClickable(true);
            item.setOnClickListener(v->{ tab=tabs[idx]; screen=SCR_MAIN; rebuild(); });
            nav.addView(item,lpW(1f));
        }
        return nav;
    }

    void showAddMenu(){
        String[] opts={t("➕ নতুন Account যোগ করুন","➕ Add new account"),
            t("🔢 Follower Count যোগ করুন","🔢 Add follower count"),
            t("⟳ সব Auto Refresh করুন","⟳ Refresh all (auto)")};
        dlg().setTitle(t("যোগ করুন","Add"))
            .setItems(opts,(d,w)->{
                if(w==0){ editingId=-1; formPlatform="Telegram";
                    formCategory=Db.PERSONAL; clearFormDraft(); screen=SCR_FORM; rebuild(); }
                else if(w==1) pickAccountForCount();
                else refreshAllUi(null);
            }).show();
    }

    // ---------- aggregates ----------
    List<Db.Account> filtered(String platform,String category){
        List<Db.Account> out=new ArrayList<>();
        for(Db.Account a:accounts){
            if(platform!=null&&!"All".equals(platform)
                    &&!platform.equals(a.platform)) continue;
            if(category!=null&&!"All".equals(category)
                    &&!category.equals(a.category)) continue;
            out.add(a);
        }
        return out;
    }
    long totalOf(List<Db.Account> list){
        long s=0; for(Db.Account a:list)
            if(a.watchlist==0) s+=Db.current(es(a)); return s;
    }
    long watchTotalOf(List<Db.Account> list){
        long s=0; for(Db.Account a:list)
            if(a.watchlist!=0) s+=Db.current(es(a)); return s;
    }
    List<Db.Account> ownOnly(List<Db.Account> list){
        List<Db.Account> o=new ArrayList<>();
        for(Db.Account a:list) if(a.watchlist==0) o.add(a); return o;
    }
    long estimatedTotalOf(List<Db.Account> list){
        long s=0; for(Db.Account a:list)
            if(a.watchlist==0)
                s+=Db.estimatedValue(a,Db.current(es(a))); return s;
    }
    String valueText(long v){ return "৳"+Prefs.fmt(this,v); }
    /** Sum of known changes; MIN_VALUE if none known. kind:0 today,1 week,2 month */
    long changeSum(List<Db.Account> list,int kind){
        long s=0; boolean any=false;
        for(Db.Account a:list){
            if(a.watchlist!=0) continue;
            long v=kind==0?Db.todayChange(es(a))
                :Db.changeDays(es(a),kind==1?7:30);
            if(v!=Long.MIN_VALUE){ s+=v; any=true; }
        }
        return any?s:Long.MIN_VALUE;
    }
    List<long[]> totalPoints(List<Db.Account> list){
        list=ownOnly(list);
        TreeSet<String> dates=new TreeSet<>();
        for(Db.Account a:list) for(Db.Entry e:Db.pastOnly(es(a)))
            dates.add(e.date);
        List<long[]> pts=new ArrayList<>();
        for(String d:dates){
            long s=0; boolean any=false;
            for(Db.Account a:list){
                long v=Db.valueAtOrBefore(es(a),d);
                if(v>=0){ s+=v; any=true; }
            }
            if(any) pts.add(new long[]{Db.parseDate(d),s});
        }
        return pts;
    }
    Views.Chart chartView(List<long[]> pts,int heightDp){
        Views.Chart ch=new Views.Chart(this);
        ch.lineColor=pal.gold;
        ch.textColor=pal.muted;
        ch.gridColor="light".equals(Prefs.theme(this))?0x22000000:0x33FFFFFF;
        ch.emptyText=t("Graph-এর জন্য অন্তত ২ দিনের Count লাগবে",
                       "Need counts on at least 2 days for a graph");
        ch.fmt=v->Prefs.compact(this,v);
        if(!pts.isEmpty()){
            ch.firstLabel=Prefs.dateLabel(this,Db.fmt(pts.get(0)[0]));
            ch.lastLabel=Prefs.dateLabel(this,Db.fmt(pts.get(pts.size()-1)[0]));
        }
        ch.setData(pts);
        ch.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT,dp(heightDp)));
        return ch;
    }

    /** Points inside the selected graph range (1/7/30/0=all).
     *  Today range = yesterday baseline -> today. */
    List<long[]> rangePoints(List<long[]> pts){
        if(graphRange==0||pts.size()<2) return pts;
        long cutoff=Db.parseDate(Db.daysAgo(graphRange==1?1:graphRange));
        List<long[]> out=new ArrayList<>();
        long[] before=null;
        for(long[] p:pts){
            if(p[0]<cutoff) before=p;
            else out.add(p);
        }
        if(before!=null&&(out.isEmpty()||out.get(0)[0]>cutoff))
            out.add(0,new long[]{cutoff,before[1]});
        return out.size()>=2?out:pts;
    }
    View graphRangeChips(){
        HorizontalScrollView hsv=new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chips=row(); chips.setPadding(dp(14),dp(2),dp(14),0);
        int[] vals={1,7,30,0};
        String[] labels={t("আজ","Today"),t("সপ্তাহ","Week"),
            t("মাস","Month"),t("সব","All")};
        for(int i=0;i<vals.length;i++){
            final int v=vals[i];
            TextView ch=chip(labels[i],graphRange==v);
            ch.setOnClickListener(x->{ graphRange=v; rebuild(); });
            chips.addView(ch);
        }
        hsv.addView(chips); return hsv;
    }
    /** Dashboard: all accounts at a glance (feature 1/3/8). */
    View dashboardCard(List<Db.Account> list){
        List<Db.Account> own=ownOnly(list);
        LinearLayout c=card();
        c.addView(tv(t("📊 Dashboard — সব Account এক নজরে",
            "📊 Dashboard — all accounts at a glance"),15,pal.gold,true));
        LinearLayout r1=row(); r1.setPadding(0,dp(8),0,0);
        r1.addView(dashStat(t("মোট Followers","Total followers"),
            Prefs.fmt(this,totalOf(list))),lpW(1f));
        r1.addView(dashStat(t("Account","Accounts"),
            Prefs.num(this,String.valueOf(own.size()))),lpW(1f));
        r1.addView(dashStat(t("Watchlist","Watchlist"),
            Prefs.num(this,String.valueOf(list.size()-own.size()))),lpW(1f));
        c.addView(r1);
        LinearLayout r2=row(); r2.setPadding(0,dp(8),0,0);
        r2.addView(dashStat(t("আজ","Today"),
            changeText(changeSum(list,0))),lpW(1f));
        r2.addView(dashStat(t("৭ দিন","7 days"),
            changeText(changeSum(list,1))),lpW(1f));
        r2.addView(dashStat(t("৩০ দিন","30 days"),
            changeText(changeSum(list,2))),lpW(1f));
        c.addView(r2);
        // goal progress overall
        int goals=0; double prog=0; Db.Account nearest=null;
        long nearestLeft=Long.MAX_VALUE;
        for(Db.Account a:own) if(a.goal>0){
            goals++; long cur=Db.current(es(a));
            prog+=Math.min(1.0,(double)cur/a.goal);
            if(cur<a.goal&&a.goal-cur<nearestLeft){
                nearestLeft=a.goal-cur; nearest=a;
            }
        }
        if(goals>0){
            long avg=Math.round(prog/goals*100);
            c.addView(spacer(8));
            c.addView(tv(t("🎯 Goal Progress: ","🎯 Goal progress: ")
                +Prefs.num(this,String.valueOf(avg))+"% ("
                +Prefs.num(this,String.valueOf(goals))
                +t("টি Goal)"," goals)"),13,pal.text,true));
            c.addView(progressBar(avg,100));
            if(nearest!=null) c.addView(tv(t("সবচেয়ে কাছে: ",
                "Closest: ")+nearest.name+" — "
                +Prefs.fmt(this,nearestLeft)+t(" বাকি"," to go"),
                12,pal.muted,false));
        }
        c.addView(spacer(8));
        c.addView(tv(t("💰 আনুমানিক Page Value: ",
            "💰 Estimated page value: ")
            +valueText(estimatedTotalOf(list)),13,pal.text,true));
        c.addView(tv(t("শুধু আনুমানিক হিসাব (Followers অনুযায়ী) — "
            +"আসল দাম Engagement ও Niche অনুযায়ী বদলায়।",
            "Rough estimate from followers only — real value depends "
            +"on engagement and niche."),11,pal.muted,false));
        if(watchTotalOf(list)>0)
            c.addView(tv(t("👀 Watchlist মোট: ","👀 Watchlist total: ")
                +Prefs.fmt(this,watchTotalOf(list))
                +t(" (নিজের মোটে যোগ হয়নি)",
                   " (not in your total)"),12,pal.muted,false));
        return c;
    }
    View dashStat(String label,String value){
        LinearLayout c=col();
        c.addView(tv(label,11,pal.muted,false));
        TextView v=tv(value,16,pal.text,true); v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(v); return c;
    }

    // ---------- HOME ----------
    void buildHome(LinearLayout content){
        // platform tabs
        HorizontalScrollView hsv=new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs=row(); tabs.setPadding(dp(10),dp(4),dp(10),dp(2));
        List<String> names=new ArrayList<>();
        names.add("All"); Collections.addAll(names,Db.PLATFORMS);
        for(String name:names){
            LinearLayout chipBox=row();
            boolean sel=name.equals(platformTab);
            chipBox.setBackground(roundBg(sel?pal.accent:pal.surface2,20,
                sel?0:pal.border));
            chipBox.setPadding(dp(10),dp(6),dp(12),dp(6));
            LinearLayout.LayoutParams p=lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            p.setMargins(dp(4),dp(4),dp(4),dp(4)); chipBox.setLayoutParams(p);
            if(!"All".equals(name)){
                Views.Logo lg=new Views.Logo(this,name);
                lg.setLayoutParams(lp(dp(22),dp(22))); chipBox.addView(lg);
            }
            TextView lb=tv("All".equals(name)?t("🏠 সব","🏠 Home"):name,
                13,sel?Color.WHITE:pal.text,sel);
            lb.setPadding(dp(6),0,0,0); chipBox.addView(lb);
            chipBox.setClickable(true);
            chipBox.setOnClickListener(v->{ platformTab=name; rebuild(); });
            tabs.addView(chipBox);
        }
        hsv.addView(tabs); content.addView(hsv);

        List<Db.Account> list=filtered(platformTab,"All");
        // hero summary
        LinearLayout hero=card();
        GradientDrawable hg=new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{pal.accent,pal.accentDark});
        hg.setCornerRadius(dp(18)); hg.setStroke(dp(1),pal.gold);
        hero.setBackground(hg);
        String heroTitle="All".equals(platformTab)
            ?t("মোট Followers (সব Platform)","Grand Total Followers")
            :platformTab+" "+t("মোট","Total");
        hero.addView(tv(heroTitle,13,blend(pal.accent,0xFFFFFFFF,0.65f),true));
        hero.addView(tv(Prefs.fmt(this,totalOf(list)),36,Color.WHITE,true));
        long tc=changeSum(list,0);
        TextView todayTv=tv(t("আজ ","Today ")+changeText(tc),15,
            tc==Long.MIN_VALUE||tc==0?0xFFC9BFA3:(tc>0?0xFF5CE08F:0xFFFF8A80),true);
        hero.addView(todayTv);
        LinearLayout mini=row(); mini.setPadding(0,dp(10),0,0);
        mini.addView(miniStat(t("৭ দিনে","7 days"),changeSum(list,1)),lpW(1f));
        mini.addView(miniStat(t("৩০ দিনে","30 days"),changeSum(list,2)),lpW(1f));
        mini.addView(miniStat(t("Account","Accounts"),
            list.size(),true),lpW(1f));
        hero.addView(mini);
        content.addView(hero);

        if("All".equals(platformTab)){
            // personal vs business
            LinearLayout pvb=row();
            pvb.setPadding(dp(14),0,dp(14),0);
            pvb.addView(catCard(t("👤 Personal","👤 Personal"),
                filtered("All",Db.PERSONAL)),lpW(1f));
            View gap=new View(this); gap.setLayoutParams(lp(dp(10),1));
            pvb.addView(gap);
            pvb.addView(catCard(t("💼 Business","💼 Business"),
                filtered("All",Db.BUSINESS)),lpW(1f));
            content.addView(pvb);
        }

        if(accounts.isEmpty()){
            content.addView(emptyState());
            return;
        }
        content.addView(dashboardCard(list));

        // best grower + alerts
        Db.Account best=bestGrower(list);
        if(best!=null){
            long bv=Db.todayChange(es(best));
            if(bv==Long.MIN_VALUE) bv=Db.changeDays(es(best),7);
            LinearLayout c=card();
            c.addView(tv(t("🏆 সেরা Growth","🏆 Best Grower")
                +" ("+bestGrowerPeriod+")",14,pal.gold,true));
            LinearLayout r=row(); r.setPadding(0,dp(6),0,0);
            r.addView(accountAvatar(best,36));
            LinearLayout mid=col(); mid.setPadding(dp(10),0,0,0);
            mid.addView(tv(best.name,15,pal.text,true));
            mid.addView(tv(best.platform+" • "+Prefs.fmt(this,Db.current(es(best))),
                12,pal.muted,false));
            r.addView(mid,lpW(1f));
            r.addView(tv(changeText(bv),16,changeColor(bv),true));
            c.addView(r);
            c.setClickable(true);
            final long bid=best.id;
            c.setOnClickListener(v->{ detailId=bid; screen=SCR_DETAIL; rebuild(); });
            content.addView(c);
        }
        List<String[]> alerts=computeAlerts(list);
        if(!alerts.isEmpty()){
            content.addView(section(t("🔔 Alert","🔔 Alerts")));
            LinearLayout c=card();
            for(String[] al:alerts){
                TextView v=tv(al[0],13,pal.text,false);
                v.setPadding(0,dp(5),0,dp(5)); v.setClickable(true);
                final long aid=Long.parseLong(al[1]);
                v.setOnClickListener(x->{ detailId=aid; screen=SCR_DETAIL; rebuild(); });
                c.addView(v);
            }
            content.addView(c);
        }

        // total graph with today/week/month range
        content.addView(section(t("📈 মোট Graph","📈 Total Graph")));
        content.addView(graphRangeChips());
        LinearLayout gc=card();
        gc.addView(chartView(rangePoints(totalPoints(list)),170));
        content.addView(gc);

        // account list for this tab
        content.addView(section("All".equals(platformTab)
            ?t("সব Account","All Accounts")
            :platformTab+" "+t("Account","Accounts")));
        if(list.isEmpty()){
            LinearLayout c=card();
            c.addView(tv(t("এই Platform-এ এখনো কোনো Account নেই।",
                "No account on this platform yet."),14,pal.muted,false));
            Button add=primaryBtn(t("➕ Account যোগ করুন","➕ Add Account"));
            add.setOnClickListener(v->{ editingId=-1;
                formPlatform="All".equals(platformTab)?"Telegram":platformTab;
                formCategory=Db.PERSONAL; clearFormDraft(); screen=SCR_FORM; rebuild(); });
            LinearLayout.LayoutParams p=lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            p.setMargins(0,dp(10),0,0); add.setLayoutParams(p);
            c.addView(add); content.addView(c);
        }else{
            List<Db.Account> sorted=ownOnly(list);
            sortAccounts(sorted);
            for(Db.Account a:sorted) content.addView(accountRow(a));
            List<Db.Account> watch=new ArrayList<>();
            for(Db.Account a:list) if(a.watchlist!=0) watch.add(a);
            if(!watch.isEmpty()){
                content.addView(section(t("👀 Watchlist (অন্যের Account)",
                    "👀 Watchlist (other accounts)")));
                sortAccounts(watch);
                for(Db.Account a:watch) content.addView(accountRow(a));
            }
        }
        // last refresh info
        long lastBg=Prefs.sp(this).getLong("last_bg_refresh",0);
        TextView info=tv(t("Auto Refresh: ","Auto refresh: ")
            +refreshIntervalLabel()+" • "
            +t("শেষ Background Check: ","Last background check: ")
            +Prefs.timeLabel(this,lastBg),11,pal.muted,false);
        info.setPadding(dp(18),dp(10),dp(18),0);
        content.addView(info);
    }
    View miniStat(String label,long change){
        LinearLayout c=col();
        c.addView(tv(label,11,0xFFC9BFA3,false));
        c.addView(tv(changeText(change),15,
            change==Long.MIN_VALUE||change==0?Color.WHITE
                :(change>0?0xFF5CE08F:0xFFFF8A80),true));
        return c;
    }
    View miniStat(String label,long value,boolean plain){
        LinearLayout c=col();
        c.addView(tv(label,11,0xFFC9BFA3,false));
        c.addView(tv(Prefs.fmt(this,value),15,Color.WHITE,true));
        return c;
    }
    View catCard(String title,List<Db.Account> list){
        LinearLayout c=col();
        c.setBackground(roundBg(pal.surface,18,pal.border));
        c.setPadding(dp(14),dp(12),dp(14),dp(12));
        LinearLayout.LayoutParams p=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0,dp(6),0,dp(6)); c.setLayoutParams(p);
        c.addView(tv(title,13,pal.gold,true));
        c.addView(tv(Prefs.fmt(this,totalOf(list)),22,pal.text,true));
        long tc=changeSum(list,0);
        c.addView(tv(t("আজ ","Today ")+changeText(tc),12,changeColor(tc),true));
        c.addView(tv(Prefs.num(this,String.valueOf(list.size()))
            +" "+t("টি Account","accounts"),11,pal.muted,false));
        c.setClickable(true);
        c.setOnClickListener(v->{ tab=TAB_ACCOUNTS;
            catFilter=title.contains("Personal")?Db.PERSONAL:Db.BUSINESS;
            rebuild(); });
        return c;
    }
    View emptyState(){
        LinearLayout c=card(); c.setGravity(Gravity.CENTER_HORIZONTAL);
        Views.Logo lg=new Views.Logo(this,"Other");
        lg.setLayoutParams(lp(dp(72),dp(72))); c.addView(lg);
        TextView h=tv(t("প্রথম Account যোগ করুন!","Add your first account!"),
            18,pal.text,true); h.setGravity(Gravity.CENTER);
        h.setPadding(0,dp(10),0,dp(4)); c.addView(h);
        TextView s=tv(t("Telegram, X, YouTube, Facebook, Instagram, TikTok — "
            +"সব Followers এক জায়গায় দেখুন। Telegram ও YouTube-এর Count "
            +"Public Page থেকে নিজে নিজে আসবে, বাকিগুলো হাতে বসাতে পারবেন।",
            "Telegram, X, YouTube, Facebook, Instagram, TikTok — all "
            +"followers in one place. Telegram & YouTube counts fetch "
            +"automatically from public pages; others can be entered manually."),
            13,pal.muted,false);
        s.setGravity(Gravity.CENTER); c.addView(s);
        Button add=primaryBtn(t("➕ Account যোগ করুন","➕ Add Account"));
        add.setOnClickListener(v->{ editingId=-1; formPlatform="Telegram";
            formCategory=Db.PERSONAL; clearFormDraft(); screen=SCR_FORM; rebuild(); });
        LinearLayout.LayoutParams p=lp(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0,dp(14),0,dp(4)); add.setLayoutParams(p);
        c.addView(add);
        return c;
    }
    String bestGrowerPeriod="";
    Db.Account bestGrower(List<Db.Account> list){
        // compare like with like: today for everyone, else 7 days
        for(int kind=0;kind<2;kind++){
            Db.Account best=null; long bestVal=0;
            for(Db.Account a:list){
                if(a.watchlist!=0) continue;
                long v=kind==0?Db.todayChange(es(a))
                    :Db.changeDays(es(a),7);
                if(v!=Long.MIN_VALUE&&v>bestVal){ bestVal=v; best=a; }
            }
            if(best!=null){
                bestGrowerPeriod=kind==0?t("আজ","today"):t("৭ দিনে","7 days");
                return best;
            }
        }
        return null;
    }
    /** [text, accountId] alerts: big gain/drop today, goal reached, stale. */
    List<String[]> computeAlerts(List<Db.Account> list){
        List<String[]> out=new ArrayList<>();
        for(Db.Account a:list){
            List<Db.Entry> e=es(a);
            long tc=Db.todayChange(e);
            long cur=Db.current(e);
            long prevC=cur-tc;
            boolean sudden=tc!=Long.MIN_VALUE&&prevC>0
                &&Math.abs(tc)>=50&&Math.abs(tc)*100>=prevC*10;
            if(tc!=Long.MIN_VALUE&&tc!=0
                    &&(sudden||Math.abs(tc)>=10
                        ||(cur>0&&Math.abs(tc)*100>=cur*5))){
                out.add(new String[]{(sudden?"⚡":"")
                    +(tc>0?"📈 ":"📉 ")+a.name+" ("+a.platform
                    +") "+(sudden?t("হঠাৎ ","sudden "):"")
                    +t("আজ ","today ")+changeText(tc),
                    String.valueOf(a.id)});
            }
            if(a.goal>0&&cur>=a.goal)
                out.add(new String[]{"🎯 "+a.name+" "+t("Goal পূরণ হয়েছে! (",
                    "reached its goal! (")+Prefs.fmt(this,cur)+")",
                    String.valueOf(a.id)});
            Db.Entry last=Db.latest(e);
            if(last!=null&&Db.daysBetween(last.date,Db.today())>=3)
                out.add(new String[]{"⏰ "+a.name+" "+t("শেষ Count ",
                    "last count ")+Prefs.dateLabel(this,last.date)
                    +t(" — নতুন Count বসান"," — add a fresh count"),
                    String.valueOf(a.id)});
            if(last==null)
                out.add(new String[]{"🔢 "+a.name+" "
                    +t("এখনো কোনো Count বসানো হয়নি","has no count yet"),
                    String.valueOf(a.id)});
        }
        return out;
    }
    void sortAccounts(List<Db.Account> list){
        Collections.sort(list,(x,y)->{
            if(sortMode==1) return x.name.compareToIgnoreCase(y.name);
            if(sortMode==2){
                long a=Db.todayChange(es(x)),b=Db.todayChange(es(y));
                if(a==Long.MIN_VALUE)a=-Long.MAX_VALUE/2;
                if(b==Long.MIN_VALUE)b=-Long.MAX_VALUE/2;
                return Long.compare(b,a);
            }
            return Long.compare(Db.current(es(y)),Db.current(es(x)));
        });
    }
    // profile-picture cache: bounded LRU + failed-url cooldown +
    // in-flight dedupe (no unbounded growth / repeat downloads)
    static final android.util.LruCache<String,Bitmap> avatarCache=
        new android.util.LruCache<String,Bitmap>(24*1024){
            @Override protected int sizeOf(String k,Bitmap v){
                return Math.max(1,v.getByteCount()/1024);
            }};
    static final Map<String,Long> avatarFail=new HashMap<>();
    static final java.util.Set<String> avatarLoading=
        java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    /** Circular profile picture over the platform logo; logo shows
     *  until/unless the picture downloads. */
    View accountAvatar(Db.Account a,int sizeDp){
        FrameLayout f=new FrameLayout(this);
        f.setLayoutParams(lp(dp(sizeDp),dp(sizeDp)));
        Views.Logo lg=new Views.Logo(this,a.platform);
        lg.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        f.addView(lg);
        if(a.imageUrl!=null&&a.imageUrl.startsWith("http")){
            ImageView iv=new ImageView(this);
            iv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            iv.setOutlineProvider(new ViewOutlineProvider(){
                @Override public void getOutline(View v,Outline o){
                    o.setOval(0,0,v.getWidth(),v.getHeight());
                }});
            iv.setTag(a.imageUrl);
            Bitmap cached=avatarCache.get(a.imageUrl);
            if(cached!=null) iv.setImageBitmap(cached);
            else{
                long failAt=avatarFail.getOrDefault(a.imageUrl,0L);
                if(System.currentTimeMillis()-failAt>10*60000L
                        &&avatarLoading.add(a.imageUrl))
                new Thread(()->{
                    Bitmap bm=Fetcher.fetchBitmap(a.imageUrl);
                    avatarLoading.remove(a.imageUrl);
                    if(bm!=null){
                        avatarCache.put(a.imageUrl,bm);
                        ui.post(()->{ if(a.imageUrl.equals(iv.getTag()))
                            iv.setImageBitmap(bm); });
                    }else avatarFail.put(a.imageUrl,
                        System.currentTimeMillis());
                },"avatar").start();
            }
            f.addView(iv);
        }
        return f;
    }
    View accountRow(Db.Account a){
        LinearLayout c=card();
        LinearLayout r=row();
        r.addView(accountAvatar(a,46));
        LinearLayout mid=col(); mid.setPadding(dp(12),0,dp(6),0);
        LinearLayout nameRow=row();
        TextView nm15=tv(a.name,15,pal.text,true);
        nm15.setSingleLine(true);
        nm15.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameRow.addView(nm15,lpW(1f));
        boolean auto=a.autoFetch!=0&&Fetcher.attemptable(a.platform)
            &&!Fetcher.handle(a.platform,a.username).isEmpty();
        nameRow.addView(badge(auto?"AUTO":"MANUAL",
            auto?pal.green:pal.surface2,auto?Color.WHITE:pal.muted));
        mid.addView(nameRow);
        String sub=a.platform
            +(a.username.isEmpty()?"":" • "+a.username)
            +" • "+(a.watchlist!=0?t("👀 Watchlist","👀 Watchlist")
                :Db.BUSINESS.equals(a.category)
                ?t("Business","Business"):t("Personal","Personal"));
        mid.addView(tv(sub,12,pal.muted,false));
        if(a.lastUpdated>0)
            mid.addView(tv(t("শেষ Update: ","Updated: ")
                +Prefs.timeLabel(this,a.lastUpdated),11,pal.muted,false));
        r.addView(mid,lpW(1f));
        LinearLayout right=col(); right.setGravity(Gravity.END);
        TextView cur=tv(Prefs.fmt(this,Db.current(es(a))),17,pal.text,true);
        cur.setGravity(Gravity.END); right.addView(cur);
        long tc=Db.todayChange(es(a));
        TextView ch=tv(changeText(tc),12,changeColor(tc),true);
        ch.setGravity(Gravity.END); right.addView(ch);
        r.addView(right);
        c.addView(r);
        if(a.goal>0){
            long curV=Db.current(es(a));
            c.addView(spacer(8));
            c.addView(progressBar(curV,a.goal));
            c.addView(tv(t("Goal ","Goal ")+Prefs.fmt(this,curV)+" / "
                +Prefs.fmt(this,a.goal)+" ("
                +Prefs.num(this,String.valueOf(
                    Math.min(100,a.goal==0?0:curV*100/a.goal)))+"%)",
                11,pal.muted,false));
        }
        c.setClickable(true);
        c.setOnClickListener(v->{ detailId=a.id; screen=SCR_DETAIL; rebuild(); });
        return c;
    }
    View progressBar(long cur,long goal){
        FrameLayout f=new FrameLayout(this);
        f.setBackground(roundBg(pal.surface2,8,0));
        f.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT,dp(10)));
        View fill=new View(this);
        float frac=goal<=0?0:Math.min(1f,(float)cur/goal);
        fill.setBackground(roundBg(pal.accent,8,0));
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(
            0,ViewGroup.LayoutParams.MATCH_PARENT);
        // width set after layout via post
        fill.setLayoutParams(p);
        f.addView(fill);
        f.post(()->{
            FrameLayout.LayoutParams fp=(FrameLayout.LayoutParams)
                fill.getLayoutParams();
            fp.width=frac<=0?0:Math.max(dp(10),(int)(f.getWidth()*frac));
            fill.setLayoutParams(fp);
        });
        return f;
    }

    // ---------- ACCOUNTS ----------
    void buildAccounts(LinearLayout content){
        LinearLayout searchCard=card();
        EditText search=input(t("🔍 Account খুঁজুন (নাম / Username / Platform)",
            "🔍 Search accounts (name / username / platform)"),
            searchQuery,InputType.TYPE_CLASS_TEXT);
        searchCard.addView(search);
        HorizontalScrollView hsv=new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chips=row();
        String[] cats={"All",Db.PERSONAL,Db.BUSINESS,"Watchlist"};
        for(String cat:cats){
            TextView ch=chip("All".equals(cat)?t("সব","All")
                :"Watchlist".equals(cat)?"👀 Watchlist":cat,
                cat.equals(catFilter));
            ch.setOnClickListener(v->{ catFilter=cat; rebuild(); });
            chips.addView(ch);
        }
        String[] sorts={t("Followers অনুযায়ী","By followers"),
            t("নাম অনুযায়ী","By name"),t("আজকের Growth","By today's growth")};
        TextView sortChip=chip("⇅ "+sorts[sortMode],false);
        sortChip.setOnClickListener(v->{
            dlg().setTitle(t("সাজান","Sort by")).setItems(sorts,(d,w)->{
                sortMode=w; rebuild();
            }).show();
        });
        chips.addView(sortChip);
        hsv.addView(chips); searchCard.addView(hsv);
        content.addView(searchCard);

        accountsListBox=col();
        content.addView(accountsListBox);
        fillAccountsList();
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                searchQuery=s.toString(); fillAccountsList();
            }
            public void afterTextChanged(android.text.Editable s){}
        });
        if(accounts.isEmpty()) content.addView(emptyState());
    }
    void fillAccountsList(){
        if(accountsListBox==null) return;
        accountsListBox.removeAllViews();
        String q=searchQuery.trim().toLowerCase(Locale.US);
        List<Db.Account> list=new ArrayList<>();
        String qq=q.startsWith("@")?q.substring(1):q;
        for(Db.Account a:accounts){
            if("Watchlist".equals(catFilter)&&a.watchlist==0) continue;
            if(!"All".equals(catFilter)&&!"Watchlist".equals(catFilter)
                    &&!catFilter.equals(a.category)) continue;
            if(qq.isEmpty()||a.name.toLowerCase(Locale.US).contains(qq)
                    ||a.username.toLowerCase(Locale.US).contains(qq)
                    ||a.platform.toLowerCase(Locale.US).contains(qq)
                    ||a.category.toLowerCase(Locale.US).contains(qq)
                    ||(a.watchlist!=0&&"watchlist".contains(qq)))
                list.add(a);
        }
        sortAccounts(list);
        if(list.isEmpty()&&!accounts.isEmpty()){
            LinearLayout c=card();
            c.addView(tv(t("কোনো Account মিলল না।","No account matches."),
                14,pal.muted,false));
            accountsListBox.addView(c);
        }
        for(Db.Account a:list) accountsListBox.addView(accountRow(a));
    }

    // ---------- STATS ----------
    void buildStats(LinearLayout content){
        if(accounts.isEmpty()){ content.addView(emptyState()); return; }
        List<Db.Account> all=filtered("All","All");
        LinearLayout hero=card();
        hero.addView(tv(t("মোট Followers","Grand Total"),13,pal.gold,true));
        hero.addView(tv(Prefs.fmt(this,totalOf(all)),32,pal.text,true));
        LinearLayout r=row();
        r.addView(statBox(t("আজ","Today"),changeSum(all,0)),lpW(1f));
        r.addView(statBox(t("৭ দিন","7 days"),changeSum(all,1)),lpW(1f));
        r.addView(statBox(t("৩০ দিন","30 days"),changeSum(all,2)),lpW(1f));
        hero.addView(r);
        content.addView(hero);

        content.addView(dashboardCard(all));
        content.addView(section(t("📈 মোট Graph","📈 Total Graph")));
        content.addView(graphRangeChips());
        LinearLayout gc=card();
        gc.addView(chartView(rangePoints(totalPoints(all)),190));
        content.addView(gc);
        buildCompare(content);

        content.addView(section(t("Platform অনুযায়ী","By Platform")));
        LinearLayout pc=card();
        long maxPlat=1;
        for(String p:Db.PLATFORMS)
            maxPlat=Math.max(maxPlat,totalOf(filtered(p,"All")));
        for(String p:Db.PLATFORMS){
            List<Db.Account> list=filtered(p,"All");
            if(list.isEmpty()) continue;
            LinearLayout row1=row(); row1.setPadding(0,dp(6),0,dp(2));
            Views.Logo lg=new Views.Logo(this,p);
            lg.setLayoutParams(lp(dp(30),dp(30))); row1.addView(lg);
            TextView nm=tv(p+" ("+Prefs.num(this,String.valueOf(list.size()))+")",
                14,pal.text,true);
            nm.setPadding(dp(10),0,0,0); row1.addView(nm,lpW(1f));
            row1.addView(tv(Prefs.fmt(this,totalOf(list)),14,pal.text,true));
            long tc=changeSum(list,0);
            TextView ch=tv("  "+changeText(tc),12,changeColor(tc),true);
            row1.addView(ch);
            pc.addView(row1);
            pc.addView(progressBar(totalOf(list),maxPlat));
            row1.setClickable(true);
            row1.setOnClickListener(v->{ platformTab=p; tab=TAB_HOME; rebuild(); });
        }
        content.addView(pc);

        content.addView(section(t("Personal বনাম Business","Personal vs Business")));
        LinearLayout pvb=row(); pvb.setPadding(dp(14),0,dp(14),0);
        pvb.addView(catCard("👤 Personal",filtered("All",Db.PERSONAL)),lpW(1f));
        View gap=new View(this); gap.setLayoutParams(lp(dp(10),1)); pvb.addView(gap);
        pvb.addView(catCard("💼 Business",filtered("All",Db.BUSINESS)),lpW(1f));
        content.addView(pvb);

        // ranking: all platforms together, then each platform alone
        addRanking(content,t("🏆 সব Platform Ranking (Followers)",
            "🏆 All Platforms Ranking (Followers)"),ownOnly(all),true);
        for(String p:Db.PLATFORMS){
            List<Db.Account> list=filtered(p,"All");
            if(list.isEmpty()) continue;
            addRanking(content,"🏆 "+p+" "+t("Ranking","Ranking"),
                list,false);
        }

        List<String[]> alerts=computeAlerts(all);
        if(!alerts.isEmpty()){
            content.addView(section(t("🔔 সব Alert","🔔 All Alerts")));
            LinearLayout c=card();
            for(String[] al:alerts){
                TextView v=tv(al[0],13,pal.text,false);
                v.setPadding(0,dp(5),0,dp(5)); v.setClickable(true);
                final long aid=Long.parseLong(al[1]);
                v.setOnClickListener(x->{ detailId=aid; screen=SCR_DETAIL; rebuild(); });
                c.addView(v);
            }
            content.addView(c);
        }
    }
    /** One ranking list (followers desc, medals for top 3). */
    void addRanking(LinearLayout content,String title,
            List<Db.Account> list,boolean showPlatform){
        content.addView(section(title));
        List<Db.Account> ranked=new ArrayList<>(list);
        Collections.sort(ranked,(x,y)->
            Long.compare(Db.current(es(y)),Db.current(es(x))));
        int rank=0; long prevCount=Long.MIN_VALUE;
        for(int i=0;i<ranked.size();i++){
            Db.Account a=ranked.get(i);
            long curC=Db.current(es(a));
            if(curC!=prevCount){ rank=i+1; prevCount=curC; }
            LinearLayout c=card();
            LinearLayout rr=row();
            String medal=rank==1?"🥇":rank==2?"🥈":rank==3?"🥉":"";
            TextView rk=tv((medal.isEmpty()?"":medal+" ")
                +Prefs.num(this,String.valueOf(rank)),16,pal.gold,true);
            rk.setMinWidth(dp(52)); rr.addView(rk);
            rr.addView(accountAvatar(a,36));
            LinearLayout mid=col(); mid.setPadding(dp(10),0,dp(6),0);
            TextView nm=tv(a.name,14,pal.text,true);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            mid.addView(nm);
            long mile=Db.nextMilestone(Db.current(es(a)));
            mid.addView(tv((showPlatform?a.platform+" • ":"")
                +t("পরের Milestone: ","Next milestone: ")
                +Prefs.compact(this,mile)+" ("
                +Prefs.fmt(this,mile-Db.current(es(a)))
                +t(" বাকি)"," to go)"),11,pal.muted,false));
            rr.addView(mid,lpW(1f));
            rr.addView(tv(Prefs.fmt(this,Db.current(es(a))),15,pal.text,true));
            c.addView(rr);
            c.setClickable(true);
            final long aid=a.id;
            c.setOnClickListener(v->{ detailId=aid; screen=SCR_DETAIL; rebuild(); });
            content.addView(c);
        }
    }
    View statBox(String label,long change){
        LinearLayout c=col(); c.setPadding(0,dp(8),0,0);
        c.addView(tv(label,11,pal.muted,false));
        c.addView(tv(changeText(change),15,changeColor(change),true));
        return c;
    }

    // ---------- COMPARE (feature 6) ----------
    void buildCompare(LinearLayout content){
        content.addView(section(t("⚖️ দুটি Account তুলনা",
            "⚖️ Compare Two Accounts")));
        LinearLayout c=card();
        if(accounts.size()<2){
            c.addView(tv(t("তুলনার জন্য অন্তত ২টি Account যোগ করুন।",
                "Add at least 2 accounts to compare."),13,pal.muted,false));
            content.addView(c); return;
        }
        Db.Account a=findAccount(compareA), b=findAccount(compareB);
        if(a==null){ a=accounts.get(0); compareA=a.id; }
        if(b==null||b.id==a.id){
            for(Db.Account x:accounts) if(x.id!=a.id){ b=x; break; }
            compareB=b.id;
        }
        LinearLayout pick=row();
        Button pa=ghostBtn("🅰 "+a.name);
        pa.setOnClickListener(v->pickCompare(true));
        pick.addView(pa,lpW(1f));
        View g=new View(this); g.setLayoutParams(lp(dp(8),1)); pick.addView(g);
        Button pb=ghostBtn("🅱 "+b.name);
        pb.setOnClickListener(v->pickCompare(false));
        pick.addView(pb,lpW(1f));
        c.addView(pick);
        c.addView(spacer(8));
        c.addView(compareRow(t("Followers","Followers"),
            Prefs.fmt(this,Db.current(es(a))),
            Prefs.fmt(this,Db.current(es(b))),
            Long.compare(Db.current(es(a)),Db.current(es(b)))));
        c.addView(compareRow(t("আজ","Today"),
            changeText(Db.todayChange(es(a))),
            changeText(Db.todayChange(es(b))),
            cmpChange(Db.todayChange(es(a)),Db.todayChange(es(b)))));
        c.addView(compareRow(t("৭ দিন","7 days"),
            changeText(Db.changeDays(es(a),7)),
            changeText(Db.changeDays(es(b),7)),
            cmpChange(Db.changeDays(es(a),7),Db.changeDays(es(b),7))));
        c.addView(compareRow(t("৩০ দিন","30 days"),
            changeText(Db.changeDays(es(a),30)),
            changeText(Db.changeDays(es(b),30)),
            cmpChange(Db.changeDays(es(a),30),Db.changeDays(es(b),30))));
        c.addView(compareRow(t("Goal","Goal"),
            a.goal>0?Prefs.fmt(this,a.goal):"—",
            b.goal>0?Prefs.fmt(this,b.goal):"—",0));
        c.addView(compareRow(t("পরের Milestone","Next milestone"),
            Prefs.compact(this,Db.nextMilestone(Db.current(es(a)))),
            Prefs.compact(this,Db.nextMilestone(Db.current(es(b)))),0));
        c.addView(compareRow(t("আনুমানিক Value","Estimated value"),
            valueText(Db.estimatedValue(a,Db.current(es(a)))),
            valueText(Db.estimatedValue(b,Db.current(es(b)))),
            Long.compare(Db.estimatedValue(a,Db.current(es(a))),
                Db.estimatedValue(b,Db.current(es(b))))));
        long diff=Db.current(es(a))-Db.current(es(b));
        c.addView(spacer(6));
        c.addView(tv(diff==0?t("দুজনেই সমান Followers-এ আছেন।",
                "Both have the same followers.")
            :(diff>0?a.name:b.name)+" "
                +Prefs.fmt(this,Math.abs(diff))
                +t(" Followers এগিয়ে।"," followers ahead."),
            13,pal.gold,true));
        // dual-line graph
        List<long[]> paPts=new ArrayList<>(),pbPts=new ArrayList<>();
        for(Db.Entry e:Db.pastOnly(es(a)))
            paPts.add(new long[]{Db.parseDate(e.date),e.count});
        for(Db.Entry e:Db.pastOnly(es(b)))
            pbPts.add(new long[]{Db.parseDate(e.date),e.count});
        Views.Chart ch=chartView(rangePoints(paPts),170);
        ch.points2=rangePoints(pbPts);
        ch.lineColor2=0xFFE8C766;
        c.addView(ch);
        c.addView(tv("🅰 "+a.name+"   🟡 🅱 "+b.name,11,pal.muted,false));
        content.addView(c);
    }
    Db.Account findAccount(long id){
        for(Db.Account a:accounts) if(a.id==id) return a;
        return null;
    }
    int cmpChange(long x,long y){
        if(x==Long.MIN_VALUE||y==Long.MIN_VALUE) return 0;
        return Long.compare(x,y);
    }
    View compareRow(String label,String va,String vb,int winner){
        LinearLayout r=row(); r.setPadding(0,dp(5),0,dp(5));
        TextView la=tv(va,13,winner>0?pal.green:pal.text,winner>0);
        r.addView(la,lpW(1f));
        TextView mid=tv(label,11,pal.muted,false);
        mid.setGravity(Gravity.CENTER); r.addView(mid,lpW(1f));
        TextView lb=tv(vb,13,winner<0?pal.green:pal.text,winner<0);
        lb.setGravity(Gravity.END); r.addView(lb,lpW(1f));
        return r;
    }
    void pickCompare(boolean first){
        String[] names=new String[accounts.size()];
        for(int i=0;i<accounts.size();i++){
            Db.Account a=accounts.get(i);
            names[i]=a.name+" ("+a.platform+") — "
                +Prefs.fmt(this,Db.current(es(a)));
        }
        dlg().setTitle(first?t("প্রথম Account বাছুন","Pick first account")
                             :t("দ্বিতীয় Account বাছুন","Pick second account"))
            .setItems(names,(d,w)->{
                if(first) compareA=accounts.get(w).id;
                else compareB=accounts.get(w).id;
                rebuild();
            }).show();
    }

    // ---------- DETAIL ----------
    long historyForId=-1;
    void buildDetail(LinearLayout content){
        if(historyForId!=detailId){ historyForId=detailId; historyShown=60; }
        Db.Account a=Db.get(this).account(detailId);
        if(a==null){ screen=SCR_MAIN; navReplaceOnce=true;
            buildHome(content); return; } // safety net; see rebuild()
        List<Db.Entry> e=es(a);
        long cur=Db.current(e);
        LinearLayout hero=card();
        LinearLayout r=row();
        r.addView(accountAvatar(a,58));
        LinearLayout mid=col(); mid.setPadding(dp(12),0,0,0);
        LinearLayout nameRow=row();
        TextView nm19=tv(a.name,19,pal.text,true);
        nm19.setSingleLine(true);
        nm19.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameRow.addView(nm19,lpW(1f));
        boolean auto=a.autoFetch!=0&&Fetcher.attemptable(a.platform)
            &&!Fetcher.handle(a.platform,a.username).isEmpty();
        nameRow.addView(badge(auto?"AUTO":"MANUAL",
            auto?pal.green:pal.surface2,auto?Color.WHITE:pal.muted));
        mid.addView(nameRow);
        mid.addView(tv(a.platform+" • "
            +(Db.BUSINESS.equals(a.category)?"Business":"Personal"),
            13,pal.muted,false));
        if(!a.username.isEmpty()){
            TextView link=tv(a.username+"  ↗",13,pal.gold,false);
            link.setClickable(true);
            link.setOnClickListener(v->openAccountLink(a));
            mid.addView(link);
        }
        r.addView(mid,lpW(1f));
        hero.addView(r);
        hero.addView(spacer(10));
        hero.addView(tv(t("বর্তমান Followers","Current Followers"),
            12,pal.muted,false));
        hero.addView(tv(Prefs.fmt(this,cur),34,pal.text,true));
        LinearLayout stats=row();
        stats.addView(statBox(t("আজ","Today"),Db.todayChange(e)),lpW(1f));
        stats.addView(statBox(t("৭ দিন","7 days"),Db.changeDays(e,7)),lpW(1f));
        stats.addView(statBox(t("৩০ দিন","30 days"),Db.changeDays(e,30)),lpW(1f));
        double avg=Db.avgDailyGrowth(e);
        LinearLayout avgBox=col(); avgBox.setPadding(0,dp(8),0,0);
        avgBox.addView(tv(t("গড়/দিন","Avg/day"),11,pal.muted,false));
        avgBox.addView(tv(avg==0?"—":(avg>0?"+":"")
            +Prefs.num(this,String.format(Locale.US,"%.1f",avg)),
            15,avg>0?pal.green:(avg<0?pal.red:pal.muted),true));
        stats.addView(avgBox,lpW(1f));
        hero.addView(stats);
        hero.addView(spacer(8));
        hero.addView(tv(t("শেষ Update: ","Last updated: ")
            +Prefs.timeLabel(this,a.lastUpdated)
            +(a.lastSource.isEmpty()?"":" • "+a.lastSource),
            11,pal.muted,false));
        // actions
        LinearLayout acts=row(); acts.setPadding(0,dp(12),0,0);
        Button addCount=primaryBtn(t("🔢 Count যোগ","🔢 Add Count"));
        addCount.setOnClickListener(v->showCountDialog(a,null));
        acts.addView(addCount,lpW(1f));
        View g1=new View(this); g1.setLayoutParams(lp(dp(8),1)); acts.addView(g1);
        Button refresh=ghostBtn(t("⟳ Refresh","⟳ Refresh"));
        refresh.setOnClickListener(v->refreshAllUi(a));
        acts.addView(refresh,lpW(1f));
        View g2=new View(this); g2.setLayoutParams(lp(dp(8),1)); acts.addView(g2);
        Button edit=ghostBtn(t("✏️ Edit","✏️ Edit"));
        edit.setOnClickListener(v->{ editingId=a.id; formPlatform=a.platform;
            formCategory=a.category; clearFormDraft(); screen=SCR_FORM; rebuild(); });
        acts.addView(edit,lpW(1f));
        hero.addView(acts);
        content.addView(hero);

        // goal + milestone
        LinearLayout gc=card();
        gc.addView(tv(t("🎯 Goal ও Milestone","🎯 Goal & Milestone"),
            15,pal.gold,true));
        if(a.goal>0){
            gc.addView(spacer(8));
            gc.addView(progressBar(cur,a.goal));
            gc.addView(tv(Prefs.fmt(this,cur)+" / "+Prefs.fmt(this,a.goal)
                +" ("+Prefs.num(this,String.valueOf(
                    Math.min(100,cur*100/Math.max(1,a.goal))))+"%) • "
                +Prefs.fmt(this,Math.max(0,a.goal-cur))
                +t(" বাকি"," remaining"),12,pal.muted,false));
            if(cur<a.goal){
                if(avg>0){
                    long days=(long)Math.ceil((a.goal-cur)/avg);
                    gc.addView(tv(t("এই গতিতে আনুমানিক ","At this pace, about ")
                        +Prefs.fmt(this,days)
                        +t(" দিনে Goal পূরণ হবে।"," days to reach the goal."),
                        13,pal.green,true));
                }else gc.addView(tv(t(
                    "Goal-এর সময় হিসাব করতে আরও কয়েক দিনের Growth লাগবে।",
                    "Need a few days of growth to estimate goal time."),
                    12,pal.muted,false));
            }else gc.addView(tv(t("🎉 Goal পূরণ হয়েছে!",
                "🎉 Goal reached!"),14,pal.green,true));
        }else{
            gc.addView(tv(t("কোনো Goal সেট করা নেই। Edit থেকে Goal বসান।",
                "No goal set. Add one from Edit."),13,pal.muted,false));
        }
        long mile=Db.nextMilestone(cur);
        gc.addView(spacer(8));
        gc.addView(tv(t("পরের Milestone: ","Next milestone: ")
            +Prefs.compact(this,mile)+" ("+Prefs.fmt(this,mile-cur)
            +t(" বাকি)"," to go)"),13,pal.text,true));
        gc.addView(progressBar(cur,mile));
        content.addView(gc);

        // estimated value (feature 8)
        LinearLayout vc=card();
        vc.addView(tv(t("💰 আনুমানিক Page Value","💰 Estimated Page Value"),
            15,pal.gold,true));
        vc.addView(tv(valueText(Db.estimatedValue(a,cur)),24,pal.text,true));
        double rate=a.valuePer1000>0?a.valuePer1000
            :Db.defaultValuePer1000(a.platform);
        vc.addView(tv(t("হিসাব: প্রতি ১,০০০ Followers ≈ ",
            "Based on approx. per 1,000 followers ≈ ")
            +valueText(Math.round(rate))
            +t("। শুধু আনুমানিক — আসল দাম Engagement, দেশ ও Niche "
               +"অনুযায়ী অনেক বদলায়। Edit থেকে নিজের Rate বসাতে পারবেন।",
               ". Estimate only — real value varies a lot with "
               +"engagement, country and niche. Set your own rate in Edit."),
            11,pal.muted,false));
        content.addView(vc);

        // graph
        content.addView(section(t("📈 Graph","📈 Graph")));
        content.addView(graphRangeChips());
        LinearLayout chartCard=card();
        List<long[]> pts=new ArrayList<>();
        for(Db.Entry en:Db.pastOnly(e))
            pts.add(new long[]{Db.parseDate(en.date),en.count});
        chartCard.addView(chartView(rangePoints(pts),190));
        content.addView(chartCard);

        // history
        content.addView(section(t("🗂️ Count History","🗂️ Count History")));
        if(e.isEmpty()){
            LinearLayout c=card();
            c.addView(tv(t("এখনো কোনো Count নেই। উপরে Count যোগ করুন "
                +"অথবা Refresh চাপুন।",
                "No counts yet. Add a count above or tap Refresh."),
                13,pal.muted,false));
            content.addView(c);
        }
        List<Db.Entry> rev=new ArrayList<>(e);
        Collections.reverse(rev);
        int shown=0;
        for(Db.Entry en:rev){
            if(shown>=historyShown) break;
            shown++;
            LinearLayout c=card();
            LinearLayout rr=row();
            LinearLayout left=col();
            left.addView(tv(Prefs.dateLabel(this,en.date),14,pal.text,true));
            left.addView(tv("auto".equals(en.source)
                ?t("Auto (Public Page)","Auto (public page)")
                :t("Manual","Manual"),11,pal.muted,false));
            rr.addView(left,lpW(1f));
            // change vs previous entry
            int idx=e.indexOf(en);
            if(idx>0){
                long d=en.count-e.get(idx-1).count;
                rr.addView(tv(changeText(d)+"  ",12,changeColor(d),true));
            }
            rr.addView(tv(Prefs.fmt(this,en.count),16,pal.text,true));
            TextView del=tv("  🗑️",16,pal.red,false);
            del.setPadding(dp(10),dp(4),dp(2),dp(4)); del.setClickable(true);
            del.setOnClickListener(v->{
                Db.Entry snapshot=en;
                Db.get(this).deleteEntry(en.id);
                dataChanged(); rebuild();
                showUndo(t("Count মুছে ফেলা হয়েছে","Count deleted"),()->{
                    Db.get(this).restoreEntry(snapshot);
                    dataChanged(); rebuild();
                });
            });
            rr.addView(del);
            c.addView(rr);
            c.setClickable(true);
            c.setOnClickListener(v->showCountDialog(a,en));
            content.addView(c);
        }

        if(rev.size()>historyShown){
            Button more=ghostBtn(t("আরও History দেখুন (",
                "Show more history (")
                +Prefs.num(this,String.valueOf(rev.size()-historyShown))
                +t("টি বাকি)"," more)"));
            more.setOnClickListener(v->{ historyShown+=100; rebuild(); });
            LinearLayout mc=card(); mc.addView(more); content.addView(mc);
        }
        // delete account
        LinearLayout dc=card();
        Button delAcc=btn(t("🗑️ Account মুছুন","🗑️ Delete Account"),
            pal.surface2,pal.red);
        delAcc.setOnClickListener(v->confirm(
            t("Account মুছবেন?","Delete account?"),
            a.name+" "+t("ও এর সব History মুছে যাবে।",
                "and all its history will be deleted."),()->{
                Db.Account snap=a;
                List<Db.Entry> snapEntries=new ArrayList<>(es(a));
                Db.get(this).deleteAccount(a.id);
                dataChanged(); navReplaceOnce=true;
                screen=SCR_MAIN; rebuild();
                showUndo(t("Account মুছে ফেলা হয়েছে","Account deleted"),()->{
                    Db.get(this).restoreAccount(snap,snapEntries);
                    dataChanged(); rebuild();
                });
            }));
        dc.addView(delAcc);
        content.addView(dc);
    }
    void openAccountLink(Db.Account a){
        String url=accountUrl(a);
        if(url==null){ toast(t("Link তৈরি করা যায়নি","Could not build link")); return; }
        try{ startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
        catch(Exception e){ toast(t("খোলা যায়নি","Could not open")); }
    }
    String accountUrl(Db.Account a){
        String u=a.username.trim();
        if(u.startsWith("http://")||u.startsWith("https://")) return u;
        String h=Fetcher.handle(a.platform,u);
        if(h.isEmpty()) return null;
        switch(a.platform){
            case "Telegram": return "https://t.me/"+h;
            case "X": return "https://x.com/"+h;
            case "YouTube":
                if(h.startsWith("@")||h.contains("/"))
                    return "https://www.youtube.com/"+h;
                return "https://www.youtube.com/@"+h;
            case "Facebook": return "https://www.facebook.com/"+h;
            case "Instagram": return "https://www.instagram.com/"+h;
            case "TikTok": return "https://www.tiktok.com/@"+h;
            default: return null;
        }
    }

    // ---------- ADD / EDIT FORM ----------
    String formPlatform="Telegram", formCategory=Db.PERSONAL;
    // live form widgets (autofill updates them in place, no rebuild)
    EditText formLinkIn,formNameIn,formUserIn;
    TextView formStatusTv;
    ImageView formPreviewIv;
    String formImageUrl=""; long formFetchedCount=-1;
    boolean formCountApprox=false;
    final Map<String,LinearLayout> formPlatformCells=new HashMap<>();
    String lastAutoLink="",lastAutoName="",lastAutoUser="";
    final Runnable formAutofillRun=()->{
        if(formLinkIn!=null) autofillFromLink(false);
    };

    void paintPlatformCells(){
        for(Map.Entry<String,LinearLayout> e:formPlatformCells.entrySet()){
            boolean sel=e.getKey().equals(formPlatform);
            e.getValue().setBackground(roundBg(
                sel?pal.surface2:pal.surface,14,sel?pal.gold:pal.border));
            if(e.getValue().getChildCount()>1
                    &&e.getValue().getChildAt(1) instanceof TextView){
                TextView lb=(TextView)e.getValue().getChildAt(1);
                lb.setTextColor(sel?pal.gold:pal.text);
                lb.setTypeface(sel?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
            }
        }
    }
    void formStatus(String s){
        if(formStatusTv!=null) formStatusTv.setText(s);
    }

    /** Ready-made first part of the link for each platform (v1.6):
     *  the link box opens with this already typed, so the user only
     *  writes the username after it. Pasting a full link still works. */
    String platformLinkPrefix(String platform){
        switch(platform==null?"":platform){
            case "Telegram": return "https://t.me/";
            case "X": return "https://x.com/";
            case "YouTube": return "https://www.youtube.com/@";
            case "Facebook": return "https://www.facebook.com/";
            case "Instagram": return "https://www.instagram.com/";
            case "TikTok": return "https://www.tiktok.com/@";
            default: return "https://";
        }
    }
    /** True when the box holds only a platform prefix (no username
     *  yet) — nothing to fetch or save from that alone. */
    boolean isOnlyLinkPrefix(String raw){
        if(raw==null) return true;
        String v=raw.trim();
        if(v.isEmpty()) return true;
        for(String p:Db.PLATFORMS)
            if(v.equalsIgnoreCase(platformLinkPrefix(p))) return true;
        return v.equalsIgnoreCase("https://www.youtube.com/")
            ||v.equalsIgnoreCase("https://www.tiktok.com/")
            ||v.equalsIgnoreCase("https://youtube.com/@")
            ||v.equalsIgnoreCase("https://tiktok.com/@");
    }
    /** Username hiding inside a typed/pasted link (or bare username). */
    String usernameFromLinkText(String raw){
        if(raw==null||isOnlyLinkPrefix(raw)) return "";
        String v=raw.trim();
        Fetcher.LinkInfo li=Fetcher.parseLink(v);
        String u=li.username==null?"":li.username.trim();
        if(u.startsWith("http://")||u.startsWith("https://")) return "";
        if(u.startsWith("@")) u=u.substring(1);
        return u;
    }
    /** Same username, new platform prefix — used when the user taps
     *  another platform, so only the first part of the link changes. */
    String linkForPlatform(String platform,String raw){
        String prefix=platformLinkPrefix(platform);
        String user=usernameFromLinkText(raw);
        if(user.isEmpty()) return prefix;
        if("Other".equals(platform)){
            String v=raw==null?"":raw.trim();
            return v.contains("://")?v:prefix;
        }
        if("YouTube".equals(platform)&&user.contains("/"))
            return "https://www.youtube.com/"+user;
        if("Facebook".equals(platform)&&user.matches("\\d+"))
            return prefix+"profile.php?id="+user;
        return prefix+user;
    }
    boolean formLinkNeedsAutofill=false;

    /**
     * Link autofill: pasting a channel/profile link fills platform,
     * username and name (public page title, else a guess from the
     * username). A name the user typed themselves is never replaced.
     */
    void autofillFromLink(boolean force){
        if(formLinkIn==null||formNameIn==null||formUserIn==null) return;
        String rawInput=formLinkIn.getText().toString().trim();
        if(rawInput.isEmpty()) return;
        if(isOnlyLinkPrefix(rawInput)){
            formStatus(t("শেষে শুধু Username লিখুন — নাম, ছবি ও Count "
                    +"নিজে নিজে আসবে।",
                "Just type the username at the end — name, picture "
                    +"and count will fill in."));
            return;
        }
        if(!force&&rawInput.equals(lastAutoLink)) return;
        // A bare username typed over the prefix still works: put the
        // selected platform's prefix back in front of it.
        String raw=rawInput;
        Fetcher.LinkInfo parsed=Fetcher.parseLink(raw);
        if(!parsed.isLink&&!"Other".equals(formPlatform)
                &&!raw.contains("/")
                &&!raw.toLowerCase(Locale.US).startsWith("www.")){
            String user=raw.startsWith("@")?raw.substring(1):raw;
            raw=platformLinkPrefix(formPlatform)+user;
            parsed=Fetcher.parseLink(raw);
        }
        final Fetcher.LinkInfo li=parsed;
        if(!li.isLink&&!force) return;
        lastAutoLink=rawInput;
        formFetchedCount=-1; formCountApprox=false;
        if(li.isLink){
            formPlatform=li.platform;
            paintPlatformCells();
        }
        if(!li.username.isEmpty()){
            formUserIn.setText(li.username);
            lastAutoUser=li.username;
        }
        String curName=formNameIn.getText().toString().trim();
        boolean nameReplaceable=curName.isEmpty()
            ||curName.equals(lastAutoName);
        if(nameReplaceable&&!li.nameGuess.isEmpty()){
            formNameIn.setText(li.nameGuess);
            lastAutoName=li.nameGuess;
        }
        if(!li.isLink){
            formStatus(t("Username থেকে নাম বসানো হয়েছে — ঠিক করে Save করুন।",
                "Name filled from username — check and save."));
            return;
        }
        formStatus(t("🔎 Link থেকে নাম, ছবি ও Count আনা হচ্ছে…",
            "🔎 Fetching name, picture and count from the link…"));
        final String linkAtStart=rawInput;
        final boolean canReplaceName=nameReplaceable;
        new Thread(()->{
            Fetcher.fetchLinkInfo(li);
            String real=li.name;
            Bitmap pic=li.imageUrl.isEmpty()?null
                :Fetcher.fetchBitmap(li.imageUrl);
            ui.post(()->{
                if(formLinkIn==null||screen!=SCR_FORM) return;
                if(!linkAtStart.equals(
                        formLinkIn.getText().toString().trim())) return;
                if(!li.username.isEmpty()
                        &&!li.username.equals(
                            formUserIn.getText().toString().trim())
                        &&formUserIn.getText().toString().trim()
                            .equals(lastAutoUser)){
                    formUserIn.setText(li.username);
                    lastAutoUser=li.username;
                }
                if(!real.isEmpty()&&canReplaceName){
                    String now=formNameIn.getText().toString().trim();
                    if(now.isEmpty()||now.equals(lastAutoName)){
                        formNameIn.setText(real);
                        lastAutoName=real;
                    }
                }
                if(!li.imageUrl.isEmpty()){
                    formImageUrl=li.imageUrl;
                    if(pic!=null){
                        avatarCache.put(li.imageUrl,pic);
                        if(formPreviewIv!=null)
                            formPreviewIv.setImageBitmap(pic);
                    }
                }
                if(li.count>=0){
                    formFetchedCount=li.count;
                    formCountApprox=li.countApprox;
                }
                boolean hasName=!formNameIn.getText().toString()
                    .trim().isEmpty();
                String extra=(pic!=null
                        ?t(" • ছবি এসেছে"," • picture found"):"")
                    +(li.count>=0
                        ?t(" • Count "," • count ")
                            +Prefs.fmt(this,li.count)
                            +(li.countApprox?t(" (আনুমানিক)"," (approx)"):"")
                        :"");
                formStatus(hasName
                    ?t("✅ "+formPlatform+" • নাম ও Username বসানো হয়েছে"
                        +extra+" — দেখে Save করুন।",
                       "✅ "+formPlatform+" • name and username filled"
                        +extra+" — check and save.")
                    :t("ℹ️ "+formPlatform+" বোঝা গেছে, কিন্তু নাম আনা যায়নি "
                        +"(Login লাগতে পারে) — নামটা লিখে Save করুন।",
                       "ℹ️ "+formPlatform+" detected, but the name could "
                        +"not be fetched (login may be needed) — "
                        +"type the name and save."));
            });
        },"link-autofill").start();
    }

    void buildForm(LinearLayout content){
        Db.Account existing=editingId>0?Db.get(this).account(editingId):null;
        LinearLayout c=card();

        // 1) link first — paste and everything else fills itself
        c.addView(tv(t("🔗 Channel / Profile Link","🔗 Channel / Profile Link"),
            14,pal.gold,true));
        c.addView(tv(t("Link-এর প্রথম অংশ বসানোই আছে — শেষে শুধু "
                +"Username লিখুন, Platform, নাম, Profile ছবি ও Count "
                +"নিজে নিজে বসে যাবে। পুরো Link Paste করলেও হবে। "
                +"তারপর শুধু Save করুন।",
                "The first part of the link is already filled in — "
                +"just type the username at the end and platform, name, "
                +"profile picture and count fill in automatically. "
                +"Pasting a full link also works. Then just save."),
            12,pal.muted,false));
        String linkPrefix=platformLinkPrefix(formPlatform);
        c.addView(tv(t("যেমন: ","Example: ")
                +("Other".equals(formPlatform)
                    ?"https://example.com/username"
                    :linkPrefix+"username"),
            11,pal.muted,false));
        String existingLink="";
        if(existing!=null){
            String u=existing.username==null?"":existing.username.trim();
            existingLink=u.startsWith("http")?u
                :linkForPlatform(existing.platform,u);
        }
        formLinkIn=input(("Other".equals(formPlatform)
                ?"https://example.com/username":linkPrefix+"username"),
            draftVal("link",existing==null?linkPrefix:existingLink),
            InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        formLinkIn.setId(9000); c.addView(formLinkIn);
        // cursor right after the prefix, ready for the username
        formLinkIn.setSelection(formLinkIn.getText().length());
        LinearLayout linkRow=row();
        Button fetchBtn=ghostBtn(t("✨ Link থেকে তথ্য আনুন",
            "✨ Fill from link"));
        fetchBtn.setOnClickListener(v->{
            if(isOnlyLinkPrefix(formLinkIn.getText().toString()))
                toast(t("শেষে Username লিখুন","Type the username at the end"));
            else autofillFromLink(true);
        });
        linkRow.addView(fetchBtn,lpW(1f));
        c.addView(linkRow);
        LinearLayout previewRow=row();
        previewRow.setPadding(0,dp(8),0,0);
        formPreviewIv=new ImageView(this);
        formPreviewIv.setLayoutParams(lp(dp(56),dp(56)));
        formPreviewIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        formPreviewIv.setClipToOutline(true);
        formPreviewIv.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View v,Outline o){
                o.setOval(0,0,v.getWidth(),v.getHeight());
            }});
        formPreviewIv.setBackground(roundBg(pal.surface2,28,pal.border));
        if(existing!=null&&existing.imageUrl!=null
                &&existing.imageUrl.startsWith("http")){
            formImageUrl=draftVal("imageUrl",existing.imageUrl);
            Bitmap cached=avatarCache.get(formImageUrl);
            if(cached!=null) formPreviewIv.setImageBitmap(cached);
            else{
                final String iu=formImageUrl;
                new Thread(()->{
                    Bitmap bm=Fetcher.fetchBitmap(iu);
                    if(bm!=null){ avatarCache.put(iu,bm);
                        ui.post(()->{ if(formPreviewIv!=null
                            &&iu.equals(formImageUrl))
                            formPreviewIv.setImageBitmap(bm); }); }
                },"form-avatar").start();
            }
        }else formImageUrl=draftVal("imageUrl","");
        previewRow.addView(formPreviewIv);
        formStatusTv=tv(isOnlyLinkPrefix(formLinkIn.getText().toString())
                ?t("শেষে শুধু Username লিখুন — এখানে Profile ছবি দেখা যাবে।",
                   "Just type the username at the end — the profile "
                       +"picture will appear here.")
                :t("Link দিলে এখানে Profile ছবি দেখা যাবে।",
                   "The profile picture will appear here."),
            12,pal.green,false);
        formStatusTv.setPadding(dp(12),0,0,0);
        previewRow.addView(formStatusTv,lpW(1f));
        c.addView(previewRow);
        // paste detection: autofill shortly after the link settles
        formLinkIn.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int n){}
            public void onTextChanged(CharSequence s,int a,int b,int n){}
            public void afterTextChanged(Editable s){
                ui.removeCallbacks(formAutofillRun);
                String v=s.toString().trim();
                // prefix alone: wait for the username after it
                if(isOnlyLinkPrefix(v)) return;
                if(v.length()>=3&&(v.contains("://")
                        ||v.contains("/")||!v.contains(" ")))
                    ui.postDelayed(formAutofillRun,650);
            }
        });

        c.addView(spacer(12));
        c.addView(tv(t("Platform","Platform"),14,pal.gold,true));
        // platform grid (4 + 3)
        formPlatformCells.clear();
        LinearLayout grid=col(); grid.setPadding(0,dp(8),0,dp(4));
        for(int rowI=0;rowI<2;rowI++){
            LinearLayout gr=row();
            for(int colI=0;colI<4;colI++){
                int idx=rowI*4+colI;
                if(idx>=Db.PLATFORMS.length){
                    gr.addView(new View(this),lpW(1f)); continue;
                }
                String p=Db.PLATFORMS[idx];
                LinearLayout cell=col(); cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(4),dp(10),dp(4),dp(8));
                Views.Logo lg=new Views.Logo(this,p);
                lg.setLayoutParams(lp(dp(42),dp(42))); cell.addView(lg);
                TextView lb=tv(p,11,pal.text,false);
                lb.setGravity(Gravity.CENTER); cell.addView(lb);
                LinearLayout.LayoutParams cp=lpW(1f);
                cp.setMargins(dp(3),dp(3),dp(3),dp(3));
                cell.setLayoutParams(cp);
                cell.setClickable(true);
                cell.setOnClickListener(v->{
                    // keep the typed username, swap only the prefix
                    if(formLinkIn!=null)
                        formLinkIn.setText(linkForPlatform(p,
                            formLinkIn.getText().toString()));
                    saveFormDraft();
                    formPlatform=p;
                    formFetchedCount=-1; formCountApprox=false;
                    lastAutoLink="";
                    formLinkNeedsAutofill=formLinkIn!=null
                        &&!isOnlyLinkPrefix(
                            formLinkIn.getText().toString());
                    rebuild();
                });
                formPlatformCells.put(p,cell);
                gr.addView(cell);
            }
            grid.addView(gr);
        }
        c.addView(grid);
        paintPlatformCells();
        c.addView(tv(Fetcher.reliable(formPlatform)
            ?t("✅ এই Platform-এর Count Public Page থেকে Auto আসবে "
               +"(Username/Link ঠিক থাকলে)।",
               "✅ Counts auto-fetch from the public page "
               +"(with a correct username/link).")
            :Fetcher.attemptable(formPlatform)
            ?t("ℹ️ এই Platform সাধারণত Login/API ছাড়া Count দেয় না — "
               +"Auto চেষ্টা হবে, না হলে Manual বসাতে হবে।",
               "ℹ️ This platform usually needs login/API for counts — "
               +"auto will be tried, manual entry is the fallback.")
            :t("ℹ️ Other Platform-এ Count Manual বসাতে হবে।",
               "ℹ️ Other platforms use manual counts."),
            12,pal.muted,false));

        c.addView(spacer(10));
        c.addView(tv(t("নাম *","Name *"),13,pal.text,true));
        formNameIn=input(t("Channel / Account-এর নাম","Channel / account name"),
            draftVal("name",existing==null?"":existing.name),
            InputType.TYPE_CLASS_TEXT);
        formNameIn.setId(9001); c.addView(formNameIn);
        c.addView(tv(t("Username / Link","Username / Link"),13,pal.text,true));
        formUserIn=input(usernameHint(formPlatform),
            draftVal("username",existing==null?"":existing.username),
            InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        formUserIn.setId(9002); c.addView(formUserIn);
        final EditText nameIn=formNameIn, userIn=formUserIn;
        formUserIn.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int n){}
            public void onTextChanged(CharSequence s,int a,int b,int n){}
            public void afterTextChanged(Editable s){
                String v=s.toString().trim();
                if(v.contains("://")||v.startsWith("t.me/")
                        ||v.startsWith("www.")){
                    if(!v.equals(formLinkIn.getText().toString().trim())){
                        formLinkIn.setText(v);
                        ui.removeCallbacks(formAutofillRun);
                        ui.postDelayed(formAutofillRun,400);
                    }
                }
            }
        });

        c.addView(tv(t("Category","Category"),13,pal.text,true));
        LinearLayout catRow=row(); catRow.setPadding(0,dp(4),0,dp(8));
        for(String cat:new String[]{Db.PERSONAL,Db.BUSINESS}){
            TextView ch=chip(cat.equals(Db.PERSONAL)
                ?t("👤 Personal","👤 Personal"):t("💼 Business","💼 Business"),
                cat.equals(formCategory));
            ch.setOnClickListener(v->{ saveFormDraft(); formCategory=cat; rebuild(); });
            catRow.addView(ch);
        }
        c.addView(catRow);

        c.addView(tv(t("Goal (Followers, ঐচ্ছিক)","Goal (followers, optional)"),
            13,pal.text,true));
        EditText goalIn=input(t("Goal সংখ্যা (ঐচ্ছিক)","Goal number (optional)"),
            draftVal("goal",existing==null||existing.goal==0?""
                :String.valueOf(existing.goal)),
            InputType.TYPE_CLASS_NUMBER);
        goalIn.setId(9003); c.addView(goalIn);

        EditText initIn=null;
        if(existing==null){
            c.addView(tv(t("বর্তমান Count (ঐচ্ছিক, আজকের তারিখে বসবে)",
                "Current count (optional, saved for today)"),13,pal.text,true));
            initIn=input(t("বর্তমান Follower সংখ্যা (ঐচ্ছিক)",
                "Current follower count (optional)"),draftVal("init",""),
                InputType.TYPE_CLASS_NUMBER);
            initIn.setId(9004); c.addView(initIn);
        }
        LinearLayout autoRow=row();
        LinearLayout autoText=col();
        autoText.addView(tv(t("Auto Refresh","Auto refresh"),14,pal.text,true));
        autoText.addView(tv(t("Public Page থেকে নিজে নিজে Count আনবে",
            "Fetch count from public page automatically"),11,pal.muted,false));
        autoRow.addView(autoText,lpW(1f));
        Switch autoSw=new Switch(this);
        autoSw.setChecked(existing==null||existing.autoFetch!=0);
        autoRow.addView(autoSw);
        c.addView(autoRow);
        LinearLayout watchRow=row(); watchRow.setPadding(0,dp(8),0,0);
        LinearLayout watchText=col();
        watchText.addView(tv(t("👀 Watchlist","👀 Watchlist"),14,pal.text,true));
        watchText.addView(tv(t("অন্যের Account — নিজের মোটে যোগ হবে না",
            "Someone else's account — not in your total"),11,pal.muted,false));
        watchRow.addView(watchText,lpW(1f));
        Switch watchSw=new Switch(this);
        watchSw.setChecked(existing!=null&&existing.watchlist!=0);
        watchRow.addView(watchSw);
        c.addView(watchRow);
        c.addView(spacer(8));
        c.addView(tv(t("আনুমানিক Value Rate (প্রতি ১,০০০ Followers, ৳ — ঐচ্ছিক)",
            "Estimated value rate (per 1,000 followers, BDT — optional)"),
            13,pal.text,true));
        EditText valueIn=input(t("খালি রাখলে Platform-এর আনুমানিক Rate",
            "Leave empty for the platform estimate"),
            draftVal("value",existing==null||existing.valuePer1000==0?""
                :String.valueOf((long)existing.valuePer1000)),
            InputType.TYPE_CLASS_NUMBER);
        valueIn.setId(9005); c.addView(valueIn);

        Button save=primaryBtn(existing==null
            ?t("✅ Account যোগ করুন","✅ Add Account")
            :t("✅ Save করুন","✅ Save"));
        LinearLayout.LayoutParams sp=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(0,dp(16),0,0); save.setLayoutParams(sp);
        final EditText fInit=initIn;
        save.setOnClickListener(v->{
            // fast tap before autofill ran: parse the link right now
            // (a bare prefix with no username counts as no link)
            String link=formLinkIn.getText().toString().trim();
            if(isOnlyLinkPrefix(link)) link="";
            if(!link.isEmpty()&&!link.equals(lastAutoLink)){
                Fetcher.LinkInfo li=Fetcher.parseLink(link);
                if(li.isLink) formPlatform=li.platform;
                if(!li.username.isEmpty()
                        &&userIn.getText().toString().trim().isEmpty())
                    userIn.setText(li.username);
                if(nameIn.getText().toString().trim().isEmpty()
                        &&!li.nameGuess.isEmpty())
                    nameIn.setText(li.nameGuess);
            }
            String name=nameIn.getText().toString().trim();
            String username=userIn.getText().toString().trim();
            if(name.isEmpty()&&!username.isEmpty()){
                name=Fetcher.prettyName(username);
                if(name.isEmpty()) name=username;
            }
            if(name.isEmpty()){
                toast(t("Link-এর শেষে Username লিখুন অথবা নাম দিন",
                    "Type the username after the link prefix, or enter a name")); return;
            }
            // validate numbers instead of silently saving 0
            long goalVal=0;
            if(!goalIn.getText().toString().trim().isEmpty()){
                goalVal=parseCountInput(goalIn.getText().toString());
                if(goalVal<0){ toast(t("Goal সংখ্যাটি ঠিক নয়",
                    "Goal number is not valid")); return; }
            }
            long valueVal=0;
            if(!valueIn.getText().toString().trim().isEmpty()){
                valueVal=parseCountInput(valueIn.getText().toString());
                if(valueVal<0){ toast(t("Value Rate ঠিক নয়",
                    "Value rate is not valid")); return; }
            }
            if(fInit!=null&&!fInit.getText().toString().trim().isEmpty()
                    &&parseCountInput(fInit.getText().toString())<0){
                toast(t("Count সংখ্যাটি ঠিক নয়","Count is not valid"));
                return;
            }
            String finalUser=username.isEmpty()&&!link.isEmpty()
                ?link:username;
            // duplicate account guard (same platform + handle)
            String newHandle=Fetcher.handle(formPlatform,finalUser)
                .toLowerCase(Locale.US);
            for(Db.Account other:accounts){
                if(existing!=null&&other.id==existing.id) continue;
                if(!other.platform.equals(formPlatform)) continue;
                String oh=Fetcher.handle(other.platform,other.username)
                    .toLowerCase(Locale.US);
                boolean dup=!newHandle.isEmpty()&&newHandle.equals(oh);
                if(!dup&&newHandle.isEmpty()&&oh.isEmpty()
                        &&other.name.equalsIgnoreCase(name)) dup=true;
                if(dup){
                    toast(t("এই Account আগেই যোগ করা আছে: ",
                        "This account is already added: ")+other.name);
                    return;
                }
            }
            Db.Account a=existing==null?new Db.Account():existing;
            boolean handleChanged=existing!=null
                &&!Fetcher.handle(existing.platform,existing.username)
                    .equalsIgnoreCase(
                        Fetcher.handle(formPlatform,finalUser));
            a.platform=formPlatform; a.name=name;
            a.username=finalUser;
            a.category=formCategory;
            // handle changed but no new picture fetched: drop old one
            a.imageUrl=formImageUrl==null?"":formImageUrl;
            if(handleChanged&&a.imageUrl.equals(existing.imageUrl))
                a.imageUrl="";
            a.goal=goalVal;
            a.autoFetch=autoSw.isChecked()?1:0;
            a.watchlist=watchSw.isChecked()?1:0;
            a.valuePer1000=valueVal;
            clearFormDraft();
            if(existing==null){
                a.id=Db.get(this).addAccount(a);
                long init=fInit==null?-1:parseLong(fInit.getText().toString());
                boolean manualInit=init>=0&&fInit!=null
                    &&!fInit.getText().toString().trim().isEmpty();
                if(manualInit){
                    Db.get(this).upsertEntry(a.id,Db.today(),init,"manual");
                    a.lastUpdated=System.currentTimeMillis();
                    a.lastSource="Manual";
                    Db.get(this).updateAccount(a);
                }else if(formFetchedCount>=0){
                    // count that came with the link — never start at 0
                    Db.get(this).upsertEntry(a.id,Db.today(),
                        formFetchedCount,"auto");
                    a.lastUpdated=System.currentTimeMillis();
                    a.lastSource=a.platform+" public page"
                        +(formCountApprox?" (approx)":"");
                    Db.get(this).updateAccount(a);
                }
                dataChanged();
                detailId=a.id; navReplaceOnce=true;
                screen=SCR_DETAIL; rebuild();
                toast(t("Account যোগ হয়েছে ✅","Account added ✅"));
                if(a.autoFetch!=0&&Fetcher.attemptable(a.platform)
                        &&!Fetcher.handle(a.platform,a.username).isEmpty())
                    refreshAllUi(Db.get(this).account(a.id));
            }else{
                Db.get(this).updateAccount(a);
                dataChanged();
                detailId=a.id; navReplaceOnce=true;
                screen=SCR_DETAIL; rebuild();
                toast(t("Save হয়েছে ✅","Saved ✅"));
            }
        });
        c.addView(save);
        content.addView(c);
        // link already in the field (draft, or just switched
        // platform): fill once — never for a bare prefix
        String startLink=formLinkIn.getText().toString().trim();
        if(!isOnlyLinkPrefix(startLink)
                &&(formLinkNeedsAutofill
                    ||(existing==null
                        &&formNameIn.getText().toString().trim().isEmpty()))){
            formLinkNeedsAutofill=false;
            ui.postDelayed(formAutofillRun,400);
        }
    }
    String usernameHint(String platform){
        switch(platform){
            case "Telegram": return t("Username বা Link","Username or link");
            case "YouTube": return t("Channel Username বা Link",
                "Channel username or link");
            case "X": return t("Username বা Link","Username or link");
            case "TikTok": return t("Username বা Link","Username or link");
            case "Instagram": return t("Username বা Link","Username or link");
            case "Facebook": return t("Page Username বা Link",
                "Page username or link");
            default: return t("Username / Link (ঐচ্ছিক)","Username / link (optional)");
        }
    }
    // form draft survives platform/category rebuilds
    final Map<String,String> formDraft=new HashMap<>();
    void saveFormDraft(){
        int[] ids={9000,9001,9002,9003,9004,9005};
        String[] keys={"link","name","username","goal","init","value"};
        for(int i=0;i<ids.length;i++){
            View v=root==null?null:root.findViewById(ids[i]);
            if(v instanceof EditText)
                formDraft.put(keys[i],((EditText)v).getText().toString());
        }
        formDraft.put("imageUrl",formImageUrl==null?"":formImageUrl);
    }
    String draftVal(String key,String fallback){
        String v=formDraft.get(key);
        return v!=null?v:fallback;
    }
    void clearFormDraft(){
        formDraft.clear();
        lastAutoLink=""; lastAutoName=""; lastAutoUser="";
        formImageUrl=""; formFetchedCount=-1; formCountApprox=false;
        formLinkNeedsAutofill=false;
    }
    /** Strict count input: Bangla digits, commas, 12.3K/1.2M.
     *  -1 = invalid (never silently 0). */
    long parseCountInput(String s){
        if(s==null) return -1;
        String v=s.trim();
        if(v.isEmpty()) return -1;
        StringBuilder sb=new StringBuilder();
        for(char ch:v.toCharArray()){
            if(ch>='০'&&ch<='৯') sb.append((char)('0'+ch-'০'));
            else sb.append(ch);
        }
        v=sb.toString().replace(" ","");
        Fetcher.Result r=Fetcher.parsed(v,"input");
        return r.ok?r.count:-1;
    }
    long parseLong(String s){
        long v=parseCountInput(s);
        return v<0?0:v;
    }

    // ---------- COUNT DIALOG ----------
    void pickAccountForCount(){
        if(accounts.isEmpty()){
            toast(t("আগে একটি Account যোগ করুন","Add an account first"));
            editingId=-1; formPlatform="Telegram"; formCategory=Db.PERSONAL;
            clearFormDraft(); screen=SCR_FORM; rebuild(); return;
        }
        String[] names=new String[accounts.size()];
        for(int i=0;i<accounts.size();i++){
            Db.Account a=accounts.get(i);
            names[i]=a.name+" ("+a.platform+") — "
                +Prefs.fmt(this,Db.current(es(a)));
        }
        dlg().setTitle(t("কোন Account-এর Count?","Which account?"))
            .setItems(names,(d,w)->showCountDialog(accounts.get(w),null))
            .show();
    }
    void showCountDialog(Db.Account a,Db.Entry existing){
        LinearLayout box=col();
        box.setPadding(dp(20),dp(8),dp(20),dp(4));
        box.addView(tv(a.name+" ("+a.platform+")",14,pal.gold,true));
        EditText countIn=input(t("Follower Count","Follower count"),
            existing==null?"":String.valueOf(existing.count),
            InputType.TYPE_CLASS_NUMBER);
        box.addView(countIn);
        final String[] date={existing==null?Db.today():existing.date};
        Button dateBtn=ghostBtn("📅 "+Prefs.dateLabel(this,date[0]));
        dateBtn.setOnClickListener(v->{
            Calendar cal=Calendar.getInstance();
            long ms=Db.parseDate(date[0]);
            if(ms>0) cal.setTimeInMillis(ms);
            DatePickerDialog dpd=new DatePickerDialog(this,(view,y,m,d)->{
                date[0]=String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d);
                dateBtn.setText("📅 "+Prefs.dateLabel(this,date[0]));
            },cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH));
            dpd.getDatePicker().setMaxDate(System.currentTimeMillis());
            dpd.show();
        });
        box.addView(dateBtn);
        if(existing==null)
            box.addView(tv(t("একই তারিখে আবার বসালে আগেরটা বদলে যাবে।",
                "Saving again for the same date replaces it."),
                11,pal.muted,false));
        dlg().setTitle(existing==null?t("Count যোগ করুন","Add Count")
                                      :t("Count Edit","Edit Count"))
            .setView(box)
            .setPositiveButton(t("Save","Save"),(d,w)->{
                String txt=countIn.getText().toString().trim();
                if(txt.isEmpty()){ toast(t("Count দিন","Enter a count")); return; }
                long count=parseCountInput(txt);
                if(count<0){ toast(t("Count সংখ্যাটি ঠিক নয়",
                    "Count is not valid")); return; }
                long prev=Db.current(es(a));
                Runnable doSave=()->{
                    if(existing==null){
                        Db.get(this).upsertEntry(a.id,date[0],count,"manual");
                    }else{
                        Db.Entry copy=new Db.Entry();
                        copy.id=existing.id; copy.accountId=existing.accountId;
                        copy.date=date[0]; copy.count=count;
                        copy.source="manual"; copy.created=existing.created;
                        if(!Db.get(this).updateEntry(copy)){
                            toast(t("ওই তারিখে আগেই একটি Count আছে — "
                                +"আগে সেটা Edit করুন।",
                                "That date already has a count — "
                                +"edit that one instead."));
                            return;
                        }
                    }
                    a.lastUpdated=System.currentTimeMillis();
                    a.lastSource="Manual";
                    Db.get(this).updateAccount(a);
                    dataChanged(); rebuild();
                    toast(t("Count Save হয়েছে ✅","Count saved ✅"));
                    if(Db.today().equals(date[0]))
                        checkCountAlerts(a,prev,count);
                };
                // warn before replacing an existing day's count
                Db.Entry clash=Db.get(this).entryOn(a.id,date[0]);
                if(clash!=null&&(existing==null||clash.id!=existing.id)
                        &&existing==null){
                    confirm(t("আগের Count বদলে যাবে?",
                        "Replace existing count?"),
                        Prefs.dateLabel(this,date[0])+" • "
                        +Prefs.fmt(this,clash.count)+" → "
                        +Prefs.fmt(this,count),doSave);
                }else doSave.run();
            })
            .setNegativeButton(t("বাতিল","Cancel"),null).show();
    }

    // ---------- UNDO BAR ----------
    LinearLayout undoBar; Runnable undoTimer;
    void showUndo(String msg,Runnable undo){
        if(undoBar!=null&&undoBar.getParent()!=null)
            ((ViewGroup)undoBar.getParent()).removeView(undoBar);
        if(undoTimer!=null) ui.removeCallbacks(undoTimer);
        final LinearLayout bar=row();
        undoBar=bar;
        bar.setBackground(roundBg(pal.surface2,16,pal.gold));
        bar.setPadding(dp(16),dp(12),dp(10),dp(12));
        bar.addView(tv(msg,13,pal.text,false),lpW(1f));
        TextView undoTv=tv(t("Undo","Undo"),14,pal.gold,true);
        undoTv.setPadding(dp(12),dp(4),dp(8),dp(4)); undoTv.setClickable(true);
        bar.addView(undoTv);
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        p.gravity=Gravity.BOTTOM;
        p.setMargins(dp(14),0,dp(14),dp(86));
        bar.setLayoutParams(p);
        root.addView(bar);
        undoTv.setOnClickListener(v->{
            if(bar.getParent()!=null)
                ((ViewGroup)bar.getParent()).removeView(bar);
            if(undoTimer!=null) ui.removeCallbacks(undoTimer);
            undo.run();
        });
        undoTimer=()->{ try{
            if(bar.getParent()!=null)
                ((ViewGroup)bar.getParent()).removeView(bar);
        }catch(Exception ignored){} };
        ui.postDelayed(undoTimer,6000);
    }

    // ---------- PROFILE + SETTINGS ----------
    View settingRow(String icon,String title,String sub,Runnable onClick){
        LinearLayout r=row(); r.setPadding(0,dp(10),0,dp(10));
        r.addView(tv(icon,20,pal.text,false));
        LinearLayout mid=col(); mid.setPadding(dp(14),0,0,0);
        mid.addView(tv(title,14,pal.text,true));
        if(sub!=null&&!sub.isEmpty()) mid.addView(tv(sub,12,pal.muted,false));
        r.addView(mid,lpW(1f));
        r.addView(tv("›",20,pal.muted,false));
        r.setClickable(true);
        r.setOnClickListener(v->onClick.run());
        return r;
    }
    View switchRow(String icon,String title,String sub,boolean checked,
                   java.util.function.Consumer<Boolean> onChange){
        LinearLayout r=row(); r.setPadding(0,dp(10),0,dp(10));
        r.addView(tv(icon,20,pal.text,false));
        LinearLayout mid=col(); mid.setPadding(dp(14),0,0,0);
        mid.addView(tv(title,14,pal.text,true));
        if(sub!=null&&!sub.isEmpty()) mid.addView(tv(sub,12,pal.muted,false));
        r.addView(mid,lpW(1f));
        Switch sw=new Switch(this); sw.setChecked(checked);
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(pal.accent));
        sw.setTrackTintList(android.content.res.ColorStateList.valueOf(
            blend(pal.surface2,pal.accent,0.45f)));
        sw.setOnCheckedChangeListener((b,v)->onChange.accept(v));
        r.addView(sw);
        r.setClickable(true);
        r.setOnClickListener(v->sw.setChecked(!sw.isChecked()));
        return r;
    }
    void buildProfile(LinearLayout content){
        // profile card
        LinearLayout pc=card();
        LinearLayout r=row();
        ImageView avatar=avatarView(64);
        r.addView(avatar);
        LinearLayout mid=col(); mid.setPadding(dp(14),0,0,0);
        String pname=Prefs.profileName(this);
        mid.addView(tv(pname.isEmpty()?t("আপনার নাম বসান","Set your name"):pname,
            18,pal.text,true));
        String pbio=Prefs.profileBio(this);
        if(!pbio.isEmpty())
            mid.addView(tv(pbio,13,pal.muted,false));
        mid.addView(tv(t("মোট ","Total ")+Prefs.fmt(this,
            totalOf(filtered("All","All")))+" Followers • "
            +Prefs.num(this,String.valueOf(accounts.size()))
            +" "+t("টি Account","accounts"),12,pal.muted,false));
        r.addView(mid,lpW(1f));
        // small Edit option -> one edit page, one Save for everything
        TextView editPill=tv(t("✏️ Edit","✏️ Edit"),12,pal.gold,true);
        editPill.setPadding(dp(12),dp(6),dp(12),dp(6));
        editPill.setBackground(roundBg(pal.surface2,16,pal.gold));
        editPill.setClickable(true);
        editPill.setContentDescription(t("Profile Edit","Edit Profile"));
        editPill.setOnClickListener(v->openProfileEdit());
        r.addView(editPill);
        pc.addView(r);
        content.addView(pc);

        // appearance
        content.addView(section(t("🎨 Appearance","🎨 Appearance")));
        LinearLayout ac=card();
        ac.addView(settingRow("🌐",t("ভাষা / Language","Language / ভাষা"),
            bn?"বাংলা":"English",()->{
                String[] opts={"বাংলা","English"};
                dlg().setTitle("ভাষা / Language")
                    .setSingleChoiceItems(opts,bn?0:1,(d,w)->{
                        Prefs.sp(this).edit().putBoolean("bn",w==0).apply();
                        d.dismiss(); rebuild(); SocialWidget.updateAll(this);
                    }).show();
            }));
        ac.addView(settingRow("🌓",t("Theme","Theme"),themeLabel(),
            this::pickTheme));
        ac.addView(settingRow("✨",t("Accent রঙ","Accent Colour"),
            ACCENT_NAMES[Prefs.accent(this)],this::pickAccent));
        content.addView(ac);

        // auto refresh + update
        content.addView(section(t("⟳ Auto Refresh ও Update","⟳ Auto Refresh & Update")));
        LinearLayout rc=card();
        rc.addView(settingRow("⏱️",t("Auto Refresh ব্যবধান","Auto refresh interval"),
            refreshIntervalLabel(),this::pickRefreshInterval));
        rc.addView(settingRow("⟳",t("এখনই সব Refresh করুন","Refresh all now"),
            t("Public Page থেকে Count আনবে","Fetch counts from public pages"),
            ()->refreshAllUi(null)));
        rc.addView(switchRow("🔄",t("Auto Update Check","Auto update check"),
            t("নতুন Version এলে Notification পাবেন",
              "Get notified when a new version arrives"),
            Prefs.autoUpdate(this),v->{
                Prefs.sp(this).edit().putBoolean("auto_update",v).apply();
                if(v) maybeRequestNotify();
                Prefs.scheduleAll(this);
            }));
        rc.addView(switchRow("𝕏",
            t("X Public API ব্যবহার","Use X public API"),
            t("X-এর Count-এর জন্য তৃতীয় পক্ষের Public API (FxEmbed)-তে "
              +"শুধু Username যাবে। বন্ধ করলে শুধু x.com দেখা হবে।",
              "Sends only the username to a third-party public API "
              +"(FxEmbed) for X counts. Off = x.com only."),
            Prefs.sp(this).getBoolean("x_public_api",true),v->{
                Prefs.sp(this).edit().putBoolean("x_public_api",v).apply();
                Fetcher.useXPublicApi=v;
            }));
        String pending=UpdateChecker.pendingVersion(this);
        rc.addView(settingRow("⬆️",t("Update চেক করুন","Check for updates"),
            pending.isEmpty()?t("বর্তমান Version v","Current version v")
                +UpdateChecker.currentVersion(this)
                :t("নতুন Version v","New version v")+pending
                +t(" পাওয়া গেছে!"," available!"),
            ()->{
                if(!UpdateChecker.pendingVersion(this).isEmpty()){
                    showUpdatePopup(); return;
                }
                toast(t("Update চেক হচ্ছে…","Checking for updates…"));
                UpdateChecker.check(this,true,(status,msg)->ui.post(()->{
                    if("update".equals(status)) showUpdatePopup();
                    else { toast(msg); rebuild(); }
                }));
            }));
        content.addView(rc);

        // backup: File Manager OR Google Drive folder (system
        // picker / SAF), Refresh, Restore (Yes/No), Change Folder,
        // last-backup time + success/failure, daily 9:00 pm
        // Asia/Dhaka auto backup even with the app closed.
        content.addView(section(t("💾 Backup","💾 Backup")));
        LinearLayout bc=card();
        String folderName=backupFolderName();
        boolean hasFolder=!backupFolderUri().isEmpty();
        String locType=Prefs.sp(this)
            .getString("backup_location_type","");
        long lastBackup=Prefs.sp(this).getLong("last_backup_at",0);
        boolean lastOk=Prefs.sp(this).getBoolean("last_backup_ok",true);
        long lastErrAt=Prefs.sp(this)
            .getLong("last_backup_error_at",0);
        StringBuilder bstat=new StringBuilder();
        if(!hasFolder){
            bstat.append(t(
                "Backup Folder বাছাই করা হয়নি। নিচের দুটি অপশনের "
                +"একটি বেছে Folder দিন — File Manager-এর Folder, "
                +"অথবা Google Drive-এর Folder। তারপর প্রতিদিন "
                +"রাত ৯টায় (বাংলাদেশ সময়) App বন্ধ থাকলেও "
                +"নিজে নিজে Backup হবে, Data বদলালেও হবে।",
                "No backup folder chosen yet. Pick one of the two "
                +"options below — a File Manager folder or a "
                +"Google Drive folder. Then backup runs by itself "
                +"every day at 9:00 pm (Bangladesh time), even "
                +"with the app closed, and whenever data changes."));
        }else{
            bstat.append("drive".equals(locType)
                ?t("☁️ Google Drive Folder: ","☁️ Google Drive folder: ")
                :t("📁 File Manager Folder: ","📁 File Manager folder: "));
            bstat.append(folderName.isEmpty()
                ?t("(নাম পড়া যায়নি)","(name unavailable)"):folderName);
            bstat.append(t("\n📄 একটাই Backup File: "
                +BackupManager.BACKUP_FILE
                +" — প্রতিবার ওই একই File-এই লেখা হয়, নতুন File "
                +"তৈরি হয় না।",
                "\n📄 One backup file: "+BackupManager.BACKUP_FILE
                +" — every backup overwrites that same file; no new "
                +"file is created."));
            bstat.append(t("\n🕘 Auto Backup: প্রতিদিন রাত ৯টা "
                +"(বাংলাদেশ সময়), App বন্ধ থাকলেও — Notification "
                +"আসবে না।",
                "\n🕘 Auto backup: daily 9:00 pm (Bangladesh "
                +"time), even with the app closed — no notification."));
            if(lastBackup>0)
                bstat.append(t("\n✅ শেষ Backup: ","\n✅ Last backup: ")
                    +Prefs.timeLabel(this,lastBackup));
            else
                bstat.append(t("\nশেষ Backup: এখনো হয়নি",
                    "\nLast backup: not yet"));
            if(!lastOk&&lastErrAt>lastBackup)
                bstat.append(t("\n⚠️ শেষ চেষ্টা ব্যর্থ হয়েছে (",
                    "\n⚠️ Last attempt failed (")
                    +Prefs.timeLabel(this,lastErrAt)
                    +t(") — Folder/Permission ঠিক আছে কিনা দেখুন।",
                       ") — check the folder/permission."));
        }
        bc.addView(tv(bstat.toString(),12,pal.muted,false));
        // permission warnings (folder grant lost / exact alarm off)
        if(hasFolder&&!BackupManager.hasPermission(this)){
            TextView warn=tv(t(
                "⚠️ এই Folder-এর Permission আর নেই — Backup হবে না। "
                +"নিচে Change Folder দিয়ে আবার Folder বেছে দিন।",
                "⚠️ Permission for this folder is gone — backup "
                +"cannot run. Choose the folder again below."),
                12,pal.red,true);
            warn.setPadding(0,dp(8),0,0); bc.addView(warn);
        }
        if(!Prefs.canExactAlarm(this)){
            TextView warn=tv(t(
                "⚠️ Exact Alarm Permission বন্ধ — রাত ৯টার Auto "
                +"Backup কিছুটা দেরিতে হতে পারে। ঠিক করতে এখানে চাপুন।",
                "⚠️ Exact-alarm permission is off — the 9:00 pm "
                +"auto backup may run late. Tap here to fix."),
                12,pal.red,true);
            warn.setPadding(0,dp(8),0,0); warn.setClickable(true);
            warn.setOnClickListener(v->{
                suppressAutoLockOnce=true;
                try{ startActivity(new Intent(
                    android.provider.Settings
                        .ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:"+getPackageName())));
                }catch(Exception e){ toast(t(
                    "Settings খোলা যায়নি","Could not open Settings")); }
            });
            bc.addView(warn);
        }
        // two location options
        LinearLayout locRow=row(); locRow.setPadding(0,dp(12),0,0);
        Button fileBtn=("file".equals(locType)&&hasFolder)
            ?primaryBtn(t("📁 File Manager","📁 File Manager"))
            :ghostBtn(t("📁 File Manager","📁 File Manager"));
        fileBtn.setOnClickListener(v->pickBackupFolder("file"));
        locRow.addView(fileBtn,lpW(1f));
        View locGap=new View(this); locGap.setLayoutParams(lp(dp(10),1));
        locRow.addView(locGap);
        Button driveBtn=("drive".equals(locType)&&hasFolder)
            ?primaryBtn(t("☁️ Google Drive","☁️ Google Drive"))
            :ghostBtn(t("☁️ Google Drive","☁️ Google Drive"));
        driveBtn.setOnClickListener(v->pickBackupFolder("drive"));
        locRow.addView(driveBtn,lpW(1f));
        bc.addView(locRow);
        TextView locHint=tv(t(
            "Google Drive চাপলে Folder বাছাই সরাসরি Google "
            +"Drive-এ খুলবে, File Manager চাপলে ফোনের Folder-এ "
            +"খুলবে (Drive-এর জন্য ফোনে Google Drive App ও "
            +"Sign-in লাগবে)।",
            "Tapping Google Drive opens the folder picker "
            +"straight in Google Drive; File Manager opens it "
            +"in the phone folders (Drive needs the Drive app "
            +"signed in on this phone)."),
            11,pal.muted,false);
        locHint.setPadding(0,dp(6),0,0); bc.addView(locHint);
        Button refreshBackup=primaryBtn(t("🔄 Refresh Backup",
            "🔄 Refresh Backup"));
        LinearLayout.LayoutParams rbp=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        rbp.setMargins(0,dp(12),0,0); refreshBackup.setLayoutParams(rbp);
        refreshBackup.setOnClickListener(v->refreshBackup());
        bc.addView(refreshBackup);
        Button restoreBackup=ghostBtn(t("📥 Restore Backup",
            "📥 Restore Backup"));
        LinearLayout.LayoutParams rsp=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        rsp.setMargins(0,dp(8),0,0); restoreBackup.setLayoutParams(rsp);
        restoreBackup.setOnClickListener(v->restoreBackup());
        bc.addView(restoreBackup);
        TextView changeFolder=tv(t("Change Folder","Change Folder"),
            12,pal.gold,true);
        changeFolder.setPadding(0,dp(10),0,0);
        changeFolder.setClickable(true);
        changeFolder.setOnClickListener(v->pickBackupFolder(
            locType.isEmpty()?"file":locType));
        bc.addView(changeFolder);
        content.addView(bc);

        // password lock (Settings only; never forced on existing users)
        content.addView(section(t("🔐 Password Lock","🔐 Password Lock")));
        LinearLayout lc=card();
        if(!lockIsSet()){
            lc.addView(settingRow("🔐",
                t("Password Lock বসান","Set Password Lock"),
                t("App খুলতে Password/PIN লাগবে (ঐচ্ছিক)",
                  "Require a password/PIN to open the app (optional)"),
                ()->{ lockSetupMode=1; screen=SCR_LOCK_SETUP; rebuild(); }));
        }else{
            lc.addView(settingRow("🔑",
                t("Password বদলান","Change Password"),
                t("বর্তমান Password লাগবে","Current password required"),
                ()->{ lockSetupMode=2; screen=SCR_LOCK_SETUP; rebuild(); }));
            lc.addView(settingRow("⏱️",
                t("Auto-Lock সময়","Auto-Lock Time"),
                lockTimeoutLabel(),this::pickLockTimeout));
            lc.addView(settingRow("🔓",
                t("Password Lock তুলে দিন","Remove Password Lock"),
                t("বর্তমান Password লাগবে","Current password required"),
                ()->{ lockSetupMode=3; screen=SCR_LOCK_SETUP; rebuild(); }));
        }
        content.addView(lc);

        // about
        content.addView(section(t("ℹ️ সম্পর্কে","ℹ️ About")));
        LinearLayout oc=card();
        oc.addView(settingRow("👋",t("Welcome Intro আবার দেখুন","Replay Welcome Intro"),
            t("প্রথমবারের পরিচিতি পেজগুলো","The first-install intro pages"),
            ()->{ welcomePage=0; welcomeFirstInstall=false;
                screen=SCR_WELCOME; rebuild(); }));
        oc.addView(settingRow("⭐",t("সব Feature","All Features"),
            t("এই App-এ যা যা আছে","Everything in this app"),
            ()->{ screen=SCR_FEATURES; rebuild(); }));
        oc.addView(settingRow("🔒","Privacy Policy",
            t("আপনার Data কোথায় থাকে","Where your data lives"),
            ()->{ screen=SCR_PRIVACY; rebuild(); }));
        oc.addView(settingRow("👨‍💻","Developer Info","Md. Mashrafe Fardoush",
            ()->{ screen=SCR_DEV; rebuild(); }));
        oc.addView(settingRow("🐞",t("Bug Report পাঠান","Report a bug"),
            "whyitworks.science@gmail.com",this::sendBugReport));
        oc.addView(settingRow("📱","My Social Tracker",
            "Version "+UpdateChecker.currentVersion(this),()->
                toast("My Social Tracker v"+UpdateChecker.currentVersion(this))));
        content.addView(oc);
    }
    /** Colour picker with real swatches; tapping applies at once to
     *  every screen (full rebuild) and confirms with a toast. */
    void pickTheme(){
        String[] labels={t("🌑 Dark","🌑 Dark"),t("🌿 Mid","🌿 Mid"),
            t("☀️ Light","☀️ Light")};
        String[] vals={"dark","mid","light"};
        int[] swatches={0xFF02140C,0xFF1A5C3A,0xFFF4F7EC};
        int cur=Math.max(0,java.util.Arrays.asList(vals)
            .indexOf(Prefs.theme(this)));
        LinearLayout box=col(); box.setPadding(dp(8),dp(6),dp(8),dp(6));
        AlertDialog[] holder=new AlertDialog[1];
        for(int i=0;i<labels.length;i++){
            final int idx=i;
            box.addView(swatchRow(labels[i],swatches[i],i==cur,()->{
                Prefs.sp(this).edit().putString("theme",vals[idx]).apply();
                if(holder[0]!=null) holder[0].dismiss();
                rebuild(); SocialWidget.updateAll(this);
                toast(t("Theme: ","Theme: ")+labels[idx]);
            }));
        }
        holder[0]=dlg().setTitle("Theme").setView(box).show();
    }
    void pickAccent(){
        LinearLayout box=col(); box.setPadding(dp(8),dp(6),dp(8),dp(6));
        AlertDialog[] holder=new AlertDialog[1];
        for(int i=0;i<ACCENT_NAMES.length;i++){
            final int idx=i;
            box.addView(swatchRow(ACCENT_NAMES[i],ACCENTS[i],
                i==Prefs.accent(this),()->{
                Prefs.sp(this).edit().putInt("accent",idx).apply();
                if(holder[0]!=null) holder[0].dismiss();
                rebuild(); SocialWidget.updateAll(this);
                toast(t("Accent রঙ: ","Accent colour: ")+ACCENT_NAMES[idx]);
            }));
        }
        holder[0]=dlg().setTitle(t("Accent রঙ","Accent Colour"))
            .setView(box).show();
    }
    View swatchRow(String label,int color,boolean selected,Runnable onTap){
        LinearLayout r=row(); r.setPadding(dp(12),dp(12),dp(12),dp(12));
        View dot=new View(this);
        dot.setBackground(roundBg(color,16,selected?pal.gold:pal.border));
        r.addView(dot,lp(dp(32),dp(32)));
        TextView lb=tv(label,15,pal.text,selected);
        lb.setPadding(dp(14),0,0,0); r.addView(lb,lpW(1f));
        if(selected) r.addView(tv("✓",18,pal.gold,true));
        if(selected) r.setBackground(roundBg(pal.surface2,14,pal.gold));
        r.setClickable(true);
        r.setOnClickListener(v->onTap.run());
        return r;
    }
    String themeLabel(){
        switch(Prefs.theme(this)){
            case "light": return t("☀️ Light","☀️ Light");
            case "mid": return t("🌿 Mid","🌿 Mid");
            default: return t("🌑 Dark","🌑 Dark");
        }
    }
    String refreshIntervalLabel(){
        int m=Prefs.refreshMinutes(this);
        if(m<=0) return t("বন্ধ","Off");
        if(m<60) return Prefs.num(this,String.valueOf(m))+t(" মিনিট"," min");
        return Prefs.num(this,String.valueOf(m/60))+t(" ঘণ্টা"," hour(s)");
    }
    void pickRefreshInterval(){
        int[] vals={0,15,30,60,180,360,720,1440};
        String[] labels={t("বন্ধ","Off"),
            Prefs.num(this,"15")+t(" মিনিট"," minutes"),
            Prefs.num(this,"30")+t(" মিনিট"," minutes"),
            Prefs.num(this,"1")+t(" ঘণ্টা"," hour"),
            Prefs.num(this,"3")+t(" ঘণ্টা"," hours"),
            Prefs.num(this,"6")+t(" ঘণ্টা"," hours"),
            Prefs.num(this,"12")+t(" ঘণ্টা"," hours"),
            Prefs.num(this,"24")+t(" ঘণ্টা"," hours")};
        int cur=0;
        for(int i=0;i<vals.length;i++)
            if(vals[i]==Prefs.refreshMinutes(this)) cur=i;
        dlg().setTitle(t("Auto Refresh ব্যবধান","Auto refresh interval"))
            .setSingleChoiceItems(labels,cur,(d,w)->{
                Prefs.sp(this).edit().putInt("refresh_min",vals[w]).apply();
                if(vals[w]>0) maybeRequestNotify();
                Prefs.scheduleAll(this);
                d.dismiss(); rebuild();
                toast(t("Auto Refresh: ","Auto refresh: ")+labels[w]);
            }).show();
    }
    void maybeRequestNotify(){
        if(Build.VERSION.SDK_INT>=33&&!Prefs.canNotify(this))
            requestPermissions(new String[]{
                android.Manifest.permission.POST_NOTIFICATIONS},501);
    }
    ImageView avatarView(int sizeDp){
        ImageView iv=new ImageView(this);
        iv.setLayoutParams(lp(dp(sizeDp),dp(sizeDp)));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        File f=new File(getFilesDir(),"profile.jpg");
        if(f.exists()){
            BitmapFactory.Options o=new BitmapFactory.Options();
            o.inSampleSize=2;
            Bitmap bm=BitmapFactory.decodeFile(f.getAbsolutePath(),o);
            if(bm!=null) iv.setImageBitmap(bm);
        }
        if(iv.getDrawable()==null){
            iv.setImageResource(R.drawable.ic_launcher_foreground);
            iv.setBackground(roundBg(pal.surface2,sizeDp/2f,pal.gold));
        }
        iv.setClipToOutline(true);
        iv.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View view,Outline outline){
                outline.setOval(0,0,view.getWidth(),view.getHeight());
            }
        });
        return iv;
    }
    // ---------- PROFILE EDIT (one page, one Save) ----------
    String profileDraftName=null,profileDraftBio=null;
    Bitmap profileDraftPhoto=null;   // picked, not yet saved
    boolean profileDraftRemovePhoto=false;
    EditText profileNameIn,profileBioIn;
    ImageView profilePhotoPreview;

    void openProfileEdit(){
        profileDraftName=null; profileDraftBio=null;
        profileDraftPhoto=null; profileDraftRemovePhoto=false;
        screen=SCR_PROFILE_EDIT; rebuild();
    }
    void captureProfileDraft(){
        if(profileNameIn!=null)
            profileDraftName=profileNameIn.getText().toString();
        if(profileBioIn!=null)
            profileDraftBio=profileBioIn.getText().toString();
    }
    void buildProfileEdit(LinearLayout content){
        LinearLayout c=card();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        // photo preview: staged pick > remove > saved photo > placeholder
        profilePhotoPreview=new ImageView(this);
        profilePhotoPreview.setLayoutParams(lp(dp(96),dp(96)));
        profilePhotoPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        profilePhotoPreview.setClipToOutline(true);
        profilePhotoPreview.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View view,Outline outline){
                outline.setOval(0,0,view.getWidth(),view.getHeight());
            }
        });
        if(profileDraftPhoto!=null)
            profilePhotoPreview.setImageBitmap(profileDraftPhoto);
        else if(!profileDraftRemovePhoto){
            File f=new File(getFilesDir(),"profile.jpg");
            if(f.exists()){
                Bitmap bm=BitmapFactory.decodeFile(f.getAbsolutePath());
                if(bm!=null) profilePhotoPreview.setImageBitmap(bm);
            }
        }
        if(profilePhotoPreview.getDrawable()==null){
            profilePhotoPreview.setImageResource(
                R.drawable.ic_launcher_foreground);
            profilePhotoPreview.setBackground(
                roundBg(pal.surface2,48,pal.gold));
        }
        c.addView(profilePhotoPreview);
        Button changePhoto=ghostBtn(t("🖼️ Gallery থেকে ছবি বাছুন",
            "🖼️ Choose Photo from Gallery"));
        LinearLayout.LayoutParams cpp=lp(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        cpp.setMargins(0,dp(12),0,0); changePhoto.setLayoutParams(cpp);
        changePhoto.setOnClickListener(v->pickProfilePhoto());
        c.addView(changePhoto);
        if(profileDraftPhoto!=null||(!profileDraftRemovePhoto
                &&new File(getFilesDir(),"profile.jpg").exists())){
            TextView rm=tv(t("ছবি মুছুন","Remove photo"),12,pal.red,false);
            rm.setPadding(0,dp(10),0,0); rm.setClickable(true);
            rm.setOnClickListener(v->{
                captureProfileDraft();
                profileDraftPhoto=null; profileDraftRemovePhoto=true;
                rebuild();
            });
            c.addView(rm);
        }
        content.addView(c);

        LinearLayout fc=card();
        fc.addView(tv(t("নাম","Name"),13,pal.text,true));
        profileNameIn=input(t("আপনার নাম","Your name"),
            profileDraftName!=null?profileDraftName:Prefs.profileName(this),
            InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        fc.addView(profileNameIn);
        fc.addView(tv(t("Bio (ঐচ্ছিক)","Bio (optional)"),13,pal.text,true));
        profileBioIn=input(t("নিজের সম্পর্কে এক লাইন (ঐচ্ছিক)",
            "One line about you (optional)"),
            profileDraftBio!=null?profileDraftBio:Prefs.profileBio(this),
            InputType.TYPE_CLASS_TEXT);
        fc.addView(profileBioIn);
        // ONE Save for every field on this page
        Button save=primaryBtn(t("✅ Save করুন","✅ Save"));
        LinearLayout.LayoutParams sp=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(0,dp(10),0,0); save.setLayoutParams(sp);
        save.setOnClickListener(v->{
            Prefs.sp(this).edit()
                .putString("profile_name",
                    profileNameIn.getText().toString().trim())
                .putString("profile_bio",
                    profileBioIn.getText().toString().trim())
                .apply();
            if(profileDraftPhoto!=null){
                boolean saved=false;
                try(FileOutputStream out=new FileOutputStream(
                        new File(getFilesDir(),"profile.jpg"))){
                    saved=profileDraftPhoto.compress(
                        Bitmap.CompressFormat.JPEG,88,out);
                }catch(Exception ignored){}
                if(!saved){
                    toast(t("ছবি Save করা যায়নি — আবার চেষ্টা করুন।",
                        "Photo could not be saved — try again."));
                    return;
                }
            }else if(profileDraftRemovePhoto){
                new File(getFilesDir(),"profile.jpg").delete();
            }
            profileDraftName=null; profileDraftBio=null;
            profileDraftPhoto=null; profileDraftRemovePhoto=false;
            dataChanged();
            navReplaceOnce=true;
            tab=TAB_PROFILE; screen=SCR_MAIN; rebuild();
            toast(t("Profile Save হয়েছে ✅","Profile saved ✅"));
        });
        fc.addView(save);
        content.addView(fc);
    }
    /**
     * Photo picker opens Photos/Gallery — never the file manager.
     * Android 13+ Photo Picker first; ACTION_PICK on MediaStore as
     * the gallery fallback for older versions.
     */
    void pickProfilePhoto(){
        suppressAutoLockOnce=true;
        captureProfileDraft();
        Intent i;
        if(Build.VERSION.SDK_INT>=33){
            i=new Intent(MediaStore.ACTION_PICK_IMAGES);
            i.setType("image/*");
        }else{
            i=new Intent(Intent.ACTION_PICK,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            i.setType("image/*");
        }
        try{ startActivityForResult(i,103); }
        catch(Exception e){
            try{
                Intent pick=new Intent(Intent.ACTION_PICK,
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
                pick.setType("image/*");
                startActivityForResult(pick,103);
            }catch(Exception e2){
                toast(t("Gallery খোলা যায়নি","Could not open gallery"));
            }
        }
    }
    void sendBugReport(){
        String body="\n\n---\nApp: My Social Tracker v"
            +UpdateChecker.currentVersion(this)
            +"\nAndroid: "+Build.VERSION.RELEASE
            +"\nDevice: "+Build.MANUFACTURER+" "+Build.MODEL;
        Intent i=new Intent(Intent.ACTION_SENDTO,
            Uri.parse("mailto:whyitworks.science@gmail.com"));
        i.putExtra(Intent.EXTRA_SUBJECT,
            "My Social Tracker — Bug Report");
        i.putExtra(Intent.EXTRA_TEXT,
            t("সমস্যাটি লিখুন:\n","Describe the problem:\n")+body);
        try{ startActivity(i); }
        catch(Exception e){ toast("whyitworks.science@gmail.com"); }
    }

    // ---------- PASSWORD LOCK ----------
    // Offered after first-install welcome or from Settings only.
    // Existing installs default to NO lock and are never forced.
    // Password stored only as salted SHA-256 hash, never plain,
    // and never included in backups.
    static final int SCR_LOCK=8,SCR_LOCK_SETUP=9;
    int lockSetupMode=0; // 0 first install,1 set,2 change,3 remove
    boolean welcomeFirstInstall=false,pendingWelcomeAdd=false;
    long pausedAt=0;
    boolean suppressAutoLockOnce=false;

    boolean lockIsSet(){
        return !Prefs.sp(this).getString("lock_hash","").isEmpty();
    }
    int lockTimeoutMinutes(){
        return Prefs.sp(this).getInt("lock_timeout_min",0); // 0 = never
    }
    String lockTimeoutLabel(){
        int m=lockTimeoutMinutes();
        if(m<=0) return t("কখনো নয় (শুধু App খুললে)",
            "Never (only on app open)");
        return Prefs.num(this,String.valueOf(m))
            +t(" মিনিট পর"," minutes");
    }
    void pickLockTimeout(){
        int[] vals={0,1,5,15,30,60};
        String[] labels=new String[vals.length];
        labels[0]=t("কখনো নয় (শুধু App খুললে)",
            "Never (only on app open)");
        for(int i=1;i<vals.length;i++)
            labels[i]=Prefs.num(this,String.valueOf(vals[i]))
                +t(" মিনিট পর Auto-Lock"," min auto-lock");
        int cur=0;
        for(int i=0;i<vals.length;i++)
            if(vals[i]==lockTimeoutMinutes()) cur=i;
        dlg().setTitle(t("Auto-Lock সময়","Auto-Lock Time"))
            .setSingleChoiceItems(labels,cur,(d,w)->{
                Prefs.sp(this).edit()
                    .putInt("lock_timeout_min",vals[w]).apply();
                d.dismiss(); rebuild();
            }).show();
    }
    private String hashPassword(String saltHex,String password){
        try{
            java.security.MessageDigest md=
                java.security.MessageDigest.getInstance("SHA-256");
            byte[] cur=(saltHex+":"+password)
                .getBytes(StandardCharsets.UTF_8);
            for(int i=0;i<10000;i++) cur=md.digest(cur);
            StringBuilder hex=new StringBuilder();
            for(byte b:cur) hex.append(String.format("%02x",b));
            return hex.toString();
        }catch(Exception e){ return ""; }
    }
    void saveLockPassword(String password){
        byte[] salt=new byte[16];
        new java.security.SecureRandom().nextBytes(salt);
        StringBuilder sh=new StringBuilder();
        for(byte b:salt) sh.append(String.format("%02x",b));
        Prefs.sp(this).edit()
            .putString("lock_hash","v2:"+sh+":"
                +pbkdf2(sh.toString(),password))
            .remove("lock_fails").remove("lock_until")
            .apply();
    }
    private String pbkdf2(String saltHex,String password){
        try{
            byte[] salt=new byte[saltHex.length()/2];
            for(int i=0;i<salt.length;i++)
                salt[i]=(byte)Integer.parseInt(
                    saltHex.substring(i*2,i*2+2),16);
            javax.crypto.spec.PBEKeySpec spec=
                new javax.crypto.spec.PBEKeySpec(
                    password.toCharArray(),salt,120000,256);
            byte[] hash=javax.crypto.SecretKeyFactory
                .getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).getEncoded();
            StringBuilder hex=new StringBuilder();
            for(byte b:hash) hex.append(String.format("%02x",b));
            return hex.toString();
        }catch(Exception e){ return hashPassword(saltHex,password); }
    }
    boolean checkLockPassword(String password){
        String stored=Prefs.sp(this).getString("lock_hash","");
        try{
            if(stored.startsWith("v2:")){
                String[] parts=stored.split(":");
                if(parts.length!=3) return false;
                return java.security.MessageDigest.isEqual(
                    parts[2].getBytes(StandardCharsets.UTF_8),
                    pbkdf2(parts[1],password)
                        .getBytes(StandardCharsets.UTF_8));
            }
            int i=stored.indexOf(':');
            if(i<=0) return false;
            String salt=stored.substring(0,i),hash=stored.substring(i+1);
            return java.security.MessageDigest.isEqual(
                hash.getBytes(StandardCharsets.UTF_8),
                hashPassword(salt,password)
                    .getBytes(StandardCharsets.UTF_8));
        }catch(Exception e){ return false; }
    }
    // brute-force lockout: 5 fails -> 30s, doubling to 15 min
    long lockRemainingSec(){
        long until=Prefs.sp(this).getLong("lock_until",0);
        long left=(until-System.currentTimeMillis())/1000;
        return Math.max(0,left);
    }
    void recordLockFail(){
        int fails=Prefs.sp(this).getInt("lock_fails",0)+1;
        android.content.SharedPreferences.Editor ed=
            Prefs.sp(this).edit().putInt("lock_fails",fails);
        if(fails>=5){
            long wait=Math.min(900,30L<<(Math.min(5,fails-5)));
            ed.putLong("lock_until",
                System.currentTimeMillis()+wait*1000);
        }
        ed.apply();
    }
    void recordLockSuccess(){
        Prefs.sp(this).edit().remove("lock_fails")
            .remove("lock_until").apply();
    }
    EditText passwordInput(String hint){
        EditText e=input(hint,"",InputType.TYPE_CLASS_TEXT
            |InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }
    void afterLockSetupDone(){
        navReplaceOnce=true; // Back never returns to lock setup
        if(lockSetupMode==0){ // first install -> welcome destination
            if(pendingWelcomeAdd){
                editingId=-1; formPlatform="Telegram";
                formCategory=Db.PERSONAL; clearFormDraft();
                screen=SCR_FORM;
            }else screen=SCR_MAIN;
            tab=TAB_HOME;
        }else{
            tab=TAB_PROFILE; screen=SCR_MAIN;
        }
        rebuild();
    }
    void buildLockSetup(LinearLayout content){
        LinearLayout c=card();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(tv("🔐",44,pal.gold,false));
        String title=lockSetupMode==2?t("Password বদলান","Change Password")
            :lockSetupMode==3?t("Password Lock তুলে দিন","Remove Password Lock")
            :t("Password Lock বসাবেন?","Set a Password Lock?");
        TextView tt=tv(title,20,pal.text,true);
        tt.setGravity(Gravity.CENTER); tt.setPadding(0,dp(8),0,dp(6));
        c.addView(tt);
        TextView sub=tv(lockSetupMode==0
            ?t("চাইলে নিজের Password/PIN বসান — App খুলতে সেটা লাগবে। "
               +"না চাইলে \"No lock\" চাপুন, পরে Settings থেকেও বসানো যাবে।",
               "Set your own password/PIN if you like — it will be "
               +"needed to open the app. Or tap \"No lock\"; you can "
               +"set it later from Settings.")
            :lockSetupMode==3
            ?t("বর্তমান Password দিলে Lock উঠে যাবে।",
               "Enter your current password to remove the lock.")
            :t("নিজের পছন্দের Password/PIN বসান (কমপক্ষে ৪ অক্ষর)।",
               "Choose your own password/PIN (at least 4 characters)."),
            13,pal.muted,false);
        sub.setGravity(Gravity.CENTER); c.addView(sub);
        content.addView(c);

        LinearLayout fc=card();
        EditText curIn=null,newIn=null,confirmIn=null;
        if(lockSetupMode==2||lockSetupMode==3){
            fc.addView(tv(t("বর্তমান Password","Current password"),
                13,pal.text,true));
            curIn=passwordInput(t("বর্তমান Password","Current password"));
            fc.addView(curIn);
        }
        if(lockSetupMode!=3){
            fc.addView(tv(t("নতুন Password / PIN","New password / PIN"),
                13,pal.text,true));
            newIn=passwordInput(t("নতুন Password / PIN",
                "New password / PIN"));
            fc.addView(newIn);
            fc.addView(tv(t("আবার লিখুন (Confirm)","Type again (confirm)"),
                13,pal.text,true));
            confirmIn=passwordInput(t("আবার লিখুন","Type again"));
            fc.addView(confirmIn);
        }
        TextView err=tv("",13,pal.red,true);
        fc.addView(err);
        if(lockSetupMode!=3)
            fc.addView(tv(t("⚠️ Password ভুলে গেলে ফিরে পাওয়ার কোনো উপায় "
                +"নেই — App-এ ঢোকা যাবে না। মনে রাখুন বা নিরাপদ জায়গায় "
                +"লিখে রাখুন।",
                "⚠️ If you forget the password there is no way to "
                +"recover it — you will not be able to open the app. "
                +"Remember it or write it somewhere safe."),
                12,pal.gold,false));
        final EditText fCur=curIn,fNew=newIn,fConfirm=confirmIn;
        Button primary=primaryBtn(lockSetupMode==3
            ?t("🔓 Lock তুলে দিন","🔓 Remove Lock")
            :lockSetupMode==2?t("✅ Password বদলান","✅ Change Password")
            :t("🔐 Password বসান","🔐 Set Password"));
        LinearLayout.LayoutParams pp=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.setMargins(0,dp(14),0,0); primary.setLayoutParams(pp);
        primary.setOnClickListener(v->{
            if(fCur!=null&&lockRemainingSec()>0){
                err.setText(t("⏳ অনেকবার ভুল হয়েছে — কিছুক্ষণ অপেক্ষা করুন।",
                    "⏳ Too many wrong tries — wait a bit."));
                return;
            }
            if(fCur!=null&&!checkLockPassword(
                    fCur.getText().toString())){
                recordLockFail();
                err.setText(t("❌ বর্তমান Password ভুল।",
                    "❌ Current password is wrong."));
                return;
            }
            if(lockSetupMode==3){
                Prefs.sp(this).edit().remove("lock_hash")
                    .remove("lock_timeout_min").apply();
                toast(t("Password Lock উঠে গেছে ✅",
                    "Password lock removed ✅"));
                afterLockSetupDone();
                return;
            }
            String nw=fNew.getText().toString();
            if(nw.length()<4){
                err.setText(t("❌ Password কমপক্ষে ৪ অক্ষরের হতে হবে।",
                    "❌ Password must be at least 4 characters."));
                return;
            }
            if(!nw.equals(fConfirm.getText().toString())){
                err.setText(t("❌ দুইবারের Password মিলেনি।",
                    "❌ The two passwords do not match."));
                return;
            }
            saveLockPassword(nw);
            toast(t("Password Lock বসানো হয়েছে ✅",
                "Password lock set ✅"));
            afterLockSetupDone();
        });
        fc.addView(primary);
        Button secondary=ghostBtn(lockSetupMode==0
            ?t("No lock — Lock ছাড়াই চলুন","No lock — continue without")
            :t("বাতিল","Cancel"));
        LinearLayout.LayoutParams sp2=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        sp2.setMargins(0,dp(8),0,0); secondary.setLayoutParams(sp2);
        secondary.setOnClickListener(v->afterLockSetupDone());
        fc.addView(secondary);
        content.addView(fc);
    }
    void buildLock(LinearLayout content){
        LinearLayout c=card();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(22),dp(28),dp(22),dp(20));
        Views.Logo lg=new Views.Logo(this,"Other");
        lg.setLayoutParams(lp(dp(72),dp(72))); c.addView(lg);
        TextView tt=tv("My Social Tracker",20,pal.text,true);
        tt.setGravity(Gravity.CENTER); tt.setPadding(0,dp(14),0,dp(4));
        c.addView(tt);
        TextView sub=tv(t("🔐 Password দিন","🔐 Enter your password"),
            14,pal.muted,false);
        sub.setGravity(Gravity.CENTER); c.addView(sub);
        content.addView(c);
        LinearLayout fc=card();
        EditText passIn=passwordInput("Password / PIN");
        fc.addView(passIn);
        TextView err=tv("",13,pal.red,true);
        fc.addView(err);
        Runnable unlock=()->{
            long wait=lockRemainingSec();
            if(wait>0){
                err.setText(t("⏳ অনেকবার ভুল হয়েছে — ",
                    "⏳ Too many wrong tries — ")
                    +Prefs.num(this,String.valueOf(wait))
                    +t(" সেকেন্ড পর আবার চেষ্টা করুন।",
                       " seconds before trying again."));
                return;
            }
            if(checkLockPassword(passIn.getText().toString())){
                recordLockSuccess();
                navStack.clear(); navReplaceOnce=true;
                screen=SCR_MAIN; rebuild();
                // pending update popup may show now
                String pending=UpdateChecker.pendingVersion(this);
                if(!pending.isEmpty()&&!pending.equals(
                        Prefs.sp(this).getString("dismissed_version","")))
                    ui.postDelayed(this::showUpdatePopup,600);
            }else{
                recordLockFail();
                long w2=lockRemainingSec();
                err.setText(w2>0
                    ?t("⏳ অনেকবার ভুল হয়েছে — ","⏳ Too many wrong tries — ")
                        +Prefs.num(this,String.valueOf(w2))
                        +t(" সেকেন্ড অপেক্ষা করুন।"," seconds wait.")
                    :t("❌ Password ভুল — আবার চেষ্টা করুন।",
                       "❌ Wrong password — try again."));
                passIn.setText("");
            }
        };
        passIn.setOnEditorActionListener((v,actionId,event)->{
            unlock.run(); return true;
        });
        Button unlockBtn=primaryBtn(t("🔓 Unlock করুন","🔓 Unlock"));
        LinearLayout.LayoutParams pp=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.setMargins(0,dp(10),0,0); unlockBtn.setLayoutParams(pp);
        unlockBtn.setOnClickListener(v->unlock.run());
        fc.addView(unlockBtn);
        TextView warn=tv(t("⚠️ Password ভুলে গেলে ফিরে পাওয়ার উপায় নেই।",
            "⚠️ A forgotten password cannot be recovered."),
            12,pal.muted,false);
        warn.setPadding(0,dp(12),0,0); fc.addView(warn);
        content.addView(fc);
    }


    // ---------- FEATURE LIST (single list, no tiers) ----------
    // Every feature is free for everyone, so there is no tier /
    // comparison presentation — just one clear list.
    // Colours come from pal.* so Dark/Mid/Light and every accent
    // stay readable; text always wraps (never single-line/ellipsised).
    void wrapText(TextView v){
        v.setSingleLine(false);
        v.setEllipsize(null);
        v.setLineSpacing(0,1.15f);
        v.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        v.setHyphenationFrequency(
            android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
    }
    LinearLayout featureColumn(String heading,String sub,boolean advanced){
        LinearLayout c=col();
        GradientDrawable bg=roundBg(pal.surface,18,
            advanced?pal.gold:pal.border);
        if(advanced) bg.setStroke(dp(2),pal.gold);
        c.setBackground(bg);
        c.setPadding(dp(10),dp(12),dp(10),dp(4));
        TextView h=tv(heading,15,advanced?pal.gold:pal.text,true);
        h.setGravity(Gravity.CENTER); wrapText(h); c.addView(h);
        TextView st=tv(sub,11,pal.muted,false);
        st.setGravity(Gravity.CENTER); wrapText(st);
        st.setPadding(0,dp(3),0,dp(10)); c.addView(st);
        return c;
    }
    LinearLayout featureMiniCard(String icon,String title,String desc,
                                 boolean advanced){
        LinearLayout c=col();
        c.setBackground(roundBg(pal.surface2,14,
            advanced?pal.gold:pal.border));
        c.setPadding(dp(10),dp(10),dp(10),dp(10));
        LinearLayout.LayoutParams pp=lp(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.setMargins(0,0,0,dp(8)); c.setLayoutParams(pp);
        TextView ic=tv(icon,20,pal.text,false); wrapText(ic); c.addView(ic);
        TextView ti=tv(title,13.5f,pal.text,true); wrapText(ti);
        ti.setPadding(0,dp(4),0,dp(4)); c.addView(ti);
        TextView de=tv(desc,12,pal.muted,false); wrapText(de); c.addView(de);
        return c;
    }
    /** Compact feature summary (welcome intro, last page) — one
     *  list; this app has no tiers, everything is for everyone. */
    LinearLayout featureCompareSummary(){
        String[] items={
            t("✓ Welcome Splash (Tap-এ Skip)","✓ Welcome splash (tap to skip)"),
            t("✓ Back-এ আগের পেজ, বন্ধ শুধু Home থেকে",
              "✓ Back = previous page, exit only from Home"),
            t("✓ Platform Tab ও মোট হিসাব","✓ Platform tabs & totals"),
            t("✓ Personal ও Business","✓ Personal & Business"),
            t("✓ Manual Count ও History","✓ Manual counts & history"),
            t("✓ Graph, Goal ও Ranking","✓ Graphs, goals & ranking"),
            t("✓ Search, Filter, Sort","✓ Search, filter, sort"),
            t("✓ Auto Fetch ও Refresh","✓ Auto fetch & refresh"),
            t("✓ Dashboard ও Compare","✓ Dashboard & compare"),
            t("✓ Watchlist ও আনুমানিক Value","✓ Watchlist & est. value"),
            t("✓ Backup (File Manager / Google Drive) ও Restore",
              "✓ Backup (File Manager / Google Drive) & restore"),
            t("✓ Password Lock ও Alert","✓ Password lock & alerts"),
            t("✓ Home Widget","✓ Home widget"),
            t("✓ বাংলা/English, Theme","✓ Bangla/English, themes"),
            t("✓ Developer Info-তে আমার অন্য App",
              "✓ My other apps in Developer Info")};
        LinearLayout c=featureColumn(t("⭐ সব Feature","⭐ All Features"),
            t("সবই সবার জন্য চালু","Everything is on for everyone"),
            false);
        for(String x:items){
            TextView v=tv(x,12,pal.text,false); wrapText(v);
            v.setPadding(0,0,0,dp(7)); c.addView(v);
        }
        LinearLayout wrap=col();
        wrap.setPadding(dp(14),dp(6),dp(14),dp(6));
        wrap.addView(c);
        return wrap;
    }

    // ---------- FEATURES / PRIVACY / DEV ----------
    void buildFeatures(LinearLayout content){
        String[][] feats={
            {"👋",t("Welcome Splash","Welcome Splash"),
             t("প্রতিবার App খুললেই Logo, App-এর নাম ও Welcome লেখাসহ সুন্দর Splash Screen আসে — নিচের Progress Line ৪.৫ সেকেন্ডে ভরে, তারপর সুন্দর Transition-এ App-এ ঢোকে। অপেক্ষা করতে না চাইলে Screen-এ Tap করলেই Skip হয়ে যাবে। Password Lock বসানো থাকলে Splash-এর পরেই Lock আসবে।",
               "Every time the app opens, a beautiful splash shows the logo, app name and Welcome text — the progress line fills in 4.5 seconds, then transitions into the app. Tap anywhere to skip. If a password lock is set, it appears right after the splash.")},
            {"⬅️",t("Back বোতামে আগের পেজ","Back Goes to the Previous Page"),
             t("যেকোনো পেজ থেকে Back চাপলে ঠিক আগের পেজেই ফিরে যাবেন — আগের Tab, Account-এর বিবরণ, Developer Info, যেখান থেকে এসেছেন সেখানেই। শুধু Home পেজে থাকলেই Back চাপলে App বন্ধ হবে, অন্য কোথাও নয়।",
               "Back from any page returns to the exact previous page — the previous tab, account details, Developer Info, wherever you came from. The app closes on Back only from Home, nowhere else.")},
            {"🏠",t("Platform Tab","Platform Tabs"),
             t("Home, Telegram, X, YouTube, Facebook, Instagram, TikTok, Other — প্রতিটি Platform-এর মোট ও আজ/৭ দিন/৩০ দিনের পরিবর্তন।",
               "Home, Telegram, X, YouTube, Facebook, Instagram, TikTok, Other — totals and today/7-day/30-day change per platform.")},
            {"🔗",t("Link-এর প্রথম অংশ তৈরি, শুধু Username লিখুন",
                   "Link Prefix Ready — Just Type the Username"),
             t("Account যোগ করার সময় Link-এর ঘরে Platform অনুযায়ী প্রথম অংশ বসানোই থাকে (যেমন https://t.me/ , https://x.com/ , https://www.youtube.com/@) — শেষে শুধু Username লিখলেই আসল নাম, Profile ছবি, Platform ও Count নিজে নিজে বসে যাবে, তারপর শুধু Save। পুরো Link Paste করলেও হবে। Platform বদলালে Username থেকে যাবে, শুধু প্রথম অংশ বদলাবে। Telegram, X, YouTube, Facebook, Instagram, TikTok ও অন্য Link-এ কাজ করে (Login-বন্ধ Page-এ নাম/Count হাতে বসাতে হতে পারে)।",
               "When adding an account, the link box already holds the platform prefix (e.g. https://t.me/ , https://x.com/ , https://www.youtube.com/@) — just type the username at the end and name, profile picture, platform and count fill in automatically, then save. Pasting a full link also works, and switching platform keeps your username and swaps only the prefix.")},
            {"👤💼",t("Personal ও Business","Personal & Business"),
             t("প্রতিটি Account Personal বা Business; Home-এ আলাদা মোট ও Grand Total।",
               "Every account is Personal or Business; separate totals plus grand total on Home.")},
            {"⟳",t("Auto Fetch","Auto Fetch"),
             t("Telegram ও YouTube-এর Public Count Login/API ছাড়াই নিজে নিজে আসে। বাকি Platform-এ চেষ্টা হয়, না হলে Manual — সৎভাবে জানানো হয়।",
               "Telegram & YouTube public counts fetch automatically, no login/API key. Other platforms are tried honestly with manual fallback.")},
            {"⏱️",t("Auto Refresh ও Notification","Auto Refresh & Notifications"),
             t("১৫ মিনিট থেকে ২৪ ঘণ্টা ব্যবধানে Background Check; Count বদলালে History-তে বসে ও Join/Leave Notification আসে।",
               "Background checks every 15 min to 24 h; changes are recorded and notified (join/leave).")},
            {"🔢",t("Manual Count ও History","Manual Counts & History"),
             t("যেকোনো তারিখে Count বসান, Edit/Delete করুন, ভুল হলে Undo। একই তারিখে একটি Entry।",
               "Add counts for any date, edit/delete, undo mistakes. One entry per day.")},
            {"📈",t("Graph","Graphs"),
             t("প্রতিটি Account ও মোট Followers-এর Line Graph।",
               "Line graph per account and for the grand total.")},
            {"🎯",t("Goal ও Milestone","Goals & Milestones"),
             t("Goal Progress Bar, পরের Milestone (100, 500, 1K, 5K, 10K…), গড় Growth থেকে আনুমানিক দিন।",
               "Goal progress bar, next milestone (100, 500, 1K, 5K, 10K…), estimated days from average growth.")},
            {"🥇",t("Ranking","Ranking"),
             t("সব Platform মিলিয়ে Ranking, আবার প্রতিটি Platform-এর আলাদা Ranking — Followers অনুযায়ী, প্রথম তিনজনের Medalসহ।",
               "All-platform ranking plus a separate ranking per platform, by followers, with medals for the top three.")},
            {"🏆",t("Best Grower ও Alert","Best Grower & Alerts"),
             t("আজকের সেরা Growth, বড় বাড়া/কমা, Goal পূরণ ও পুরনো Count-এর Alert।",
               "Today's best grower, big gain/drop, goal-reached and stale-count alerts.")},
            {"🔍",t("Search, Filter, Sort","Search, Filter, Sort"),
             t("নাম/Username/Platform দিয়ে খুঁজুন; Personal/Business Filter; Followers/নাম/Growth অনুযায়ী সাজান।",
               "Search by name/username/platform; Personal/Business filter; sort by followers/name/growth.")},
            {"💾",t("Backup ও Restore","Backup & Restore"),
             t("File Manager বা Google Drive — যেকোনো একটি Folder বাছুন। Folder-এ একটাই Backup File থাকবে; প্রতিবার ওই একই File-এই নতুন Backup লেখা হবে (নতুন File তৈরি হবে না, তাই Drive-এ বারবার Upload Notification আসবে না), ভেতরে আগের ভালো Backup-ও সুরক্ষিত থাকবে। প্রতিদিন রাত ৯টায় (বাংলাদেশ সময়) App বন্ধ থাকলেও নিজে নিজে Backup হবে (Notification আসবে না), Data বদলালেও হবে। Refresh Backup, Restore (হ্যাঁ/না), Change Folder ও শেষ Backup-এর সময় Settings-এ আছে।",
               "Choose a File Manager or Google Drive folder. The folder holds ONE backup file; every backup overwrites that same file (no new file is created, so Drive does not keep showing upload notifications), and the previous good backup stays protected inside it. Backup runs by itself daily at 9:00 pm (Bangladesh time) even with the app closed (no notification), and whenever data changes. Refresh, Restore (Yes/No), Change Folder and last-backup time are in Settings.")},
            {"⬆️",t("App Update","App Updates"),
             t("GitHub Release থেকে Update Check, What Is New Popup, Download ও Install — সব App-এর ভেতরেই।",
               "GitHub Releases update check, What Is New popup, download and install in-app.")},
            {"🌐",t("বাংলা / English","Bangla / English"),
             t("এক চাপে ভাষা বদলান।","Switch language in one tap.")},
            {"🌓",t("Dark / Mid / Light Theme","Dark / Mid / Light Themes"),
             t("Emerald-Gold পরিবারের তিনটি Theme ও ৪টি Accent রঙ।",
               "Three emerald-gold themes and four accent colours.")},
            {"🖼️",t("Profile","Profile"),
             t("উপরের Profile Icon-এ চাপলেই Profile; ছোট Edit অপশনে এক পেজে নাম, Bio ও Gallery থেকে ছবি — সব এক Save-এ (শুরুতে ফাঁকা)।",
               "Tap the profile icon in the top bar; the small Edit option opens one page for name, bio and a gallery photo — all saved with one Save (blank by default).")},
            {"🔐",t("Password Lock","Password Lock"),
             t("প্রথমবার Welcome-এর পর নিজের Password/PIN বসানো বা No lock বেছে নেওয়া যায়; পরে Settings থেকে বসানো/বদলানো/তোলা (বর্তমান Password লাগবে) ও Auto-Lock সময় বাছা যায়। Password শুধু Hash হিসেবে থাকে।",
               "After the first-install welcome, set your own password/PIN or choose No lock; later set/change/remove it from Settings (current password required) and pick an auto-lock time. The password is stored only as a hash.")},
            {"📱",t("Home Widget","Home Widget"),
             t("Home Screen-এ মোট Followers ও আজকের পরিবর্তন; এক চাপে Count যোগ।",
               "Total followers and today's change on your home screen; one-tap add count.")},
            {"📊",t("Dashboard","Dashboard"),
             t("সব Account এক নজরে — মোট, আজ/সপ্তাহ/মাস, Goal Progress ও আনুমানিক Value।",
               "All accounts at a glance — totals, today/week/month, goal progress and estimated value.")},
            {"⚖️",t("দুটি Account তুলনা","Compare Two Accounts"),
             t("Stats-এ যেকোনো দুটি Account-এর Followers, Growth, Goal ও Value পাশাপাশি, Graphসহ।",
               "In Stats, compare any two accounts side by side with a dual graph.")},
            {"👀",t("Watchlist","Watchlist"),
             t("অন্যের Account আলাদা করে Track করুন — নিজের মোটে যোগ হবে না।",
               "Track other people's accounts separately — not counted in your total.")},
            {"💰",t("আনুমানিক Page Value","Estimated Page Value"),
             t("Followers অনুযায়ী আনুমানিক দাম (নিজের Rate-ও বসানো যায়) — শুধু ধারণা, আসল দাম নয়।",
               "Rough value estimate from followers (own rate allowed) — an idea, not a real price.")},
            {"🏆",t("Milestone ও হঠাৎ পরিবর্তন Alert","Milestone & Sudden Alerts"),
             t("1K/10K-সহ Milestone পূর্ণ হলে ও হঠাৎ বড় বাড়া/কমা হলে Notification।",
               "Notification when a milestone (1K/10K…) is reached or counts suddenly jump/drop.")},
            {"🔒",t("Offline ও Private","Offline & Private"),
             t("সব Data ফোনেই থাকে। Internet শুধু Public Count, Update Check ও Developer Info-র অন্য App Download Link-এর জন্য।",
               "All data stays on your phone. Internet only for public counts, update checks and other-app download links in Developer Info.")},
            {"📱",t("আমার অন্য App","My Other Apps"),
             t("Developer Info পেজে Developer-এর বাকি ৮টি App Serial অনুযায়ী Logo, নাম ও ছোট পরিচিতিসহ আছে। Open Now বা Play Now চাপলেই GitHub থেকে সবসময় Latest Version Download হবে।",
               "Developer Info lists the developer's other eight apps in serial order with logo, name and a short line. Tap Open Now or Play Now to download the latest version from GitHub.")},
        };
        // One list for everyone — no tiers, nothing locked.
        LinearLayout head=card();
        TextView ht=tv(t("⭐ সব Feature — সবই Free ✅",
            "⭐ All Features — everything is free ✅"),
            16,pal.gold,true);
        ht.setGravity(Gravity.CENTER); wrapText(ht); head.addView(ht);
        TextView hb=tv(t(
            "নিচের সব Featureই সবার জন্য চালু — কিছুই Unlock করতে "
            +"হয় না।",
            "Every feature below is on for everyone — nothing to "
            +"unlock."),
            13,pal.muted,false);
        hb.setGravity(Gravity.CENTER); wrapText(hb);
        hb.setPadding(0,dp(6),0,0); head.addView(hb);
        content.addView(head);
        LinearLayout list=col();
        list.setPadding(dp(14),dp(6),dp(14),dp(6));
        for(String[] f:feats)
            list.addView(featureMiniCard(f[0],f[1],f[2],false));
        content.addView(list);
    }
    void buildPrivacy(LinearLayout content){
        LinearLayout c=card();
        String txt=t(
            "My Social Tracker আপনার সব Data (Account, Follower Count, "
            +"History, Profile) শুধু আপনার ফোনের ভেতরেই রাখে (SQLite Database)।\n\n"
            +"• আপনার Account/History কোনো Server-এ পাঠানো হয় না।\n"
            +"• Internet ব্যবহার হয়: (১) Telegram/YouTube ইত্যাদির "
            +"Public Page থেকে Follower Count আনা (Login বা Password লাগে না) — "
            +"এতে শুধু ওই Channel-এর Username/Link ওই Platform-এর কাছে যায়; "
            +"X-এর জন্য তৃতীয় পক্ষের Public API (FxEmbed) ব্যবহার হতে পারে "
            +"(Settings থেকে বন্ধ করা যায়), "
            +"(২) GitHub থেকে App Update দেখা ও Download করা, "
            +"(৩) Developer Info-তে Open Now/Play Now চাপলে Developer-এর "
            +"অন্য App-এর GitHub Latest Download Link খোলা।\n"
            +"• Backup শুধু আপনার বাছাই করা Folder-এ যাবে।\n"
            +"• Password Lock বসালে Password শুধু Hash হিসেবে ফোনে থাকে, Backup-এ যায় না।\n"
            +"• App মুছে ফেললে Data-ও মুছে যাবে — তাই মাঝে মাঝে Backup নিন।\n"
            +"• কোনো বিজ্ঞাপন বা Tracking নেই।",
            "My Social Tracker keeps all your data (accounts, follower "
            +"counts, history, profile) only on your phone (SQLite).\n\n"
            +"• Your accounts/history are never sent to any server.\n"
            +"• Internet is used for: (1) fetching follower counts "
            +"from public pages like Telegram/YouTube (no login or "
            +"password) — only that channel's username/link goes to "
            +"that platform; for X a third-party public API (FxEmbed) "
            +"may be used (can be turned off in Settings), "
            +"(2) checking GitHub for app updates and downloading them, and "
            +"(3) opening the GitHub latest-download link for the "
            +"developer's other apps when you tap Open Now/Play Now in "
            +"Developer Info.\n"
            +"• Backups go only to the folder you choose.\n"
            +"• If you set a password lock, only its hash stays on the phone; it is never in backups.\n"
            +"• Uninstalling deletes the data — take backups sometimes.\n"
            +"• No ads, no tracking.");
        c.addView(tv(txt,14,pal.text,false));
        content.addView(c);
    }
    void openPromoDownload(String appName,String url){
        try{
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));
        }catch(Exception e){
            toast(t(appName+" Download Link খোলা যায়নি। Browser আছে কিনা দেখে আবার চেষ্টা করুন।",
                    "Could not open the "+appName+" download link. Check your browser and try again."));
        }
    }
    LinearLayout promoAppCard(int serial,int logoRes,String name,String line,
                              String buttonText,String url,boolean play){
        LinearLayout c=col();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable bg=new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xFF06351F,0xFF02140C});
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1),play?0xFFD4AF37:0xFF1E7A4A);
        c.setBackground(bg);
        c.setPadding(dp(12),dp(12),dp(12),dp(16));
        LinearLayout.LayoutParams cp=lpW(1f);
        cp.setMargins(dp(5),dp(5),dp(5),dp(5));
        c.setLayoutParams(cp);
        c.setClickable(true);
        c.setContentDescription(name+" — "+buttonText);
        c.setOnClickListener(v->openPromoDownload(name,url));

        FrameLayout logoWrap=new FrameLayout(this);
        logoWrap.setLayoutParams(lp(dp(76),dp(76)));
        ImageView logo=new ImageView(this);
        logo.setLayoutParams(new FrameLayout.LayoutParams(dp(76),dp(76)));
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setImageResource(logoRes);
        logo.setContentDescription(name+" logo");
        logo.setClipToOutline(true);
        logo.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View view,Outline outline){
                outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(18));
            }
        });
        logoWrap.addView(logo);
        TextView serialView=tv(String.valueOf(serial),10,0xFF1A1405,true);
        serialView.setGravity(Gravity.CENTER);
        GradientDrawable badgeBg=new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL); badgeBg.setColor(0xFFD4AF37);
        serialView.setBackground(badgeBg);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(dp(20),dp(20));
        sp.gravity=Gravity.BOTTOM|Gravity.END;
        serialView.setLayoutParams(sp);
        logoWrap.addView(serialView);
        c.addView(logoWrap);

        TextView appName=tv(name,15,Color.WHITE,true);
        appName.setGravity(Gravity.CENTER);
        appName.setPadding(0,dp(11),0,dp(3));
        c.addView(appName);

        TextView tagline=tv(line,11.5f,0xFF5ED6B2,false);
        tagline.setGravity(Gravity.CENTER);
        c.addView(tagline);

        Button button=btn(buttonText,
            play?0xFFD4AF37:0xFF16A34A,
            play?0xFF032316:Color.WHITE);
        button.setTextSize(13);
        button.setMinHeight(dp(42));
        button.setPadding(dp(18),dp(8),dp(18),dp(8));
        LinearLayout.LayoutParams bp=lp(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(0,dp(13),0,0);
        button.setLayoutParams(bp);
        button.setContentDescription(buttonText+" — "+name);
        button.setOnClickListener(v->openPromoDownload(name,url));
        c.addView(button);
        return c;
    }
    void addOtherAppsPromotion(LinearLayout content){
        content.addView(section(t("📱 আমার অন্য App","📱 My Other Apps")));
        Object[][] apps={
            {R.drawable.promo_strength_builder,"My Strength Builder",
             "You are stronger than the urge.","Open Now",
             "https://github.com/Mashrafe0274/my-strength-builder-updates/releases/latest/download/My-Strength-Builder.apk",
             Boolean.FALSE},
            {R.drawable.promo_step_counter,"My Step Counter",
             "Walk daily, stay healthy.","Open Now",
             "https://github.com/Mashrafe0274/MyStepCounter/releases/latest/download/MyStepCounter.apk",
             Boolean.FALSE},
            {R.drawable.promo_expense,"My Expense",
             "Track easily, spend wisely.","Open Now",
             "https://github.com/Mashrafe0274/MyExpense/releases/latest/download/MyExpense.apk",
             Boolean.FALSE},
            {R.drawable.promo_gaming_app,"My Gaming App",
             "Play, win, level up.","Play Now",
             "https://github.com/Mashrafe0274/MyGamingApp/releases/latest/download/MyGamingApp.apk",
             Boolean.TRUE},
            {R.drawable.promo_gk_master,"My GK Master",
             "Grow knowledge, be a Master.","Open Now",
             "https://github.com/Mashrafe0274/MyGKMaster/releases/latest/download/MyGKMaster.apk",
             Boolean.FALSE},
            {R.drawable.promo_weather_app,"My Weather App",
             "Weather, alerts and disasters.","Open Now",
             "https://github.com/Mashrafe0274/MyWeatherApp/releases/latest/download/MyWeatherApp.apk",
             Boolean.FALSE},
            {R.drawable.promo_calculator_pro,"My Calculator Pro",
             "Fast, exact, professional.","Open Now",
             "https://github.com/Mashrafe0274/MyCalculatorPro/releases/latest/download/MyCalculatorPro.apk",
             Boolean.FALSE},
            {R.drawable.promo_ramadan,"My Ramadan",
             "Ramadan, prayer & peace.","Open Now",
             "https://github.com/Mashrafe0274/MyRamadan/releases/latest/download/MyRamadan.apk",
             Boolean.FALSE},
        };
        int[] serials={1,2,3,5,6,7,8,9};
        for(int i=0;i<apps.length;i+=2){
            LinearLayout r=row();
            r.setGravity(Gravity.TOP);
            r.setPadding(dp(9),0,dp(9),0);
            for(int j=0;j<2;j++){
                int index=i+j;
                if(index<apps.length){
                    Object[] app=apps[index];
                    r.addView(promoAppCard(serials[index],(Integer)app[0],
                        (String)app[1],(String)app[2],(String)app[3],
                        (String)app[4],(Boolean)app[5]));
                }else{
                    View empty=new View(this);
                    LinearLayout.LayoutParams ep=lpW(1f);
                    ep.setMargins(dp(5),dp(5),dp(5),dp(5));
                    empty.setLayoutParams(ep);
                    r.addView(empty);
                }
            }
            content.addView(r);
        }
    }
    void buildDev(LinearLayout content){
        LinearLayout c=card(); c.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView photo=new ImageView(this);
        photo.setLayoutParams(lp(dp(110),dp(110)));
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setImageResource(R.drawable.dev_photo);
        photo.setClipToOutline(true);
        photo.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View view,Outline outline){
                outline.setOval(0,0,view.getWidth(),view.getHeight());
            }
        });
        c.addView(photo);
        TextView designed=tv("DESIGNED & DEVELOPED BY",11,pal.gold,true);
        designed.setGravity(Gravity.CENTER); designed.setPadding(0,dp(14),0,0);
        c.addView(designed);
        TextView name=tv("Md. Mashrafe Fardoush",20,pal.text,true);
        name.setGravity(Gravity.CENTER); c.addView(name);
        TextView pill=tv("My Social Tracker  •  v"
            +UpdateChecker.currentVersion(this),12,Color.WHITE,true);
        pill.setBackground(roundBg(pal.accent,16,0));
        pill.setPadding(dp(14),dp(6),dp(14),dp(6));
        LinearLayout.LayoutParams pp=lp(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.setMargins(0,dp(10),0,dp(6)); pill.setLayoutParams(pp);
        c.addView(pill);
        content.addView(c);
        LinearLayout info=card();
        info.addView(settingRow("📱",t("Version","Version"),
            "v"+UpdateChecker.currentVersion(this),()->
                toast("v"+UpdateChecker.currentVersion(this))));
        int buildCode=0;
        try{ buildCode=(int)getPackageManager()
            .getPackageInfo(getPackageName(),0).getLongVersionCode();
        }catch(Exception ignored){}
        final int buildNo=buildCode;
        info.addView(settingRow("🔨","Developer Build",
            "v"+UpdateChecker.currentVersion(this)
            +" (versionCode "+buildNo+") • "
            +t("Backup: File Manager/Google Drive, রাত ৯টায় Auto",
               "Backup: File Manager/Google Drive, 9:00 pm auto"),()->
                toast("Developer Build v"
                    +UpdateChecker.currentVersion(this)
                    +" ("+buildNo+")")));
        info.addView(settingRow("🤖","Platform","Android",()->
            toast("Android "+Build.VERSION.RELEASE)));
        info.addView(settingRow("🐞",t("Bug Report","Bug Report"),
            "whyitworks.science@gmail.com",this::sendBugReport));
        info.addView(settingRow("⭐",t("সব Feature","All Features"),"",
            ()->{ screen=SCR_FEATURES; rebuild(); }));
        info.addView(settingRow("🔒","Privacy Policy","",
            ()->{ screen=SCR_PRIVACY; rebuild(); }));
        content.addView(info);
        addOtherAppsPromotion(content);
        TextView copy=tv("© 2026 Md. Mashrafe Fardoush",12,pal.muted,false);
        copy.setGravity(Gravity.CENTER); copy.setPadding(0,dp(8),0,0);
        content.addView(copy);
    }

    // ---------- REFRESH UI ----------
    /** Refresh one account (only!=null) or all auto accounts.
     *  Parallel + cancellable; NO result popup afterwards — the
     *  screen simply updates, with a short toast summary. */
    void refreshAllUi(Db.Account only){
        if(Fetcher.isRefreshing()){
            toast(t("Refresh চলছে…","Refresh already running…"));
            return;
        }
        List<Db.Account> targets=new ArrayList<>();
        if(only!=null) targets.add(only);
        else for(Db.Account a:accounts)
            if(a.autoFetch!=0&&Fetcher.attemptable(a.platform)
                    &&!Fetcher.handle(a.platform,a.username).isEmpty())
                targets.add(a);
        if(targets.isEmpty()){
            toast(only!=null
                ?t("এই Account-এ Auto Fetch হবে না — Username/Link দিন, "
                   +"অথবা Manual Count বসান।",
                   "Auto fetch not possible here — add a username/link "
                   +"or enter the count manually.")
                :t("Auto Fetch করার মতো Account নেই। Usernameসহ Account "
                   +"যোগ করুন (Telegram/YouTube সবচেয়ে ভালো কাজ করে)।",
                   "No auto-fetchable account. Add one with a username "
                   +"(Telegram/YouTube work best)."));
            return;
        }
        Fetcher.useXPublicApi=Prefs.sp(this)
            .getBoolean("x_public_api",true);
        LinearLayout box=col(); box.setPadding(dp(20),dp(10),dp(20),dp(6));
        ProgressBar pb=new ProgressBar(this,null,
            android.R.attr.progressBarStyleHorizontal);
        pb.setMax(targets.size()); pb.setProgress(0);
        pb.setProgressTintList(android.content.res.ColorStateList
            .valueOf(pal.accent));
        box.addView(pb);
        TextView status=tv(t("Count আনা হচ্ছে… ০/",
            "Fetching counts… 0/")
            +Prefs.num(this,String.valueOf(targets.size())),
            13,pal.muted,false);
        status.setPadding(0,dp(10),0,0); box.addView(status);
        final Fetcher.CancelToken token=new Fetcher.CancelToken();
        refreshToken=token;
        AlertDialog dialog=dlg()
            .setTitle(t("⟳ Refresh হচ্ছে","⟳ Refreshing"))
            .setView(box).setCancelable(false)
            .setNegativeButton(t("বাতিল","Cancel"),
                (d,w)->token.cancel())
            .create();
        dialog.show();
        new Thread(()->{
            Fetcher.RefreshOutcome o=Fetcher.refreshAccounts(
                this,targets,new Fetcher.Progress(){
                    public void onOne(String name,Fetcher.Result r){}
                    public void onProgress(int done,int total,String name){
                        ui.post(()->{
                            pb.setProgress(done);
                            status.setText(name+" • "
                                +Prefs.num(MainActivity.this,
                                    String.valueOf(done))+"/"
                                +Prefs.num(MainActivity.this,
                                    String.valueOf(total)));
                        });
                    }
                },token);
            Prefs.sp(this).edit()
                .putLong("last_bg_refresh",System.currentTimeMillis())
                .apply();
            ui.post(()->{
                try{ dialog.dismiss(); }catch(Exception ignored){}
                dataChanged(); rebuild();
                if(o.cancelled)
                    toast(t("Refresh বাতিল করা হয়েছে।",
                        "Refresh cancelled."));
                else if(o.failed==0)
                    toast(t("Refresh শেষ ✅ ","Refresh done ✅ ")
                        +Prefs.num(this,String.valueOf(o.ok))
                        +t("টি Account আপডেট হয়েছে।",
                           " accounts updated."));
                else
                    toast(t("Refresh শেষ: ","Refresh done: ")
                        +Prefs.num(this,String.valueOf(o.ok))
                        +t("টি হয়েছে, "," ok, ")
                        +Prefs.num(this,String.valueOf(o.failed))
                        +t("টি আনা যায়নি (শেষ Count-ই আছে)।",
                           " could not be fetched (last count kept)."));
                for(String al:o.alerts)
                    Prefs.notify(this,Prefs.CH_CHANGES,
                        7400+(int)(System.currentTimeMillis()%400),
                        t("Followers Alert ⚡","Followers alert ⚡"),al);
                if(!o.alerts.isEmpty()) toast(o.alerts.get(0));
            });
        },"manual-refresh").start();
    }

    // ---------- BACKUP ----------
    // Engine lives in BackupManager (shared with the daily 9:00 pm
    // alarm receiver): SAF folder (File Manager / Google Drive),
    // ONE backup file overwritten in place (two slots + checksums
    // inside it, previous good generation kept), read-back
    // verification, last time + success/failure recorded, never
    // a notification, no new timestamp file, nothing deleted.
    String buildBackupJson() throws Exception{
        return BackupManager.buildBackupJson(this);
    }
    String pendingBackupType="file";
    String backupFolderUri(){ return BackupManager.folderUri(this); }
    String backupFolderName(){ return BackupManager.folderName(this); }
    void pickBackupFolder(){ pickBackupFolder("file"); }
    /** Initial location for the folder picker so each option opens
     *  where its name says: Google Drive -> Drive root (or the
     *  Drive folder already granted), File Manager -> phone
     *  Documents (or the local folder already granted). Without
     *  EXTRA_INITIAL_URI both buttons opened the same last-used
     *  place (the v2.2 bug: Drive opened File Manager).
     *  Android limit: EXTRA_INITIAL_URI is a hint the system
     *  picker honours on stock DocumentsUI; a provider/OEM picker
     *  may still fall back to its default, and Drive's root
     *  document id ("root") is provider-defined, not a public
     *  API. A previously granted tree of the same kind is exact,
     *  so it wins whenever one exists. */
    Uri backupPickerInitialUri(String type){
        boolean drive="drive".equals(type);
        try{
            // exact: current folder, if it is of the requested kind
            String cur=backupFolderUri();
            if(!cur.isEmpty()){
                Uri u=Uri.parse(cur);
                String a=u.getAuthority()==null?"":u.getAuthority();
                boolean curDrive=a.contains("docs")||a.contains("drive");
                if(curDrive==drive) return u;
            }
            // exact: any earlier persisted grant of the same kind
            for(android.content.UriPermission perm:
                    getContentResolver().getPersistedUriPermissions()){
                Uri u=perm.getUri();
                String a=u.getAuthority()==null?"":u.getAuthority();
                boolean isDrive=a.contains("docs")||a.contains("drive");
                if(isDrive==drive&&DocumentsContract.isTreeUri(u))
                    return u;
            }
        }catch(Exception ignored){}
        try{
            return drive
                ?DocumentsContract.buildDocumentUri(
                    "com.google.android.apps.docs.storage","root")
                :DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents",
                    "primary:Documents");
        }catch(Exception e){ return null; }
    }
    boolean driveAppInstalled(){
        try{ getPackageManager()
            .getPackageInfo("com.google.android.apps.docs",0);
            return true;
        }catch(Exception e){ return false; }
    }
    void pickBackupFolder(String type){
        pendingBackupType=type;
        suppressAutoLockOnce=true;
        if("drive".equals(type)&&!driveAppInstalled())
            toast(t("ফোনে Google Drive App পাওয়া যায়নি — "
                    +"Drive App বসিয়ে Sign-in করে আবার চেষ্টা করুন।",
                "Google Drive app not found on this phone — "
                    +"install it, sign in, then try again."));
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            |Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            |Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        Uri initial=backupPickerInitialUri(type);
        if(initial!=null)
            i.putExtra(DocumentsContract.EXTRA_INITIAL_URI,initial);
        try{ startActivityForResult(i,101); }
        catch(Exception e){ toast(t("Folder বাছাই খোলা যায়নি",
            "Could not open folder picker")); }
    }
    /** Write latest data to the chosen folder. True on success. */
    boolean writeBackupToFolder(){
        if(!dbError.isEmpty()) return false;
        return BackupManager.writeBackup(this);
    }
    /** Manual Refresh button: re-back up latest data to the folder. */
    void refreshBackup(){
        if(backupFolderUri().isEmpty()){
            toast(t("আগে Backup Folder বাছুন — File Manager বা "
                    +"Google Drive",
                    "Choose a backup folder first — File Manager "
                    +"or Google Drive"));
            return;
        }
        if(!BackupManager.hasPermission(this)){
            toast(t("⚠️ Folder-এর Permission নেই — Change Folder "
                    +"দিয়ে আবার বেছে দিন।",
                    "⚠️ Folder permission is gone — choose it "
                    +"again with Change Folder."));
            rebuild(); return;
        }
        toast(t("Backup হচ্ছে…","Backing up…"));
        new Thread(()->{
            boolean ok=writeBackupToFolder();
            ui.post(()->{ rebuild();
                toast(ok?t("Backup হয়েছে ✅","Backup done ✅")
                    :t("Backup করা যায়নি — Folderটি আছে কিনা দেখুন, "
                        +"দরকারে Folder বদলান।",
                        "Backup failed — check the folder, "
                        +"or change it.")); });
        },"backup-refresh").start();
    }
    /** Data changed -> folder copy refreshed (in addition to the
     *  daily 9:00 pm Asia/Dhaka alarm, which needs no app open). */
    void autoBackupToFolder(){
        if(backupFolderUri().isEmpty()) return;
        new Thread(this::writeBackupToFolder,"backup-auto").start();
    }
    void restoreBackup(){
        if(backupFolderUri().isEmpty()){
            // no folder yet: let the user point at a backup file
            pickRestoreFile();
            return;
        }
        new Thread(()->{
            // The single backup file (active slot, else the other
            // slot); if missing/corrupt, the newest legacy
            // "-prev"/timestamp file or the app-private last-good
            // copy. Null only when nothing valid exists anywhere.
            String json=BackupManager.readBestBackupJson(this);
            if(json==null){
                ui.post(()->{
                    toast(t("এই Folder-এ Backup পাওয়া যায়নি — "
                        +"File বেছে Restore করুন।",
                        "No backup in this folder — pick a file."));
                    pickRestoreFile();
                });
                return;
            }
            ui.post(()->doImport(json));
        },"backup-restore").start();
    }
    void pickRestoreFile(){
        suppressAutoLockOnce=true;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try{ startActivityForResult(i,102); }
        catch(Exception e){ toast(t("File বাছাই খোলা যায়নি",
            "Could not open file picker")); }
    }
    void doImport(String json){
        // Validate EVERYTHING first; only then replace atomically.
        // A bad file can never wipe current data.
        final List<Db.Account> accs=new ArrayList<>();
        final List<List<Db.Entry>> allEs=new ArrayList<>();
        final JSONObject root;
        try{
            // checksum guard; unwraps the single-file two-slot
            // container and still accepts legacy plain /
            // "-prev" / timestamp backup files
            root=BackupManager.validate(json);
            JSONArray arr=root.optJSONArray("accounts");
            if(arr==null) throw new Exception("no accounts");
            java.util.Set<String> seen=new java.util.HashSet<>();
            for(int i=0;i<arr.length();i++){
                JSONObject o=arr.optJSONObject(i);
                if(o==null) throw new Exception("bad account "+i);
                Db.Account a=new Db.Account();
                a.platform=o.optString("platform","Other");
                boolean known=false;
                for(String p:Db.PLATFORMS) if(p.equals(a.platform)) known=true;
                if(!known) a.platform="Other";
                a.name=o.optString("name","").trim();
                a.username=o.optString("username","").trim();
                if(a.name.isEmpty()&&a.username.isEmpty())
                    throw new Exception("empty account");
                if(a.name.isEmpty()) a.name=a.username;
                a.category=Db.BUSINESS.equals(o.optString("category",""))
                    ?Db.BUSINESS:Db.PERSONAL;
                a.goal=Math.max(0,o.optLong("goal",0));
                a.autoFetch=o.optInt("autoFetch",1)==0?0:1;
                a.lastUpdated=Math.max(0,o.optLong("lastUpdated",0));
                a.lastSource=o.optString("lastSource","");
                a.imageUrl=o.optString("imageUrl","");
                if(!a.imageUrl.startsWith("http")) a.imageUrl="";
                a.watchlist=o.optInt("watchlist",0)==0?0:1;
                a.valuePer1000=Math.max(0,o.optDouble("valuePer1000",0));
                a.created=Math.max(0,o.optLong("created",0));
                String key=a.platform+"|"+Fetcher.handle(a.platform,
                    a.username).toLowerCase(Locale.US);
                if(!Fetcher.handle(a.platform,a.username).isEmpty()
                        &&!seen.add(key)) continue; // skip duplicates
                List<Db.Entry> es=new ArrayList<>();
                JSONArray esArr=o.optJSONArray("entries");
                if(esArr!=null) for(int j=0;j<esArr.length();j++){
                    JSONObject eo=esArr.optJSONObject(j);
                    if(eo==null) continue;
                    String date=eo.optString("date","");
                    long count=eo.optLong("count",-1);
                    if(!Db.validDate(date)||count<0) continue;
                    Db.Entry e=new Db.Entry();
                    e.date=date; e.count=count;
                    e.source="auto".equals(eo.optString("source",""))
                        ?"auto":"manual";
                    es.add(e);
                }
                accs.add(a); allEs.add(es);
            }
        }catch(Exception e){
            toast(t("এটি My Social Tracker-এর ঠিক Backup File নয় — "
                +"বর্তমান Data অপরিবর্তিত আছে।",
                "Not a valid My Social Tracker backup — "
                +"your current data is unchanged."));
            return;
        }
        long exportedAt=root.optLong("exportedAt",0);
        confirm(t("Backup Restore করবেন?","Restore backup?"),
            t("বর্তমান সব Account ও History বদলে Backup-এর Data আসবে (",
              "Current accounts & history will be replaced (")
            +Prefs.num(this,String.valueOf(accs.size()))
            +t("টি Account"," accounts")
            +(exportedAt>0?", "+Prefs.timeLabel(this,exportedAt):"")
            +t(")। Restore-এর আগের Data App-এর ভেতরে সুরক্ষিত থাকবে।",
               "). Your pre-restore data is kept safely in the app."),
            ()->{
                try{
                    // safety snapshot of current data before replacing
                    try{
                        File snap=new File(getFilesDir(),
                            "pre-restore-backup.json");
                        try(FileOutputStream out=new FileOutputStream(snap)){
                            out.write(buildBackupJson()
                                .getBytes(StandardCharsets.UTF_8));
                        }
                    }catch(Exception ignored){}
                    Db.get(this).replaceAll(accs,allEs);
                    if(root.has("profileName")) Prefs.sp(this).edit()
                        .putString("profile_name",
                            root.optString("profileName",""))
                        .putString("profile_bio",
                            root.optString("profileBio","")).apply();
                    // do NOT auto-backup over the folder copy right
                    // after restore (it would destroy the newer backup)
                    suppressAutoBackupOnce=true;
                    dataChanged(); navReplaceOnce=true;
                    screen=SCR_MAIN; tab=TAB_HOME; rebuild();
                    toast(t("Backup Restore হয়েছে ✅",
                        "Backup restored ✅"));
                }catch(Exception e){
                    toast(t("Restore করা যায়নি — বর্তমান Data ঠিক আছে।",
                        "Restore failed — your current data is intact."));
                }
            });
    }

    // ---------- UPDATE POPUP ----------
    boolean updatePopupShowing=false;
    /** Bottom popup: version + numbered (serial) Bangla changelog
     *  + Update/Later. Shown once at a time; Later (or Back /
     *  outside tap / swipe down) dismisses for THIS version only —
     *  it will not nag again on resume, but Settings → Check for
     *  updates can reopen it. Without Later it resumes on return. */
    void showUpdatePopup(){
        if(updatePopupShowing) return; // never stack duplicates
        if(splashShowing){ runAfterSplash(this::showUpdatePopup); return; }
        String ver=UpdateChecker.pendingVersion(this);
        if(ver.isEmpty()||isFinishing()||screen==SCR_LOCK) return;
        updatePopupShowing=true;
        LinearLayout box=col();
        box.setBackground(roundBg(pal.surface,22,pal.gold));
        box.setPadding(dp(20),dp(18),dp(20),dp(16));
        box.addView(tv("⬆️ My Social Tracker v"+ver,18,pal.text,true));
        box.addView(tv(t("নতুন Version পাওয়া গেছে! বর্তমান Version v",
                "A new version is available! Current version v")
            +UpdateChecker.currentVersion(this),12,pal.muted,false));
        box.addView(spacer(12));
        box.addView(tv("What Is New In This Version",15,pal.gold,true));
        LinearLayout itemsBox=col();
        List<String> items=UpdateChecker.changelogItems(this);
        if(items.isEmpty())
            itemsBox.addView(tv(t("১. নতুন উন্নতি ও Bug Fix",
                "1. Improvements and bug fixes"),13,pal.text,false));
        else for(int i=0;i<items.size();i++){
            String item=items.get(i);
            // numbered list even if the stored line lost its number
            if(!item.matches("^\\d+[.)].*")
                    &&!item.matches("^[০-৯]+[.)].*"))
                item=(bn?Prefs.num(this,String.valueOf(i+1))
                        :String.valueOf(i+1))+". "+item;
            TextView v=tv(item,13,pal.text,false);
            v.setPadding(0,dp(3),0,dp(3)); itemsBox.addView(v);
        }
        ScrollView sv=new ScrollView(this);
        sv.addView(itemsBox);
        sv.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT,
            dp(220)));
        box.addView(sv);
        final AlertDialog[] holder=new AlertDialog[1];
        LinearLayout acts=row(); acts.setPadding(0,dp(14),0,0);
        Button later=ghostBtn(t("পরে","Later"));
        later.setOnClickListener(v->{
            Prefs.sp(this).edit()
                .putString("dismissed_version",ver).apply();
            if(holder[0]!=null) holder[0].dismiss();
        });
        // swipe down on the popup = Later
        final float[] downY={-1};
        box.setOnTouchListener((v,ev)->{
            if(ev.getAction()==android.view.MotionEvent.ACTION_DOWN)
                downY[0]=ev.getRawY();
            else if(ev.getAction()
                    ==android.view.MotionEvent.ACTION_UP
                    &&downY[0]>=0&&ev.getRawY()-downY[0]>dp(90)){
                later.performClick(); return true;
            }
            return false;
        });
        acts.addView(later,lpW(1f));
        View gap=new View(this); gap.setLayoutParams(lp(dp(10),1));
        acts.addView(gap);
        Button update=primaryBtn(t("⬆️ Update করুন","⬆️ Update"));
        update.setOnClickListener(v->{
            if(holder[0]!=null) holder[0].dismiss();
            downloadUpdate();
        });
        acts.addView(update,lpW(1f));
        box.addView(acts);
        AlertDialog dialog=dlg().setView(box).create();
        holder[0]=dialog;
        dialog.setOnDismissListener(d->updatePopupShowing=false);
        // Back / outside tap behaves exactly like Later, so the
        // popup does not silently reappear on the next resume.
        dialog.setOnCancelListener(d->{
            Prefs.sp(this).edit()
                .putString("dismissed_version",ver).apply();
        });
        dialog.show();
        // anchor to the bottom of the screen, full width
        if(dialog.getWindow()!=null){
            android.view.Window w=dialog.getWindow();
            w.setBackgroundDrawable(new android.graphics.drawable
                .ColorDrawable(Color.TRANSPARENT));
            android.view.WindowManager.LayoutParams lp=w.getAttributes();
            lp.gravity=Gravity.BOTTOM;
            lp.width=ViewGroup.LayoutParams.MATCH_PARENT;
            lp.y=dp(10);
            w.setAttributes(lp);
        }
    }
    void downloadUpdate(){
        LinearLayout box=col(); box.setPadding(dp(20),dp(10),dp(20),dp(6));
        ProgressBar pb=new ProgressBar(this,null,
            android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgressTintList(android.content.res.ColorStateList
            .valueOf(pal.accent));
        box.addView(pb);
        TextView status=tv(t("Download হচ্ছে… ০%","Downloading… 0%"),
            13,pal.muted,false);
        status.setPadding(0,dp(10),0,0); box.addView(status);
        AlertDialog dialog=dlg()
            .setTitle(t("⬆️ Update Download","⬆️ Downloading update"))
            .setView(box).setCancelable(false)
            .setNegativeButton(t("বাতিল","Cancel"),
                (d,w)->UpdateChecker.cancelDownload())
            .create();
        dialog.show();
        UpdateChecker.download(this,new UpdateChecker.DownloadCb(){
            public void onProgress(int pct){
                ui.post(()->{ pb.setProgress(pct);
                    status.setText(t("Download হচ্ছে… ","Downloading… ")
                        +Prefs.num(MainActivity.this,String.valueOf(pct))+"%"); });
            }
            public void onDone(File apk,String error){
                ui.post(()->{
                    dialog.dismiss();
                    if(error!=null){
                        toast(error);
                        // Cancel/failure returns to the update
                        // popup (retry or Later) instead of
                        // stranding the user; a partial download
                        // is kept and resumed on the next try.
                        if(!UpdateChecker.pendingVersion(
                                MainActivity.this).isEmpty())
                            ui.postDelayed(
                                MainActivity.this::showUpdatePopup,400);
                        return;
                    }
                    boolean launched=UpdateChecker.install(
                        MainActivity.this,apk);
                    if(!launched) toast(t(
                        "Install-এর অনুমতি দিন, তারপর আবার Update চাপুন।",
                        "Allow install permission, then tap Update again."));
                });
            }
        });
    }

    // ---------- ACTIVITY RESULT ----------
    @Override protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(res!=RESULT_OK||data==null||data.getData()==null) return;
        Uri uri=data.getData();
        if(req==101){ // backup folder chosen -> back up right away
            try{
                getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                    |Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            }catch(Exception ignored){}
            // Label by the provider actually picked (Drive vs local),
            // not just which button opened the picker.
            String auth=uri.getAuthority()==null?"":uri.getAuthority();
            String actualType=(auth.contains("docs")
                    ||auth.contains("drive"))?"drive":"file";
            Prefs.sp(this).edit()
                .putString("backup_folder_uri",uri.toString())
                .putString("backup_location_type",actualType)
                .apply();
            Prefs.scheduleBackup(this); // daily 9:00 pm Asia/Dhaka
            final boolean mismatch=
                !pendingBackupType.equals(actualType);
            new Thread(()->{
                boolean ok=writeBackupToFolder();
                ui.post(()->{ rebuild();
                    String msg=ok?t("Folder বাছাই হয়েছে, Backup-ও হয়েছে ✅",
                               "Folder chosen and backed up ✅")
                            :t("Folder বাছাই হয়েছে — Refresh Backup চাপুন।",
                               "Folder chosen — tap Refresh Backup.");
                    if(mismatch) msg+=t(
                        " (খেয়াল করুন: বাছাই করা Folderটি "
                        +("drive".equals(actualType)
                            ?"Google Drive-এর":"File Manager-এর")
                        +" — উপরে সেভাবেই দেখানো হচ্ছে।)",
                        " (Note: the folder picked is in "
                        +("drive".equals(actualType)
                            ?"Google Drive":"File Manager")
                        +" — shown that way above.)");
                    toast(msg); });
            },"backup-folder").start();
        }else if(req==102){ // restore from a picked file
            new Thread(()->{
                try{
                    String json=readAll(uri);
                    ui.post(()->doImport(json));
                }catch(Exception e){
                    ui.post(()->toast(t("File পড়া যায়নি",
                        "Could not read file")));
                }
            }).start();
        }else if(req==103){ // profile photo from Gallery (staged)
            new Thread(()->{
                try{
                    // bounds first: never decode a full-size photo
                    BitmapFactory.Options bounds=
                        new BitmapFactory.Options();
                    bounds.inJustDecodeBounds=true;
                    try(InputStream in=getContentResolver()
                            .openInputStream(uri)){
                        BitmapFactory.decodeStream(in,null,bounds);
                    }
                    if(bounds.outWidth<=0) throw new Exception("bad image");
                    int sample=1;
                    while(Math.max(bounds.outWidth,bounds.outHeight)
                            /sample>1024) sample*=2;
                    BitmapFactory.Options o=new BitmapFactory.Options();
                    o.inSampleSize=sample;
                    Bitmap bm;
                    try(InputStream in=getContentResolver()
                            .openInputStream(uri)){
                        bm=BitmapFactory.decodeStream(in,null,o);
                    }
                    if(bm==null) throw new Exception("bad image");
                    // honour EXIF rotation
                    try(InputStream in=getContentResolver()
                            .openInputStream(uri)){
                        android.media.ExifInterface ex=
                            new android.media.ExifInterface(in);
                        int ori=ex.getAttributeInt(
                            android.media.ExifInterface.TAG_ORIENTATION,
                            android.media.ExifInterface.ORIENTATION_NORMAL);
                        int deg=ori==android.media.ExifInterface
                                .ORIENTATION_ROTATE_90?90
                            :ori==android.media.ExifInterface
                                .ORIENTATION_ROTATE_180?180
                            :ori==android.media.ExifInterface
                                .ORIENTATION_ROTATE_270?270:0;
                        if(deg!=0){
                            android.graphics.Matrix m=
                                new android.graphics.Matrix();
                            m.postRotate(deg);
                            bm=Bitmap.createBitmap(bm,0,0,
                                bm.getWidth(),bm.getHeight(),m,true);
                        }
                    }catch(Exception ignored){}
                    int max=512;
                    float scale=Math.min(1f,
                        (float)max/Math.max(bm.getWidth(),bm.getHeight()));
                    Bitmap small=Bitmap.createScaledBitmap(bm,
                        Math.max(1,(int)(bm.getWidth()*scale)),
                        Math.max(1,(int)(bm.getHeight()*scale)),true);
                    ui.post(()->{
                        // staged only — written on the one Save tap
                        profileDraftPhoto=small;
                        profileDraftRemovePhoto=false;
                        if(screen==SCR_PROFILE_EDIT) rebuild();
                        toast(t("ছবি বাছাই হয়েছে — Save চাপলেই বসবে ✅",
                            "Photo chosen — tap Save to apply ✅"));
                    });
                }catch(Exception e){
                    ui.post(()->toast(t("ছবি বসানো যায়নি",
                        "Could not set photo")));
                }
            }).start();
        }
    }
    String readAll(Uri uri) throws Exception{
        try(InputStream in=getContentResolver().openInputStream(uri);
            ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null) throw new Exception("no stream");
            byte[] buf=new byte[8192]; int n;
            while((n=in.read(buf))!=-1){
                out.write(buf,0,n);
                if(out.size()>20_000_000)
                    throw new Exception("file too large");
            }
            return out.toString("UTF-8");
        }
    }

    // ---------- WELCOME SPLASH (every app open) ----------
    // Logo + app name + Welcome text + progress line filling over
    // 4.5 seconds, tap to skip, then a fade/scale transition into
    // the existing flow underneath (Welcome Intro on first install,
    // Password Lock if set, otherwise Home) — splash never bypasses
    // the lock. Shown once per activity creation (cold open), not
    // on resume/rotation (configChanges are handled in place).
    View splashOverlay=null;
    boolean splashShowing=false,splashFinishing=false;
    android.animation.ValueAnimator splashAnim=null;
    Runnable afterSplashAction=null;
    void runAfterSplash(Runnable r){
        if(!splashShowing){ r.run(); return; }
        Runnable prev=afterSplashAction;
        afterSplashAction=()->{ if(prev!=null) prev.run(); r.run(); };
    }
    void showSplash(){
        if(splashShowing||root==null) return;
        loadPal();
        splashShowing=true; splashFinishing=false;
        LinearLayout ov=col();
        ov.setGravity(Gravity.CENTER);
        GradientDrawable bg=new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{pal.surface,pal.bg,pal.bg});
        ov.setBackground(bg);
        ov.setPadding(dp(32),dp(32),dp(32),dp(32));
        ov.setClickable(true); ov.setFocusable(true);
        ov.setContentDescription(t(
            "স্বাগতম — এগিয়ে যেতে tap করুন",
            "Welcome — tap to continue"));
        Views.Logo logo=new Views.Logo(this,"Other");
        LinearLayout.LayoutParams llp=lp(dp(108),dp(108));
        llp.gravity=Gravity.CENTER_HORIZONTAL;
        logo.setLayoutParams(llp); ov.addView(logo);
        TextView name=tv("My Social Tracker",29,pal.text,true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0,dp(20),0,dp(4)); ov.addView(name);
        TextView welcome=tv(t("👋 স্বাগতম — Welcome","👋 Welcome"),
            19,pal.gold,true);
        welcome.setGravity(Gravity.CENTER); ov.addView(welcome);
        TextView tag=tv(t("সব Social Media Followers এক জায়গায়",
            "All your social followers in one place"),
            14,pal.muted,false);
        tag.setGravity(Gravity.CENTER);
        tag.setPadding(0,dp(6),0,dp(30)); ov.addView(tag);
        FrameLayout track=new FrameLayout(this);
        track.setBackground(roundBg(pal.surface2,3,pal.border));
        LinearLayout.LayoutParams tlp=lp(dp(220),dp(6));
        tlp.gravity=Gravity.CENTER_HORIZONTAL;
        track.setLayoutParams(tlp);
        View fill=new View(this);
        GradientDrawable fg=new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{pal.accent,pal.gold});
        fg.setCornerRadius(dp(3));
        fill.setBackground(fg);
        fill.setLayoutParams(new FrameLayout.LayoutParams(
            dp(220),ViewGroup.LayoutParams.MATCH_PARENT));
        fill.setPivotX(0f); fill.setScaleX(0f);
        track.addView(fill); ov.addView(track);
        TextView skip=tv(t("চাপ দিলে এড়িয়ে যাবেন • Tap to skip",
            "Tap to skip"),12,pal.muted,false);
        skip.setGravity(Gravity.CENTER);
        skip.setPadding(0,dp(16),0,0); ov.addView(skip);
        LinearLayout bottom=col();
        LinearLayout.LayoutParams bp=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin=dp(72); bottom.setLayoutParams(bp);
        TextView ver=tv("Version "+UpdateChecker.currentVersion(this),
            12,pal.muted,false);
        ver.setGravity(Gravity.CENTER); bottom.addView(ver);
        TextView dev=tv("Md. Mashrafe Fardoush",13,pal.muted,true);
        dev.setGravity(Gravity.CENTER);
        dev.setPadding(0,dp(4),0,0); bottom.addView(dev);
        ov.addView(bottom);
        ov.setOnClickListener(v->finishSplash());
        splashOverlay=ov;
        root.addView(ov,new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        // staggered fade-and-rise entrance
        logo.setAlpha(0f); logo.setScaleX(0.8f); logo.setScaleY(0.8f);
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(650).start();
        View[] rise={name,welcome,tag,track,skip,bottom};
        for(int i=0;i<rise.length;i++){
            rise[i].setAlpha(0f);
            rise[i].setTranslationY(dp(16));
            rise[i].animate().alpha(1f).translationY(0f)
                .setStartDelay(140L+i*110L).setDuration(520)
                .setInterpolator(
                    new android.view.animation.DecelerateInterpolator())
                .start();
        }
        // Progress line fills over 4.5s, started on the first drawn
        // frame so startup time never eats into it; its end (or a
        // tap) transitions into the app.
        ov.post(()->{
            if(!splashShowing||splashFinishing) return;
            splashAnim=android.animation.ValueAnimator.ofFloat(0f,1f);
            splashAnim.setDuration(4500);
            splashAnim.setInterpolator(
                new android.view.animation.LinearInterpolator());
            splashAnim.addUpdateListener(a->
                fill.setScaleX((Float)a.getAnimatedValue()));
            splashAnim.addListener(
                new android.animation.AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(
                        android.animation.Animator a){
                    fill.setScaleX(1f); // fully full first
                    finishSplash();
                }
            });
            splashAnim.start();
        });
    }
    void finishSplash(){
        if(!splashShowing||splashFinishing) return;
        splashFinishing=true;
        if(splashAnim!=null){
            splashAnim.removeAllListeners();
            splashAnim.cancel(); splashAnim=null;
        }
        final View ov=splashOverlay;
        if(ov==null||isFinishing()){
            splashShowing=false; splashOverlay=null;
            Runnable r=afterSplashAction; afterSplashAction=null;
            if(r!=null&&!isFinishing()) r.run();
            return;
        }
        // beautiful transition: splash gently grows and fades away,
        // revealing the lock / welcome intro / app underneath
        ov.animate().alpha(0f).scaleX(1.05f).scaleY(1.05f)
            .setDuration(380)
            .setInterpolator(
                new android.view.animation.DecelerateInterpolator())
            .withEndAction(()->{
                if(ov.getParent()!=null)
                    ((ViewGroup)ov.getParent()).removeView(ov);
                if(splashOverlay==ov) splashOverlay=null;
                splashShowing=false; splashFinishing=false;
                Runnable r=afterSplashAction; afterSplashAction=null;
                if(r!=null&&!isFinishing()) r.run();
            }).start();
    }

    // ---------- WELCOME INTRO (first install) ----------
    static final int SCR_WELCOME=6;
    int welcomePage=0;
    void buildWelcome(LinearLayout content){
        String[][] pages={
            {"📈",
             t("My Social Tracker-এ স্বাগতম!",
               "Welcome to My Social Tracker!"),
             t("Telegram, X, YouTube, Facebook, Instagram, TikTok — আপনার "
               +"সব Channel ও Account-এর Followers এক জায়গায় দেখুন। "
               +"Personal ও Business আলাদা মোট, Grand Total, আজকের "
               +"বাড়া-কমা সব এক নজরে।",
               "Telegram, X, YouTube, Facebook, Instagram, TikTok — see "
               +"followers of all your channels and accounts in one place. "
               +"Personal and Business totals, grand total, and today's "
               +"change at a glance.")},
            {"⟳",
             t("Count নিজে নিজেই আসবে",
               "Counts update themselves"),
             t("Channel-এর Link Paste করলেই আসল নাম, ছবি, Platform, Username ও Count নিজে "
               +"নিজে বসে যাবে। Telegram ও YouTube-এর Public Count Login বা API Key ছাড়াই "
               +"Auto আসবে। বাকি Platform-এ Auto চেষ্টা হবে, না হলে হাতে "
               +"বসাতে পারবেন — কোনো ভুয়া সংখ্যা দেখানো হবে না। "
               +"Background-এ নির্দিষ্ট সময় পরপর Check হবে, Count বদলালে "
               +"Notification পাবেন।",
               "Paste a channel link and platform, username and name "
               +"fill in automatically. Telegram and YouTube public counts fetch automatically — "
               +"no login or API key. Other platforms are tried honestly "
               +"with manual fallback; no fake numbers. Background checks "
               +"run on your schedule and notify you when counts change.")},
            {"🎯",
             t("Graph, Goal ও Milestone",
               "Graphs, goals & milestones"),
             t("প্রতিটি Account-এর Growth Graph, Goal Progress, পরের "
               +"Milestone আর Goal পূরণের আনুমানিক সময়। আজকের সেরা "
               +"Growth ও বড় বাড়া-কমার Alert-ও পাবেন।",
               "Growth graph per account, goal progress, next milestone "
               +"and estimated time to goal. Plus best-grower and "
               +"big-change alerts.")},
            {"🔒",
             t("আপনার Data, আপনার ফোনেই",
               "Your data stays on your phone"),
             t("সব হিসাব Offline, ফোনের ভেতরেই থাকে। JSON Backup নিয়ে "
               +"যেকোনো জায়গায় রাখুন, দরকারে ফিরিয়ে আনুন। বাংলা/English, "
               +"Dark/Mid/Light Theme আর Home Widget-ও আছে।",
               "Everything is offline on your phone. Take a JSON backup "
               +"anywhere and restore when needed. Bangla/English, "
               +"Dark/Mid/Light themes and a home widget included.")},
        };
        int page=Math.max(0,Math.min(pages.length-1,welcomePage));
        LinearLayout c=card(); c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(22),dp(26),dp(22),dp(20));
        if(page==0){
            Views.Logo lg=new Views.Logo(this,"Other");
            lg.setLayoutParams(lp(dp(84),dp(84))); c.addView(lg);
        }else if(page==1){
            LinearLayout grid=col();
            for(int rI=0;rI<2;rI++){
                LinearLayout gr=row(); gr.setGravity(Gravity.CENTER);
                for(int cI=0;cI<3;cI++){
                    String p=Db.PLATFORMS[rI*3+cI];
                    LinearLayout cell=col(); cell.setGravity(Gravity.CENTER);
                    cell.setPadding(dp(8),dp(6),dp(8),dp(6));
                    Views.Logo lg=new Views.Logo(this,p);
                    lg.setLayoutParams(lp(dp(46),dp(46))); cell.addView(lg);
                    TextView lb=tv(p,11,pal.muted,false);
                    lb.setGravity(Gravity.CENTER); cell.addView(lb);
                    gr.addView(cell);
                }
                grid.addView(gr);
            }
            c.addView(grid);
        }else{
            TextView icon=tv(pages[page][0],56,pal.gold,false);
            icon.setGravity(Gravity.CENTER); c.addView(icon);
        }
        TextView title=tv(pages[page][1],21,pal.text,true);
        title.setGravity(Gravity.CENTER); title.setPadding(0,dp(16),0,dp(8));
        c.addView(title);
        TextView body=tv(pages[page][2],14,pal.muted,false);
        body.setGravity(Gravity.CENTER); wrapText(body); c.addView(body);
        content.addView(c);
        if(page==pages.length-1){
            // Feature list in the intro too — one list, all free.
            TextView cmpTitle=tv(t(
                "সব Feature — সবই Free ✅",
                "All features — everything is free ✅"),
                15,pal.gold,true);
            cmpTitle.setGravity(Gravity.CENTER); wrapText(cmpTitle);
            cmpTitle.setPadding(dp(14),dp(10),dp(14),0);
            content.addView(cmpTitle);
            content.addView(featureCompareSummary());
            TextView cmpNote=tv(t(
                "বিস্তারিত তালিকা: Profile → সব Feature",
                "Full list: Profile → All Features"),
                12,pal.muted,false);
            cmpNote.setGravity(Gravity.CENTER); wrapText(cmpNote);
            cmpNote.setPadding(dp(14),0,dp(14),dp(4));
            content.addView(cmpNote);
        }

        // dots
        LinearLayout dots=row(); dots.setGravity(Gravity.CENTER);
        dots.setPadding(0,dp(14),0,dp(6));
        for(int i=0;i<pages.length;i++){
            TextView dot=tv("●",i==page?14:10,
                i==page?pal.gold:pal.muted,false);
            dot.setPadding(dp(4),0,dp(4),0);
            final int idx=i;
            dot.setClickable(true);
            dot.setOnClickListener(v->{ if(idx<welcomePage)
                    navBackOnce=true; welcomePage=idx; rebuild(); });
            dots.addView(dot);
        }
        content.addView(dots);

        LinearLayout acts=row(); acts.setPadding(dp(14),dp(8),dp(14),0);
        if(page<pages.length-1){
            Button skip=ghostBtn(t("Skip","Skip"));
            skip.setOnClickListener(v->finishWelcome(false));
            acts.addView(skip,lpW(1f));
            View g=new View(this); g.setLayoutParams(lp(dp(10),1)); acts.addView(g);
            Button next=primaryBtn(t("পরের →","Next →"));
            next.setOnClickListener(v->{ welcomePage=page+1; rebuild(); });
            acts.addView(next,lpW(1f));
        }else{
            Button start=primaryBtn(t("➕ প্রথম Account যোগ করুন",
                "➕ Add my first account"));
            start.setOnClickListener(v->finishWelcome(true));
            acts.addView(start,lpW(1f));
        }
        content.addView(acts);
        if(page==pages.length-1){
            TextView later=tv(t("পরে যোগ করব — Home-এ যান",
                "I'll add later — go to Home"),13,pal.muted,false);
            later.setGravity(Gravity.CENTER); later.setPadding(0,dp(14),0,0);
            later.setClickable(true);
            later.setOnClickListener(v->finishWelcome(false));
            content.addView(later);
        }
        // swipe left/right
        content.setOnTouchListener(new View.OnTouchListener(){
            float downX=0;
            public boolean onTouch(View v,android.view.MotionEvent ev){
                if(ev.getAction()==android.view.MotionEvent.ACTION_DOWN)
                    downX=ev.getX();
                else if(ev.getAction()==android.view.MotionEvent.ACTION_UP){
                    float dx=ev.getX()-downX;
                    if(dx<-dp(60)&&welcomePage<pages.length-1){
                        welcomePage++; rebuild(); return true;
                    }
                    if(dx>dp(60)&&welcomePage>0){
                        navBackOnce=true;
                        welcomePage--; rebuild(); return true;
                    }
                }
                return false;
            }
        });
    }
    void finishWelcome(boolean addAccount){
        Prefs.sp(this).edit().putBoolean("welcome_seen",true).apply();
        welcomePage=0;
        // Intro finished: Back must not walk back through it.
        for(int i=navStack.size()-1;i>=0;i--)
            if(navStack.get(i).screen==SCR_WELCOME)
                navStack.remove(i);
        navReplaceOnce=true;
        if(welcomeFirstInstall&&!lockIsSet()){
            // first install: offer password lock or "No lock"
            welcomeFirstInstall=false;
            pendingWelcomeAdd=addAccount;
            lockSetupMode=0; screen=SCR_LOCK_SETUP; rebuild();
            return;
        }
        welcomeFirstInstall=false;
        if(addAccount){
            editingId=-1; formPlatform="Telegram";
            formCategory=Db.PERSONAL; clearFormDraft(); screen=SCR_FORM;
        }else screen=SCR_MAIN;
        tab=TAB_HOME; rebuild();
    }
}
