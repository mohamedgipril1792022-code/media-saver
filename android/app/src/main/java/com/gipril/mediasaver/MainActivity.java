package com.gipril.mediasaver;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;

/** The four screens and the bar that moves between them. */
public class MainActivity extends Activity implements Queue.Watch {
    static final String MADE = "الجمعة ١ يناير ٢٠٢٧", SHORT = "٠١-٠١-٢٠٢٧";
    static final String[] NEWS = {
        "اسم وشكل جديد: Media Downloader، فاتح وغامق",
        "بتشوف صورة الفيديو واسمه وحجم كل جودة قبل ما تحمّل، لحد 4K",
        "طابور تحميل: وقّف، كمّل من نفس المكان، وكذا ملف مع بعض",
        "لو النت قطع، التحميل بيكمّل لوحده لما يرجع",
        "كذا رابط مرة واحدة، والقوايم كاملة",
        "ترجمة مع الفيديو، وقص جزء بس منه",
        "مشغّل جوه البرنامج، وبحث في اللي حمّلته",
        "حالات واتساب بقت شبكة صور"
    };

    FrameLayout root, stage;
    LinearLayout main, nav;
    HomePage home; DownloadsPage downs; BrowserPage web; StatusPage status;
    View[] pages; TextView badge;
    int tab = 0;
    String fromUrl = "", fromPage = "";

    static String version(Activity a) { return "نسخة " + Ui.ar(Updater.ver(a)) + "\u00A0 · \u00A0" + SHORT; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Engine.warm(this);
        ArrayList<String> ask = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) ask.add(Manifest.permission.POST_NOTIFICATIONS);
        if (Build.VERSION.SDK_INT < 29) { ask.add(Manifest.permission.WRITE_EXTERNAL_STORAGE); ask.add(Manifest.permission.READ_EXTERNAL_STORAGE); }
        for (String p : new ArrayList<>(ask)) if (checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED) ask.remove(p);
        if (!ask.isEmpty() && b == null) requestPermissions(ask.toArray(new String[0]), 1);

