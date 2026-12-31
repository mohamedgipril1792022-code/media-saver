package com.gipril.mediasaver;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/** Colours, type and small view builders shared by every screen. */
final class Ui {
    static int BG, CARD, SOFT, INK, MUTED, LINE, ACC, ONACC, MANGO, BAD, OK;
    static boolean dark;
    static float den = 1;
    static Typeface R, S, B;

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("settings", 0); }

    static void init(Context c) {
        den = c.getResources().getDisplayMetrics().density;
        int t = sp(c).getInt("theme", 0);
        dark = t == 2 || (t == 0 && (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
        if (dark) {
            BG = 0xFF13152E; CARD = 0xFF1E2146; SOFT = 0xFF2A2E5C; INK = 0xFFF0F1FF; MUTED = 0xFFA6ABD6; LINE = 0xFF353A6E;
            ACC = 0xFF6F61FF; ONACC = Color.WHITE; MANGO = 0xFFFFB020; BAD = 0xFFFF7A85; OK = 0xFF4FD6A0;
        } else {
            BG = 0xFFEEF0FA; CARD = Color.WHITE; SOFT = 0xFFE3E6F8; INK = 0xFF15183C; MUTED = 0xFF5E6390; LINE = 0xFFD5D9F0;
            ACC = 0xFF4B3BFF; ONACC = Color.WHITE; MANGO = 0xFFFFB020; BAD = 0xFFC9273A; OK = 0xFF0B8A5C;
        }
        if (R == null) {
            R = Typeface.createFromAsset(c.getAssets(), "r.ttf");
            S = Typeface.createFromAsset(c.getAssets(), "s.ttf");
            B = Typeface.createFromAsset(c.getAssets(), "b.ttf");
        }
    }

    static void bars(Activity a, int top, boolean topDarkIcons, int bottom) {
        a.getWindow().setStatusBarColor(top);
        int f = 0;
        if (topDarkIcons) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) { a.getWindow().setNavigationBarColor(bottom); if (!dark) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; }
        else a.getWindow().setNavigationBarColor(dark ? bottom : Color.BLACK);
        a.getWindow().getDecorView().setSystemUiVisibility(f);
    }

    static int dp(float v) { return Math.round(v * den); }

    static GradientDrawable shape(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(r));
        return g;
    }

    static GradientDrawable outline(int color, int stroke, float r) {
        GradientDrawable g = shape(color, r);
        g.setStroke(dp(1.5f), stroke);
        return g;
    }

    static Drawable press(Drawable base, float r) {
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x22000040), base, shape(Color.WHITE, r));
    }

    static TextView text(Context c, String s, float size, int color, Typeface f) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setTypeface(f);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(1), 1f);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return t;
    }

    /** A line of small facts: always reads right to left, whatever language is inside. */
    static TextView meta(Context c, String s, float size) { TextView t = text(c, s, size, MUTED, R); t.setTextDirection(View.TEXT_DIRECTION_RTL); return t; }

    static ImageView icon(Context c, int res, int color, int size) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return v;
    }

    /** Round 48dp icon button with a spoken label. */
    static ImageView iconBtn(Context c, int res, String label, int fg, int bg) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(fg));
        v.setPadding(dp(12), dp(12), dp(12), dp(12));
        v.setBackground(press(shape(bg, 24), 24));
        v.setContentDescription(label);
        v.setClickable(true); v.setFocusable(true);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        return v;
    }

    static TextView button(Context c, String s, int icon, int bg, int fg) {
        TextView t = text(c, s, 15, fg, S);
        t.setGravity(Gravity.CENTER);
        t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        t.setMinHeight(dp(50));
        t.setPadding(dp(18), dp(8), dp(18), dp(8));
        t.setBackground(press(shape(bg, 16), 16));
        t.setClickable(true); t.setFocusable(true);
        if (icon != 0) {
            Drawable d = c.getDrawable(icon).mutate();
            d.setTint(fg); d.setBounds(0, 0, dp(20), dp(20));
            t.setCompoundDrawablesRelative(d, null, null, null);
            t.setCompoundDrawablePadding(dp(8));
        }
        return t;
    }

    static TextView chip(Context c, String s, boolean on) {
        TextView t = text(c, s, 14, on ? ONACC : INK, on ? S : R);
        t.setGravity(Gravity.CENTER);
        t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        t.setSingleLine(true);
        t.setMinHeight(dp(42));
        t.setPadding(dp(16), dp(6), dp(16), dp(6));
        t.setBackground(press(shape(on ? ACC : SOFT, 21), 21));
        t.setClickable(true); t.setFocusable(true);
        return t;
    }

    static LinearLayout col(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    static LinearLayout.LayoutParams lp(int w, int h, float weight, int s, int t, int e, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w > 0 ? dp(w) : w, h > 0 ? dp(h) : h, weight);
        p.setMarginStart(dp(s)); p.topMargin = dp(t); p.setMarginEnd(dp(e)); p.bottomMargin = dp(b);
        return p;
    }
    static LinearLayout.LayoutParams fill(int t) { return lp(-1, -2, 0, 0, t, 0, 0); }
    static LinearLayout.LayoutParams wrap(int s) { return lp(-2, -2, 0, s, 0, 0, 0); }
    static LinearLayout.LayoutParams grow(int s) { return lp(0, -2, 1, s, 0, 0, 0); }
    static FrameLayout.LayoutParams match() { return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); }

    static void show(View v, boolean on) { v.setVisibility(on ? View.VISIBLE : View.GONE); }

    /** Arabic digits. */
    static String ar(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') b.append((char) ('٠' + c - '0'));
            else if (c == '.' && i > 0 && i < s.length() - 1 && Character.isDigit(s.charAt(i - 1)) && Character.isDigit(s.charAt(i + 1))) b.append('٫');
            else b.append(c);
        }
        return b.toString();
    }
    static String ar(long n) { return ar(String.valueOf(n)); }

    static String size(double b) {
        if (b <= 0 || Double.isNaN(b)) return "";
        if (b < 1048576) return ar(String.valueOf(Math.max(1, Math.round(b / 1024)))) + " ك.ب";
        if (b < 104857600) return ar(String.format(Locale.US, "%.1f", b / 1048576)) + " م.ب";
        if (b < 1073741824) return ar(String.valueOf(Math.round(b / 1048576))) + " م.ب";
        return ar(String.format(Locale.US, "%.2f", b / 1073741824)) + " ج.ب";
    }

    static String clock(double sec) {
        long s = Math.round(sec);
        return ar(s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.US, "%d:%02d", s / 60, s % 60));
    }

    /** Arabic counting: 1 thing, 2 things, 3-10 plural, 11+ singular. */
    static String count(int n, String one, String two, String few, String many) {
        if (n == 1) return one;
        if (n == 2) return two;
        int m = n % 100;
        return ar(n) + " " + (m >= 3 && m <= 10 ? few : many);
    }
}
