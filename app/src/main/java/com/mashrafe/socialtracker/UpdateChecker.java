package com.mashrafe.socialtracker;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Update system via GitHub Releases (Mashrafe0274/MySocialTracker),
 * asset MySocialTracker.apk. Repo may not exist yet — every failure
 * (404 / offline / rate-limit) is handled gracefully with an honest
 * message, never a crash or a fake "up to date".
 *
 * Release body must NOT show a readable changelog on GitHub:
 *   # <!--MSC1:<base64 of numbered Bangla changelog lines>-->
 * The app decodes it for the "What Is New In This Version" popup only.
 */
public class UpdateChecker {
    public static final String OWNER="Mashrafe0274", REPO="MySocialTracker",
        ASSET="MySocialTracker.apk";
    public interface Callback{ void onResult(String status,String message); }
    // status: update | latest | error

    public static String currentVersion(Context c){
        try{ return c.getPackageManager()
            .getPackageInfo(c.getPackageName(),0).versionName; }
        catch(Exception e){ return "1.0"; }
    }
    /** Pending update version, or "" if none. A pending version
     *  that is not newer than the installed one is STALE (the user
     *  already installed it) — clear it and report none, so the
     *  popup never offers the same version again. */
    public static String pendingVersion(Context c){
        String v=Prefs.sp(c).getString("pending_version","");
        if(v.isEmpty()) return "";
        if(cmpVersion(v,currentVersion(c))<=0){
            clearPending(c);
            return "";
        }
        return v;
    }
    public static void clearPending(Context c){
        Prefs.sp(c).edit()
            .remove("pending_version").remove("pending_changelog")
            .remove("pending_apk_url").remove("pending_digest")
            .remove("pending_size")
            .apply();
    }
    public static List<String> changelogItems(Context c){
        List<String> out=new ArrayList<>();
        String body=Prefs.sp(c).getString("pending_changelog","");
        String decoded=decodeChangelog(body);
        if(decoded!=null)
            for(String line:decoded.split("\n"))
                if(!line.trim().isEmpty()) out.add(line.trim());
        return out;
    }
    /** Decode MSC1 block; null if absent/invalid. */
    public static String decodeChangelog(String body){
        if(body==null||body.isEmpty()) return null;
        Matcher m=Pattern.compile("MSC1:([A-Za-z0-9+/=_\\-\\s]+?)(?:-->|$)")
            .matcher(body);
        if(!m.find()) return null;
        String b64=m.group(1).replaceAll("\\s+","")
            .replace('-','+').replace('_','/');
        while(b64.length()%4!=0) b64+="=";
        try{
            byte[] raw=java.util.Base64.getDecoder().decode(b64);
            String s=new String(raw,StandardCharsets.UTF_8).trim();
            return s.isEmpty()?null:s;
        }catch(Exception e){ return null; }
    }
    static int cmpVersion(String a,String b){ // a vs b
        String[] pa=a.replaceAll("[^0-9.]","").split("\\."),
                 pb=b.replaceAll("[^0-9.]","").split("\\.");
        int n=Math.max(pa.length,pb.length);
        for(int i=0;i<n;i++){
            int x=i<pa.length&&!pa[i].isEmpty()?Integer.parseInt(pa[i]):0;
            int y=i<pb.length&&!pb[i].isEmpty()?Integer.parseInt(pb[i]):0;
            if(x!=y) return Integer.compare(x,y);
        }
        return 0;
    }

