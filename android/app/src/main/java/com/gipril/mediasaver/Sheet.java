package com.gipril.mediasaver;

import android.app.Activity;
import android.app.Dialog;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A panel that rises from the bottom, used for menus, settings and messages. */
final class Sheet {
    final Activity a;
    final Dialog d;
    final LinearLayout box;

    Sheet(Activity a, String title) {
        this.a = a;
        d = new Dialog(a, R.style.SheetD);
        LinearLayout outer = Ui.col(a);
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        outer.setBackground(Ui.shape(Ui.CARD, 26));
        outer.setPadding(Ui.dp(20), Ui.dp(22), Ui.dp(20), Ui.dp(16));
        if (title != null) outer.addView(Ui.text(a, title, 19, Ui.INK, Ui.B), Ui.lp(-1, -2, 0, 0, 0, 0, 12));
        ScrollView sv = new ScrollView(a); sv.setVerticalScrollBarEnabled(false);
        box = Ui.col(a); sv.addView(box);
        outer.addView(sv, new LinearLayout.LayoutParams(-1, -2, 1));
        d.setContentView(outer);
        d.getWindow().setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels - Ui.dp(20), Ui.dp(560)), -2);
        WindowManager.LayoutParams p = d.getWindow().getAttributes();
        p.gravity = Gravity.BOTTOM; p.y = Ui.dp(10); p.dimAmount = 0.5f;
        d.getWindow().setAttributes(p);
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    Sheet say(String m) { box.addView(Ui.text(a, m, 15, Ui.MUTED, Ui.R), Ui.lp(-1, -2, 0, 0, 0, 0, 12)); return this; }

    /** A tappable line with an icon. */
    Sheet item(int icon, String t, int color, Runnable r) {
        LinearLayout l = Ui.row(a);
        l.setMinimumHeight(Ui.dp(54));
        l.addView(Ui.icon(a, icon, color, 22));
        l.addView(Ui.text(a, t, 16, color, Ui.R), Ui.grow(16));
        l.setBackground(Ui.press(null, 14)); l.setClickable(true); l.setFocusable(true);
        l.setOnClickListener(v -> { d.dismiss(); r.run(); });
        box.addView(l, Ui.fill(0));
        return this;
    }

    Sheet main(String t, Runnable r) { return btn(t, Ui.ACC, Ui.ONACC, r); }
    Sheet other(String t, Runnable r) { return btn(t, Ui.SOFT, Ui.INK, r); }
    private Sheet btn(String t, int bg, int fg, Runnable r) {
        TextView b = Ui.button(a, t, 0, bg, fg);
        b.setOnClickListener(v -> { d.dismiss(); if (r != null) r.run(); });
        box.addView(b, Ui.fill(8));
        return this;
    }

    Sheet show() { try { if (!a.isFinishing()) d.show(); } catch (Throwable t) { } return this; }
}
