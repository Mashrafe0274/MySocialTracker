package com.mashrafe.socialtracker;

import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Backup to a user-chosen SAF folder (File Manager or Google Drive,
 * picked through the system folder picker — no storage permission,
 * no Google sign-in inside the app). Used by the Settings UI, by
 * data-change auto backup, and by the daily 9:00 pm (Asia/Dhaka)
 * alarm receiver, which runs even when the app is closed.
 *
 * Corruption guard: the new JSON is built and validated in memory
 * first, the previous backup is copied to -prev, the new file is
 * written and then read back and verified (parse + exportedAt +
 * SHA-256 checksum of the accounts payload). If verification fails
 * the previous content is written back, so a bad write can never
 * destroy the last good backup. No notification is ever posted.
 */
public class BackupManager {
    public static final String BACKUP_FILE="MySocialTracker-backup.json";
    public static final String PREV_FILE="MySocialTracker-backup-prev.json";
    private static final Object LOCK=new Object();

    public static String folderUri(Context c){
        return Prefs.sp(c).getString("backup_folder_uri","");
    }
    public static boolean hasFolder(Context c){
        return !folderUri(c).isEmpty();
    }
    /** True only if the persisted SAF grant (read+write) still exists. */
    public static boolean hasPermission(Context c){
        String uri=folderUri(c);
        if(uri.isEmpty()) return false;
        try{
            for(UriPermission p:c.getContentResolver()
                    .getPersistedUriPermissions()){
                if(p.getUri().toString().equals(uri)
                        &&p.isReadPermission()&&p.isWritePermission())
                    return true;
            }
        }catch(Exception ignored){}
        return false;
    }
    public static String folderName(Context c){
        String uri=folderUri(c);
        if(uri.isEmpty()) return "";
        try{
            Uri tree=Uri.parse(uri);
            String docId=DocumentsContract.getTreeDocumentId(tree);
            Uri docUri=DocumentsContract
                .buildDocumentUriUsingTree(tree,docId);
            try(Cursor cur=c.getContentResolver().query(docUri,
                    new String[]{DocumentsContract.Document
                        .COLUMN_DISPLAY_NAME},null,null,null)){
                if(cur!=null&&cur.moveToFirst()&&!cur.isNull(0))
                    return cur.getString(0);
            }
            String tail=docId.contains(":")
                ?docId.substring(docId.indexOf(':')+1):docId;
            return tail.isEmpty()?docId:tail;
        }catch(Exception e){ return ""; }
    }