    /** Background check. manual=true -> always report via callback.
     *  GitHub API first; if it fails for ANY reason (rate-limit 403,
     *  timeout, blocked api.github.com) fall back to the plain
     *  github.com/releases/latest redirect, which needs no API quota.
     *  Only if both fail is it reported as an internet error. */
    public static void check(Context ctx,boolean manual,Callback cb){
        if(!CHECKING.compareAndSet(false,true)){
            if(manual&&cb!=null) cb.onResult("error",Prefs.bn(ctx)
                ?"Update চেক চলছে…":"Update check already running…");
            return;
        }
        final Context app=ctx.getApplicationContext();
        new Thread(()->{ try{
            boolean bn=Prefs.bn(app);
            if(checkViaApi(app,manual,cb,bn)) return;
            if(checkViaRedirect(app,manual,cb,bn)) return;
            finish(app,manual,cb,"error",bn
                ?"Update চেক করা যায়নি — Internet চালু আছে কিনা দেখে আবার চেষ্টা করুন।"
                :"Could not check for updates — check your internet and try again.");
            }finally{ CHECKING.set(false); }
        },"update-check").start();
    }
    private static boolean checkViaApi(Context app,boolean manual,
                                       Callback cb,boolean bn){
        try{
            HttpURLConnection con=(HttpURLConnection)new URL(
                "https://api.github.com/repos/"+OWNER+"/"+REPO
                +"/releases/latest").openConnection();
            con.setConnectTimeout(10000); con.setReadTimeout(12000);
            con.setRequestProperty("Accept","application/vnd.github+json");
            con.setRequestProperty("User-Agent","MySocialTracker");
            int code=con.getResponseCode();
            if(code<200||code>=300) return false; // 403 rate-limit etc.
            StringBuilder sb=new StringBuilder();
            try(BufferedReader br=new BufferedReader(new InputStreamReader(
                    con.getInputStream(),StandardCharsets.UTF_8))){
                char[] buf=new char[8192]; int n;
                while((n=br.read(buf))!=-1) sb.append(buf,0,n);
            }
            JSONObject rel=new JSONObject(sb.toString());
            String tag=rel.optString("tag_name","");
            Matcher vm=Pattern.compile("(\\d+(?:\\.\\d+)*)").matcher(tag);
            String ver=vm.find()?vm.group(1):"";
            if(ver.isEmpty()) return false;
            String apkUrl="",digest=""; long apkSize=0;
            JSONArray assets=rel.optJSONArray("assets");
            if(assets!=null) for(int i=0;i<assets.length();i++){
                JSONObject a=assets.optJSONObject(i);
                if(a!=null&&ASSET.equals(a.optString("name"))){
                    apkUrl=a.optString("browser_download_url","");
                    digest=a.optString("digest","");
                    apkSize=a.optLong("size",0);
                }
            }
            if(apkUrl.isEmpty())
                apkUrl="https://github.com/"+OWNER+"/"+REPO
                    +"/releases/download/"+Uri.encode(tag)+"/"+ASSET;
            finishWithVersion(app,manual,cb,bn,ver,
                rel.optString("body",""),apkUrl,digest,apkSize);
            return true;
        }catch(Exception e){ return false; }
    }
    private static boolean checkViaRedirect(Context app,boolean manual,
                                            Callback cb,boolean bn){
        try{
            HttpURLConnection con=(HttpURLConnection)new URL(
                "https://github.com/"+OWNER+"/"+REPO+"/releases/latest")
                .openConnection();
            con.setConnectTimeout(10000); con.setReadTimeout(12000);
            con.setInstanceFollowRedirects(false);
            con.setRequestProperty("User-Agent","MySocialTracker");
            int code=con.getResponseCode();
            String loc=con.getHeaderField("Location");
            if(loc==null||code<300||code>=400) return false;
            Matcher tm=Pattern.compile("/releases/tag/([^/?#]+)").matcher(loc);
            if(!tm.find()) return false;
            String tag=Uri.decode(tm.group(1));
            Matcher vm=Pattern.compile("(\\d+(?:\\.\\d+)*)").matcher(tag);
            String ver=vm.find()?vm.group(1):"";
            if(ver.isEmpty()) return false;
            String apkUrl="https://github.com/"+OWNER+"/"+REPO
                +"/releases/download/"+Uri.encode(tag)+"/"+ASSET;
            // changelog body is not on the redirect path; popup falls
            // back to its generic line, download still verifies
            // package + version + signature before installing.
            finishWithVersion(app,manual,cb,bn,ver,"",apkUrl,"",0);
            return true;
        }catch(Exception e){ return false; }
    }
    private static void finishWithVersion(Context app,boolean manual,
            Callback cb,boolean bn,String ver,String body,String apkUrl,
            String digest,long apkSize){
        Prefs.sp(app).edit()
            .putLong("last_update_check",System.currentTimeMillis()).apply();
        String status,msg;
        if(cmpVersion(ver,currentVersion(app))>0){
            // keep an earlier API-fetched changelog for same version
            String oldBody=ver.equals(Prefs.sp(app)
                .getString("pending_version",""))
                ?Prefs.sp(app).getString("pending_changelog",""):"";
            Prefs.sp(app).edit()
                .putString("pending_version",ver)
                .putString("pending_changelog",
                    body.isEmpty()?oldBody:body)
                .putString("pending_apk_url",apkUrl)
                .putString("pending_digest",digest)
                .putLong("pending_size",apkSize)
                .apply();
            status="update";
            msg=(bn?"নতুন Version ":"New version ")+ver
                +(bn?" পাওয়া গেছে!":" available!");
            if(!manual&&!ver.equals(
                    Prefs.sp(app).getString("notified_version",""))){
                Prefs.sp(app).edit()
                    .putString("notified_version",ver).apply();
                Prefs.notify(app,Prefs.CH_UPDATES,7401,
                    "My Social Tracker "+ver,msg);
            }
        }else{
            clearPending(app);
            status="latest";
            msg=bn?"আপনি সর্বশেষ Version ব্যবহার করছেন (v"
                    +currentVersion(app)+")।"
                  :"You are on the latest version (v"
                    +currentVersion(app)+").";
        }
        finish(app,manual,cb,status,msg);
    }
    private static void finish(Context app,boolean manual,Callback cb,
                               String status,String msg){
        if(cb!=null) cb.onResult(status,msg);
    }