        root = new FrameLayout(this); root.setBackgroundColor(Ui.BG); root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        main = Ui.col(this); root.addView(main, Ui.match());
        stage = new FrameLayout(this); main.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
        home = new HomePage(this); downs = new DownloadsPage(this); web = new BrowserPage(this); status = new StatusPage(this);
        pages = new View[]{home.view, downs.view, web.view, status.view};
        for (View v : pages) stage.addView(v, Ui.match());
        nav = Ui.row(this); nav.setBackgroundColor(Ui.CARD); main.addView(nav, Ui.lp(-1, 64, 0, 0, 0, 0, 0));
        setContentView(root);
        tab(b == null ? 0 : b.getInt("tab"));
        if (b == null) handle(getIntent());
        if (b == null || !b.getBoolean("theme")) Updater.check(this);
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); }

    static final int[] IC = {R.drawable.ic_home, R.drawable.ic_down, R.drawable.ic_web, R.drawable.ic_status};
    static final String[] NM = {"الرئيسية", "التحميلات", "المتصفح", "الحالات"};

    void tab(int t) {
        tab = t;
        for (int i = 0; i < 4; i++) Ui.show(pages[i], i == t);
        nav.removeAllViews();
        for (int i = 0; i < 4; i++) {
            final int k = i; boolean on = i == t;
            FrameLayout f = new FrameLayout(this);
            LinearLayout l = Ui.col(this); l.setGravity(Gravity.CENTER);
            l.addView(Ui.icon(this, IC[i], on ? Ui.ACC : Ui.MUTED, 24));
            TextView n = Ui.text(this, NM[i], 12, on ? Ui.ACC : Ui.MUTED, on ? Ui.S : Ui.R); n.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); l.addView(n, Ui.lp(-2, -2, 0, 0, 4, 0, 0));
            f.addView(l, Ui.match());
            if (i == 1) { badge = Ui.text(this, "", 11, 0xFF15183C, Ui.B); badge.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); badge.setBackground(Ui.shape(Ui.MANGO, 9)); badge.setPadding(Ui.dp(6), Ui.dp(3), Ui.dp(6), Ui.dp(3)); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL); p.topMargin = Ui.dp(5); f.addView(badge, p); badge.setTranslationX(-Ui.dp(17)); }
            f.setBackground(Ui.press(null, 16)); f.setClickable(true); f.setFocusable(true); f.setContentDescription(NM[i]); f.setSelected(on); f.setOnClickListener(v -> { if (k == 1) home.fillRecent(); tab(k); });
            nav.addView(f, new LinearLayout.LayoutParams(0, -1, 1));
        }
        Ui.bars(this, t == 0 ? Ui.ACC : Ui.BG, t != 0 && !Ui.dark, Ui.CARD);
        if (t == 0) home.fillRecent();
        if (t == 1) downs.changed(true);
        if (t == 2) web.shown();
        if (t == 3) status.load();
        badge();
    }

    void badge() { int n = Queue.get(this).count(true); Ui.show(badge, n > 0); badge.setText(Ui.ar(n)); }

    @Override public void changed(boolean s) { if (tab == 1) downs.changed(s); if (s) { badge(); if (tab == 0) home.fillRecent(); } }
    @Override protected void onStart() { super.onStart(); Queue.get(this).watch.add(this); Queue.get(this).pump(); changed(true); }
    @Override protected void onStop() { super.onStop(); Queue.get(this).watch.remove(this); }
    @Override protected void onResume() { super.onResume(); web.web.onResume(); }
    @Override protected void onPause() { super.onPause(); web.web.onPause(); android.webkit.CookieManager.getInstance().flush(); }
    @Override protected void onDestroy() { super.onDestroy(); home.stopLook(); web.web.destroy(); }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f && tab == 0) home.checkClip(); }
    @Override protected void onActivityResult(int q, int r, Intent d) { if (q == StatusPage.REQ_TREE && r == RESULT_OK && d != null && d.getData() != null) status.picked(d); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handle(i); }

    void handle(Intent i) {
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        String act = i.getAction();
        if (Intent.ACTION_SEND.equals(act) || Intent.ACTION_SEND_MULTIPLE.equals(act)) {
            final ArrayList<Uri> us = new ArrayList<>();
            if (Intent.ACTION_SEND.equals(act)) { Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM); if (u != null) us.add(u); } else { ArrayList<Uri> l = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if (l != null) us.addAll(l); }
            if (!us.isEmpty()) { new Thread(() -> { int ok = 0; for (Uri u : us) try { Queue.get(this).addDone(Files.saveShared(this, u), "من تطبيق تاني"); ok++; } catch (Throwable t) { } final int n = ok; runOnUiThread(() -> { tab(1); Toast.makeText(this, "اتحفظ " + Ui.ar(n) + " من " + Ui.ar(us.size()), Toast.LENGTH_LONG).show(); }); }).start(); return; }
            ArrayList<String> ls = Engine.links(i.getStringExtra(Intent.EXTRA_TEXT));
            if (ls.isEmpty()) { Toast.makeText(this, "مفيش رابط في اللي اتشارك", Toast.LENGTH_LONG).show(); return; }
            if (Ui.sp(this).getBoolean("instant", false)) {
                ArrayList<Job> js = new ArrayList<>(); for (String u : ls) { Job j = Queue.make(u, Ui.sp(this).getString("q", "720")); if (Engine.IMG.matcher(u).find()) { j.q = "img"; j.direct = u; j.title = Engine.fileTitle(u); } js.add(j); }
                Queue.get(this).add(js); tab(1); return;
            }
            home.go(android.text.TextUtils.join("\n", ls));
        } else if (i.hasExtra("tab")) {
            tab(i.getIntExtra("tab", 1));
            String p = i.getStringExtra("play"); if (p != null) for (Job j : Queue.get(this).list()) if (j.id.equals(p)) play(j);
        }
    }

    // ------------------------------------------------------------ shared by the screens

    void look(String url, String page) { fromUrl = url; fromPage = page; home.go(url); }
    void browse(String url) { tab(2); web.open(url); }

    void play(Job j) {
        if (!Files.exists(this, j.uri())) { new Sheet(this, "الملف مش موجود").say("اتمسح أو اتنقل من مكانه.").main("شيله من القايمة", () -> Queue.get(this).remove(j, false)).other("سيبه", null).show(); return; }
        PlayerActivity.open(this, j.uri(), j.mime(), j.name(), j.thumb);
    }
    void outside(Job j) { try { startActivity(Intent.createChooser(Files.view(j.uri(), j.mime()), "افتح بـ")); } catch (Throwable t) { Toast.makeText(this, "مفيش تطبيق يفتح النوع ده", Toast.LENGTH_SHORT).show(); } }
    void share(Job j) {
        ArrayList<Uri> l = new ArrayList<>(); for (int k = 0; k < j.files.length(); k++) if (Files.media(j.file(k).optString("mime"))) l.add(Uri.parse(j.file(k).optString("uri")));
        try { startActivity(Files.share(l, j.mime())); } catch (Throwable t) { Toast.makeText(this, "تعذّرت المشاركة", Toast.LENGTH_SHORT).show(); }
    }

    void full(View v) { root.addView(v, Ui.match()); Ui.show(main, false); getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY); setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR); }
    void unfull(View v) { root.removeView(v); Ui.show(main, true); setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED); tab(tab); }

    @Override public void onBackPressed() {
        if (tab == 2 && web.back()) return;
        if (tab == 0 && home.result.getChildCount() > 0) { home.clear(); return; }
        if (tab != 0) { tab(0); return; }
        super.onBackPressed();
    }

    // ------------------------------------------------------------ settings

    void settings() {
        final Sheet s = new Sheet(this, "الإعدادات");
        pick(s, "الجودة المفضلة", "q", HomePage.PRE, "720", null);
        pickInt(s, "كام ملف يتحمّلوا مع بعض", "par", new String[]{"١", "٢", "٣"}, new int[]{1, 2, 3}, 2, () -> Queue.get(this).pump());
        pickInt(s, "الشكل", "theme", new String[]{"زي الموبايل", "فاتح", "غامق"}, new int[]{0, 1, 2}, 0, () -> { s.d.dismiss(); recreate(); });
        flag(s, "واي فاي بس", "ما يحمّلش على باقة الموبايل", "wifi", false);
        flag(s, "حمّل على طول لما أشارك رابط", "من غير ما يسأل، بالجودة المفضلة", "instant", false);
        flag(s, "حط الاسم والصورة جوه الملف", "بتبان في مشغّل الأغاني", "tags", true);
        final TextView e = Ui.button(this, "حدّث محرك التحميل", R.drawable.ic_retry, Ui.SOFT, Ui.INK);
        final TextView en = Ui.text(this, "المحرك: " + Engine.version(this) + "\nحدّثه لو موقع بطّل يتحمّل.", 13, Ui.MUTED, Ui.R);
        e.setOnClickListener(v -> { e.setText("بيحدّث المحرك"); e.setEnabled(false); new Thread(() -> { final String bad = Engine.update(getApplicationContext()); runOnUiThread(() -> { e.setEnabled(true); e.setText("حدّث محرك التحميل"); en.setText(bad == null ? "المحرك على آخر نسخة: " + Engine.version(this) : "ما اتحدّثش. اتأكد من النت وجرّب تاني."); }); }).start(); });
        s.box.addView(e, Ui.fill(18)); s.box.addView(en, Ui.fill(8));
        TextView u = Ui.button(this, "دوّر على نسخة جديدة", R.drawable.ic_down, Ui.SOFT, Ui.INK); u.setOnClickListener(v -> { s.d.dismiss(); Toast.makeText(this, "بيدوّر على نسخة جديدة", Toast.LENGTH_SHORT).show(); Updater.run(this, true); }); s.box.addView(u, Ui.fill(16));
        TextView ver = Ui.text(this, version(this), 14, Ui.ACC, Ui.S); ver.setPadding(0, Ui.dp(16), 0, Ui.dp(12)); ver.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        ver.setOnClickListener(v -> { StringBuilder n = new StringBuilder("اتعملت يوم " + MADE + "\n\nالجديد فيها:"); for (String x : NEWS) n.append("\n• ").append(x); new Sheet(this, "نسخة " + Ui.ar(Updater.ver(this))).say(n.toString()).main("تمام", null).show(); });
        s.box.addView(ver);
        s.show();
    }

    void pick(Sheet s, String title, String key, String[][] o, String def, Runnable then) {
        s.box.addView(Ui.text(this, title, 15, Ui.INK, Ui.S), Ui.fill(14));
        android.widget.HorizontalScrollView h = new android.widget.HorizontalScrollView(this); h.setHorizontalScrollBarEnabled(false); LinearLayout l = Ui.row(this); h.addView(l);
        final Runnable[] d = new Runnable[1];
        d[0] = () -> { l.removeAllViews(); for (final String[] x : o) { TextView c = Ui.chip(this, x[1], Ui.sp(this).getString(key, def).equals(x[0])); c.setOnClickListener(v -> { Ui.sp(this).edit().putString(key, x[0]).apply(); d[0].run(); if (then != null) then.run(); }); l.addView(c, Ui.lp(-2, -2, 0, 0, 0, 8, 0)); } };
        d[0].run(); s.box.addView(h, Ui.fill(10));
    }

    void pickInt(Sheet s, String title, String key, String[] n, int[] o, int def, Runnable then) {
        s.box.addView(Ui.text(this, title, 15, Ui.INK, Ui.S), Ui.fill(18));
        LinearLayout l = Ui.row(this); final Runnable[] d = new Runnable[1];
        d[0] = () -> { l.removeAllViews(); for (int i = 0; i < o.length; i++) { final int x = o[i]; TextView c = Ui.chip(this, n[i], Ui.sp(this).getInt(key, def) == x); c.setOnClickListener(v -> { Ui.sp(this).edit().putInt(key, x).commit(); d[0].run(); then.run(); }); l.addView(c, Ui.lp(-2, -2, 0, 0, 0, 8, 0)); } };
        d[0].run(); s.box.addView(l, Ui.fill(10));
    }

    void flag(Sheet s, String title, String what, String key, boolean def) {
        LinearLayout l = Ui.row(this); l.setMinimumHeight(Ui.dp(56)); LinearLayout w = Ui.col(this);
        w.addView(Ui.text(this, title, 15, Ui.INK, Ui.S)); w.addView(Ui.text(this, what, 13, Ui.MUTED, Ui.R), Ui.fill(3)); l.addView(w, Ui.grow(0));
        final android.widget.Switch sw = new android.widget.Switch(this); sw.setChecked(Ui.sp(this).getBoolean(key, def)); sw.setContentDescription(title);
        sw.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Ui.ACC, Ui.MUTED})); sw.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Ui.ACC, Ui.LINE}));
        sw.setOnCheckedChangeListener((v, on) -> { Ui.sp(this).edit().putBoolean(key, on).commit(); Queue.get(this).pump(); });
        l.addView(sw); l.setOnClickListener(v -> sw.toggle());
        s.box.addView(l, Ui.fill(14));
    }
}
