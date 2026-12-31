package com.gipril.mediasaver;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;

/** The download list: order, state, saving it between runs, and starting the next one. */
final class Queue {
    interface Watch { void changed(boolean structure); }

    private static Queue one;
    static synchronized Queue get(Context c) { if (one == null) one = new Queue(c.getApplicationContext()); return one; }

    final Context c;
    final ArrayList<Job> jobs = new ArrayList<>();
    final ArrayList<Watch> watch = new ArrayList<>();
    final Handler ui = new Handler(Looper.getMainLooper());
    private int running = 0;
    private long told = 0;
    private boolean pendingTell;

    private Queue(Context c) {
        this.c = c;
        load();
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            cm.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) { ui.postDelayed(Queue.this::pump, 1500); }
                @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities x) { ui.removeCallbacks(kick); ui.postDelayed(kick, 1500); }
            });
        } catch (Throwable t) { }
    }
    private final Runnable kick = this::pump;

    // ------------------------------------------------------------ storage

    private File store() { return new File(c.getFilesDir(), "jobs.json"); }

    private void load() {
        try {
            File f = store();
            if (f.exists()) {
                byte[] b = new byte[(int) f.length()];
                FileInputStream in = new FileInputStream(f); int o = 0, n; while (o < b.length && (n = in.read(b, o, b.length - o)) > 0) o += n; in.close();
                JSONArray a = new JSONArray(new String(b, "UTF-8"));
                for (int i = 0; i < a.length(); i++) { Job j = Job.of(a.getJSONObject(i)); if (j.state == Job.RUN) j.state = Job.WAIT; jobs.add(j); }
            } else importOld();
        } catch (Throwable t) { android.util.Log.i("msdl", "load " + t); }
    }

    /** First run after the old version: list what it had already saved. */
    private void importOld() {
        if (Build.VERSION.SDK_INT < 29) return;
        android.database.Cursor q = null;
        try {
            android.net.Uri base = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            q = c.getContentResolver().query(base, new String[]{"_id", "_display_name", "mime_type", "_size", "date_added"}, "relative_path LIKE ?", new String[]{"Download/" + Files.OLD + "%"}, "date_added DESC");
            while (q != null && q.moveToNext() && jobs.size() < 500) {
                Job j = new Job();
                j.id = "old" + q.getLong(0); j.url = ""; j.state = Job.DONE; j.at = q.getLong(4) * 1000; j.size = q.getLong(3);
                String n = q.getString(1), m = q.getString(2);
                if (m == null) m = Files.mime(n);
                if (!Files.media(m)) continue;
                j.q = m.startsWith("image") ? "img" : m.startsWith("audio") ? "m4a" : "best";
                j.files.put(new org.json.JSONObject().put("name", n).put("mime", m).put("size", j.size).put("uri", android.content.ContentUris.withAppendedId(base, q.getLong(0)).toString()));
                jobs.add(j);
            }
        } catch (Throwable t) { } finally { if (q != null) q.close(); }
    }

    private final Object disk = new Object();
    void save() {
        final JSONArray a = new JSONArray();
        synchronized (jobs) { for (Job j : jobs) a.put(j.json()); }
        new Thread(() -> { synchronized (disk) {
            try {
                File t = new File(c.getFilesDir(), "jobs.tmp");
                FileOutputStream o = new FileOutputStream(t); o.write(a.toString().getBytes("UTF-8")); o.close();
                t.renameTo(store());
            } catch (Throwable e) { }
        } }).start();
    }

    // ------------------------------------------------------------ listening

    void tell(final boolean structure) {
        if (structure) { ui.post(() -> { for (Watch w : new ArrayList<>(watch)) w.changed(true); }); return; }
        ui.post(() -> {
            if (pendingTell) return;
            long gap = System.currentTimeMillis() - told;
            pendingTell = true;
            ui.postDelayed(() -> { pendingTell = false; told = System.currentTimeMillis(); for (Watch w : new ArrayList<>(watch)) w.changed(false); }, Math.max(0, 700 - gap));
        });
    }

    List<Job> list() { synchronized (jobs) { return new ArrayList<>(jobs); } }
    int count(boolean active) { int n = 0; synchronized (jobs) { for (Job j : jobs) if (j.active() == active) n++; } return n; }
    int live() { synchronized (jobs) { int n = 0; for (Job j : jobs) if (j.state == Job.RUN || j.state == Job.WAIT) n++; return n; } }

    Job same(String url, String q) { synchronized (jobs) { for (Job j : jobs) if (j.url.equals(url) && j.q.equals(q) && j.state != Job.FAIL && j.cut.length() == 0) return j; } return null; }

    // ------------------------------------------------------------ actions

    static Job make(String url, String q) {
        Job j = new Job();
        j.id = Long.toString(System.currentTimeMillis(), 36) + Integer.toString((int) (Math.random() * 46655), 36);
        j.url = url; j.q = q; j.site = Engine.site(url); j.at = System.currentTimeMillis();
        return j;
    }

    void add(List<Job> js) { synchronized (jobs) { for (int i = js.size() - 1; i >= 0; i--) jobs.add(0, js.get(i)); } save(); tell(true); pump(); }
    void add(Job j) { ArrayList<Job> l = new ArrayList<>(); l.add(j); add(l); }

    /** A file that is already saved (statuses, shared files) joins the list. */
    void addDone(org.json.JSONObject file, String site) {
        Job j = make("", file.optString("mime").startsWith("image") ? "img" : "best");
        j.site = site; j.state = Job.DONE; j.files.put(file); j.size = file.optLong("size");
        synchronized (jobs) { jobs.add(0, j); }
        save(); tell(true);
    }

    void pause(Job j) { boolean run = j.state == Job.RUN; j.state = Job.PAUSED; if (run) new Thread(() -> Engine.kill(j)).start(); j.stop = run; save(); tell(true); pump(); }
    void resume(Job j) { if (j.state == Job.RUN || busy.contains(j.id)) { ui.postDelayed(() -> { if (j.state == Job.PAUSED) resume(j); }, 400); return; } j.err = ""; j.note = ""; j.stop = false; j.state = Job.WAIT; save(); tell(true); pump(); }
    void pauseAll() { for (Job j : list()) if (j.active()) pause(j); }
    void resumeAll() { for (Job j : list()) if (j.state == Job.PAUSED) resume(j); }

    void remove(Job j, boolean file) {
        synchronized (jobs) { jobs.remove(j); }
        final boolean run = j.state == Job.RUN;
        j.stop = true;
        new Thread(() -> {
            if (run) { Engine.kill(j); for (int i = 0; i < 50 && busy.contains(j.id); i++) try { Thread.sleep(100); } catch (Throwable t) { } }
            if (j.state != Job.DONE) Engine.clean(c, j);
            if (file) for (int i = 0; i < j.files.length(); i++) Files.delete(c, j.file(i).optString("uri"));
        }).start();
        save(); tell(true); pump();
    }

    // ------------------------------------------------------------ running

    final java.util.Set<String> busy = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /** 0 = go, 1 = no network, 2 = waiting for Wi-Fi */
    int net() {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities n = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (n == null || !n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return 1;
            if (Ui.sp(c).getBoolean("wifi", false) && !n.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) return 2;
            return 0;
        } catch (Throwable t) { return 0; }
    }

    void pump() {
        final int net = net();
        boolean changed = false, start = false;
        synchronized (jobs) {
            int max = Ui.sp(c).getInt("par", 2);
            for (int i = jobs.size() - 1; i >= 0; i--) {
                final Job j = jobs.get(i);
                if (net != 0) { if (j.state == Job.WAIT) { j.state = Job.NET; j.live = net == 2 ? "مستني واي فاي" : "مستني النت"; changed = true; } continue; }
                if (j.state == Job.NET) { j.state = Job.WAIT; changed = true; }
                if (j.state != Job.WAIT || running >= max || busy.contains(j.id)) continue;
                j.state = Job.RUN; j.stop = false; j.pct = -1; j.live = "بيبدأ"; running++; busy.add(j.id); changed = start = true;
                new Thread(() -> work(j), "dl-" + j.id).start();
            }
        }
        if (start) DownloadService.wake(c);
        if (changed) { save(); tell(true); }
    }

    private void work(final Job j) {
        try {
            Engine.download(c, j, new Engine.Sink() {
                @Override public void at(float p, String m) { if (p >= 0) j.pct = Math.max(j.pct, p); if (m != null) j.live = m; tell(false); }
                @Override public void title(String t) { if (j.title.length() == 0 && t.length() > 0) { j.title = t; tell(false); } }
            });
            j.state = Job.DONE; j.at = System.currentTimeMillis();
            DownloadService.finished(c, j);
        } catch (Throwable t) {
            if (j.stop) { if (j.state == Job.RUN) j.state = Job.PAUSED; }
            else {
                String m = String.valueOf(t.getMessage());
                if (Engine.offline(m.toLowerCase()) && net() != 0) { j.state = Job.NET; j.live = "مستني النت"; }
                else { j.state = Job.FAIL; j.err = m.length() > 1500 ? m.substring(m.length() - 1500) : m; DownloadService.finished(c, j); }
            }
        } finally {
            synchronized (jobs) { running--; busy.remove(j.id); }
            save(); tell(true); ui.post(this::pump);
        }
    }
}
