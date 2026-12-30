package com.mashrafe.socialtracker;

import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * Minimal provider for sharing report/backup files (PDF/CSV/JSON/PNG)
 * from cache or internal files without storage permission.
 * Authority: <package>.fileprovider (see AndroidManifest).
 *
 * Fixes over the old basename-only scheme:
 * - URIs name their root (cache/, files/, cache-reports/,
 *   files-reports/, shared/<token>/), so a same-named file in another
 *   root can never be served instead of the intended one. Files
 *   outside those roots are rejected instead of silently sharing an
 *   unrelated same-named cache file. Legacy basename / reports/ URIs
 *   still resolve for shares already in flight.
 * - shareFileIntent() copies the file to a unique immutable snapshot
 *   (cacheDir/shared/<token>/<name>) before sharing: the receiver can
 *   never read a half-rewritten or stale same-named report, and two
 *   shares of "my-expense-2026-12.csv" are different URIs. The
 *   original file name is preserved as the last segment.
 * - query() answers DISPLAY_NAME and SIZE; many receivers refuse or
 *   mislabel a share whose provider returns a null cursor.
 * - openFile() is read-only, rejects write modes, extra path
 *   segments, ".." and anything escaping the allowed roots
 *   (canonical-path containment, so symlinks cannot escape either).
 */
public class ShareProvider extends ContentProvider {
    @Override public boolean onCreate(){ return true; }

    /** Resolve a URI to its file, or null if it names nothing valid. */
    private File resolve(Uri uri){
        Context ctx=getContext();
        if(ctx==null||uri==null) return null;
        List<String> seg=uri.getPathSegments();
        if(seg==null||seg.isEmpty()||seg.size()>3) return null;
        for(String s:seg)
            if(s==null||s.isEmpty()||s.equals(".")||s.equals("..")
                    ||s.contains("/")||s.contains("\\")
                    ||s.indexOf('\0')>=0)
                return null;
        File root=null; String name=null;
        if(seg.size()==3&&"shared".equals(seg.get(0))){
            root=new File(new File(ctx.getCacheDir(),"shared"),seg.get(1));
            name=seg.get(2);
        }else if(seg.size()==2){
            name=seg.get(1);
            switch(seg.get(0)){
                case "cache":         root=ctx.getCacheDir(); break;
                case "files":         root=ctx.getFilesDir(); break;
                case "cache-reports":
                    root=new File(ctx.getCacheDir(),"reports"); break;
                case "files-reports":
                    root=new File(ctx.getFilesDir(),"reports"); break;
                case "reports": // legacy: cache first, then files
                    File f=new File(new File(ctx.getCacheDir(),"reports"),name);
                    if(f.isFile()) return contained(f,
                            new File(ctx.getCacheDir(),"reports"));
                    root=new File(ctx.getFilesDir(),"reports"); break;
                default: return null;
            }
        }else if(seg.size()==1){ // legacy basename: cache, then files
            name=seg.get(0);
            File f=new File(ctx.getCacheDir(),name);
            if(f.isFile()) return contained(f,ctx.getCacheDir());
            root=ctx.getFilesDir();
        }else return null;
        if(root==null||name==null) return null;
        return contained(new File(root,name),root);
    }

