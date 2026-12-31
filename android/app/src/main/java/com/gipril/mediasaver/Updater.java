package com.gipril.mediasaver;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Checks the GitHub release on launch; if its APK is newer than the installed build, offers to install it. */
public class Updater {
    static final String REPO = "mohamedgipril1792022-code/media-saver";
    static final String TAG = "preview";
    static boolean checked = false;

    static void check(final Activity a) { run(a, false); }

    static String ver(Activity a) {
        try { return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Throwable t) { return "?"; }
    }

    static void say(final Activity a, final String m) {
        a.runOnUiThread(() -> new Sheet(a, "التحديث").say(m).main("تمام", null).show());
    }

    /** The small build made for this phone's processor. */
    static String apk() {
        String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "";
        return "https://github.com/" + REPO + "/releases/download/" + TAG + "/" + (abi.equals("arm64-v8a") ? "media-downloader-arm64.apk" : "media-saver.apk");
    }

    static String readAll(HttpURLConnection c) throws Exception {
        InputStream is = c.getInputStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[8192]; int n;
        while ((n = is.read(b)) > 0) bo.write(b, 0, n);
        return bo.toString("UTF-8");
    }

    static HttpURLConnection open(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(8000); c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "media-saver");
        return c;
    }

    static void run(final Activity a, final boolean manual) {
        if (!manual) { if (checked) return; checked = true; }
        new Thread(new Runnable() { @Override public void run() {
            long curCode = 0;
            try { curCode = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode; } catch (Throwable t) { }
            final String apkUrl = apk();
            // Primary: version.txt asset on the release. Plain file download, no GitHub API rate limit.
            try {
                HttpURLConnection c = open("https://github.com/" + REPO + "/releases/download/" + TAG + "/version.txt");
                if (c.getResponseCode() == 200) {
                    String txt = readAll(c);
                    java.util.regex.Matcher mm = java.util.regex.Pattern.compile("(\\d+)").matcher(txt);
                    if (mm.find()) {
                        int relNum = Integer.parseInt(mm.group(1));
                        if (curCode > 0 && relNum > curCode) { offer(a, apkUrl); return; }
                        if (manual) say(a, "معاك آخر نسخة: " + MainActivity.version(a));
                        return;
                    }
                }
            } catch (Throwable t) { }
            if (manual) say(a, "ما عرفتش أوصل لصفحة التحديث. اتأكد من النت وجرّب تاني.");
        } }).start();
    }

    static void offer(final Activity a, final String url) {
        a.runOnUiThread(() -> new Sheet(a, "فيه نسخة جديدة").say("تحميلاتك وإعداداتك هتفضل زي ما هي.").main("حدّث دلوقتي", () -> download(a, url)).other("بعدين", null).show());
    }

    static void download(final Activity a, String url) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "فعّل السماح بالتثبيت من التطبيق ده وارجع", Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            checked = false;
            return;
        }
        try { new java.io.File(a.getExternalFilesDir(null), "update.apk").delete(); } catch (Throwable t) { }
        final DownloadManager dm = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
        r.setTitle("تحديث التطبيق");
        r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_HIDDEN);
        r.setDestinationInExternalFilesDir(a, null, "update.apk");
        final long id = dm.enqueue(r);
        final android.app.ProgressDialog pd = new android.app.ProgressDialog(a);
        pd.setTitle("تحديث التطبيق");
        pd.setMessage("جاري تنزيل النسخة الجديدة...");
        pd.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
        pd.setIndeterminate(false); pd.setMax(100); pd.setProgress(0);
        pd.setCancelable(false);
        pd.setButton(DialogInterface.BUTTON_NEGATIVE, "إلغاء", new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) { try { dm.remove(id); } catch (Throwable t) { } }
        });
        pd.show();
        new Thread(new Runnable() { @Override public void run() {
            long t0 = System.currentTimeMillis();
            while (System.currentTimeMillis() - t0 < 600000L) {
                try { Thread.sleep(500); } catch (Throwable t) { }
                android.database.Cursor cu = null;
                try {
                    cu = dm.query(new DownloadManager.Query().setFilterById(id));
                    if (cu == null || !cu.moveToFirst()) break;
                    int st = cu.getInt(cu.getColumnIndex(DownloadManager.COLUMN_STATUS));
                    final long got = cu.getLong(cu.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    final long tot = cu.getLong(cu.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    if (st == DownloadManager.STATUS_SUCCESSFUL) break;
                    if (st == DownloadManager.STATUS_FAILED) break;
                    a.runOnUiThread(new Runnable() { @Override public void run() {
                        try {
                            if (tot > 0) { pd.setProgress((int) (got * 100 / tot)); pd.setMessage("جاري التنزيل: " + (got / 1048576) + " / " + (tot / 1048576) + " MB"); }
                        } catch (Throwable t) { }
                    } });
                } catch (Throwable t) { break; } finally { if (cu != null) cu.close(); }
            }
            a.runOnUiThread(new Runnable() { @Override public void run() { try { pd.dismiss(); } catch (Throwable t) { } } });
        } }).start();
        BroadcastReceiver rc = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return;
                try { c.unregisterReceiver(this); } catch (Throwable t) { }
                Uri u = dm.getUriForDownloadedFile(id);
                if (u == null) { Toast.makeText(c, "فشل تنزيل التحديث أو اتلغى", Toast.LENGTH_LONG).show(); return; }
                Toast.makeText(c, "تم التنزيل. اضغط تثبيت", Toast.LENGTH_LONG).show();
                Intent in = new Intent(Intent.ACTION_VIEW);
                in.setDataAndType(u, "application/vnd.android.package-archive");
                in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(in);
            }
        };
        if (Build.VERSION.SDK_INT >= 33) a.registerReceiver(rc, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_EXPORTED);
        else a.registerReceiver(rc, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
    }
}
