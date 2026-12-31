package com.gipril.mediasaver;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;

/** Everything running and everything saved. */
final class DownloadsPage implements Queue.Watch {
    final MainActivity a;
    final LinearLayout view, chips, empty;
    final TextView sum, all;
    final EditText find;
    final ListView list;
    ArrayList<Job> shown = new ArrayList<>();
    int kind = 0;

    DownloadsPage(MainActivity a) {
        this.a = a;
        view = Ui.col(a);
        LinearLayout top = Ui.row(a); top.setPadding(Ui.dp(20), Ui.dp(14), Ui.dp(12), 0);
        LinearLayout w = Ui.col(a);
        w.addView(Ui.text(a, "التحميلات", 24, Ui.INK, Ui.B));
        sum = Ui.text(a, "", 13, Ui.MUTED, Ui.R); w.addView(sum, Ui.fill(4));
        top.addView(w, Ui.grow(0));
        all = Ui.chip(a, "", false); all.setOnClickListener(v -> { Queue q = Queue.get(a); if (q.count(true) > 0) q.pauseAll(); else q.resumeAll(); });
        top.addView(all);
        view.addView(top, Ui.fill(0));
        find = new EditText(a); find.setHint("دوّر بالاسم"); find.setTypeface(Ui.R); find.setTextSize(15); find.setTextColor(Ui.INK); find.setHintTextColor(Ui.MUTED); find.setSingleLine(true);
        find.setBackground(Ui.shape(Ui.CARD, 16)); find.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12));
        find.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void afterTextChanged(Editable e) { changed(true); }
        });
        view.addView(find, Ui.lp(-1, -2, 0, 16, 14, 16, 0));
        chips = Ui.row(a); view.addView(chips, Ui.lp(-1, -2, 0, 16, 10, 16, 6));
        empty = Ui.col(a); empty.setPadding(Ui.dp(20), Ui.dp(40), Ui.dp(20), 0); view.addView(empty);
        list = new ListView(a); list.setDivider(null); list.setSelector(new android.graphics.drawable.ColorDrawable(0)); list.setClipToPadding(false); list.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(16)); list.setVerticalScrollBarEnabled(false);
        list.setAdapter(ad);
        view.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        drawChips();
    }

    void drawChips() {
        chips.removeAllViews();
        String[] n = {"الكل", "فيديو", "صوت", "صور"};
        for (int i = 0; i < 4; i++) { final int k = i; TextView c = Ui.chip(a, n[i], kind == i); if (kind != i) c.setBackground(Ui.press(Ui.shape(Ui.CARD, 21), 21)); c.setOnClickListener(v -> { kind = k; drawChips(); changed(true); }); chips.addView(c, Ui.lp(-2, -2, 0, 0, 0, 8, 0)); }
    }

    @Override public void changed(boolean structure) {
        if (!structure) { for (int i = 0; i < list.getChildCount(); i++) if (list.getChildAt(i).getTag() instanceof Row) ((Row) list.getChildAt(i).getTag()).live(); return; }
        ArrayList<Job> act = new ArrayList<>(), rest = new ArrayList<>();
        String f = find.getText().toString().trim().toLowerCase();
        long bytes = 0; int done = 0, paused = 0, live = 0;
        for (Job j : Queue.get(a).list()) {
            if (j.state == Job.DONE) { done++; bytes += j.size; } else if (j.state == Job.PAUSED) paused++; else if (j.active()) live++;
            if (f.length() > 0 && !j.name().toLowerCase().contains(f)) continue;
            if (kind == 1 && (j.audio() || j.image()) || kind == 2 && !j.audio() || kind == 3 && !j.image()) continue;
            (j.state == Job.DONE ? rest : act).add(j);
        }
        act.addAll(rest); shown = act;
        sum.setText(done == 0 && live == 0 ? "" : (live > 0 ? Ui.count(live, "ملف بيتحمّل", "ملفين بيتحمّلوا", "ملفات بتتحمّل", "ملف بيتحمّل") + (done > 0 ? "، " : "") : "") + (done > 0 ? Ui.count(done, "ملف واحد", "ملفين", "ملفات", "ملف") + "، " + Ui.size(bytes) : ""));
        Ui.show(all, live + paused > 0); all.setText(live > 0 ? "وقّف الكل" : "كمّل الكل");
        empty.removeAllViews(); Ui.show(empty, shown.isEmpty()); Ui.show(list, !shown.isEmpty());
        boolean none = live + done + paused == 0 && Queue.get(a).list().isEmpty();
        Ui.show(find, !none); Ui.show(chips, !none);
        if (shown.isEmpty()) {
            empty.addView(Ui.text(a, none ? "لسه ما حمّلتش حاجة" : "مفيش حاجة بالبحث ده", 18, Ui.INK, Ui.B));
            empty.addView(Ui.text(a, none ? "الملفات بتتحفظ في Downloads، جوه مجلد Media Downloader، وبتلاقيها هنا." : "غيّر الكلمة أو اختار «الكل».", 15, Ui.MUTED, Ui.R), Ui.fill(8));
            if (none) { TextView b = Ui.button(a, "الصق رابط", 0, Ui.ACC, Ui.ONACC); b.setOnClickListener(v -> a.tab(0)); empty.addView(b, Ui.lp(-2, -2, 0, 0, 18, 0, 0)); }
        }
        ad.notifyDataSetChanged();
    }

    final BaseAdapter ad = new BaseAdapter() {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View v, ViewGroup p) { Row r = v == null ? new Row() : (Row) v.getTag(); r.bind(shown.get(i)); return r.out; }
    };

    final class Row {
        final LinearLayout out = Ui.col(a), l = Ui.row(a);
        final ThumbView th = new ThumbView(a, 14);
        final TextView name = Ui.text(a, "", 15, Ui.INK, Ui.S), pct = Ui.text(a, "", 15, Ui.ACC, Ui.B), sub = Ui.meta(a, "", 13);
        final ImageView act = Ui.iconBtn(a, R.drawable.ic_pause, "", Ui.INK, 0);
        Job j;
        int icon;

        Row() {
            out.setTag(this); out.setPadding(0, Ui.dp(5), 0, Ui.dp(5));
            l.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(4), Ui.dp(10)); l.setBackground(Ui.press(Ui.shape(Ui.CARD, 20), 20));
            l.addView(th, Ui.lp(104, 72, 0, 0, 0, 0, 0));
            LinearLayout w = Ui.col(a);
            name.setMaxLines(2); name.setEllipsize(android.text.TextUtils.TruncateAt.END); name.setLineSpacing(0, .92f); w.addView(name);
            LinearLayout s = Ui.row(a); s.setGravity(Gravity.TOP); s.addView(pct, Ui.lp(-2, -2, 0, 0, 0, 8, 0)); sub.setMaxLines(2); sub.setLineSpacing(0, .92f); s.addView(sub, Ui.grow(0));
            w.addView(s, Ui.fill(6));
            l.addView(w, Ui.grow(12)); l.addView(act);
            l.setClickable(true);
            l.setOnClickListener(v -> { if (j.state == Job.DONE) a.play(j); else if (j.state == Job.FAIL) trouble(j); else menu(j); });
            l.setOnLongClickListener(v -> { menu(j); return true; });
            act.setOnClickListener(v -> { Queue q = Queue.get(a); if (j.active()) q.pause(j); else if (j.state == Job.DONE) menu(j); else q.resume(j); });
            out.addView(l, Ui.fill(0));
        }

        void bind(Job x) { j = x; Thumbs.job(th, j); live(); }

        void live() {
            name.setText(j.name());
            boolean run = j.state == Job.RUN, moving = j.state == Job.RUN || j.state == Job.PAUSED || j.state == Job.NET;
            th.progress(j.state == Job.DONE ? 1 : Math.max(0, j.pct));
            Ui.show(pct, moving && j.pct >= 0); if (j.pct >= 0) pct.setText(Ui.ar(Math.round(j.pct * 100)) + "٪");
            String t = j.state == Job.WAIT ? "في الطابور" : j.state == Job.PAUSED ? "واقف" : j.state == Job.FAIL ? Engine.friendly(j.err) : j.state == Job.DONE
                ? (j.note.length() > 0 ? j.note : join(Ui.size(j.size), j.dur > 0 ? Ui.clock(j.dur) : "", j.site)) : j.live;
            sub.setMaxLines(j.state == Job.FAIL ? 4 : 2); sub.setText(t); sub.setTextColor(j.state == Job.FAIL ? Ui.BAD : Ui.MUTED);
            int ic = j.active() ? R.drawable.ic_pause : j.state == Job.DONE ? R.drawable.ic_more : j.state == Job.FAIL ? R.drawable.ic_retry : R.drawable.ic_down;
            if (ic != icon) { icon = ic; act.setImageResource(ic); act.setContentDescription(j.active() ? "وقّف مؤقتًا" : j.state == Job.DONE ? "اختيارات" : j.state == Job.FAIL ? "إعادة" : "كمّل"); }
        }
    }

    static String join(String... s) { StringBuilder b = new StringBuilder(); for (String x : s) if (x.length() > 0) { if (b.length() > 0) b.append("، "); b.append(x); } return b.toString(); }

    void trouble(final Job j) {
        Sheet s = new Sheet(a, "ما كملش").say(Engine.friendly(j.err));
        s.main("إعادة", () -> Queue.get(a).resume(j));
        if (Engine.needsLogin(j.err)) s.other("ادخل بحسابي من المتصفح", () -> a.browse(j.url));
        s.other("التفاصيل", () -> new Sheet(a, "التفاصيل").say(j.err + "\n\nالمحرك: " + Engine.version(a)).main("تمام", null).show());
        s.other("شيله من القايمة", () -> Queue.get(a).remove(j, false));
        s.show();
    }

    void menu(final Job j) {
        final Queue q = Queue.get(a);
        Sheet s = new Sheet(a, j.name());
        if (j.state == Job.DONE) {
            s.item(R.drawable.ic_play, "افتح", Ui.INK, () -> a.play(j));
            s.item(R.drawable.ic_share, "شارك", Ui.INK, () -> a.share(j));
            s.item(R.drawable.ic_web, "افتح بتطبيق تاني", Ui.INK, () -> a.outside(j));
        } else {
            if (j.active()) s.item(R.drawable.ic_pause, "وقّف مؤقتًا", Ui.INK, () -> q.pause(j)); else s.item(R.drawable.ic_retry, "كمّل", Ui.INK, () -> q.resume(j));
        }
        if (j.url.length() > 0) s.item(R.drawable.ic_paste, "انسخ الرابط", Ui.INK, () -> { ((ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("", j.url)); a.home.offered = "x"; Toast.makeText(a, "الرابط اتنسخ", Toast.LENGTH_SHORT).show(); });
        if (j.state == Job.DONE) {
            s.item(R.drawable.ic_close, "شيله من القايمة بس", Ui.INK, () -> q.remove(j, false));
            s.item(R.drawable.ic_trash, "امسح الملف", Ui.BAD, () -> new Sheet(a, "تمسح الملف من الموبايل؟").say(j.name()).main("امسحه", () -> q.remove(j, true)).other("سيبه", null).show());
        } else s.item(R.drawable.ic_trash, "الغي التحميل", Ui.BAD, () -> q.remove(j, false));
        s.show();
    }
}
