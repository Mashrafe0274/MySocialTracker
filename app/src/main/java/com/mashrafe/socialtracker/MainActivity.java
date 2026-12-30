package com.mashrafe.socialtracker;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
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
import android.text.InputType;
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
 * My Social Tracker v1.0 — manual + public auto-fetch follower tracking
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
            pal.bg=0xFF17452F; pal.surface=0xFF206040; pal.surface2=0xFF2A7052;
            pal.text=0xFFFFFDF2; pal.muted=0xFFD8E8C8; pal.gold=0xFFF0D27A;
            pal.green=0xFF5CE08F; pal.red=0xFFFF8A80; pal.border=0xFF3A8562;
        }else{ // dark emerald
            pal.bg=0xFF02140C; pal.surface=0xFF0A2E1F; pal.surface2=0xFF0F3D29;
            pal.text=0xFFFFF8E7; pal.muted=0xFFC9BFA3; pal.gold=0xFFE8C766;
            pal.green=0xFF2FBF71; pal.red=0xFFFF6B6B; pal.border=0xFF1E5C3F;
        }
        pal.accent=ACCENTS[Math.max(0,Math.min(3,Prefs.accent(this)))];
        pal.accentDark=pal.accent;
    }
    String t(String bnText,String enText){ return bn?bnText:enText; }

    // ---------- state ----------
    static final int TAB_HOME=0,TAB_ACCOUNTS=1,TAB_STATS=2,TAB_PROFILE=3;
    static final int SCR_MAIN=0,SCR_DETAIL=1,SCR_FORM=2,SCR_FEATURES=3,
        SCR_PRIVACY=4,SCR_DEV=5;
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
        if(!Prefs.sp(this).getBoolean("welcome_seen",false))
            screen=6; // SCR_WELCOME (declared below)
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
        // Pending update popup (once per version per dismissal).
        String pending=UpdateChecker.pendingVersion(this);
        if(!pending.isEmpty()&&!pending.equals(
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
    @Override protected void onResume(){
        super.onResume();
        if(root!=null) rebuild();
    }
    void handleIntent(Intent i){
        if(i!=null&&i.getBooleanExtra(SocialWidget.EXTRA_ADD_COUNT,false)){
            i.removeExtra(SocialWidget.EXTRA_ADD_COUNT);
            ui.postDelayed(this::pickAccountForCount,300);
        }
    }
    @Override public void onBackPressed(){
        if(screen!=SCR_MAIN){ screen=SCR_MAIN; rebuild(); }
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
        if(Prefs.sp(this).getBoolean("auto_backup",false)){
            new Thread(()->{
                try{
                    File f=new File(getFilesDir(),"auto-backup.json");
                    try(FileOutputStream o=new FileOutputStream(f)){
                        o.write(buildBackupJson().getBytes(StandardCharsets.UTF_8));
                    }
                }catch(Exception ignored){}
            }).start();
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
        if(screen!=SCR_WELCOME) shell.addView(header());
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
            default:
                if(tab==TAB_HOME) buildHome(content);
                else if(tab==TAB_ACCOUNTS) buildAccounts(content);
                else if(tab==TAB_STATS) buildStats(content);
                else buildProfile(content);
        }
        scroll.addView(content);
        shell.addView(scroll,new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,0,1f));
        if(screen!=SCR_WELCOME) shell.addView(bottomNav());
        root.addView(shell);
        setContentView(root);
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
            back.setOnClickListener(v->{ screen=SCR_MAIN; rebuild(); });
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
        return h;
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
        ch.lineColor=pal.accent==ACCENTS[1]?pal.gold:pal.green;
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
            "light".equals(Prefs.theme(this))
                ?new int[]{0xFF0E7A4A,0xFF07301E}
                :new int[]{0xFF0F5132,0xFF02140C});
        hg.setCornerRadius(dp(18)); hg.setStroke(dp(1),pal.gold);
        hero.setBackground(hg);
        String heroTitle="All".equals(platformTab)
            ?t("মোট Followers (সব Platform)","Grand Total Followers")
            :platformTab+" "+t("মোট","Total");
        hero.addView(tv(heroTitle,13,0xFFE8C766,true));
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
            Views.Logo lg=new Views.Logo(this,best.platform);
            lg.setLayoutParams(lp(dp(36),dp(36))); r.addView(lg);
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
    View accountRow(Db.Account a){
        LinearLayout c=card();
        LinearLayout r=row();
        Views.Logo lg=new Views.Logo(this,a.platform);
        lg.setLayoutParams(lp(dp(46),dp(46))); r.addView(lg);
        LinearLayout mid=col(); mid.setPadding(dp(12),0,dp(6),0);
        LinearLayout nameRow=row();
        nameRow.addView(tv(a.name,15,pal.text,true));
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
            fp.width=Math.max(dp(10),(int)(f.getWidth()*frac));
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

        // ranking
        content.addView(section(t("🏆 Ranking (Followers)","🏆 Ranking (Followers)")));
        List<Db.Account> ranked=new ArrayList<>(all);
        Collections.sort(ranked,(x,y)->
            Long.compare(Db.current(es(y)),Db.current(es(x))));
        int rank=1;
        for(Db.Account a:ranked){
            LinearLayout c=card();
            LinearLayout rr=row();
            rr.addView(tv(Prefs.num(this,String.valueOf(rank++)),16,pal.gold,true));
            Views.Logo lg=new Views.Logo(this,a.platform);
            lg.setLayoutParams(lp(dp(34),dp(34)));
            LinearLayout.LayoutParams lp2=lp(dp(34),dp(34));
            lp2.setMargins(dp(10),0,dp(10),0); lg.setLayoutParams(lp2);
            rr.addView(lg);
            LinearLayout mid=col();
            mid.addView(tv(a.name,14,pal.text,true));
            long mile=Db.nextMilestone(Db.current(es(a)));
            mid.addView(tv(t("পরের Milestone: ","Next milestone: ")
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
        Views.Logo lg=new Views.Logo(this,a.platform);
        lg.setLayoutParams(lp(dp(58),dp(58))); r.addView(lg);
        LinearLayout mid=col(); mid.setPadding(dp(12),0,0,0);
        LinearLayout nameRow=row();
        nameRow.addView(tv(a.name,19,pal.text,true));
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
    void buildForm(LinearLayout content){
        Db.Account existing=editingId>0?Db.get(this).account(editingId):null;
        LinearLayout c=card();
        c.addView(tv(t("Platform বাছুন","Choose platform"),14,pal.gold,true));
        // platform grid (4 + 3)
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
                boolean sel=p.equals(formPlatform);
                cell.setBackground(roundBg(sel?pal.surface2:pal.surface,14,
                    sel?pal.gold:pal.border));
                Views.Logo lg=new Views.Logo(this,p);
                lg.setLayoutParams(lp(dp(42),dp(42))); cell.addView(lg);
                TextView lb=tv(p,11,sel?pal.gold:pal.text,sel);
                lb.setGravity(Gravity.CENTER); cell.addView(lb);
                LinearLayout.LayoutParams cp=lpW(1f);
                cp.setMargins(dp(3),dp(3),dp(3),dp(3));
                cell.setLayoutParams(cp);
                cell.setClickable(true);
                cell.setOnClickListener(v->{
                    // keep typed values across rebuild
                    saveFormDraft();
                    formPlatform=p; rebuild();
                });
                gr.addView(cell);
            }
            grid.addView(gr);
        }
        c.addView(grid);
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
        EditText nameIn=input(t("যেমন: বিস্ময়িকা / আমার Channel",
            "e.g. My Channel"),draftVal("name",existing==null?"":existing.name),
            InputType.TYPE_CLASS_TEXT);
        nameIn.setId(9001); c.addView(nameIn);
        c.addView(tv(t("Username / Link","Username / Link"),13,pal.text,true));
        EditText userIn=input(usernameHint(formPlatform),
            draftVal("username",existing==null?"":existing.username),
            InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        userIn.setId(9002); c.addView(userIn);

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
        EditText goalIn=input(t("যেমন: 10000","e.g. 10000"),
            draftVal("goal",existing==null||existing.goal==0?""
                :String.valueOf(existing.goal)),
            InputType.TYPE_CLASS_NUMBER);
        goalIn.setId(9003); c.addView(goalIn);

        EditText initIn=null;
        if(existing==null){
            c.addView(tv(t("বর্তমান Count (ঐচ্ছিক, আজকের তারিখে বসবে)",
                "Current count (optional, saved for today)"),13,pal.text,true));
            initIn=input(t("যেমন: 1250","e.g. 1250"),draftVal("init",""),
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
            String name=nameIn.getText().toString().trim();
            if(name.isEmpty()){
                toast(t("নাম দিন","Please enter a name")); return;
            }
            Db.Account a=existing==null?new Db.Account():existing;
            a.platform=formPlatform; a.name=name;
            a.username=userIn.getText().toString().trim();
            a.category=formCategory;
            a.goal=parseLong(goalIn.getText().toString());
            a.autoFetch=autoSw.isChecked()?1:0;
            clearFormDraft();
            if(existing==null){
                a.id=Db.get(this).addAccount(a);
                long init=fInit==null?-1:parseLong(fInit.getText().toString());
                if(init>=0&&!fInit.getText().toString().trim().isEmpty()){
                    Db.get(this).upsertEntry(a.id,Db.today(),init,"manual");
                    a.lastUpdated=System.currentTimeMillis();
                    a.lastSource="Manual";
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
    }
    String usernameHint(String platform){
        switch(platform){
            case "Telegram": return t("যেমন: @Bisshoyika বা t.me/Bisshoyika",
                "e.g. @mychannel or t.me/mychannel");
            case "YouTube": return t("যেমন: @MyChannel বা Channel Link",
                "e.g. @MyChannel or channel link");
            case "X": return t("যেমন: @Mashrafe_02","e.g. @username");
            case "TikTok": return t("যেমন: @username","e.g. @username");
            case "Instagram": return t("যেমন: username","e.g. username");
            case "Facebook": return t("যেমন: Page Username / Link",
                "e.g. page username / link");
            default: return t("Username / Link (ঐচ্ছিক)","Username / link (optional)");
        }
    }
    // form draft survives platform/category rebuilds
    final Map<String,String> formDraft=new HashMap<>();
    void saveFormDraft(){
        int[] ids={9001,9002,9003,9004};
        String[] keys={"name","username","goal","init"};
        for(int i=0;i<ids.length;i++){
            View v=root==null?null:root.findViewById(ids[i]);
            if(v instanceof EditText)
                formDraft.put(keys[i],((EditText)v).getText().toString());
        }
    }
    String draftVal(String key,String fallback){
        String v=formDraft.get(key);
        return v!=null?v:fallback;
    }
    void clearFormDraft(){ formDraft.clear(); }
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
        mid.addView(tv(t("মোট ","Total ")+Prefs.fmt(this,
            totalOf(filtered("All","All")))+" Followers • "
            +Prefs.num(this,String.valueOf(accounts.size()))
            +" "+t("টি Account","accounts"),12,pal.muted,false));
        r.addView(mid,lpW(1f));
        pc.addView(r);
        LinearLayout acts=row(); acts.setPadding(0,dp(12),0,0);
        Button editName=ghostBtn(t("✏️ নাম Edit","✏️ Edit Name"));
        editName.setOnClickListener(v->editProfileName());
        acts.addView(editName,lpW(1f));
        View g=new View(this); g.setLayoutParams(lp(dp(8),1)); acts.addView(g);
        Button editPhoto=ghostBtn(t("🖼️ ছবি বদলান","🖼️ Change Photo"));
        editPhoto.setOnClickListener(v->pickProfilePhoto());
        acts.addView(editPhoto,lpW(1f));
        pc.addView(acts);
        if(new File(getFilesDir(),"profile.jpg").exists()){
            TextView rm=tv(t("ছবি মুছুন","Remove photo"),12,pal.red,false);
            rm.setPadding(0,dp(10),0,0); rm.setClickable(true);
            rm.setOnClickListener(v->confirm(t("ছবি মুছবেন?","Remove photo?"),
                "",()->{ new File(getFilesDir(),"profile.jpg").delete();
                    rebuild(); }));
            pc.addView(rm);
        }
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
        ac.addView(settingRow("🌓",t("Theme","Theme"),themeLabel(),()->{
            String[] opts={t("🌑 Dark (Emerald)","🌑 Dark (Emerald)"),
                t("🌿 Mid (Emerald)","🌿 Mid (Emerald)"),
                t("☀️ Light (Emerald-Gold)","☀️ Light (Emerald-Gold)")};
            String[] vals={"dark","mid","light"};
            int cur=java.util.Arrays.asList(vals).indexOf(Prefs.theme(this));
            dlg().setTitle("Theme").setSingleChoiceItems(opts,Math.max(0,cur),
                (d,w)->{ Prefs.sp(this).edit().putString("theme",vals[w]).apply();
                    d.dismiss(); rebuild(); }).show();
        }));
        ac.addView(settingRow("✨",t("Accent রঙ","Accent Colour"),
            ACCENT_NAMES[Prefs.accent(this)],()->{
                dlg().setTitle(t("Accent রঙ","Accent Colour"))
                    .setSingleChoiceItems(ACCENT_NAMES,Prefs.accent(this),
                        (d,w)->{ Prefs.sp(this).edit().putInt("accent",w).apply();
                            d.dismiss(); rebuild(); }).show();
            }));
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

        // backup
        content.addView(section(t("💾 Backup","💾 Backup")));
        LinearLayout bc=card();
        bc.addView(settingRow("📤",t("Backup Export (JSON)","Export backup (JSON)"),
            t("সব Account ও History একটি File-এ","All accounts & history in one file"),
            this::exportBackup));
        bc.addView(settingRow("📥",t("Backup Import","Import backup"),
            t("আগের Backup File থেকে ফিরিয়ে আনুন","Restore from a backup file"),
            this::importBackupPick));
        bc.addView(settingRow("🔗",t("Backup Share করুন","Share backup"),
            t("WhatsApp / Telegram / Drive-এ পাঠান","Send via WhatsApp / Telegram / Drive"),
            this::shareBackup));
        bc.addView(switchRow("🛡️",t("Auto Backup","Auto backup"),
            t("পরিবর্তন হলেই App-এর ভেতরে Backup রাখবে",
              "Keep an in-app backup on every change"),
            Prefs.sp(this).getBoolean("auto_backup",false),v->{
                Prefs.sp(this).edit().putBoolean("auto_backup",v).apply();
                if(v) dataChanged();
            }));
        content.addView(bc);

        // about
        content.addView(section(t("ℹ️ সম্পর্কে","ℹ️ About")));
        LinearLayout oc=card();
        oc.addView(settingRow("👋",t("Welcome Intro আবার দেখুন","Replay Welcome Intro"),
            t("প্রথমবারের পরিচিতি পেজগুলো","The first-install intro pages"),
            ()->{ welcomePage=0; screen=SCR_WELCOME; rebuild(); }));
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
    void editProfileName(){
        EditText in=input(t("আপনার নাম","Your name"),Prefs.profileName(this),
            InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        LinearLayout box=col(); box.setPadding(dp(20),dp(8),dp(20),0);
        box.addView(in);
        dlg().setTitle(t("নাম Edit","Edit Name")).setView(box)
            .setPositiveButton(t("Save","Save"),(d,w)->{
                Prefs.sp(this).edit()
                    .putString("profile_name",in.getText().toString().trim())
                    .apply();
                rebuild();
            })
            .setNegativeButton(t("বাতিল","Cancel"),null).show();
    }
    void pickProfilePhoto(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try{ startActivityForResult(i,103); }
        catch(Exception e){ toast(t("Gallery খোলা যায়নি","Could not open gallery")); }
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

    // ---------- FEATURES / PRIVACY / DEV ----------
    void buildFeatures(LinearLayout content){
        String[][] feats={
            {"🏠",t("Platform Tab","Platform Tabs"),
             t("Home, Telegram, X, YouTube, Facebook, Instagram, TikTok, Other — প্রতিটি Platform-এর মোট ও আজ/৭ দিন/৩০ দিনের পরিবর্তন।",
               "Home, Telegram, X, YouTube, Facebook, Instagram, TikTok, Other — totals and today/7-day/30-day change per platform.")},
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
            {"🏆",t("Best Grower ও Alert","Best Grower & Alerts"),
             t("আজকের সেরা Growth, বড় বাড়া/কমা, Goal পূরণ ও পুরনো Count-এর Alert।",
               "Today's best grower, big gain/drop, goal-reached and stale-count alerts.")},
            {"🔍",t("Search, Filter, Sort","Search, Filter, Sort"),
             t("নাম/Username/Platform দিয়ে খুঁজুন; Personal/Business Filter; Followers/নাম/Growth অনুযায়ী সাজান।",
               "Search by name/username/platform; Personal/Business filter; sort by followers/name/growth.")},
            {"💾",t("Backup Export/Import/Share","Backup Export/Import/Share"),
             t("JSON Backup যেকোনো Folder-এ Save, ফিরিয়ে আনা ও Share; Auto Backup-ও আছে।",
               "Save JSON backup anywhere, restore it, share it; optional auto backup.")},
            {"⬆️",t("App Update","App Updates"),
             t("GitHub Release থেকে Update Check, What Is New Popup, Download ও Install — সব App-এর ভেতরেই।",
               "GitHub Releases update check, What Is New popup, download and install in-app.")},
            {"🌐",t("বাংলা / English","Bangla / English"),
             t("এক চাপে ভাষা বদলান।","Switch language in one tap.")},
            {"🌓",t("Dark / Mid / Light Theme","Dark / Mid / Light Themes"),
             t("Emerald-Gold পরিবারের তিনটি Theme ও ৪টি Accent রঙ।",
               "Three emerald-gold themes and four accent colours.")},
            {"🖼️",t("Profile","Profile"),
             t("নিজের নাম ও ছবি বসান (শুরুতে ফাঁকা)।",
               "Set your own name and photo (blank by default).")},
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
            +"• Backup File আপনি নিজে যেখানে Save/Share করবেন, সেখানেই যাবে।\n"
            +"• App মুছে ফেললে Data-ও মুছে যাবে — তাই মাঝে মাঝে Backup নিন।\n"
            +"• কোনো বিজ্ঞাপন বা Tracking নেই।",
            "My Social Tracker keeps all your data (accounts, follower "
            +"counts, history, profile) only on your phone (SQLite).\n\n"
            +"• Nothing is sent to any server.\n"
            +"• Internet is used only for: (1) fetching follower counts "
            +"from public pages like Telegram/YouTube (no login or "
            +"password), (2) checking GitHub for app updates and "
            +"downloading them.\n"
            +"• Backup files go only where you save/share them.\n"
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
        JSONArray accs=new JSONArray();
        for(Db.Account a:Db.get(this).accounts()){
            JSONObject o=new JSONObject();
            o.put("platform",a.platform); o.put("name",a.name);
            o.put("username",a.username); o.put("category",a.category);
            o.put("goal",a.goal); o.put("autoFetch",a.autoFetch);
            o.put("lastUpdated",a.lastUpdated); o.put("lastSource",a.lastSource);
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
    void exportBackup(){
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.setType("application/json");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_TITLE,
            "my-social-tracker-backup-"+Db.today()+".json");
        try{ startActivityForResult(i,101); }
        catch(Exception e){ toast(t("File বাছাই খোলা যায়নি",
            "Could not open file picker")); }
    }
    void importBackupPick(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try{ startActivityForResult(i,102); }
        catch(Exception e){ toast(t("File বাছাই খোলা যায়নি",
            "Could not open file picker")); }
    }
    void shareBackup(){
        new Thread(()->{
            try{
                File f=new File(getCacheDir(),
                    "my-social-tracker-backup-"+Db.today()+".json");
                try(FileOutputStream o=new FileOutputStream(f)){
                    o.write(buildBackupJson().getBytes(StandardCharsets.UTF_8));
                }
                ui.post(()->{
                    try{
                        startActivity(Intent.createChooser(
                            ShareProvider.shareFileIntent(this,f,
                                "My Social Tracker Backup"),
                            t("Backup Share করুন","Share backup")));
                    }catch(Exception e){
                        toast(t("Share করা যায়নি","Could not share"));
                    }
                });
            }catch(Exception e){
                ui.post(()->toast(t("Backup তৈরি করা যায়নি",
                    "Could not create backup")));
            }
        }).start();
    }
    void doImport(String json){
        try{
            JSONObject root=new JSONObject(json);
            JSONArray accs=root.optJSONArray("accounts");
            if(accs==null) throw new Exception("no accounts");
            confirm(t("Backup Import করবেন?","Import backup?"),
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
                    String pn=root.optString("profileName","");
                    if(!pn.isEmpty()) Prefs.sp(this).edit()
                        .putString("profile_name",pn).apply();
                    dataChanged(); screen=SCR_MAIN; tab=TAB_HOME; rebuild();
                    toast(t("Backup Import হয়েছে ✅","Backup imported ✅"));
                }catch(Exception e){
                    toast(t("Import করা যায়নি — File ঠিক আছে কিনা দেখুন।",
                        "Import failed — check the file."));
                }
            });
        }catch(Exception e){
            toast(t("এটি My Social Tracker-এর Backup File নয়।",
                "This is not a My Social Tracker backup file."));
        }
    }

    // ---------- UPDATE POPUP ----------
    void showUpdatePopup(){
        String ver=UpdateChecker.pendingVersion(this);
        if(ver.isEmpty()||isFinishing()) return;
        LinearLayout box=col(); box.setPadding(dp(20),dp(6),dp(20),dp(4));
        box.addView(tv(t("নতুন Version v","New version v")+ver
            +t(" পাওয়া গেছে!"," is available!"),16,pal.text,true));
        box.addView(tv(t("বর্তমান Version v","Current version v")
            +UpdateChecker.currentVersion(this),12,pal.muted,false));
        box.addView(spacer(10));
        box.addView(tv("What Is New In This Version",14,pal.gold,true));
        List<String> items=UpdateChecker.changelogItems(this);
        if(items.isEmpty())
            box.addView(tv(t("• নতুন উন্নতি ও Bug Fix",
                "• Improvements and bug fixes"),13,pal.text,false));
        else for(String item:items){
            TextView v=tv(item,13,pal.text,false);
            v.setPadding(0,dp(3),0,dp(3)); box.addView(v);
        }
        ScrollView sv=new ScrollView(this); sv.addView(box);
        dlg().setTitle("⬆️ My Social Tracker v"+ver)
            .setView(sv)
            .setPositiveButton(t("Update করুন","Update"),(d,w)->downloadUpdate())
            .setNegativeButton(t("পরে","Later"),(d,w)->
                Prefs.sp(this).edit().putString("dismissed_version",ver).apply())
            .show();
    }
    void downloadUpdate(){
        LinearLayout box=col(); box.setPadding(dp(20),dp(10),dp(20),dp(6));
        ProgressBar pb=new ProgressBar(this,null,
            android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100); box.addView(pb);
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
        if(req==101){ // export
            new Thread(()->{
                try(OutputStream out=getContentResolver()
                        .openOutputStream(uri)){
                    out.write(buildBackupJson()
                        .getBytes(StandardCharsets.UTF_8));
                    ui.post(()->toast(t("Backup Save হয়েছে ✅",
                        "Backup saved ✅")));
                }catch(Exception e){
                    ui.post(()->toast(t("Backup Save করা যায়নি",
                        "Could not save backup")));
                }
            }).start();
        }else if(req==102){ // import
            new Thread(()->{
                try{
                    String json=readAll(uri);
                    ui.post(()->doImport(json));
                }catch(Exception e){
                    ui.post(()->toast(t("File পড়া যায়নি",
                        "Could not read file")));
                }
            }).start();
        }else if(req==103){ // profile photo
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
                    try(FileOutputStream out=new FileOutputStream(
                            new File(getFilesDir(),"profile.jpg"))){
                        small.compress(Bitmap.CompressFormat.JPEG,88,out);
                    }
                    ui.post(()->{ rebuild();
                        toast(t("ছবি বসানো হয়েছে ✅","Photo set ✅")); });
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
             t("Telegram ও YouTube-এর Public Count Login বা API Key ছাড়াই "
               +"Auto আসবে। বাকি Platform-এ Auto চেষ্টা হবে, না হলে হাতে "
               +"বসাতে পারবেন — কোনো ভুয়া সংখ্যা দেখানো হবে না। "
               +"Background-এ নির্দিষ্ট সময় পরপর Check হবে, Count বদলালে "
               +"Notification পাবেন।",
               "Telegram and YouTube public counts fetch automatically — "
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
        if(addAccount){
            editingId=-1; formPlatform="Telegram";
            formCategory=Db.PERSONAL; clearFormDraft(); screen=SCR_FORM;
        }else screen=SCR_MAIN;
        tab=TAB_HOME; rebuild();
    }
}
