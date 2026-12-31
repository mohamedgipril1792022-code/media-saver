package com.gipril.mediasaver;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads pictures for links and files, off the main thread, with a memory and disk cache. */
final class Thumbs {
    static final ExecutorService pool = Executors.newFixedThreadPool(4);
    static final Handler ui = new Handler(Looper.getMainLooper());
    static final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>((int) Math.min(48 << 20, Runtime.getRuntime().maxMemory() / 8)) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };

    static void job(ThumbView v, Job j) {
        v.icon(j.audio() ? R.drawable.ic_music : j.image() ? R.drawable.ic_image : R.drawable.ic_play);
        load(v, j.thumb, j.state == Job.DONE ? j.uri() : "", j.mime(), 360);
    }

    static void load(final ThumbView v, final String web, final String file, final String mime, final int px) {
        final String key = (web.length() > 0 ? web : file) + "@" + px;
        if (key.equals(v.key)) return;
        v.key = key;
        Bitmap m = mem.get(key);
        v.set(m);
        if (m != null || (web.length() == 0 && file.length() == 0)) return;
        final Context c = v.getContext().getApplicationContext();
        pool.execute(() -> {
            Bitmap b = web.length() > 0 ? web(c, web, px) : null;
            if (b == null && file.length() > 0) b = local(c, Uri.parse(file), mime, px);
            if (b == null) return;
            mem.put(key, b);
            final Bitmap r = b;
            ui.post(() -> { if (key.equals(v.key)) v.set(r); });
        });
    }

    static Bitmap web(Context c, String url, int px) {
        try {
            File d = new File(c.getCacheDir(), "thumbs"); d.mkdirs();
            File f = new File(d, Integer.toHexString(url.hashCode()) + "_" + url.length());
            if (!f.exists()) {
                File t = new File(d, f.getName() + "." + Thread.currentThread().getId());
                Files.pipe(Engine.http(url, null).getInputStream(), new FileOutputStream(t));
                t.renameTo(f);
                File[] all = d.listFiles();
                if (all != null && all.length > 400) { java.util.Arrays.sort(all, (x, y) -> Long.compare(x.lastModified(), y.lastModified())); for (int i = 0; i < 150; i++) all[i].delete(); }
            }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            Bitmap b = BitmapFactory.decodeStream(new FileInputStream(f), null, sample(o, px));
            if (b == null) f.delete();
            return b;
        } catch (Throwable t) { return null; }
    }

    static BitmapFactory.Options sample(BitmapFactory.Options b, int px) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 1;
        while (Math.min(b.outWidth, b.outHeight) / (o.inSampleSize * 2) >= px) o.inSampleSize *= 2;
        return o;
    }

    static Bitmap local(Context c, Uri u, String mime, int px) {
        try {
            if (mime.startsWith("image")) {
                BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
                InputStream a = c.getContentResolver().openInputStream(u); BitmapFactory.decodeStream(a, null, o); a.close();
                InputStream b = c.getContentResolver().openInputStream(u); Bitmap r = BitmapFactory.decodeStream(b, null, sample(o, px)); b.close();
                return r;
            }
            MediaMetadataRetriever m = new MediaMetadataRetriever();
            try {
                m.setDataSource(c, u);
                Bitmap b;
                if (mime.startsWith("audio")) { byte[] p = m.getEmbeddedPicture(); b = p == null ? null : BitmapFactory.decodeByteArray(p, 0, p.length); }
                else {
                    long ms = 0; try { ms = Long.parseLong(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)); } catch (Throwable t) { }
                    b = m.getFrameAtTime(Math.max(1000, ms / 8) * 1000);
                    if (b == null) b = m.getFrameAtTime();
                }
                if (b == null) return null;
                float k = (float) px / Math.min(b.getWidth(), b.getHeight());
                return k < 1 ? Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true) : b;
            } finally { m.release(); }
        } catch (Throwable t) { return null; }
    }
}
