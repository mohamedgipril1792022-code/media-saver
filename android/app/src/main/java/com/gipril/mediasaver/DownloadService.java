package com.gipril.mediasaver;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Keeps downloads going when the app is closed and shows their progress in the notification bar. */
public class DownloadService extends Service implements Queue.Watch {
    static final String CH = "msdl", DONE = "msdone";
    PowerManager.WakeLock wake;
    android.net.wifi.WifiManager.WifiLock wifi;
    boolean up;

    static void wake(Context c) {
        Intent i = new Intent(c, DownloadService.class);
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); } catch (Throwable t) { android.util.Log.i("msdl", "service " + t); }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CH, "التحميلات الشغالة", NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(DONE, "التحميلات اللي خلصت", NotificationManager.IMPORTANCE_DEFAULT));
    }

    static Notification.Builder builder(Context c, String ch) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
        return b.setSmallIcon(R.drawable.ic_note).setColor(0xFF4B3BFF);
    }

    static PendingIntent open(Context c, int code, String job) {
        Intent i = new Intent(c, MainActivity.class).putExtra("tab", 1).setAction("open" + code);
        if (job != null) i.putExtra("play", job);
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void finished(Context c, Job j) {
        try {
            channels(c);
            boolean ok = j.state == Job.DONE;
            int id = 100 + (j.id.hashCode() & 0xFFFF);
            Notification.Builder b = builder(c, DONE).setContentTitle(ok ? "اتحمّل" : "ما كملش").setContentText(j.name()).setAutoCancel(true).setContentIntent(open(c, id, ok ? j.id : null));
            b.setStyle(new Notification.BigTextStyle().bigText(j.name() + (ok ? "" : "\n" + Engine.friendly(j.err))));
            ((NotificationManager) c.getSystemService(NOTIFICATION_SERVICE)).notify(id, b.build());
        } catch (Throwable t) { }
    }

    Notification note() {
        Job first = null; int n = 0;
        for (Job j : Queue.get(this).list()) { if (j.state == Job.RUN || j.state == Job.WAIT) n++; if (j.state == Job.RUN) first = j; }
        Notification.Builder b = builder(this, CH).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open(this, 0, null));
        if (first == null) b.setContentTitle("Media Downloader").setContentText("بيجهّز التحميل").setProgress(0, 0, true);
        else {
            b.setContentTitle(first.name()).setContentText(first.live).setProgress(100, Math.max(0, Math.round(first.pct * 100)), first.pct < 0);
            if (n > 1) b.setSubText("و" + Ui.ar(n - 1) + " في الطابور");
        }
        b.addAction(new Notification.Action.Builder(null, "وقّف مؤقتًا", PendingIntent.getService(this, 1, new Intent(this, DownloadService.class).setAction("pause"), PendingIntent.FLAG_IMMUTABLE)).build());
        return b.build();
    }

    @Override public int onStartCommand(Intent in, int f, int id) {
        channels(this);
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, note(), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(1, note());
        if (!up) {
            up = true;
            Queue.get(this).watch.add(this);
            try {
                wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "msdl:dl"); wake.acquire(6 * 3600000L);
                wifi = ((android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "msdl"); wifi.acquire();
            } catch (Throwable t) { }
        }
        if (in != null && "pause".equals(in.getAction())) Queue.get(this).pauseAll();
        changed(true);
        return START_NOT_STICKY;
    }

    @Override public void changed(boolean s) {
        if (Queue.get(this).live() == 0) { stopForeground(true); stopSelf(); return; }
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, note()); } catch (Throwable t) { }
    }

    @Override public void onDestroy() {
        Queue.get(this).watch.remove(this);
        try { if (wake != null && wake.isHeld()) wake.release(); if (wifi != null && wifi.isHeld()) wifi.release(); } catch (Throwable t) { }
        super.onDestroy();
    }
}
