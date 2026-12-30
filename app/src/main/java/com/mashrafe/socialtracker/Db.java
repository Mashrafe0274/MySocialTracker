package com.mashrafe.socialtracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** SQLite store: accounts + dated follower-count entries.
 *  One entry per account per day (upsert) so auto-fetch and manual
 *  entry on the same day never create duplicate points. */
public class Db extends SQLiteOpenHelper {
    private static Db inst;
    public static synchronized Db get(Context c){
        if(inst==null) inst=new Db(c.getApplicationContext());
        return inst;
    }
    private Db(Context c){ super(c,"social.db",null,3); }

    public static final String[] PLATFORMS=
        {"Telegram","X","YouTube","Facebook","Instagram","TikTok","Other"};
    public static final String PERSONAL="Personal", BUSINESS="Business";

    public static class Account{
        public long id; public String platform="",name="",username="",
            category=PERSONAL,lastSource="",imageUrl="";
        public long goal=0,lastUpdated=0,created=0;
        public int autoFetch=1;
        public int watchlist=0; // 1 = watchlist (not own total)
        public double valuePer1000=0; // BDT estimate rate, 0=default
    }
    public static class Entry{
        public long id,accountId,count,created;
        public String date="",source="manual"; // manual | auto
    }

    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE accounts(id INTEGER PRIMARY KEY AUTOINCREMENT,"
            +"platform TEXT,name TEXT,username TEXT,category TEXT,goal INTEGER,"
            +"autoFetch INTEGER,lastUpdated INTEGER,lastSource TEXT,created INTEGER,imageUrl TEXT,"
            +"watchlist INTEGER DEFAULT 0,valuePer1000 REAL DEFAULT 0)");
        db.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT,"
            +"accountId INTEGER,date TEXT,count INTEGER,source TEXT,created INTEGER,"
            +"UNIQUE(accountId,date))");
        db.execSQL("CREATE INDEX idx_entries_acc ON entries(accountId,date)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int o,int n){
        // v2: profile picture URL; v3: watchlist + estimated value rate.
        // A failed migration must surface, not silently corrupt reads.
        if(o<2) db.execSQL("ALTER TABLE accounts ADD COLUMN imageUrl TEXT");
        if(o<3){
            db.execSQL("ALTER TABLE accounts ADD COLUMN watchlist INTEGER DEFAULT 0");
            db.execSQL("ALTER TABLE accounts ADD COLUMN valuePer1000 REAL DEFAULT 0");
        }
    }
    /** DB failures are never swallowed as "no data" (that once risked
     *  an empty backup overwriting a good one). */
    public static class DbException extends RuntimeException{
        public DbException(String m,Throwable t){ super(m,t); }
    }

    // ---------- dates ----------
    public static String today(){ return fmt(System.currentTimeMillis()); }
    public static String fmt(long ms){
        return new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date(ms));
    }
    public static long parseDate(String d){
        if(d==null||!d.matches("\\d{4}-\\d{2}-\\d{2}")) return 0;
        try{ SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
            f.setLenient(false);
            Date x=f.parse(d);
            // reject overflow dates lenient parsing would roll over
            if(x==null||!fmt(x.getTime()).equals(d)) return 0;
            return x.getTime(); }catch(Exception e){ return 0; }
    }
    public static boolean validDate(String d){ return parseDate(d)>0; }
    public static String daysAgo(int n){
        Calendar c=Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR,-n);
        return fmt(c.getTimeInMillis());
    }
    public static int daysBetween(String a,String b){ // b-a
        return (int)Math.round((parseDate(b)-parseDate(a))/86400000.0);
    }

    // ---------- accounts ----------
    public synchronized long addAccount(Account a){
        ContentValues v=vals(a); v.put("created",System.currentTimeMillis());
        long id=getWritableDatabase().insertOrThrow("accounts",null,v);
        a.id=id; return id;
    }
    public synchronized void updateAccount(Account a){
        getWritableDatabase().update("accounts",vals(a),"id=?",
            new String[]{String.valueOf(a.id)});
    }
    private ContentValues vals(Account a){
        ContentValues v=new ContentValues();
        v.put("platform",a.platform); v.put("name",a.name);
        v.put("username",a.username); v.put("category",a.category);
        v.put("goal",a.goal); v.put("autoFetch",a.autoFetch);
        v.put("lastUpdated",a.lastUpdated); v.put("lastSource",a.lastSource);
        v.put("imageUrl",a.imageUrl==null?"":a.imageUrl);
        v.put("watchlist",a.watchlist);
        v.put("valuePer1000",a.valuePer1000);
        return v;
    }
    public synchronized void deleteAccount(long id){
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            db.delete("entries","accountId=?",new String[]{String.valueOf(id)});
            db.delete("accounts","id=?",new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
        }finally{ db.endTransaction(); }
    }
    /** Atomically replace ALL data (backup restore). Caller validates
     *  first; any failure here rolls back, old data stays intact. */
    public synchronized void replaceAll(List<Account> accs,
            List<List<Entry>> allEntries){
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            db.delete("entries",null,null);
            db.delete("accounts",null,null);
            for(int i=0;i<accs.size();i++){
                Account a=accs.get(i);
                ContentValues v=vals(a);
                v.put("created",a.created>0?a.created:System.currentTimeMillis());
                long id=db.insertOrThrow("accounts",null,v);
                a.id=id;
                for(Entry e:allEntries.get(i)){
                    ContentValues ev=new ContentValues();
                    ev.put("accountId",id); ev.put("date",e.date);
                    ev.put("count",e.count); ev.put("source",e.source);
                    ev.put("created",e.created>0?e.created
                        :System.currentTimeMillis());
                    db.insertWithOnConflict("entries",null,ev,
                        SQLiteDatabase.CONFLICT_REPLACE);
                }
            }
            db.setTransactionSuccessful();
        }finally{ db.endTransaction(); }
    }
    /** Restore a deleted account+entries keeping original ids (undo). */
    public synchronized void restoreAccount(Account a,List<Entry> es){
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            ContentValues v=vals(a); v.put("id",a.id); v.put("created",a.created);
            db.insertWithOnConflict("accounts",null,v,SQLiteDatabase.CONFLICT_REPLACE);
            for(Entry e:es){
                ContentValues ev=new ContentValues();
                ev.put("id",e.id); ev.put("accountId",e.accountId);
                ev.put("date",e.date); ev.put("count",e.count);
                ev.put("source",e.source); ev.put("created",e.created);
                db.insertWithOnConflict("entries",null,ev,SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        }finally{ db.endTransaction(); }
    }
    public synchronized List<Account> accounts(){
        List<Account> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("accounts",null,null,null,
                null,null,"platform,name COLLATE NOCASE")){
            while(c.moveToNext()) out.add(readAcc(c));
        }catch(Exception e){ throw new DbException("read accounts",e); }
        return out;
    }
    public synchronized Account account(long id){
        try(Cursor c=getReadableDatabase().query("accounts",null,"id=?",
                new String[]{String.valueOf(id)},null,null,null)){
            if(c.moveToFirst()) return readAcc(c);
        }catch(Exception e){ throw new DbException("read account",e); }
        return null;
    }
    private Account readAcc(Cursor c){
        Account a=new Account();
        a.id=c.getLong(c.getColumnIndexOrThrow("id"));
        a.platform=nz(c.getString(c.getColumnIndexOrThrow("platform")));
        a.name=nz(c.getString(c.getColumnIndexOrThrow("name")));
        a.username=nz(c.getString(c.getColumnIndexOrThrow("username")));
        a.category=nz(c.getString(c.getColumnIndexOrThrow("category")));
        if(a.category.isEmpty()) a.category=PERSONAL;
        a.goal=c.getLong(c.getColumnIndexOrThrow("goal"));
        a.autoFetch=c.getInt(c.getColumnIndexOrThrow("autoFetch"));
        a.lastUpdated=c.getLong(c.getColumnIndexOrThrow("lastUpdated"));
        a.lastSource=nz(c.getString(c.getColumnIndexOrThrow("lastSource")));
        a.created=c.getLong(c.getColumnIndexOrThrow("created"));
        int iu=c.getColumnIndex("imageUrl");
        a.imageUrl=iu>=0?nz(c.getString(iu)):"";
        int wi=c.getColumnIndex("watchlist");
        a.watchlist=wi>=0?c.getInt(wi):0;
        int vi=c.getColumnIndex("valuePer1000");
        a.valuePer1000=vi>=0?c.getDouble(vi):0;
        if(a.goal<0)a.goal=0;
        return a;
    }
    static String nz(String s){ return s==null?"":s; }

    // ---------- entries ----------
    /** Insert or replace the entry for that account+date. */
    public synchronized void upsertEntry(long accId,String date,long count,String source){
        if(!validDate(date)||count<0)
            throw new DbException("invalid entry "+date+"/"+count,null);
        ContentValues v=new ContentValues();
        v.put("accountId",accId); v.put("date",date); v.put("count",count);
        v.put("source",source); v.put("created",System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("entries",null,v,
            SQLiteDatabase.CONFLICT_REPLACE);
    }
    /** False if another entry already exists on that date (never
     *  silently deletes the other day's count). */
    public synchronized boolean updateEntry(Entry e){
        if(!validDate(e.date)||e.count<0) return false;
        SQLiteDatabase db=getWritableDatabase();
        try(Cursor c=db.query("entries",new String[]{"id"},
                "accountId=? AND date=? AND id<>?",
                new String[]{String.valueOf(e.accountId),e.date,
                    String.valueOf(e.id)},null,null,null)){
            if(c.moveToFirst()) return false;
        }
        ContentValues v=new ContentValues();
        v.put("date",e.date); v.put("count",e.count); v.put("source",e.source);
        return db.update("entries",v,"id=?",
            new String[]{String.valueOf(e.id)})>0;
    }
    public synchronized Entry entryOn(long accId,String date){
        try(Cursor c=getReadableDatabase().query("entries",null,
                "accountId=? AND date=?",
                new String[]{String.valueOf(accId),date},null,null,null)){
            if(c.moveToFirst()) return readEntry(c);
        }catch(Exception e){ throw new DbException("read entry",e); }
        return null;
    }
    /** All entries grouped by account in ONE query (history load). */
    public synchronized java.util.Map<Long,List<Entry>> allEntries(){
        java.util.Map<Long,List<Entry>> out=new java.util.HashMap<>();
        try(Cursor c=getReadableDatabase().query("entries",null,null,null,
                null,null,"accountId,date ASC,id ASC")){
            while(c.moveToNext()){
                Entry e=readEntry(c);
                List<Entry> l=out.get(e.accountId);
                if(l==null){ l=new ArrayList<>(); out.put(e.accountId,l); }
                l.add(e);
            }
        }catch(Exception e){ throw new DbException("read all entries",e); }
        return out;
    }
    public synchronized void deleteEntry(long id){
        getWritableDatabase().delete("entries","id=?",
            new String[]{String.valueOf(id)});
    }
    public synchronized void restoreEntry(Entry e){
        ContentValues v=new ContentValues();
        v.put("id",e.id); v.put("accountId",e.accountId); v.put("date",e.date);
        v.put("count",e.count); v.put("source",e.source); v.put("created",e.created);
        getWritableDatabase().insertWithOnConflict("entries",null,v,
            SQLiteDatabase.CONFLICT_REPLACE);
    }
    public synchronized List<Entry> entries(long accId){
        List<Entry> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("entries",null,"accountId=?",
                new String[]{String.valueOf(accId)},null,null,"date ASC,id ASC")){
            while(c.moveToNext()) out.add(readEntry(c));
        }catch(Exception e){ throw new DbException("read entries",e); }
        return out;
    }
    private Entry readEntry(Cursor c){
        Entry e=new Entry();
        e.id=c.getLong(c.getColumnIndexOrThrow("id"));
        e.accountId=c.getLong(c.getColumnIndexOrThrow("accountId"));
        e.date=nz(c.getString(c.getColumnIndexOrThrow("date")));
        e.count=c.getLong(c.getColumnIndexOrThrow("count"));
        e.source=nz(c.getString(c.getColumnIndexOrThrow("source")));
        if(e.source.isEmpty()) e.source="manual";
        e.created=c.getLong(c.getColumnIndexOrThrow("created"));
        return e;
    }
    public synchronized void clearAll(){
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{ db.delete("entries",null,null);
             db.delete("accounts",null,null);
             db.setTransactionSuccessful();
        }finally{ db.endTransaction(); }
    }

    // ---------- derived stats (pure, from entry list) ----------
    public static Entry latest(List<Entry> es){
        if(es==null) return null;
        String t=today(); Entry last=null;
        for(Entry e:es){ if(e.date.compareTo(t)<=0) last=e; else break; }
        return last;
    }
    public static List<Entry> pastOnly(List<Entry> es){
        List<Entry> out=new ArrayList<>();
        if(es!=null){ String t=today();
            for(Entry e:es) if(e.date.compareTo(t)<=0) out.add(e); }
        return out;
    }
    public static long current(List<Entry> es){
        Entry e=latest(es); return e==null?0:e.count;
    }
    /** Value on/before date, or -1 if none. */
    public static long valueAtOrBefore(List<Entry> es,String date){
        long v=-1;
        for(Entry e:es){ if(e.date.compareTo(date)<=0) v=e.count; else break; }
        return v;
    }
    /** Change for today: entry today vs last entry before today.
     *  Returns Long.MIN_VALUE when unknown (no entry today / no baseline). */
    public static long todayChange(List<Entry> es){
        String t=today(); long cur=-1,base=-1;
        for(Entry e:es){
            if(e.date.equals(t)) cur=e.count;
            else if(e.date.compareTo(t)<0) base=e.count;
        }
        if(cur<0||base<0) return Long.MIN_VALUE;
        return cur-base;
    }
    /** Change over last N days: latest vs value at/before (today-N);
     *  falls back to earliest entry when history is shorter.
     *  Long.MIN_VALUE when fewer than 2 entries. */
    public static long changeDays(List<Entry> es,int days){
        List<Entry> p=pastOnly(es);
        if(p.size()<2) return Long.MIN_VALUE;
        Entry last=latest(p);
        long base=valueAtOrBefore(p,daysAgo(days));
        if(base<0){
            // history shorter than the window: change since first
            // entry (never pretend it covers the full window in UI
            // aggregates by mixing — callers label it 7/30d window)
            if(p.get(0).date.equals(last.date)) return Long.MIN_VALUE;
            base=p.get(0).count;
        }
        return last.count-base;
    }
    /** True when history actually covers the whole window. */
    public static boolean coversDays(List<Entry> es,int days){
        List<Entry> p=pastOnly(es);
        return !p.isEmpty()
            &&p.get(0).date.compareTo(daysAgo(days))<=0;
    }
    /** Average daily growth over last 30 days (actual span), 0 if unknown. */
    public static double avgDailyGrowth(List<Entry> es0){
        List<Entry> es=pastOnly(es0);
        if(es.size()<2) return 0;
        Entry last=latest(es);
        String cutoff=daysAgo(30);
        Entry base=null;
        for(Entry e:es){ if(e.date.compareTo(cutoff)<=0) base=e; else break; }
        if(base==null) base=es.get(0);
        int span=daysBetween(base.date,last.date);
        if(span<=0) return 0;
        return (double)(last.count-base.count)/span;
    }
    public static final long[] MILESTONES=
        {100,500,1000,5000,10000,50000,100000,500000,1000000,5000000,
         10000000,50000000,100000000};
    public static long nextMilestone(long cur){
        for(long m:MILESTONES) if(cur<m) return m;
        long step=100000000L;
        return (cur/step+1)*step;
    }
    /** Milestones crossed going prev -> cur (upward only). */
    public static List<Long> crossedMilestones(long prev,long cur){
        List<Long> out=new ArrayList<>();
        if(prev<0||cur<=prev) return out;
        for(long m:MILESTONES) if(prev<m&&cur>=m) out.add(m);
        return out;
    }
    /** Rough BDT value per 1,000 followers by platform (estimate
     *  only — real page value depends on engagement/country/niche). */
    public static double defaultValuePer1000(String platform){
        switch(platform==null?"":platform){
            case "YouTube": return 900;
            case "Facebook": return 450;
            case "Instagram": return 650;
            case "TikTok": return 350;
            case "X": return 550;
            case "Telegram": return 300;
            default: return 250;
        }
    }
    public static long estimatedValue(Account a,long followers){
        double rate=a.valuePer1000>0?a.valuePer1000
            :defaultValuePer1000(a.platform);
        return Math.round(followers/1000.0*rate);
    }
}
