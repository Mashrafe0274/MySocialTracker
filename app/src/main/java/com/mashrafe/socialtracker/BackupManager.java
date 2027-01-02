package com.mashrafe.socialtracker;

import android.content.Context;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Backup to a user-chosen SAF folder (File Manager or Google Drive,
 * picked through the system folder picker — no storage permission,
 * no Google sign-in inside the app). Used by the Settings UI, by
 * data-change auto backup, and by the daily 9:00 pm (Asia/Dhaka)
 * alarm receiver, which runs even when the app is closed.
 *
 * Single-file rule (v2.5): the chosen folder holds ONE backup file,
 * {@link #BACKUP_FILE}. Every backup (manual Refresh, data-change
 * auto backup and the daily 9:00 pm auto backup) overwrites that
 * same document in place ("wt"); no new timestamp file is created
 * and nothing is deleted, so Google Drive is not asked to upload a
 * brand-new file (with its upload notification) again and again.
 * The old separate "-prev" copy is gone.
 *
 * Corruption guard inside that one file: the file is a small JSON
 * container holding TWO slots. The new backup goes into one slot,
 * the previous good backup stays in the other slot, each slot is a
 * complete payload string with its own SHA-256 (and the payload
 * itself carries an accounts checksum). The new payload and the
 * whole container are built and validated in memory BEFORE the
 * file is touched; after writing, the file is read back and the
 * active slot must verify (checksum + exact payload) or the previous
 * file content is written back to the same file. If even that
 * rollback fails (or the write dies halfway), the previous good
 * payload is also kept in app-private storage
 * ("last-good-backup.json", never in the backup folder), so it
 * stays restorable. Restore picks the active slot, falls back to
 * the other slot if the active one is corrupt, and still reads
 * legacy backups: the old plain format, the old "-prev" file and
 * old timestamp-named files (read-only migration — legacy files
 * are never created, written or deleted by this version).
 * No notification is ever posted for a backup.
 */
public class BackupManager {
    public static final String BACKUP_FILE="MySocialTracker-backup.json";
    /** Legacy v2.2–v2.4 second file. Read-only migration source now;
     *  never created or written any more. */
    public static final String PREV_FILE="MySocialTracker-backup-prev.json";
    private static final String INTERNAL_FILE="last-good-backup.json";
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

    // ---------- payload (one backup generation) ----------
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
    /** Parse + structural + checksum validation of one payload. */
    private static JSONObject validatePayload(JSONObject root)
            throws Exception{
        if(!"My Social Tracker".equals(root.optString("app","")))
            throw new Exception("not our backup");
        JSONArray accs=root.optJSONArray("accounts");
        if(accs==null) throw new Exception("no accounts");
        String sum=root.optString("checksum","");
        if(!sum.isEmpty()&&!sum.equals(sha256(accs.toString())))
            throw new Exception("checksum mismatch");
        return root;
    }

    // ---------- single-file two-slot container ----------
    private static boolean isContainer(JSONObject root){
        return root.optJSONObject("slots")!=null;
    }
    /** Valid payload string stored in one slot, or null. The slot
     *  SHA-256 (over the exact stored string) must match when
     *  present, and the payload itself must validate. */
    private static String slotPayload(JSONObject root,String slot){
        try{
            JSONObject slots=root.optJSONObject("slots");
            if(slots==null) return null;
            String text=slots.optString(slot,"");
            if(text.length()<10) return null;
            JSONObject sums=root.optJSONObject("slotSha256");
            String sum=sums==null?"":sums.optString(slot,"");
            if(!sum.isEmpty()&&!sum.equals(sha256(text)))
                return null;
            validatePayload(new JSONObject(text));
            return text;
        }catch(Exception e){ return null; }
    }
    private static String otherSlot(String slot){
        return "a".equals(slot)?"b":"a";
    }
    /**
     * Best valid payload inside any backup text: the container's
     * active slot, else its other slot, else a legacy plain
     * payload (old main file / "-prev" / timestamp file).
     * Throws if nothing valid is inside.
     */
    public static String extractPayload(String json) throws Exception{
        if(json==null||json.length()<10) throw new Exception("empty");
        JSONObject root=new JSONObject(json);
        if(isContainer(root)){
            String active=root.optString("activeSlot","a");
            String text=slotPayload(root,active);
            if(text==null) text=slotPayload(root,otherSlot(active));
            if(text==null) throw new Exception("no valid slot");
            return text;
        }
        validatePayload(root);
        return json;
    }
    /** Strict: the container's ACTIVE slot only (write read-back
     *  verification must not silently accept the old slot). */
    private static String extractActivePayload(String json)
            throws Exception{
        if(json==null||json.length()<10) throw new Exception("empty");
        JSONObject root=new JSONObject(json);
        if(isContainer(root)){
            String text=slotPayload(root,
                root.optString("activeSlot","a"));
            if(text==null) throw new Exception("active slot invalid");
            return text;
        }
        validatePayload(root);
        return json;
    }
    /**
     * Validate any backup text (new container or legacy plain /
     * timestamp / "-prev" file) and return the payload to restore.
     * Throws if corrupt — a bad file can never wipe current data.
     */
    public static JSONObject validate(String json) throws Exception{
        return new JSONObject(extractPayload(json));
    }
    /** Wrap new + previous-good payloads into the one file. The new
     *  payload goes into the slot opposite the previous good one,
     *  so the previous generation stays untouched in its slot. */
    private static String buildContainer(String newPayload,
            String prevPayload,String prevGoodSlot) throws Exception{
        String active=prevGoodSlot==null?"a":otherSlot(prevGoodSlot);
        String other=otherSlot(active);
        JSONObject slots=new JSONObject();
        slots.put(active,newPayload);
        slots.put(other,prevPayload==null?newPayload:prevPayload);
        JSONObject sums=new JSONObject();
        sums.put("a",sha256(slots.getString("a")));
        sums.put("b",sha256(slots.getString("b")));
        JSONObject root=new JSONObject();
        root.put("app","My Social Tracker");
        root.put("backupVersion",3);
        root.put("format","single-file-two-slots");
        root.put("activeSlot",active);
        root.put("updatedAt",
            new JSONObject(newPayload).optLong("exportedAt",0));
        root.put("slots",slots);
        root.put("slotSha256",sums);
        return root.toString(2);
    }

