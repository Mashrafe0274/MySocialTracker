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
 * My Social Tracker v1.2 — manual + public auto-fetch follower tracking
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
    String platformTab="All", catFilter="All", searchQuery="";
    int sortMode=0; // 0 followers,1 name,2 today change
    long detailId=-1, editingId=-1;
    List<Db.Account> accounts=new ArrayList<>();
    Map<Long,List<Db.Entry>> entriesMap=new HashMap<>();
    FrameLayout root;
    LinearLayout accountsListBox;
    final Handler ui=new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        loadPal();
        if(!Prefs.sp(this).getBoolean("welcome_seen",false)){
            screen=6; // SCR_WELCOME (declared below)
            welcomeFirstInstall=true;
        }else if(lockIsSet()){
            screen=8; // SCR_LOCK — existing installs: only if user set it
        }
        Prefs.ensureChannels(this);
        Prefs.scheduleAll(this);
        if(Build.VERSION.SDK_INT>=33&&!Prefs.canNotify(this)
                &&!Prefs.sp(this).getBoolean("notif_asked",false)){
            Prefs.sp(this).edit().putBoolean("notif_asked",true).apply();
            requestPermissions(new String[]{
                android.Manifest.permission.POST_NOTIFICATIONS},501);
        }
        rebuild();
        handleIntent(getIntent());
        repairAccountsOnce();
        // Pending update popup (once per version per dismissal).
        String pending=UpdateChecker.pendingVersion(this);
        if(screen!=8&&screen!=6&&!pending.isEmpty()&&!pending.equals(
                Prefs.sp(this).getString("dismissed_version","")))
            ui.postDelayed(()->showUpdatePopup(),800);
        else if(Prefs.autoUpdate(this)){
            long last=Prefs.sp(this).getLong("last_update_check",0);
            if(System.currentTimeMillis()-last>15*60000L)
                UpdateChecker.check(this,false,(status,msg)->{
                    if("update".equals(status)) ui.post(this::showUpdatePopup);
                });
        }
    }
    @Override protected void onNewIntent(Intent i){
        super.onNewIntent(i); setIntent(i); rebuild(); handleIntent(i);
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
                    >lockTimeoutMinutes()*60000L)
            screen=SCR_LOCK;
        if(root!=null) rebuild();
    }
    static boolean repairDone=false;
    /** Once per app open: accounts saved with a guessed name or no
     *  picture (or no count yet) are repaired from the real public
     *  page in the background — exact name, picture and count. */
    void repairAccountsOnce(){
        if(repairDone) return; repairDone=true;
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
        if(screen==SCR_LOCK) super.onBackPressed(); // exit, stay locked
        else if(screen==SCR_LOCK_SETUP&&lockSetupMode==0)
            afterLockSetupDone(); // back = No lock
        else if(screen==SCR_LOCK_SETUP||screen==SCR_PROFILE_EDIT){
            tab=TAB_PROFILE; screen=SCR_MAIN; rebuild();
        }
        else if(screen!=SCR_MAIN){ screen=SCR_MAIN; rebuild(); }
        else if(tab!=TAB_HOME){ tab=TAB_HOME; rebuild(); }
        else super.onBackPressed();
    }

    void loadData(){
        accounts=Db.get(this).accounts();
        entriesMap=new HashMap<>();
        for(Db.Account a:accounts) entriesMap.put(a.id,Db.get(this).entries(a.id));
    }
    List<Db.Entry> es(Db.Account a){
        List<Db.Entry> l=entriesMap.get(a.id);
        return l==null?Collections.emptyList():l;
    }
    void dataChanged(){
        SocialWidget.updateAll(this);
        autoBackupToFolder(); // simple: chosen folder stays up to date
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
        root=new FrameLayout(this);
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
        shell.addView(scroll,new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,0,1f));
        if(!bare) shell.addView(bottomNav());
        root.addView(shell);
        setContentView(root);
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
        refresh.setPadding(dp(10),dp(4),dp(10),dp(4)); refresh.setClickable(true);
        refresh.setContentDescription(t("এখন Refresh","Refresh now"));
        refresh.setOnClickListener(v->refreshAllUi(null));
        h.addView(refresh);
        TextView search=tv("🔍",19,pal.text,false);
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
        long s=0; for(Db.Account a:list) s+=Db.current(es(a)); return s;
    }
    /** Sum of known changes; MIN_VALUE if none known. kind:0 today,1 week,2 month */
    long changeSum(List<Db.Account> list,int kind){
        long s=0; boolean any=false;
        for(Db.Account a:list){
            long v=kind==0?Db.todayChange(es(a))
                :Db.changeDays(es(a),kind==1?7:30);
            if(v!=Long.MIN_VALUE){ s+=v; any=true; }
        }
        return any?s:Long.MIN_VALUE;
    }
    List<long[]> totalPoints(List<Db.Account> list){
        TreeSet<String> dates=new TreeSet<>();
        for(Db.Account a:list) for(Db.Entry e:es(a)) dates.add(e.date);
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

        // best grower + alerts
        Db.Account best=bestGrower(list);
        if(best!=null){
            long bv=Db.todayChange(es(best));
            if(bv==Long.MIN_VALUE) bv=Db.changeDays(es(best),7);
            LinearLayout c=card();
            c.addView(tv(t("🏆 সেরা Growth","🏆 Best Grower"),14,pal.gold,true));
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

        // total graph
        content.addView(section(t("📈 মোট Graph","📈 Total Graph")));
        LinearLayout gc=card();
        gc.addView(chartView(totalPoints(list),170));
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
            List<Db.Account> sorted=new ArrayList<>(list);
            sortAccounts(sorted);
            for(Db.Account a:sorted) content.addView(accountRow(a));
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
    Db.Account bestGrower(List<Db.Account> list){
        Db.Account best=null; long bestVal=Long.MIN_VALUE;
        for(Db.Account a:list){
            long v=Db.todayChange(es(a));
            if(v==Long.MIN_VALUE) v=Db.changeDays(es(a),7);
            if(v!=Long.MIN_VALUE&&v>bestVal){ bestVal=v; best=a; }
        }
        return bestVal>0?best:null;
    }
    /** [text, accountId] alerts: big gain/drop today, goal reached, stale. */
    List<String[]> computeAlerts(List<Db.Account> list){
        List<String[]> out=new ArrayList<>();
        for(Db.Account a:list){
            List<Db.Entry> e=es(a);
            long tc=Db.todayChange(e);
            long cur=Db.current(e);
            if(tc!=Long.MIN_VALUE&&tc!=0
                    &&(Math.abs(tc)>=10||(cur>0&&Math.abs(tc)*100>=cur*5))){
                out.add(new String[]{(tc>0?"📈 ":"📉 ")+a.name+" ("+a.platform
                    +") "+t("আজ ","today ")+changeText(tc),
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
    // profile-picture cache (link autofill imageUrl)
    static final Map<String,Bitmap> avatarCache=new HashMap<>();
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
            else new Thread(()->{
                Bitmap bm=Fetcher.fetchBitmap(a.imageUrl);
                if(bm!=null){
                    avatarCache.put(a.imageUrl,bm);
                    ui.post(()->{ if(a.imageUrl.equals(iv.getTag()))
                        iv.setImageBitmap(bm); });
                }
            },"avatar").start();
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
            +" • "+(Db.BUSINESS.equals(a.category)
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
        fill.setBackground(roundBg(pal.gold,8,0));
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
        String[] cats={"All",Db.PERSONAL,Db.BUSINESS};
        for(String cat:cats){
            TextView ch=chip("All".equals(cat)?t("সব","All"):cat,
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
        for(Db.Account a:filtered("All",catFilter)){
            if(q.isEmpty()||a.name.toLowerCase(Locale.US).contains(q)
                    ||a.username.toLowerCase(Locale.US).contains(q)
                    ||a.platform.toLowerCase(Locale.US).contains(q))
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

        content.addView(section(t("📈 মোট Graph","📈 Total Graph")));
        LinearLayout gc=card(); gc.addView(chartView(totalPoints(all),190));
        content.addView(gc);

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
            "🏆 All Platforms Ranking (Followers)"),all,true);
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
        int rank=1;
        for(Db.Account a:ranked){
            LinearLayout c=card();
            LinearLayout rr=row();
            String medal=rank==1?"🥇":rank==2?"🥈":rank==3?"🥉":"";
            TextView rk=tv((medal.isEmpty()?"":medal+" ")
                +Prefs.num(this,String.valueOf(rank++)),16,pal.gold,true);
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

    // ---------- DETAIL ----------
    void buildDetail(LinearLayout content){
        Db.Account a=Db.get(this).account(detailId);
        if(a==null){ screen=SCR_MAIN; buildHome(content); return; }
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

        // graph
        content.addView(section(t("📈 Graph","📈 Graph")));
        LinearLayout chartCard=card();
        List<long[]> pts=new ArrayList<>();
        for(Db.Entry en:e) pts.add(new long[]{Db.parseDate(en.date),en.count});
        chartCard.addView(chartView(pts,190));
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
        for(Db.Entry en:rev){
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
                dataChanged(); screen=SCR_MAIN; rebuild();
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

    /**
     * Link autofill: pasting a channel/profile link fills platform,
     * username and name (public page title, else a guess from the
     * username). A name the user typed themselves is never replaced.
     */
    void autofillFromLink(boolean force){
        if(formLinkIn==null||formNameIn==null||formUserIn==null) return;
        String raw=formLinkIn.getText().toString().trim();
        if(raw.isEmpty()) return;
        if(!force&&raw.equals(lastAutoLink)) return;
        Fetcher.LinkInfo li=Fetcher.parseLink(raw);
        if(!li.isLink&&!force) return;
        lastAutoLink=raw;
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
        final String linkAtStart=raw;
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
        c.addView(tv(t("Link Paste করলেই Platform, নাম, Profile ছবি, "
                +"Username ও Count নিজে নিজে বসে যাবে। তারপর শুধু Save করুন।",
                "Paste a link and platform, name, profile picture, "
                +"username and count fill in automatically. Then just save."),
            12,pal.muted,false));
        c.addView(tv(t("যেমন: https://t.me/username  •  "
                +"https://www.youtube.com/@username  •  "
                +"https://x.com/username",
                "Example: https://t.me/username  •  "
                +"https://www.youtube.com/@username  •  "
                +"https://x.com/username"),
            11,pal.muted,false));
        String existingLink="";
        if(existing!=null){
            String u=existing.username==null?"":existing.username.trim();
            existingLink=u.startsWith("http")?u:"";
        }
        formLinkIn=input(t("Link Paste করুন — যেমন https://t.me/username",
                "Paste link — e.g. https://t.me/username"),
            draftVal("link",existingLink),
            InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        formLinkIn.setId(9000); c.addView(formLinkIn);
        LinearLayout linkRow=row();
        Button fetchBtn=ghostBtn(t("✨ Link থেকে তথ্য আনুন",
            "✨ Fill from link"));
        fetchBtn.setOnClickListener(v->{
            if(formLinkIn.getText().toString().trim().isEmpty())
                toast(t("আগে Link Paste করুন","Paste a link first"));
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
        formStatusTv=tv(t("Link দিলে এখানে Profile ছবি দেখা যাবে।",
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
                if(v.length()>=8&&(v.contains("://")||v.contains(".")
                        &&v.contains("/")))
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
                    saveFormDraft();
                    formPlatform=p; rebuild();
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

        Button save=primaryBtn(existing==null
            ?t("✅ Account যোগ করুন","✅ Add Account")
            :t("✅ Save করুন","✅ Save"));
        LinearLayout.LayoutParams sp=lp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(0,dp(16),0,0); save.setLayoutParams(sp);
        final EditText fInit=initIn;
        save.setOnClickListener(v->{
            // fast tap before autofill ran: parse the link right now
            String link=formLinkIn.getText().toString().trim();
            if(!link.isEmpty()&&!link.equals(lastAutoLink)){
                Fetcher.LinkInfo li=Fetcher.parseLink(link);
                if(li.isLink){
                    formPlatform=li.platform;
                    if(!li.username.isEmpty()
                            &&userIn.getText().toString().trim().isEmpty())
                        userIn.setText(li.username);
                    if(nameIn.getText().toString().trim().isEmpty()
                            &&!li.nameGuess.isEmpty())
                        nameIn.setText(li.nameGuess);
                }
            }
            String name=nameIn.getText().toString().trim();
            String username=userIn.getText().toString().trim();
            if(name.isEmpty()&&!username.isEmpty()){
                name=Fetcher.prettyName(username);
                if(name.isEmpty()) name=username;
            }
            if(name.isEmpty()){
                toast(t("Link Paste করুন অথবা নাম দিন",
                    "Paste a link or enter a name")); return;
            }
            Db.Account a=existing==null?new Db.Account():existing;
            a.platform=formPlatform; a.name=name;
            a.username=username.isEmpty()&&!link.isEmpty()?link:username;
            a.category=formCategory;
            a.imageUrl=formImageUrl==null?"":formImageUrl;
            a.goal=parseLong(goalIn.getText().toString());
            a.autoFetch=autoSw.isChecked()?1:0;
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
                detailId=a.id; screen=SCR_DETAIL; rebuild();
                toast(t("Account যোগ হয়েছে ✅","Account added ✅"));
                if(a.autoFetch!=0&&Fetcher.attemptable(a.platform)
                        &&!Fetcher.handle(a.platform,a.username).isEmpty())
                    refreshAllUi(Db.get(this).account(a.id));
            }else{
                Db.get(this).updateAccount(a);
                dataChanged();
                detailId=a.id; screen=SCR_DETAIL; rebuild();
                toast(t("Save হয়েছে ✅","Saved ✅"));
            }
        });
        c.addView(save);
        content.addView(c);
        // link already in the field (draft/edit): fill once
        String startLink=formLinkIn.getText().toString().trim();
        if(!startLink.isEmpty()&&existing==null
                &&formNameIn.getText().toString().trim().isEmpty())
            ui.postDelayed(formAutofillRun,400);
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
        int[] ids={9000,9001,9002,9003,9004};
        String[] keys={"link","name","username","goal","init"};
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
    }
    long parseLong(String s){
        try{ return Long.parseLong(s.trim().replace(",","")
            .replace(" ","")); }catch(Exception e){ return 0; }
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
                long count=parseLong(txt);
                if(existing==null){
                    Db.get(this).upsertEntry(a.id,date[0],count,"manual");
                }else{
                    existing.date=date[0]; existing.count=count;
                    existing.source="manual";
                    Db.get(this).updateEntry(existing);
                }
                a.lastUpdated=System.currentTimeMillis();
                a.lastSource="Manual";
                Db.get(this).updateAccount(a);
                dataChanged(); rebuild();
                toast(t("Count Save হয়েছে ✅","Count saved ✅"));
            })
            .setNegativeButton(t("বাতিল","Cancel"),null).show();
    }

    // ---------- UNDO BAR ----------
    void showUndo(String msg,Runnable undo){
        final LinearLayout bar=row();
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
        undoTv.setOnClickListener(v->{ root.removeView(bar); undo.run(); });
        ui.postDelayed(()->{ try{ root.removeView(bar); }
            catch(Exception ignored){} },6000);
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

        // backup (simple): Refresh re-backs up to the chosen folder,
        // Restore brings it back, small Change Folder option.
        content.addView(section(t("💾 Backup","💾 Backup")));
        LinearLayout bc=card();
        String folderName=backupFolderName();
        long lastBackup=Prefs.sp(this).getLong("last_backup_at",0);
        bc.addView(tv(folderName.isEmpty()
            ?t("Backup Folder বাছাই করা হয়নি। একবার Folder বাছুন — "
               +"তারপর Refresh চাপলেই সর্বশেষ Data সেখানে Backup হবে, "
               +"আর Data বদলালে নিজে নিজেই Backup হয়ে যাবে।",
               "No backup folder chosen yet. Choose one once — then "
               +"Refresh backs up the latest data there, and changes "
               +"back up automatically.")
            :t("📁 Folder: ","📁 Folder: ")+folderName
             +(lastBackup>0?t("\nশেষ Backup: ","\nLast backup: ")
                 +Prefs.timeLabel(this,lastBackup):""),
            12,pal.muted,false));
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
        TextView changeFolder=tv(folderName.isEmpty()
            ?t("📁 Folder বাছুন","📁 Choose Folder")
            :t("Folder বদলান","Change Folder"),12,pal.gold,true);
        changeFolder.setPadding(0,dp(10),0,0);
        changeFolder.setClickable(true);
        changeFolder.setOnClickListener(v->pickBackupFolder());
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
            Bitmap bm=BitmapFactory.decodeFile(f.getAbsolutePath());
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
                try(FileOutputStream out=new FileOutputStream(
                        new File(getFilesDir(),"profile.jpg"))){
                    profileDraftPhoto.compress(
                        Bitmap.CompressFormat.JPEG,88,out);
                }catch(Exception ignored){}
            }else if(profileDraftRemovePhoto){
                new File(getFilesDir(),"profile.jpg").delete();
            }
            profileDraftName=null; profileDraftBio=null;
            profileDraftPhoto=null; profileDraftRemovePhoto=false;
            dataChanged();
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
            .putString("lock_hash",sh+":"+hashPassword(sh.toString(),password))
            .apply();
    }
    boolean checkLockPassword(String password){
        String stored=Prefs.sp(this).getString("lock_hash","");
        int i=stored.indexOf(':');
        if(i<=0) return false;
        String salt=stored.substring(0,i),hash=stored.substring(i+1);
        return hash.equals(hashPassword(salt,password));
    }
    EditText passwordInput(String hint){
        EditText e=input(hint,"",InputType.TYPE_CLASS_TEXT
            |InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }
    void afterLockSetupDone(){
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
            if(fCur!=null&&!checkLockPassword(
                    fCur.getText().toString())){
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
            if(checkLockPassword(passIn.getText().toString())){
                screen=SCR_MAIN; rebuild();
                // pending update popup may show now
                String pending=UpdateChecker.pendingVersion(this);
                if(!pending.isEmpty()&&!pending.equals(
                        Prefs.sp(this).getString("dismissed_version","")))
                    ui.postDelayed(this::showUpdatePopup,600);
            }else{
                err.setText(t("❌ Password ভুল — আবার চেষ্টা করুন।",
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

    // ---------- FEATURES / PRIVACY / DEV ----------
    void buildFeatures(LinearLayout content){
        String[][] feats={
            {"🏠",t("Platform Tab","Platform Tabs"),
             t("Home, Telegram, X, YouTube, Facebook, Instagram, TikTok, Other — প্রতিটি Platform-এর মোট ও আজ/৭ দিন/৩০ দিনের পরিবর্তন।",
               "Home, Telegram, X, YouTube, Facebook, Instagram, TikTok, Other — totals and today/7-day/30-day change per platform.")},
            {"🔗",t("Link Paste = Auto Fill","Paste Link = Auto Fill"),
             t("Channel/Profile Link Paste করলেই আসল নাম, Profile ছবি, Platform, Username ও Count নিজে নিজে বসে যাবে — তারপর শুধু Save। Telegram, X, YouTube, Facebook, Instagram, TikTok ও অন্য Link-এ কাজ করে (Login-বন্ধ Page-এ নাম/Count হাতে বসাতে হতে পারে)।",
               "Paste a channel/profile link and platform, username and name (from the public page title) fill in automatically — then just save. Works for Telegram, X, YouTube, Facebook, Instagram, TikTok and other links.")},
            {"👤💼",t("Personal ও Business","Personal & Business"),
             t("প্রতিটি Account Personal বা Business; Home-এ আলাদা মোট ও Grand Total।",
               "Every account is Personal or Business; separate totals plus grand total on Home.")},
            {"⟳",t("Auto Fetch (Real-time)","Auto Fetch (Real-time)"),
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
            {"💾",t("সহজ Backup ও Restore","Simple Backup & Restore"),
             t("একবার Backup Folder বাছুন — Refresh Backup চাপলেই সর্বশেষ Data সেখানে Backup হবে, Data বদলালে নিজে নিজেই হবে। Restore দিয়ে ফিরিয়ে আনুন, ছোট Change Folder অপশনও আছে।",
               "Choose a backup folder once — Refresh Backup saves the latest data there, and changes back up automatically. Restore brings it back; a small Change Folder option is included.")},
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
            {"🔒",t("Offline ও Private","Offline & Private"),
             t("সব Data ফোনেই থাকে। Internet শুধু Public Count ও Update Check-এর জন্য।",
               "All data stays on your phone. Internet only for public counts and update checks.")},
        };
        for(String[] f:feats){
            LinearLayout c=card();
            LinearLayout r=row();
            r.addView(tv(f[0],22,pal.text,false));
            LinearLayout mid=col(); mid.setPadding(dp(12),0,0,0);
            mid.addView(tv(f[1],15,pal.text,true));
            mid.addView(tv(f[2],12,pal.muted,false));
            r.addView(mid,lpW(1f));
            c.addView(r); content.addView(c);
        }
    }
    void buildPrivacy(LinearLayout content){
        LinearLayout c=card();
        String txt=t(
            "My Social Tracker আপনার সব Data (Account, Follower Count, "
            +"History, Profile) শুধু আপনার ফোনের ভেতরেই রাখে (SQLite Database)।\n\n"
            +"• কোনো Server-এ Data পাঠানো হয় না।\n"
            +"• Internet ব্যবহার হয় শুধু দুটি কাজে: (১) Telegram/YouTube ইত্যাদির "
            +"Public Page থেকে Follower Count আনা (Login বা Password লাগে না), "
            +"(২) GitHub থেকে App Update আছে কিনা দেখা ও Download করা।\n"
            +"• Backup শুধু আপনার বাছাই করা Folder-এ যাবে।\n"
            +"• Password Lock বসালে Password শুধু Hash হিসেবে ফোনে থাকে, Backup-এ যায় না।\n"
            +"• App মুছে ফেললে Data-ও মুছে যাবে — তাই মাঝে মাঝে Backup নিন।\n"
            +"• কোনো বিজ্ঞাপন বা Tracking নেই।",
            "My Social Tracker keeps all your data (accounts, follower "
            +"counts, history, profile) only on your phone (SQLite).\n\n"
            +"• Nothing is sent to any server.\n"
            +"• Internet is used only for: (1) fetching follower counts "
            +"from public pages like Telegram/YouTube (no login or "
            +"password), (2) checking GitHub for app updates and "
            +"downloading them.\n"
            +"• Backups go only to the folder you choose.\n"
            +"• If you set a password lock, only its hash stays on the phone; it is never in backups.\n"
            +"• Uninstalling deletes the data — take backups sometimes.\n"
            +"• No ads, no tracking.");
        c.addView(tv(txt,14,pal.text,false));
        content.addView(c);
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
        info.addView(settingRow("🤖","Platform","Android",()->
            toast("Android "+Build.VERSION.RELEASE)));
        info.addView(settingRow("🐞",t("Bug Report","Bug Report"),
            "whyitworks.science@gmail.com",this::sendBugReport));
        info.addView(settingRow("⭐",t("সব Feature","All Features"),"",
            ()->{ screen=SCR_FEATURES; rebuild(); }));
        info.addView(settingRow("🔒","Privacy Policy","",
            ()->{ screen=SCR_PRIVACY; rebuild(); }));
        content.addView(info);
        TextView copy=tv("© 2026 Md. Mashrafe Fardoush",12,pal.muted,false);
        copy.setGravity(Gravity.CENTER); copy.setPadding(0,dp(8),0,0);
        content.addView(copy);
    }

    // ---------- REFRESH UI ----------
    /** Refresh one account (only!=null) or all auto accounts. */
    void refreshAllUi(Db.Account only){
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
        LinearLayout box=col(); box.setPadding(dp(20),dp(10),dp(20),dp(6));
        ProgressBar pb=new ProgressBar(this,null,
            android.R.attr.progressBarStyleHorizontal);
        pb.setMax(targets.size()); pb.setProgress(0);
        pb.setProgressTintList(android.content.res.ColorStateList
            .valueOf(pal.accent));
        box.addView(pb);
        TextView status=tv(t("Public Page থেকে Count আনা হচ্ছে…",
            "Fetching counts from public pages…"),13,pal.muted,false);
        status.setPadding(0,dp(10),0,0); box.addView(status);
        AlertDialog dialog=dlg()
            .setTitle(t("⟳ Refresh হচ্ছে","⟳ Refreshing"))
            .setView(box).setCancelable(false).create();
        dialog.show();
        new Thread(()->{
            List<String> lines=new ArrayList<>();
            int done=0;
            for(Db.Account a:targets){
                // exact name + picture repair alongside the count
                String hh=Fetcher.handle(a.platform,a.username);
                if(!hh.isEmpty()&&(a.imageUrl==null||a.imageUrl.isEmpty()
                        ||a.name.equals(Fetcher.prettyName(hh)))){
                    Fetcher.LinkInfo li=new Fetcher.LinkInfo();
                    li.isLink=true; li.platform=a.platform;
                    li.username=hh; li.url="";
                    Fetcher.fetchLinkInfo(li);
                    boolean ch=false;
                    if(!li.name.isEmpty()
                            &&a.name.equals(Fetcher.prettyName(hh))){
                        a.name=li.name; ch=true;
                    }
                    if((a.imageUrl==null||a.imageUrl.isEmpty())
                            &&!li.imageUrl.isEmpty()){
                        a.imageUrl=li.imageUrl; ch=true;
                    }
                    if(ch) Db.get(this).updateAccount(a);
                }
                Fetcher.Result r=Fetcher.fetch(a);
                if(r.ok){
                    long delta=Fetcher.apply(this,a,r);
                    String line="✅ "+a.name+" ("+a.platform+"): "
                        +Prefs.fmt(this,r.count)
                        +(r.approx?t(" (আনুমানিক)"," (approx)"):"")
                        +(delta!=Long.MIN_VALUE&&delta!=0
                            ?"  "+changeText(delta):"");
                    lines.add(line);
                }else{
                    lines.add("⚠️ "+a.name+" ("+a.platform+"): "
                        +t("আনা যায়নি — শেষ Count-ই আছে। ",
                           "could not fetch — keeping last count. ")
                        +"("+r.error+")");
                }
                done++;
                final int d=done;
                ui.post(()->{ pb.setProgress(d);
                    status.setText(a.name+" …"); });
            }
            Prefs.sp(this).edit()
                .putLong("last_bg_refresh",System.currentTimeMillis()).apply();
            ui.post(()->{
                dialog.dismiss();
                dataChanged(); rebuild();
                StringBuilder sb=new StringBuilder();
                for(String l:lines){ if(sb.length()>0)sb.append("\n\n"); sb.append(l); }
                dlg().setTitle(t("⟳ Refresh শেষ","⟳ Refresh done"))
                    .setMessage(sb.toString())
                    .setPositiveButton(t("ঠিক আছে","OK"),null).show();
            });
        },"manual-refresh").start();
    }

    // ---------- BACKUP ----------
    String buildBackupJson() throws Exception{
        JSONObject root=new JSONObject();
        root.put("app","My Social Tracker");
        root.put("backupVersion",1);
        root.put("exportedAt",System.currentTimeMillis());
        root.put("profileName",Prefs.profileName(this));
        root.put("profileBio",Prefs.profileBio(this));
        JSONArray accs=new JSONArray();
        for(Db.Account a:Db.get(this).accounts()){
            JSONObject o=new JSONObject();
            o.put("platform",a.platform); o.put("name",a.name);
            o.put("username",a.username); o.put("category",a.category);
            o.put("goal",a.goal); o.put("autoFetch",a.autoFetch);
            o.put("lastUpdated",a.lastUpdated); o.put("lastSource",a.lastSource);
            o.put("imageUrl",a.imageUrl==null?"":a.imageUrl);
            JSONArray esArr=new JSONArray();
            for(Db.Entry e:Db.get(this).entries(a.id)){
                JSONObject eo=new JSONObject();
                eo.put("date",e.date); eo.put("count",e.count);
                eo.put("source",e.source);
                esArr.put(eo);
            }
            o.put("entries",esArr);
            accs.put(o);
        }
        root.put("accounts",accs);
        return root.toString(2);
    }
    // ---------- BACKUP (simple: one folder, Refresh, Restore) ----------
    static final String BACKUP_FILE="MySocialTracker-backup.json";
    final Object backupLock=new Object();

    String backupFolderUri(){
        return Prefs.sp(this).getString("backup_folder_uri","");
    }
    String backupFolderName(){
        String uri=backupFolderUri();
        if(uri.isEmpty()) return "";
        try{
            Uri tree=Uri.parse(uri);
            String docId=DocumentsContract.getTreeDocumentId(tree);
            Uri docUri=DocumentsContract
                .buildDocumentUriUsingTree(tree,docId);
            try(Cursor cur=getContentResolver().query(docUri,
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                    null,null,null)){
                if(cur!=null&&cur.moveToFirst()&&!cur.isNull(0))
                    return cur.getString(0);
            }
            String tail=docId.contains(":")
                ?docId.substring(docId.indexOf(':')+1):docId;
            return tail.isEmpty()?docId:tail;
        }catch(Exception e){ return ""; }
    }
    void pickBackupFolder(){
        suppressAutoLockOnce=true;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            |Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{ startActivityForResult(i,101); }
        catch(Exception e){ toast(t("Folder বাছাই খোলা যায়নি",
            "Could not open folder picker")); }
    }
    /** Find (or create) the backup file inside the chosen folder. */
    Uri backupFileUri(boolean create) throws Exception{
        String uriStr=backupFolderUri();
        if(uriStr.isEmpty()) return null;
        Uri tree=Uri.parse(uriStr);
        String treeDocId=DocumentsContract.getTreeDocumentId(tree);
        Uri children=DocumentsContract
            .buildChildDocumentsUriUsingTree(tree,treeDocId);
        try(Cursor cur=getContentResolver().query(children,
                new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                null,null,null)){
            if(cur!=null) while(cur.moveToNext()){
                if(BACKUP_FILE.equals(cur.getString(1)))
                    return DocumentsContract.buildDocumentUriUsingTree(
                        tree,cur.getString(0));
            }
        }
        if(!create) return null;
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,treeDocId);
        return DocumentsContract.createDocument(getContentResolver(),
            parent,"application/json",BACKUP_FILE);
    }
    /** Write latest data to the chosen folder. True on success. */
    boolean writeBackupToFolder(){
        synchronized(backupLock){
            try{
                Uri file=backupFileUri(true);
                if(file==null) return false;
                try(OutputStream out=getContentResolver()
                        .openOutputStream(file,"wt")){
                    if(out==null) return false;
                    out.write(buildBackupJson()
                        .getBytes(StandardCharsets.UTF_8));
                }
                Prefs.sp(this).edit()
                    .putLong("last_backup_at",System.currentTimeMillis())
                    .apply();
                return true;
            }catch(Exception e){ return false; }
        }
    }
    /** Manual Refresh button: re-back up latest data to the folder. */
    void refreshBackup(){
        if(backupFolderUri().isEmpty()){
            toast(t("আগে Backup Folder বাছুন","Choose a backup folder first"));
            pickBackupFolder();
            return;
        }
        toast(t("Backup হচ্ছে…","Backing up…"));
        new Thread(()->{
            boolean ok=writeBackupToFolder();
            ui.post(()->{
                if(ok){ rebuild();
                    toast(t("Backup হয়েছে ✅","Backup done ✅")); }
                else toast(t("Backup করা যায়নি — Folderটি আছে কিনা দেখুন, "
                    +"দরকারে Folder বদলান।",
                    "Backup failed — check the folder, or change it."));
            });
        },"backup-refresh").start();
    }
    /** Simple auto backup: data changed -> folder copy refreshed. */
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
            try{
                Uri file=backupFileUri(false);
                if(file==null){
                    ui.post(()->{
                        toast(t("এই Folder-এ Backup পাওয়া যায়নি — "
                            +"File বেছে Restore করুন।",
                            "No backup in this folder — pick a file."));
                        pickRestoreFile();
                    });
                    return;
                }
                String json=readAll(file);
                ui.post(()->doImport(json));
            }catch(Exception e){
                ui.post(()->toast(t("Backup পড়া যায়নি",
                    "Could not read the backup")));
            }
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
        try{
            JSONObject root=new JSONObject(json);
            JSONArray accs=root.optJSONArray("accounts");
            if(accs==null) throw new Exception("no accounts");
            confirm(t("Backup Restore করবেন?","Restore backup?"),
                t("বর্তমান সব Account ও History বদলে Backup-এর Data আসবে ("
                  ,"Current accounts & history will be replaced (")
                +accs.length()+t("টি Account)।"," accounts)."),()->{
                try{
                    Db.get(this).clearAll();
                    for(int i=0;i<accs.length();i++){
                        JSONObject o=accs.optJSONObject(i);
                        if(o==null) continue;
                        Db.Account a=new Db.Account();
                        a.platform=o.optString("platform","Other");
                        a.name=o.optString("name","");
                        a.username=o.optString("username","");
                        a.category=o.optString("category",Db.PERSONAL);
                        a.goal=o.optLong("goal",0);
                        a.autoFetch=o.optInt("autoFetch",1);
                        a.lastUpdated=o.optLong("lastUpdated",0);
                        a.lastSource=o.optString("lastSource","");
                        a.imageUrl=o.optString("imageUrl","");
                        a.id=Db.get(this).addAccount(a);
                        JSONArray esArr=o.optJSONArray("entries");
                        if(esArr!=null) for(int j=0;j<esArr.length();j++){
                            JSONObject eo=esArr.optJSONObject(j);
                            if(eo==null) continue;
                            String date=eo.optString("date","");
                            if(Db.parseDate(date)==0) continue;
                            Db.get(this).upsertEntry(a.id,date,
                                eo.optLong("count",0),
                                eo.optString("source","manual"));
                        }
                    }
                    if(root.has("profileName")) Prefs.sp(this).edit()
                        .putString("profile_name",
                            root.optString("profileName",""))
                        .putString("profile_bio",
                            root.optString("profileBio","")).apply();
                    dataChanged(); screen=SCR_MAIN; tab=TAB_HOME; rebuild();
                    toast(t("Backup Restore হয়েছে ✅","Backup restored ✅"));
                }catch(Exception e){
                    toast(t("Restore করা যায়নি — File ঠিক আছে কিনা দেখুন।",
                        "Restore failed — check the file."));
                }
            });
        }catch(Exception e){
            toast(t("এটি My Social Tracker-এর Backup File নয়।",
                "This is not a My Social Tracker backup file."));
        }
    }

    // ---------- UPDATE POPUP ----------
    /** Bottom popup: version + numbered Bangla changelog + Update/Later. */
    void showUpdatePopup(){
        String ver=UpdateChecker.pendingVersion(this);
        if(ver.isEmpty()||isFinishing()||screen==SCR_LOCK) return;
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
            .setView(box).setCancelable(false).create();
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
                    if(error!=null){ toast(error); return; }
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
            Prefs.sp(this).edit()
                .putString("backup_folder_uri",uri.toString()).apply();
            new Thread(()->{
                boolean ok=writeBackupToFolder();
                ui.post(()->{ rebuild();
                    toast(ok?t("Folder বাছাই হয়েছে, Backup-ও হয়েছে ✅",
                               "Folder chosen and backed up ✅")
                            :t("Folder বাছাই হয়েছে — Refresh Backup চাপুন।",
                               "Folder chosen — tap Refresh Backup.")); });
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
                    Bitmap bm;
                    try(InputStream in=getContentResolver()
                            .openInputStream(uri)){
                        bm=BitmapFactory.decodeStream(in);
                    }
                    if(bm==null) throw new Exception("bad image");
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
            byte[] buf=new byte[8192]; int n;
            while((n=in.read(buf))!=-1) out.write(buf,0,n);
            return out.toString("UTF-8");
        }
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
        body.setGravity(Gravity.CENTER); c.addView(body);
        content.addView(c);

        // dots
        LinearLayout dots=row(); dots.setGravity(Gravity.CENTER);
        dots.setPadding(0,dp(14),0,dp(6));
        for(int i=0;i<pages.length;i++){
            TextView dot=tv("●",i==page?14:10,
                i==page?pal.gold:pal.muted,false);
            dot.setPadding(dp(4),0,dp(4),0);
            final int idx=i;
            dot.setClickable(true);
            dot.setOnClickListener(v->{ welcomePage=idx; rebuild(); });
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
