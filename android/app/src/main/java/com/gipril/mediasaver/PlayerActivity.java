package com.gipril.mediasaver;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

/** Plays what was downloaded: video, audio or a picture. */
public class PlayerActivity extends Activity {
    static void open(Activity a, String uri, String mime, String title, String thumb) { a.startActivity(new Intent(a, PlayerActivity.class).putExtra("u", uri).putExtra("m", mime).putExtra("t", title).putExtra("th", thumb)); }

    final Handler h = new Handler(Looper.getMainLooper());
    VideoView vv; MediaPlayer mp; View ctl; ImageView play; SeekBar bar; TextView now, end, rate;
    float speed = 1; int pos; boolean drag, pic, audio;
    static final float[] SP = {1f, 1.25f, 1.5f, 2f, 0.75f};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        final String uri = getIntent().getStringExtra("u"), mime = String.valueOf(getIntent().getStringExtra("m")), title = getIntent().getStringExtra("t");
        pic = mime.startsWith("image"); audio = mime.startsWith("audio");
        if (b != null) pos = b.getInt("p");
        getWindow().setStatusBarColor(Color.BLACK); getWindow().setNavigationBarColor(Color.BLACK);
        if (!pic) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK); root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if (pic) { ImageView i = new ImageView(this); i.setScaleType(ImageView.ScaleType.FIT_CENTER); Thumbs.pool.execute(() -> { final android.graphics.Bitmap m = Thumbs.local(this, Uri.parse(uri), mime, 1080); runOnUiThread(() -> i.setImageBitmap(m)); }); root.addView(i, Ui.match()); i.setOnClickListener(v -> flip()); }
        else {
            vv = new VideoView(this); root.addView(vv, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            if (audio) { ThumbView t = new ThumbView(this, 28); t.icon(R.drawable.ic_music); Thumbs.load(t, String.valueOf(getIntent().getStringExtra("th")), uri, mime, 720); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.dp(280), Ui.dp(280), Gravity.CENTER); p.bottomMargin = Ui.dp(60); root.addView(t, p); }
            View tap = new View(this); tap.setOnClickListener(v -> flip()); root.addView(tap, Ui.match());
        }

        FrameLayout c = new FrameLayout(this); ctl = c;
        LinearLayout top = Ui.row(this); top.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6)); top.setBackgroundColor(0x99000000);
        ImageView back = Ui.iconBtn(this, R.drawable.ic_back, "رجوع", Color.WHITE, 0); back.setOnClickListener(v -> finish()); top.addView(back);
        TextView t = Ui.text(this, title, 15, Color.WHITE, Ui.S); t.setMaxLines(1); t.setEllipsize(android.text.TextUtils.TruncateAt.END); top.addView(t, Ui.grow(4));
        ImageView sh = Ui.iconBtn(this, R.drawable.ic_share, "شارك", Color.WHITE, 0); sh.setOnClickListener(v -> { java.util.ArrayList<Uri> l = new java.util.ArrayList<>(); l.add(Uri.parse(uri)); try { startActivity(Files.share(l, mime)); } catch (Throwable e) { } }); top.addView(sh);
        c.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        if (!pic) {
            LinearLayout low = Ui.col(this); low.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(14)); low.setBackgroundColor(0x99000000);
            LinearLayout s = Ui.row(this); s.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            now = Ui.text(this, Ui.clock(0), 13, Color.WHITE, Ui.R); end = Ui.text(this, Ui.clock(0), 13, Color.WHITE, Ui.R); bar = new SeekBar(this); bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.MANGO)); bar.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.MANGO)); bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x88FFFFFF));
            s.addView(now); s.addView(bar, Ui.lp(0, 40, 1, 0, 0, 0, 0)); s.addView(end); low.addView(s);
            LinearLayout k = Ui.row(this); k.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); k.setGravity(Gravity.CENTER);
            rate = Ui.text(this, "1x", 15, Color.WHITE, Ui.B); rate.setGravity(Gravity.CENTER); rate.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); rate.setContentDescription("سرعة التشغيل"); rate.setOnClickListener(v -> { int i = 0; while (SP[i] != speed) i++; speed = SP[(i + 1) % SP.length]; rate.setText((speed == (int) speed ? String.valueOf((int) speed) : String.valueOf(speed)) + "x"); rate(); });
            ImageView rw = Ui.iconBtn(this, R.drawable.ic_rew10, "ارجع ١٠ ثواني", Color.WHITE, 0), ff = Ui.iconBtn(this, R.drawable.ic_ff10, "قدّم ١٠ ثواني", Color.WHITE, 0), ro = Ui.iconBtn(this, R.drawable.ic_rotate, "لف الشاشة", Color.WHITE, 0);
            play = Ui.iconBtn(this, R.drawable.ic_pause, "تشغيل أو إيقاف", 0xFF15183C, Ui.MANGO); play.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16)); play.setBackground(Ui.press(Ui.shape(Ui.MANGO, 30), 30));
            rw.setOnClickListener(v -> jump(-10000)); ff.setOnClickListener(v -> jump(10000)); play.setOnClickListener(v -> { if (vv.isPlaying()) vv.pause(); else { vv.start(); rate(); } tick(); });
            ro.setOnClickListener(v -> setRequestedOrientation(getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE));
            k.addView(rate, Ui.lp(56, 48, 0, 0, 0, 8, 0)); k.addView(rw); k.addView(play, Ui.lp(60, 60, 0, 16, 0, 16, 0)); k.addView(ff); k.addView(ro, Ui.lp(48, 48, 0, 16, 0, 0, 0));
            low.addView(k, Ui.fill(4)); c.addView(low, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar x, int p, boolean u) { if (u) now.setText(Ui.clock(p / 1000.0)); }
                @Override public void onStartTrackingTouch(SeekBar x) { drag = true; }
                @Override public void onStopTrackingTouch(SeekBar x) { drag = false; vv.seekTo(x.getProgress()); stay(); }
            });
            vv.setOnPreparedListener(m -> { mp = m; bar.setMax(vv.getDuration()); end.setText(Ui.clock(vv.getDuration() / 1000.0)); if (pos > 0) vv.seekTo(pos); vv.start(); tick(); stay(); });
            vv.setOnCompletionListener(m -> { show(true); tick(); });
            vv.setOnErrorListener((m, x, y) -> { try { startActivity(Files.view(uri, mime)); } catch (Throwable e) { android.widget.Toast.makeText(this, "الموبايل مش بيشغّل النوع ده، جرّب تطبيق VLC", android.widget.Toast.LENGTH_LONG).show(); } finish(); return true; });
            vv.setVideoURI(Uri.parse(uri));
        }
        root.addView(c, Ui.match());
        setContentView(root);
    }

    void rate() { try { if (mp != null && vv.isPlaying()) mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(speed)); } catch (Throwable t) { } }
    void jump(int d) { vv.seekTo(Math.max(0, Math.min(vv.getDuration(), vv.getCurrentPosition() + d))); stay(); }
    final Runnable hide = () -> { if (vv != null && vv.isPlaying() && !audio && !drag) show(false); };
    void stay() { h.removeCallbacks(hide); h.postDelayed(hide, 3500); }
    void show(boolean on) { ctl.setVisibility(on ? View.VISIBLE : View.GONE); getWindow().getDecorView().setSystemUiVisibility(on ? 0 : View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY); if (on) stay(); }
    void flip() { if (!audio) show(ctl.getVisibility() != View.VISIBLE); }

    final Runnable beat = this::tick;
    void tick() {
        h.removeCallbacks(beat);
        play.setImageResource(vv.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
        if (!drag) { bar.setProgress(vv.getCurrentPosition()); now.setText(Ui.clock(vv.getCurrentPosition() / 1000.0)); }
        h.postDelayed(beat, 400);
    }

    @Override protected void onPause() { super.onPause(); if (vv != null) { pos = vv.getCurrentPosition(); if (!isInMultiWindowMode()) vv.pause(); } h.removeCallbacksAndMessages(null); }
    @Override protected void onResume() { super.onResume(); if (vv != null && mp != null) { vv.seekTo(pos); tick(); show(true); } }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("p", pos); }
}