    /** f itself if it is a real file canonically inside root, else null. */
    private static File contained(File f,File root){
        try{
            if(!f.isFile()) return null;
            String fp=f.getCanonicalPath();
            String rp=root.getCanonicalPath();
            return fp.startsWith(rp+File.separator)?f:null;
        }catch(Exception e){
            return null;
        }
    }

    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)
            throws FileNotFoundException {
        // Read-only provider: never honour a write/truncate mode.
        if(mode!=null&&!mode.equals("r")&&!mode.equals("rt"))
            throw new FileNotFoundException("read-only: "+mode);
        File f=resolve(uri);
        if(f==null) throw new FileNotFoundException(String.valueOf(uri));
        return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri){
        String name=uri==null?null:uri.getLastPathSegment();
        return mimeFor(name==null?"":name);
    }
    public static String mimeFor(String fileName){
        String n=fileName.toLowerCase(java.util.Locale.US);
        if(n.endsWith(".pdf")) return "application/pdf";
        if(n.endsWith(".csv")) return "text/csv";
        if(n.endsWith(".json")) return "application/json";
        if(n.endsWith(".png")) return "image/png";
        if(n.endsWith(".jpg")||n.endsWith(".jpeg")) return "image/jpeg";
        if(n.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    /** DISPLAY_NAME + SIZE (receivers need both to label/save the file). */
    @Override public Cursor query(Uri u,String[] projection,String s,
                                  String[] a,String o){
        File f=resolve(u);
        if(f==null) return null;
        String[] cols=projection!=null&&projection.length>0
                ?projection
                :new String[]{OpenableColumns.DISPLAY_NAME,
                        OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(cols);
        Object[] row=new Object[cols.length];
        for(int i=0;i<cols.length;i++){
            if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))
                row[i]=f.getName();
            else if(OpenableColumns.SIZE.equals(cols[i]))
                row[i]=f.length();
            else row[i]=null;
        }
        c.addRow(row);
        return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){ return null; }
    @Override public int delete(Uri u,String s,String[] a){ return 0; }
    @Override public int update(Uri u,ContentValues v,String s,String[] a){ return 0; }

    /**
     * Root-qualified URI for a file directly in cacheDir, filesDir,
     * cacheDir/reports or filesDir/reports.
     * @throws IllegalArgumentException for a file anywhere else —
     *         copy it into one of those folders (or use
     *         shareFileIntent, which snapshots it) instead of sharing
     *         whatever same-named file happens to be in the cache.
     */
    public static Uri uriFor(Context ctx,File f){
        if(f==null) throw new IllegalArgumentException("no file");
        String root=knownRoot(ctx,f);
        if(root==null)
            throw new IllegalArgumentException(
                    "file is not in a shareable folder: "+f.getName());
        return new Uri.Builder().scheme("content")
                .authority(ctx.getPackageName()+".fileprovider")
                .appendPath(root).appendPath(f.getName()).build();
    }

    /** Root tag for f's parent folder, or null if not shareable. */
    private static String knownRoot(Context ctx,File f){
        try{
            File parent=f.getCanonicalFile().getParentFile();
            if(parent==null) return null;
            String p=parent.getPath();
            if(p.equals(ctx.getCacheDir().getCanonicalPath())) return "cache";
            if(p.equals(ctx.getFilesDir().getCanonicalPath())) return "files";
            if(p.equals(new File(ctx.getCacheDir(),"reports")
                    .getCanonicalPath())) return "cache-reports";
            if(p.equals(new File(ctx.getFilesDir(),"reports")
                    .getCanonicalPath())) return "files-reports";
        }catch(Exception ignored){}
        return null;
    }

    /**
     * Ready-to-start share intent (wrap in Intent.createChooser).
     * The file is first copied to a unique snapshot so the receiver
     * reads exactly the bytes that existed at share time — never a
     * stale same-named report or a file being rewritten — while the
     * visible name stays the original. Snapshots older than a day
     * are pruned; recent ones are kept in case a receiver is slow.
     * @throws IllegalStateException if the snapshot cannot be made
     *         (callers already toast "could not share" on failure).
     */
    public static Intent shareFileIntent(Context ctx,File f,String title){
        if(f==null||!f.isFile())
            throw new IllegalStateException("nothing to share");
        Uri uri=snapshotUri(ctx,f);
        Intent i=new Intent(Intent.ACTION_SEND);
        i.setType(mimeFor(f.getName()));
        i.putExtra(Intent.EXTRA_STREAM,uri);
        if(title!=null&&!title.isEmpty()) i.putExtra(Intent.EXTRA_SUBJECT,title);
        // ClipData + grant flag: this is what actually gives the
        // chooser's chosen app read permission for EXTRA_STREAM.
        i.setClipData(ClipData.newUri(ctx.getContentResolver(),
                f.getName(),uri));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return i;
    }

    private static Uri snapshotUri(Context ctx,File f){
        String name=f.getName().replace('/','_').replace('\\','_');
        if(name.isEmpty()||name.equals(".")||name.equals(".."))
            name="shared-file";
        File sharedRoot=new File(ctx.getCacheDir(),"shared");
        String token=System.currentTimeMillis()+"-"
                +Integer.toHexString((int)(Math.random()*0x7fffffff));
        File dir=new File(sharedRoot,token);
        File copy=new File(dir,name);
        try{
            if(!dir.mkdirs()&&!dir.isDirectory())
                throw new IllegalStateException("cannot create share folder");
            try(InputStream in=new FileInputStream(f);
                OutputStream out=new FileOutputStream(copy)){
                byte[] buf=new byte[16384]; int n;
                while((n=in.read(buf))!=-1) out.write(buf,0,n);
                out.flush();
            }
            if(copy.length()!=f.length())
                throw new IllegalStateException("share copy incomplete");
        }catch(IllegalStateException e){
            copy.delete(); dir.delete();
            throw e;
        }catch(Exception e){
            copy.delete(); dir.delete();
            throw new IllegalStateException("could not prepare share",e);
        }
        pruneSnapshots(sharedRoot,dir);
        return new Uri.Builder().scheme("content")
                .authority(ctx.getPackageName()+".fileprovider")
                .appendPath("shared").appendPath(token)
                .appendPath(name).build();
    }

    private static void pruneSnapshots(File sharedRoot,File keep){
        try{
            File[] dirs=sharedRoot.listFiles();
            if(dirs==null) return;
            long cutoff=System.currentTimeMillis()-24L*60*60*1000;
            for(File d:dirs){
                if(d.equals(keep)||d.lastModified()>cutoff) continue;
                File[] inner=d.listFiles();
                if(inner!=null) for(File x:inner) x.delete();
                d.delete();
            }
        }catch(Exception ignored){}
    }
}