    public static String buildBackupJson(Context c) throws Exception{
        JSONObject root=new JSONObject();
        root.put("app","My Social Tracker");
        root.put("backupVersion",2);
        root.put("exportedAt",System.currentTimeMillis());
        root.put("profileName",Prefs.profileName(c));
        root.put("profileBio",Prefs.profileBio(c));
        JSONArray accs=new JSONArray();
        for(Db.Account a:Db.get(c).accounts()){
            JSONObject o=new JSONObject();
            o.put("platform",a.platform); o.put("name",a.name);
            o.put("username",a.username); o.put("category",a.category);
            o.put("goal",a.goal); o.put("autoFetch",a.autoFetch);
            o.put("lastUpdated",a.lastUpdated);
            o.put("lastSource",a.lastSource);
            o.put("imageUrl",a.imageUrl==null?"":a.imageUrl);
            o.put("watchlist",a.watchlist);
            o.put("valuePer1000",a.valuePer1000);
            o.put("created",a.created);
            JSONArray esArr=new JSONArray();
            for(Db.Entry e:Db.get(c).entries(a.id)){
                JSONObject eo=new JSONObject();
                eo.put("date",e.date); eo.put("count",e.count);
                eo.put("source",e.source);
                esArr.put(eo);
            }
            o.put("entries",esArr);
            accs.put(o);
        }
        root.put("accounts",accs);
        root.put("checksum",sha256(accs.toString()));
        return root.toString(2);
    }
    static String sha256(String s) throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        StringBuilder hex=new StringBuilder();
        for(byte b:md.digest(s.getBytes(StandardCharsets.UTF_8)))
            hex.append(String.format("%02x",b));
        return hex.toString();
    }
    /** Parse + structural + checksum validation. Throws if corrupt. */
    public static JSONObject validate(String json) throws Exception{
        if(json==null||json.length()<10) throw new Exception("empty");
        JSONObject root=new JSONObject(json);
        if(!"My Social Tracker".equals(root.optString("app","")))
            throw new Exception("not our backup");
        JSONArray accs=root.optJSONArray("accounts");
        if(accs==null) throw new Exception("no accounts");
        String sum=root.optString("checksum","");
        if(!sum.isEmpty()&&!sum.equals(sha256(accs.toString())))
            throw new Exception("checksum mismatch");
        return root;
    }

    static Uri namedUri(Context c,String name,boolean create)
            throws Exception{
        String uriStr=folderUri(c);
        if(uriStr.isEmpty()) return null;
        Uri tree=Uri.parse(uriStr);
        String treeDocId=DocumentsContract.getTreeDocumentId(tree);
        Uri children=DocumentsContract
            .buildChildDocumentsUriUsingTree(tree,treeDocId);
        try(Cursor cur=c.getContentResolver().query(children,
                new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                null,null,null)){
            if(cur!=null) while(cur.moveToNext()){
                if(name.equals(cur.getString(1)))
                    return DocumentsContract.buildDocumentUriUsingTree(
                        tree,cur.getString(0));
            }
        }
        if(!create) return null;
        Uri parent=DocumentsContract
            .buildDocumentUriUsingTree(tree,treeDocId);
        return DocumentsContract.createDocument(c.getContentResolver(),
            parent,"application/json",name);
    }
    public static Uri backupFileUri(Context c,boolean create)
            throws Exception{
        return namedUri(c,BACKUP_FILE,create);
    }
    public static String readAll(Context c,Uri uri) throws Exception{
        try(InputStream in=c.getContentResolver().openInputStream(uri)){
            if(in==null) throw new Exception("no stream");
            ByteArrayOutputStream bos=new ByteArrayOutputStream();
            byte[] buf=new byte[16384]; int n;
            while((n=in.read(buf))!=-1){
                bos.write(buf,0,n);
                if(bos.size()>64*1024*1024)
                    throw new Exception("too large");
            }
            return new String(bos.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private static void writeAll(Context c,Uri uri,String text)
            throws Exception{
        try(OutputStream out=c.getContentResolver()
                .openOutputStream(uri,"wt")){
            if(out==null) throw new Exception("no stream");
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    /**
     * Write the latest data to the chosen folder. Records success /
     * failure + time in prefs for the Settings status line. Never
     * posts a notification. Returns true on verified success.
     */
    public static boolean writeBackup(Context c){
        synchronized(LOCK){
            try{
                if(!hasFolder(c)) return false;
                if(!hasPermission(c))
                    throw new SecurityException("permission lost");
                // Build + validate BEFORE touching the existing file.
                String json=buildBackupJson(c);
                JSONObject check=validate(json);
                long exportedAt=check.optLong("exportedAt",0);
                Uri file=backupFileUri(c,true);
                if(file==null) throw new Exception("no file");
                // Keep the previous (valid) backup as -prev.
                String old=null;
                try{
                    String cur=readAll(c,file);
                    validate(cur); // only preserve a good copy
                    old=cur;
                    Uri prev=namedUri(c,PREV_FILE,true);
                    if(prev!=null) writeAll(c,prev,old);
                }catch(Exception ignored){ old=null; }
                writeAll(c,file,json);
                // Read back and verify what actually landed.
                try{
                    JSONObject back=validate(readAll(c,file));
                    if(back.optLong("exportedAt",0)!=exportedAt)
                        throw new Exception("readback mismatch");
                }catch(Exception verifyFail){
                    // Roll back to the last good backup.
                    if(old!=null){
                        try{ writeAll(c,file,old); }
                        catch(Exception ignored){}
                    }
                    throw verifyFail;
                }
                Prefs.sp(c).edit()
                    .putLong("last_backup_at",System.currentTimeMillis())
                    .putBoolean("last_backup_ok",true)
                    .remove("last_backup_error")
                    .apply();
                return true;
            }catch(Exception e){
                Prefs.sp(c).edit()
                    .putBoolean("last_backup_ok",false)
                    .putLong("last_backup_error_at",
                        System.currentTimeMillis())
                    .putString("last_backup_error",
                        e instanceof SecurityException
                            ?"permission":"failed")
                    .apply();
                return false;
            }
        }
    }
}