    public interface DownloadCb{
        void onProgress(int pct); void onDone(File apk,String error);
    }
    private static volatile HttpURLConnection activeDownload;
    private static volatile boolean downloadCancelled;
    private static final java.util.concurrent.atomic.AtomicBoolean
        DOWNLOADING=new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final java.util.concurrent.atomic.AtomicBoolean
        CHECKING=new java.util.concurrent.atomic.AtomicBoolean(false);
    /** Cancel an in-flight update download. The partial (.part)
     *  file is kept, so tapping Update again RESUMES from where it
     *  stopped (HTTP Range) instead of starting over. */
    public static void cancelDownload(){
        downloadCancelled=true;
        HttpURLConnection c=activeDownload;
        if(c!=null) try{ c.disconnect(); }catch(Exception ignored){}
    }
    /** Download pending APK with progress; verify zip + package +
     *  version + signing certificate matches installed app. */
    public static void download(Context ctx,DownloadCb cb){
        if(!DOWNLOADING.compareAndSet(false,true)){
            if(cb!=null) cb.onDone(null,Prefs.bn(ctx)
                ?"Download চলছে…":"Download already running…");
            return;
        }
        downloadCancelled=false;
        final Context app=ctx.getApplicationContext();
        new Thread(()->{
            boolean bn=Prefs.bn(app);
            File outFile=null;
            try{
                // never download a version that is not newer
                if(pendingVersion(app).isEmpty()){
                    if(cb!=null) cb.onDone(null,bn
                        ?"আপনি সর্বশেষ Version ব্যবহার করছেন (v"
                            +currentVersion(app)+")।"
                        :"You are already on the latest version (v"
                            +currentVersion(app)+").");
                    return;
                }
                String url=Prefs.sp(app).getString("pending_apk_url","");
                if(url.isEmpty()) throw new Exception("no download url");
                File dir=new File(app.getFilesDir(),"updates");
                if(!dir.exists()) dir.mkdirs();
                File out=new File(dir,ASSET); outFile=out;
                File part=new File(dir,ASSET+".part");
                // Resume only a partial of THIS pending version.
                String ver=pendingVersion(app);
                if(!ver.equals(Prefs.sp(app)
                        .getString("part_version",""))){
                    part.delete();
                    Prefs.sp(app).edit()
                        .putString("part_version",ver).apply();
                }
                long have=part.exists()?part.length():0;
                long expected=Prefs.sp(app).getLong("pending_size",0);
                if(expected>0&&have>=expected){ part.delete(); have=0; }
                HttpURLConnection con=(HttpURLConnection)
                    new URL(url).openConnection();
                con.setConnectTimeout(15000); con.setReadTimeout(60000);
                con.setInstanceFollowRedirects(true);
                con.setRequestProperty("User-Agent","MySocialTracker");
                if(have>0)
                    con.setRequestProperty("Range","bytes="+have+"-");
                activeDownload=con;
                int code=con.getResponseCode();
                if(code<200||code>=300)
                    throw new Exception("HTTP "+code);
                boolean append=have>0&&code==206;
                if(!append) have=0; // server ignored Range: restart
                long total=expected>0?expected
                    :(con.getContentLengthLong()>0
                        ?have+con.getContentLengthLong():0);
                long done=have;
                if(cb!=null&&total>0)
                    cb.onProgress((int)(done*100/total));
                try(InputStream in=con.getInputStream();
                    FileOutputStream fos=new FileOutputStream(part,append)){
                    byte[] buf=new byte[16384]; int n,lastPct=-1;
                    while((n=in.read(buf))!=-1){
                        if(downloadCancelled)
                            throw new Exception("cancelled");
                        fos.write(buf,0,n); done+=n;
                        if(total>0&&cb!=null){
                            int pct=(int)Math.min(100,done*100/total);
                            if(pct!=lastPct){ lastPct=pct; cb.onProgress(pct); }
                        }
                    }
                }
                if(total>0&&done<total)
                    throw new Exception("incomplete"); // .part kept
                if(out.exists()) out.delete();
                if(!part.renameTo(out))
                    throw new Exception("rename failed");
                String err=verify(app,out);
                if(err!=null){
                    out.delete();
                    Prefs.sp(app).edit().remove("part_version").apply();
                    if(cb!=null)cb.onDone(null,err); return;
                }
                Prefs.sp(app).edit().remove("part_version").apply();
                if(cb!=null) cb.onDone(out,null);
            }catch(Exception e){
                // Keep the .part file: next Update resumes it.
                // (Only a verified-bad complete file is deleted.)
                if(cb!=null) cb.onDone(null,downloadCancelled
                    ?(bn?"Download বাতিল করা হয়েছে।":"Download cancelled.")
                    :(bn?"Download করা যায়নি। Internet দেখে আবার চেষ্টা করুন।"
                        :"Download failed. Check internet and try again."));
            }finally{
                activeDownload=null; DOWNLOADING.set(false);
            }
        },"update-download").start();
    }
    private static String verify(Context app,File apk){
        boolean bn=Prefs.bn(app);
        try{
            // exact size from the GitHub release asset
            long expectedSize=Prefs.sp(app).getLong("pending_size",0);
            if(expectedSize>0&&apk.length()!=expectedSize)
                return bn?"Download করা File-এর Size মিলেনি। আবার চেষ্টা করুন।"
                         :"Downloaded file size does not match. Try again.";
            if(apk.length()<10000)
                return bn?"Download করা File ঠিক নেই। আবার চেষ্টা করুন।"
                         :"Downloaded file looks incomplete. Try again.";
            // SHA-256 digest from GitHub when provided ("sha256:...")
            String digest=Prefs.sp(app).getString("pending_digest","");
            if(digest.startsWith("sha256:")){
                MessageDigest md=MessageDigest.getInstance("SHA-256");
                try(InputStream in=new java.io.FileInputStream(apk)){
                    byte[] buf=new byte[16384]; int n;
                    while((n=in.read(buf))!=-1) md.update(buf,0,n);
                }
                StringBuilder hex=new StringBuilder();
                for(byte b:md.digest()) hex.append(String.format("%02x",b));
                if(!hex.toString().equalsIgnoreCase(digest.substring(7)))
                    return bn?"Download করা File ঠিক নেই (SHA-256 মিলেনি)। আবার চেষ্টা করুন।"
                             :"Downloaded file failed SHA-256 check. Try again.";
            }
            PackageManager pm=app.getPackageManager();
            PackageInfo info=pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                PackageManager.GET_SIGNING_CERTIFICATES);
            if(info==null||!app.getPackageName().equals(info.packageName))
                return bn?"এই File এই App-এর Update নয়।"
                         :"This file is not an update for this app.";
            long newCode=Build.VERSION.SDK_INT>=28?info.getLongVersionCode()
                :info.versionCode;
            PackageInfo cur=pm.getPackageInfo(app.getPackageName(),
                PackageManager.GET_SIGNING_CERTIFICATES);
            long curCode=Build.VERSION.SDK_INT>=28?cur.getLongVersionCode()
                :cur.versionCode;
            if(newCode<=curCode)
                return bn?"এই Version নতুন নয়।":"This version is not newer.";
            // versionName must match the release tag we offered
            String pending=pendingVersion(app);
            if(!pending.isEmpty()&&info.versionName!=null
                    &&cmpVersion(info.versionName,pending)!=0)
                return bn?"Update-এর Version মিলেনি — Install করা হবে না।"
                         :"Update version does not match the release.";
            // Same signer required for in-place update.
            java.util.Set<String> a=certHashes(info),b=certHashes(cur);
            if(a.isEmpty()||b.isEmpty()
                    ||java.util.Collections.disjoint(a,b))
                return bn?"Update-এর Signature মিলেনি — Install করা যাবে না।"
                         :"Update signature does not match — cannot install.";
            return null;
        }catch(Exception e){
            return bn?"Update File যাচাই করা যায়নি।"
                     :"Could not verify the update file.";
        }
    }
    private static java.util.Set<String> certHashes(PackageInfo info){
        java.util.Set<String> out=new java.util.HashSet<>();
        try{
            Signature[] sigs=null;
            if(info.signingInfo!=null)
                sigs=info.signingInfo.getApkContentsSigners();
            if(sigs!=null) for(Signature s:sigs){
                MessageDigest md=MessageDigest.getInstance("SHA-256");
                StringBuilder hex=new StringBuilder();
                for(byte b:md.digest(s.toByteArray()))
                    hex.append(String.format("%02x",b));
                out.add(hex.toString());
            }
        }catch(Exception ignored){}
        return out;
    }
    /** Launch installer; returns false if install permission needed. */
    public static boolean install(Context ctx,File apk){
        if(Build.VERSION.SDK_INT>=26
                &&!ctx.getPackageManager().canRequestPackageInstalls()){
            try{
                ctx.startActivity(new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:"+ctx.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }catch(Exception ignored){}
            return false;
        }
        Uri uri;
        try{
            uri=ShareProvider.uriFor(ctx,apk.getParentFile()!=null
                &&apk.getParentFile().getName().equals("updates")
                ?copyToFiles(ctx,apk):apk);
        }catch(Exception e){ return false; }
        Intent i=new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri,"application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            |Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
        return true;
    }
    private static File copyToFiles(Context ctx,File apk){
        // ShareProvider serves files/ root; updates/ subfolder is not a
        // known root, so stage the verified APK at files root.
        File dest=new File(ctx.getFilesDir(),ASSET);
        try(InputStream in=new java.io.FileInputStream(apk);
            FileOutputStream out=new FileOutputStream(dest)){
            byte[] buf=new byte[16384]; int n;
            while((n=in.read(buf))!=-1) out.write(buf,0,n);
        }catch(Exception e){ return apk; }
        return dest;
    }
}
