package com.gipril.mediasaver;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/** Puts finished files in Downloads/Media Downloader and opens, shares or deletes them. */
final class Files {
    static final String DIR = "Media Downloader", OLD = "MediaSaver";

    static String mime(String n) {
        n = n.toLowerCase();
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".mp4") || n.endsWith(".m4v")) return "video/mp4";
        if (n.endsWith(".3gp")) return "video/3gpp";
        if (n.endsWith(".mov")) return "video/quicktime";
        if (n.endsWith(".webm")) return "video/webm";
        if (n.endsWith(".mkv")) return "video/x-matroska";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".m4a")) return "audio/mp4";
        if (n.endsWith(".aac")) return "audio/aac";
        if (n.endsWith(".wav")) return "audio/x-wav";
        if (n.endsWith(".flac")) return "audio/flac";
        if (n.endsWith(".opus") || n.endsWith(".ogg") || n.endsWith(".oga")) return "audio/ogg";
        if (n.endsWith(".srt")) return "application/x-subrip";
        return "application/octet-stream";
    }

    static boolean media(String m) { return m.startsWith("video") || m.startsWith("audio") || m.startsWith("image"); }

    static JSONObject save(Context c, InputStream in, String name, String mt) throws Exception {
        long n = 0;
        String uri;
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = c.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mt);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/" + DIR);
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new Exception("تعذّر الحفظ في Downloads");
            try { n = pipe(in, cr.openOutputStream(u)); }
            catch (Exception e) { try { cr.delete(u, null, null); } catch (Throwable t) { } throw e; }
            v = new ContentValues(); v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(u, v, null, null);
            uri = u.toString();
        } else {
            File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), DIR);
            d.mkdirs();
            File f = new File(d, name);
            int dot = name.lastIndexOf('.');
            for (int k = 1; f.exists(); k++) f = new File(d, dot > 0 ? name.substring(0, dot) + " (" + k + ")" + name.substring(dot) : name + " (" + k + ")");
            n = pipe(in, new FileOutputStream(f));
            final String[] got = {Uri.fromFile(f).toString()};
            final CountDownLatch l = new CountDownLatch(1);
            MediaScannerConnection.scanFile(c, new String[]{f.getAbsolutePath()}, new String[]{mt}, (p, u) -> { if (u != null) got[0] = u.toString(); l.countDown(); });
            l.await(5, TimeUnit.SECONDS);
            uri = got[0];
        }
        return new JSONObject().put("name", name).put("mime", mt).put("uri", uri).put("size", n);
    }

    static JSONObject save(Context c, File f) throws Exception { return save(c, new FileInputStream(f), f.getName(), mime(f.getName())); }

    /** A file another app shared to us. */
    static JSONObject saveShared(Context c, Uri src) throws Exception {
        String mt = c.getContentResolver().getType(src), nm = null;
        Cursor q = null;
        try { q = c.getContentResolver().query(src, new String[]{"_display_name"}, null, null, null); if (q != null && q.moveToFirst()) nm = q.getString(0); } catch (Throwable t) { } finally { if (q != null) q.close(); }
        String ext = mt == null ? ".jpg" : mt.startsWith("video") ? ".mp4" : mt.contains("png") ? ".png" : mt.contains("webp") ? ".webp" : mt.contains("gif") ? ".gif" : ".jpg";
        if (nm == null || nm.length() == 0) nm = "shared_" + System.currentTimeMillis() + ext;
        InputStream in = c.getContentResolver().openInputStream(src);
        if (in == null) throw new Exception("تعذّر قراءة الملف");
        return save(c, in, nm, mt == null ? mime(nm) : mt);
    }

    static long pipe(InputStream in, OutputStream out) throws Exception {
        long n = 0;
        try { byte[] b = new byte[65536]; int k; while ((k = in.read(b)) > 0) { out.write(b, 0, k); n += k; } }
        finally { try { in.close(); } catch (Throwable t) { } out.close(); }
        return n;
    }

    static boolean exists(Context c, String uri) {
        try { c.getContentResolver().openFileDescriptor(Uri.parse(uri), "r").close(); return true; } catch (Throwable t) { return false; }
    }

    static boolean delete(Context c, String uri) {
        try {
            Uri u = Uri.parse(uri);
            if ("file".equals(u.getScheme())) return new File(u.getPath()).delete();
            return c.getContentResolver().delete(u, null, null) > 0;
        } catch (Throwable t) { return false; }
    }

    static Intent view(String uri, String mime) {
        relax();
        return new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    static Intent share(java.util.ArrayList<Uri> us, String mime) {
        relax();
        Intent i = new Intent(us.size() > 1 ? Intent.ACTION_SEND_MULTIPLE : Intent.ACTION_SEND).setType(mime);
        if (us.size() > 1) i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, us); else i.putExtra(Intent.EXTRA_STREAM, us.get(0));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return Intent.createChooser(i, "شارك");
    }

    /** Only matters below Android 10, where a file the scanner missed keeps a file:// address. */
    static void relax() { try { android.os.StrictMode.setVmPolicy(new android.os.StrictMode.VmPolicy.Builder().build()); } catch (Throwable t) { } }
}