    // ---------- folder documents ----------
    private static Map<String,Uri> children(Context c) throws Exception{
        Map<String,Uri> out=new LinkedHashMap<>();
        String uriStr=folderUri(c);
        if(uriStr.isEmpty()) return out;
        Uri tree=Uri.parse(uriStr);
        String treeDocId=DocumentsContract.getTreeDocumentId(tree);
        Uri kids=DocumentsContract
            .buildChildDocumentsUriUsingTree(tree,treeDocId);
        try(Cursor cur=c.getContentResolver().query(kids,
                new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                null,null,null)){
            if(cur!=null) while(cur.moveToNext()){
                String name=cur.getString(1);
                if(name!=null&&!out.containsKey(name))
                    out.put(name,DocumentsContract
                        .buildDocumentUriUsingTree(tree,cur.getString(0)));
            }
        }
        return out;
    }
    static Uri namedUri(Context c,String name,boolean create)
            throws Exception{
        Uri found=children(c).get(name);
        if(found!=null||!create) return found;
        String uriStr=folderUri(c);
        if(uriStr.isEmpty()) return null;
        Uri tree=Uri.parse(uriStr);
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,
            DocumentsContract.getTreeDocumentId(tree));
        return DocumentsContract.createDocument(c.getContentResolver(),
            parent,"application/json",name);
    }
    public static Uri backupFileUri(Context c,boolean create)
            throws Exception{
        return namedUri(c,BACKUP_FILE,create);
    }
    /** Legacy backup names from older versions ("-prev" and
     *  timestamp-named files). Migration reads only. */
    private static boolean isLegacyBackupName(String name){
        if(name==null||BACKUP_FILE.equals(name)) return false;
        String n=name.toLowerCase(Locale.US);
        return n.endsWith(".json")
            &&(n.startsWith("mysocialtracker-backup-")
                ||n.startsWith("mysocialtracker_backup")
                ||n.startsWith("my-social-tracker-backup"));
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
        // "wt" truncates and rewrites the SAME document in place.
        try(OutputStream out=c.getContentResolver()
                .openOutputStream(uri,"wt")){
            if(out==null) throw new Exception("no stream");
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    // ---------- app-private last-good mirror ----------
    private static void saveInternal(Context c,String payload){
        try{
            validatePayload(new JSONObject(payload));
            File tmp=new File(c.getFilesDir(),INTERNAL_FILE+".tmp");
            try(FileOutputStream out=new FileOutputStream(tmp)){
                out.write(payload.getBytes(StandardCharsets.UTF_8));
            }
            File dst=new File(c.getFilesDir(),INTERNAL_FILE);
            if(!tmp.renameTo(dst)){
                try(FileOutputStream out=new FileOutputStream(dst)){
                    out.write(payload.getBytes(StandardCharsets.UTF_8));
                }
                tmp.delete();
            }
        }catch(Exception ignored){}
    }
    private static String readInternal(Context c){
        try{
            File f=new File(c.getFilesDir(),INTERNAL_FILE);
            if(!f.isFile()) return null;
            try(InputStream in=new FileInputStream(f)){
                ByteArrayOutputStream bos=new ByteArrayOutputStream();
                byte[] buf=new byte[16384]; int n;
                while((n=in.read(buf))!=-1) bos.write(buf,0,n);
                String text=new String(bos.toByteArray(),
                    StandardCharsets.UTF_8);
                return extractPayload(text);
            }
        }catch(Exception e){ return null; }
    }

    /** Newest valid legacy payload in the folder, or null. */
    private static String newestLegacyPayload(Context c){
        String best=null; long bestAt=-1;
        try{
            for(Map.Entry<String,Uri> e:children(c).entrySet()){
                if(!isLegacyBackupName(e.getKey())) continue;
                try{
                    String payload=extractPayload(readAll(c,e.getValue()));
                    long at=new JSONObject(payload)
                        .optLong("exportedAt",0);
                    if(at>bestAt){ bestAt=at; best=payload; }
                }catch(Exception ignored){}
            }
        }catch(Exception ignored){}
        return best;
    }

    /**
     * Payload to restore, or null if none: the single backup file
     * (active slot, else the other slot); if that file is missing
     * or corrupt, the newest valid legacy "-prev"/timestamp file
     * or the app-private last-good mirror, whichever is newer.
     */
    public static String readBestBackupJson(Context c){
        try{
            Uri file=backupFileUri(c,false);
            if(file!=null){
                try{ return extractPayload(readAll(c,file)); }
                catch(Exception ignored){ /* fall through */ }
            }
        }catch(Exception ignored){}
        String legacy=newestLegacyPayload(c);
        String internal=readInternal(c);
        if(legacy==null) return internal;
        if(internal==null) return legacy;
        try{
            long la=new JSONObject(legacy).optLong("exportedAt",0);
            long ia=new JSONObject(internal).optLong("exportedAt",0);
            return ia>la?internal:legacy;
        }catch(Exception e){ return legacy; }
    }

    /**
     * Overwrite the ONE backup file with the latest data. Records
     * success / failure + time in prefs for the Settings status
     * line. Never posts a notification, never creates a second
     * (timestamp/"-prev") file, never deletes anything. Returns
     * true on verified success.
     */
    public static boolean writeBackup(Context c){
        synchronized(LOCK){
            try{
                if(!hasFolder(c)) return false;
                if(!hasPermission(c))
                    throw new SecurityException("permission lost");
                // Build + validate the new payload BEFORE touching
                // the existing file.
                String newPayload=buildBackupJson(c);
                validatePayload(new JSONObject(newPayload));
                // Previous good generation + its slot, from the
                // existing single file (container or legacy plain);
                // if that is missing/corrupt, migrate the newest
                // legacy "-prev"/timestamp payload into the file.
                Uri file=backupFileUri(c,false);
                String oldRaw=null,prevPayload=null,prevGoodSlot=null;
                boolean oldRawValid=false;
                if(file!=null){
                    try{
                        oldRaw=readAll(c,file);
                        JSONObject old=new JSONObject(oldRaw);
                        if(isContainer(old)){
                            String active=old.optString("activeSlot","a");
                            prevPayload=slotPayload(old,active);
                            if(prevPayload!=null) prevGoodSlot=active;
                            else{
                                prevPayload=slotPayload(old,
                                    otherSlot(active));
                                if(prevPayload!=null)
                                    prevGoodSlot=otherSlot(active);
                            }
                        }else{
                            validatePayload(old);
                            prevPayload=oldRaw;
                        }
                        oldRawValid=prevPayload!=null;
                    }catch(Exception ignored){
                        prevPayload=null; prevGoodSlot=null;
                    }
                }
                if(prevPayload==null)
                    prevPayload=newestLegacyPayload(c);
                // Keep the previous good payload restorable even if
                // the overwrite dies halfway (app-private mirror,
                // not in the backup folder). First-ever backup:
                // mirror the new payload instead.
                saveInternal(c,prevPayload==null?newPayload:prevPayload);
                // Build + validate the whole container in memory:
                // active slot must be the new payload, the other
                // slot must hold a valid previous generation.
                String container=buildContainer(newPayload,
                    prevPayload,prevGoodSlot);
                JSONObject check=new JSONObject(container);
                String active=check.optString("activeSlot","a");
                if(slotPayload(check,active)==null
                        ||slotPayload(check,otherSlot(active))==null
                        ||!newPayload.equals(
                            extractActivePayload(container)))
                    throw new Exception("container invalid");
                // Create the single file only if it does not exist
                // yet; afterwards always overwrite the same document.
                if(file==null) file=backupFileUri(c,true);
                if(file==null) throw new Exception("no file");
                try{
                    writeAll(c,file,container);
                    // Read back: the ACTIVE slot that actually
                    // landed must be this new backup, checksums ok.
                    if(!newPayload.equals(
                            extractActivePayload(readAll(c,file))))
                        throw new Exception("readback mismatch");
                }catch(Exception writeOrVerifyFail){
                    // Roll the same file back to its previous
                    // content; if that also fails, the previous
                    // good payload remains restorable from the
                    // app-private mirror / legacy files.
                    if(oldRawValid){
                        try{
                            writeAll(c,file,oldRaw);
                            extractPayload(readAll(c,file));
                        }catch(Exception ignored){}
                    }
                    throw writeOrVerifyFail;
                }
                saveInternal(c,newPayload);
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
