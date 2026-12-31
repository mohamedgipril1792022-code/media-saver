package com.gipril.mediasaver;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;

/** Paste a link, see what it is, choose what to take. */
final class HomePage {
    final MainActivity a;
    final ScrollView view;
    final LinearLayout body, clip, result, recent, buttons;
    final EditText in;
    final TextView shut;
    Thread worker;
    int turn = 0;
    String offered = "";

    HomePage(MainActivity a) {
        this.a = a;
        view = new ScrollView(a); view.setFillViewport(true); view.setVerticalScrollBarEnabled(false);
        body = Ui.col(a); view.addView(body);
        body.setFocusableInTouchMode(true);

        // the one loud thing on the screen: the place where links go in
        LinearLayout hero = Ui.col(a);
        android.graphics.drawable.GradientDrawable g = Ui.shape(Ui.ACC, 0);
        float r = Ui.dp(30); g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        hero.setBackground(g);
        hero.setPadding(Ui.dp(20), Ui.dp(12), Ui.dp(20), Ui.dp(24));
        LinearLayout top = Ui.row(a);
        ImageView logo = new ImageView(a); logo.setImageResource(R.drawable.ic_fg); logo.setScaleX(1.5f); logo.setScaleY(1.5f);
        top.addView(logo, Ui.lp(40, 40, 0, 0, 0, 0, 0));
        TextView name = Ui.text(a, "Media Downloader", 20, 0xFFFFFFFF, Ui.B);
        top.addView(name, Ui.grow(8));
        ImageView set = Ui.iconBtn(a, R.drawable.ic_gear, "الإعدادات", 0xFFFFFFFF, 0x26FFFFFF);
        set.setOnClickListener(v -> a.settings());
        top.addView(set);
        hero.addView(top, Ui.fill(0));

        in = new EditText(a);
        in.setHint("الصق رابط، أو كذا رابط مرة واحدة");
        in.setHintTextColor(Ui.MUTED); in.setTextColor(Ui.INK); in.setTextSize(16); in.setTypeface(Ui.R);
        in.setBackground(Ui.shape(Ui.CARD, 20));
        in.setPadding(Ui.dp(18), Ui.dp(16), Ui.dp(18), Ui.dp(16));
        in.setMaxLines(4); in.setMinHeight(Ui.dp(58)); in.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        in.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        in.setRawInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        in.setImeOptions(EditorInfo.IME_ACTION_GO);
        in.setSingleLine(false); in.setMaxLines(4);
        in.setOnEditorActionListener((v, x, e) -> { go(in.getText().toString()); return true; });
        hero.addView(in, Ui.fill(20));
        shut = Ui.text(a, "", 15, 0xFFFFFFFF, Ui.R);
        shut.setTextDirection(View.TEXT_DIRECTION_LTR); shut.setSingleLine(true); shut.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE); shut.setGravity(Gravity.CENTER_VERTICAL);
        shut.setMinHeight(Ui.dp(48)); shut.setPadding(Ui.dp(16), 0, Ui.dp(16), 0); shut.setBackground(Ui.press(Ui.shape(0x26FFFFFF, 16), 16));
        shut.setOnClickListener(v -> { roomy(true); in.requestFocus(); in.setSelection(in.length()); });
        hero.addView(shut, Ui.fill(14)); Ui.show(shut, false);
        LinearLayout bt = Ui.row(a); buttons = bt;
        TextView go = Ui.button(a, "شوف الرابط", R.drawable.ic_search, Ui.MANGO, 0xFF15183C);
        go.setOnClickListener(v -> go(in.getText().toString()));
        TextView paste = Ui.button(a, "الصق", R.drawable.ic_paste, 0x33FFFFFF, 0xFFFFFFFF);
        paste.setOnClickListener(v -> { String t = clipText(); if (Engine.links(t).isEmpty()) Toast.makeText(a, "مفيش رابط منسوخ", Toast.LENGTH_SHORT).show(); else go(t); });
        bt.addView(paste, Ui.lp(0, -2, 2, 0, 0, 0, 0)); bt.addView(go, Ui.lp(0, -2, 3, 10, 0, 0, 0));
        hero.addView(bt, Ui.fill(12));
        body.addView(hero, Ui.fill(0));

        clip = Ui.col(a); body.addView(clip, Ui.lp(-1, -2, 0, 16, 0, 16, 0));
        result = Ui.col(a); body.addView(result, Ui.lp(-1, -2, 0, 16, 0, 16, 0));
        recent = Ui.col(a); body.addView(recent, Ui.fill(0));
        body.addView(new View(a), Ui.lp(-1, 20, 0, 0, 0, 0, 0));
        fillRecent();
    }

    // ------------------------------------------------------------ clipboard

    String clipText() {
        try {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData d = cm.getPrimaryClip();
            return d == null || d.getItemCount() == 0 ? "" : String.valueOf(d.getItemAt(0).coerceToText(a));
        } catch (Throwable t) { return ""; }
    }

    /** Offers a freshly copied link. On Android 12+ asks only what kind of text it is, so the system shows no "pasted" note. */
    void checkClip() {
        clip.removeAllViews();
        if (result.getChildCount() > 0) return;
        try {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipDescription d = cm.getPrimaryClipDescription();
            if (d == null || !(d.hasMimeType("text/*"))) return;
            String id = Build.VERSION.SDK_INT >= 26 ? String.valueOf(d.getTimestamp()) : clipText();
            if (id.equals(offered)) return;
            if (Build.VERSION.SDK_INT >= 31) { if (d.getClassificationStatus() != ClipDescription.CLASSIFICATION_COMPLETE || d.getConfidenceScore(android.view.textclassifier.TextClassifier.TYPE_URL) < 0.6f) return; }
            else if (Engine.links(clipText()).isEmpty()) return;
            final String mine = id;
            LinearLayout l = Ui.row(a);
            l.setBackground(Ui.shape(Ui.CARD, 18)); l.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(6), Ui.dp(8));
            l.addView(Ui.text(a, "معاك رابط منسوخ", 15, Ui.INK, Ui.R), Ui.grow(0));
            TextView b = Ui.chip(a, "شوفه", true);
            b.setOnClickListener(v -> { offered = mine; go(clipText()); });
            l.addView(b);
            ImageView x = Ui.iconBtn(a, R.drawable.ic_close, "إخفاء", Ui.MUTED, 0);
            x.setOnClickListener(v -> { offered = mine; clip.removeAllViews(); });
            l.addView(x);
            clip.addView(l, Ui.fill(14));
        } catch (Throwable t) { }
    }

    // ------------------------------------------------------------ looking

    void keys() { ((InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(in.getWindowToken(), 0); body.requestFocus(); }

    void go(String text) {
        ArrayList<String> ls = Engine.links(text);
        if (ls.isEmpty()) { Toast.makeText(a, "الصق رابط صحيح الأول", Toast.LENGTH_SHORT).show(); return; }
        a.tab(0); keys(); clip.removeAllViews();
        if (ls.size() == 1) { in.setText(ls.get(0)); look(ls.get(0), false); }
        else { in.setText(""); stopLook(); batch(ls); }
    }

    void stopLook() { turn++; if (worker != null) { worker.interrupt(); worker = null; new Thread(Engine::cancelLook).start(); } }

    /** With a link open the top shrinks, so its choices and the download button fit on the screen. */
    void roomy(boolean on) { on = on || in.length() == 0; Ui.show(buttons, on); Ui.show(in, on); Ui.show(shut, !on); shut.setText(in.getText().toString().replaceFirst("https?://(www\\.)?", "")); }

    void clear() { stopLook(); roomy(true); result.removeAllViews(); in.setText(""); fillRecent(); }

    LinearLayout card() {
        result.removeAllViews();
        LinearLayout c = Ui.col(a);
        c.setBackground(Ui.shape(Ui.CARD, 24)); c.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        result.addView(c, Ui.fill(16));
        roomy(false);
        view.post(() -> view.smoothScrollTo(0, 0));
        Ui.show(recent, false);
        return c;
    }

    void look(final String url, final boolean all) {
        stopLook();
        final int mine = turn;
        LinearLayout c = card();
        LinearLayout l = Ui.row(a);
        ProgressBar p = new ProgressBar(a); p.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.ACC));
        l.addView(p, Ui.lp(34, 34, 0, 0, 0, 0, 0));
        l.addView(Ui.text(a, "بيقرا الرابط من " + Engine.site(url), 15, Ui.INK, Ui.R), Ui.grow(14));
        TextView x = Ui.chip(a, "إلغاء", false); x.setOnClickListener(v -> clear()); l.addView(x);
        c.addView(l);
        final Context ap = a.getApplicationContext();
        worker = new Thread(() -> {
            if (turn > 1) try { Thread.sleep(150); } catch (InterruptedException e) { return; }
            Engine.Info r = null; Throwable bad = null;
            try { r = Engine.look(ap, url, all); } catch (InterruptedException e) { return; } catch (Throwable t) { bad = t; }
            final Engine.Info ok = r; final String err = bad == null ? "" : String.valueOf(bad.getMessage());
            a.runOnUiThread(() -> { if (mine != turn || a.isFinishing()) return; worker = null; if (ok != null) found(ok); else failed(url, err); });
        });
        worker.start();
    }

    void failed(String url, String err) {
        LinearLayout c = card();
        c.addView(Ui.text(a, "الرابط ما اتقراش", 18, Ui.INK, Ui.B));
        c.addView(Ui.text(a, Engine.friendly(err), 15, Ui.MUTED, Ui.R), Ui.fill(8));
        LinearLayout b = Ui.row(a);
        TextView again = Ui.button(a, "جرّب تاني", 0, Ui.ACC, Ui.ONACC); again.setOnClickListener(v -> look(url, false));
        TextView web = Ui.button(a, Engine.needsLogin(err) ? "ادخل بحسابي" : "افتحه في المتصفح", 0, Ui.SOFT, Ui.INK); web.setOnClickListener(v -> a.browse(url));
        b.addView(again, Ui.grow(0)); b.addView(web, Ui.grow(10));
        c.addView(b, Ui.fill(16));
        TextView d = Ui.text(a, "التفاصيل", 14, Ui.ACC, Ui.S); d.setPadding(0, Ui.dp(14), 0, Ui.dp(6));
        d.setOnClickListener(v -> new Sheet(a, "التفاصيل").say(err + "\n\nالمحرك: " + Engine.version(a)).main("تمام", null).show());
        c.addView(d);
    }

    // ------------------------------------------------------------ choosing

    static String label(int s) { return s >= 2160 ? "4K" : s >= 1440 ? "2K" : s + "p"; }

    void head(LinearLayout c, Engine.Info r) {
        if (r.thumb.length() > 0) {
            FrameLayout f = new FrameLayout(a);
            ThumbView t = new ThumbView(a, 16); Thumbs.load(t, r.thumb, "", "", 720);
            f.addView(t, new FrameLayout.LayoutParams(-1, Ui.dp(r.kind.equals("image") ? 240 : 180)));
            if (r.dur > 0) {
                TextView d = Ui.text(a, Ui.clock(r.dur), 13, 0xFFFFFFFF, Ui.S);
                d.setBackground(Ui.shape(0xCC15183C, 9)); d.setPadding(Ui.dp(9), Ui.dp(5), Ui.dp(9), Ui.dp(5));
                FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END); p.setMargins(Ui.dp(10), 0, Ui.dp(10), Ui.dp(10));
                f.addView(d, p);
            }
            c.addView(f, Ui.lp(-1, -2, 0, 0, 0, 0, 14));
        }
        LinearLayout l = Ui.row(a); l.setGravity(Gravity.TOP);
        LinearLayout w = Ui.col(a);
        TextView t = Ui.text(a, r.title.length() > 0 ? r.title : r.url, 17, Ui.INK, Ui.B); t.setMaxLines(3); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        w.addView(t);
        w.addView(Ui.meta(a, r.by.length() > 0 ? r.by + "، " + r.site : r.site, 14), Ui.fill(4));
        l.addView(w, Ui.grow(0));
        ImageView x = Ui.iconBtn(a, R.drawable.ic_close, "إغلاق", Ui.MUTED, 0); x.setOnClickListener(v -> clear());
        l.addView(x, Ui.lp(44, 44, 0, 4, -8, -6, 0));
        c.addView(l);
    }

    void found(final Engine.Info r) {
        LinearLayout c = card();
        head(c, r);
        if (!r.entries.isEmpty()) { many(c, r); return; }
        if (r.kind.equals("image")) { TextView b = Ui.button(a, "احفظ الصورة", R.drawable.ic_down, Ui.ACC, Ui.ONACC); b.setOnClickListener(v -> start(job(r, "img"))); c.addView(b, Ui.fill(16)); return; }
        if (r.direct.length() > 0) { TextView b = Ui.button(a, "حمّل الفيديو", R.drawable.ic_down, Ui.ACC, Ui.ONACC); b.setOnClickListener(v -> start(job(r, "best"))); c.addView(b, Ui.fill(16)); return; }
        if (r.inList) {
            TextView b = Ui.text(a, "الفيديو ده من قايمة. هات القايمة كلها", 14, Ui.ACC, Ui.S); b.setPadding(0, Ui.dp(12), 0, Ui.dp(2));
            b.setOnClickListener(v -> look(r.url, true)); c.addView(b);
        }
        new Choice(c, r);
    }

    Job job(Engine.Info r, String q) {
        Job j = Queue.make(r.url, q);
        j.title = r.title; j.thumb = r.thumb; j.dur = r.dur; j.direct = r.direct; j.site = r.site;
        if (r.url.equals(a.fromUrl)) j.referer = a.fromPage;
        return j;
    }

    void start(Job j) {
        ArrayList<Job> l = new ArrayList<>(); l.add(j);
        Job old = j.cut.length() == 0 && j.url.length() > 0 ? Queue.get(a).same(j.url, j.q) : null;
        if (old == null || (old.state == Job.DONE && !Files.exists(a, old.uri()))) { send(l); return; }
        Sheet s = new Sheet(a, old.state == Job.DONE ? "الملف ده عندك" : "الملف ده في الطابور").say(old.name());
        if (old.state == Job.DONE) s.main("افتحه", () -> a.play(old)).other("حمّله تاني", () -> send(l)); else s.main("شوف التحميلات", () -> a.tab(1));
        s.show();
    }

    void send(ArrayList<Job> l) {
        Queue.get(a).add(l);
        clear(); a.tab(1);
        if (l.size() > 1) Toast.makeText(a, Ui.count(l.size(), "", "ملفين دخلوا الطابور", "ملفات دخلوا الطابور", "ملف دخلوا الطابور"), Toast.LENGTH_SHORT).show();
    }

    /** Video or audio, quality, subtitles and cutting, for one link. */
    final class Choice {
        final Engine.Info r;
        final LinearLayout opts, extra;
        final TextView go, vid, aud;
        boolean audio, open;
        String q, aq = "mp3", sub = "";
        EditText from, to;

        Choice(LinearLayout c, Engine.Info r) {
            this.r = r;
            audio = !r.hasVideo || Ui.sp(a).getString("q", "720").startsWith("m");
            String want = Ui.sp(a).getString("q", "720");
            if (want.startsWith("m")) { aq = want; want = "720"; }
            q = "best";
            if (!want.equals("best")) for (Integer s : r.res.keySet()) if (s <= Integer.parseInt(want)) q = String.valueOf(s);
            LinearLayout seg = Ui.row(a); seg.setBackground(Ui.shape(Ui.SOFT, 18)); seg.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
            vid = Ui.button(a, "فيديو", 0, 0, Ui.INK); aud = Ui.button(a, "صوت بس", 0, 0, Ui.INK);
            vid.setMinHeight(Ui.dp(44)); aud.setMinHeight(Ui.dp(44));
            vid.setOnClickListener(v -> { audio = false; draw(); }); aud.setOnClickListener(v -> { audio = true; draw(); });
            seg.addView(vid, Ui.grow(0)); seg.addView(aud, Ui.grow(4));
            if (r.hasVideo && r.hasAudio) c.addView(seg, Ui.fill(16));
            opts = Ui.col(a); c.addView(opts, Ui.fill(12));
            extra = Ui.col(a); c.addView(extra, Ui.fill(4));
            go = Ui.button(a, "", R.drawable.ic_down, Ui.ACC, Ui.ONACC); go.setMinHeight(Ui.dp(56)); go.setTextSize(16);
            go.setOnClickListener(v -> run());
            c.addView(go, Ui.fill(14));
            draw();
        }

        void draw() {
            vid.setBackground(Ui.press(Ui.shape(audio ? 0 : Ui.CARD, 14), 14)); aud.setBackground(Ui.press(Ui.shape(audio ? Ui.CARD : 0, 14), 14));
            vid.setTextColor(audio ? Ui.MUTED : Ui.INK); aud.setTextColor(audio ? Ui.INK : Ui.MUTED);
            opts.removeAllViews();
            double size = 0; String name;
            if (audio) {
                pick("MP3", "بيشتغل على أي جهاز", r.dur * 28000, aq.equals("mp3"), () -> { aq = "mp3"; draw(); });
                pick("M4A", "الصوت الأصلي، أسرع في التحميل", r.audioSize, aq.equals("m4a"), () -> { aq = "m4a"; draw(); });
                name = aq.toUpperCase(java.util.Locale.US); size = aq.equals("m4a") ? r.audioSize : 0;
            } else if (r.res.isEmpty()) { pick("أفضل جودة", "الرابط فيه جودة واحدة", 0, true, () -> { }); name = "الفيديو"; q = "best"; }
            else {
                ArrayList<Integer> ks = new ArrayList<>(r.res.keySet()); Collections.reverse(ks);
                if (q.equals("best")) q = String.valueOf(ks.get(0));
                int n = 0;
                for (final Integer s : ks) {
                    if (n++ >= 7) break;
                    pick(label(s), s >= 1080 ? "أوضح، ومساحة أكبر" : s >= 720 ? "مناسبة لشاشة الموبايل" : s >= 480 ? "متوسطة" : "أصغر حجم", r.res.get(s), q.equals(String.valueOf(s)), () -> { q = String.valueOf(s); draw(); });
                }
                name = label(Integer.parseInt(q)); size = r.res.get(Integer.parseInt(q));
            }
            go.setText("حمّل " + name + (size > 0 ? "، حوالي " + Ui.size(size) : ""));
            if (extra.getChildCount() == 0) more();
            if (cutting()) go.setText("حمّل الجزء ده، " + name);
        }

        void pick(String name, String what, double size, boolean on, Runnable r) {
            LinearLayout l = Ui.row(a); l.setMinimumHeight(Ui.dp(52)); l.setPadding(Ui.dp(14), Ui.dp(6), Ui.dp(14), Ui.dp(6));
            l.setBackground(Ui.press(on ? Ui.outline(Ui.dark ? 0xFF2A2C66 : 0xFFECEAFF, Ui.ACC, 14) : null, 14));
            TextView n = Ui.text(a, name, 16, on ? (Ui.dark ? Ui.INK : Ui.ACC) : Ui.INK, Ui.B); n.setMinWidth(Ui.dp(62)); l.addView(n);
            l.addView(Ui.text(a, what, 13, Ui.MUTED, Ui.R), Ui.grow(10));
            if (size > 0) l.addView(Ui.text(a, Ui.size(size), 14, Ui.INK, Ui.S), Ui.wrap(8));
            l.setClickable(true); l.setFocusable(true); l.setSelected(on); l.setOnClickListener(v -> r.run());
            opts.addView(l, Ui.fill(2));
        }

        boolean cutting() { return open && from != null && from.length() + to.length() > 0; }

        EditText time(String hint) {
            EditText e = new EditText(a); e.setHint(hint); e.setTypeface(Ui.R); e.setTextSize(15); e.setTextColor(Ui.INK); e.setHintTextColor(Ui.MUTED);
            e.setBackground(Ui.shape(Ui.SOFT, 14)); e.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12)); e.setSingleLine(true); e.setGravity(Gravity.CENTER);
            e.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME);
            return e;
        }

        void more() {
            extra.removeAllViews();
            boolean canSub = !r.subs.isEmpty() || !r.autoSubs.isEmpty(), canCut = r.dur > 5 && !r.live;
            if (!canSub && !canCut) { extra.addView(new View(a), Ui.lp(-1, 1, 0, 0, 0, 0, 0)); return; }
            TextView t = Ui.text(a, open ? "إخفاء الاختيارات الزيادة" : canSub && canCut ? "ترجمة أو قص جزء" : canSub ? "إضافة ترجمة" : "قص جزء بس", 14, Ui.ACC, Ui.S);
            t.setPadding(0, Ui.dp(10), 0, Ui.dp(10)); t.setOnClickListener(v -> { open = !open; more(); draw(); });
            extra.addView(t);
            if (!open) return;
            if (canSub) {
                extra.addView(Ui.text(a, "الترجمة (مع الفيديو)", 14, Ui.MUTED, Ui.R), Ui.fill(4));
                HorizontalScrollView h = new HorizontalScrollView(a); h.setHorizontalScrollBarEnabled(false);
                LinearLayout l = Ui.row(a); h.addView(l);
                ArrayList<String> ks = new ArrayList<>(); ks.add("");
                for (String k : new String[]{"ar", "en"}) if (r.subs.contains(k) || r.autoSubs.contains(k)) ks.add(k);
                for (String k : r.subs) if (!ks.contains(k) && ks.size() < 10) ks.add(k);
                for (final String k : ks) {
                    String nm = k.length() == 0 ? "من غير" : new java.util.Locale(k.split("-")[0]).getDisplayLanguage(new java.util.Locale("ar")) + (!r.subs.contains(k) ? " (آلية)" : "");
                    TextView ch = Ui.chip(a, nm, sub.equals(k)); ch.setOnClickListener(v -> { sub = k; more(); });
                    l.addView(ch, Ui.lp(-2, -2, 0, 0, 0, 8, 0));
                }
                extra.addView(h, Ui.fill(8));
            }
            if (canCut) {
                String f0 = from == null ? "" : from.getText().toString(), t0 = to == null ? "" : to.getText().toString();
                extra.addView(Ui.text(a, "قص جزء من " + Ui.clock(r.dur) + "، اكتب الوقت زي 1:30", 14, Ui.MUTED, Ui.R), Ui.fill(14));
                from = time("من البداية"); to = time("لحد الآخر"); from.setText(f0); to.setText(t0);
                android.text.TextWatcher w = new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
                    @Override public void onTextChanged(CharSequence s, int x, int y, int z) { }
                    @Override public void afterTextChanged(android.text.Editable e) { draw(); }
                };
                from.addTextChangedListener(w); to.addTextChangedListener(w);
                LinearLayout l = Ui.row(a); l.addView(from, Ui.grow(0)); l.addView(to, Ui.grow(10));
                extra.addView(l, Ui.fill(8));
            }
        }

        void run() {
            Job j = job(r, audio ? aq : q);
            j.sub = audio ? "" : sub;
            if (open && from != null && (from.length() > 0 || to.length() > 0)) {
                double f = from.length() == 0 ? 0 : secs(from.getText().toString()), t = to.length() == 0 ? r.dur : secs(to.getText().toString());
                if (f < 0 || t < 0 || f >= t || f >= r.dur) { Toast.makeText(a, "راجع وقت القص: لازم «من» يبقى قبل «لحد»", Toast.LENGTH_LONG).show(); return; }
                t = Math.min(t, Math.ceil(r.dur));
                if (f > 0 || t < Math.floor(r.dur)) { j.cut = plain(f) + "-" + plain(t); j.dur = t - f; j.title = r.title + " (" + mark(f) + " - " + mark(t) + ")"; }
            }
            start(j);
        }
    }

    static String plain(double s) { long x = Math.round(s); return String.format(java.util.Locale.US, "%d:%02d:%02d", x / 3600, x / 60 % 60, x % 60); }
    static String mark(double s) { return plain(s).replaceFirst("^0:0?", "").replace(':', '.'); }
    static double secs(String s) {
        StringBuilder b = new StringBuilder(); for (char c : s.trim().toCharArray()) b.append(Character.isDigit(c) ? (char) ('0' + Character.digit(c, 10)) : c == '.' || c == '،' || c == '-' ? ':' : c);
        double v = 0;
        try { for (String p : b.toString().split(":")) v = v * 60 + Integer.parseInt(p.trim()); return v; } catch (Throwable t) { return -1; }
    }

    static final String[][] PRE = {{"best", "أفضل جودة"}, {"1080", "1080p"}, {"720", "720p"}, {"480", "480p"}, {"mp3", "صوت MP3"}, {"m4a", "صوت M4A"}};

    String[] preset = {"720"};
    void presets(LinearLayout to) {
        preset[0] = Ui.sp(a).getString("q", "720");
        HorizontalScrollView h = new HorizontalScrollView(a); h.setHorizontalScrollBarEnabled(false);
        final LinearLayout l = Ui.row(a); h.addView(l);
        final Runnable[] d = new Runnable[1];
        d[0] = () -> { l.removeAllViews(); for (final String[] p : PRE) { TextView c = Ui.chip(a, p[1], preset[0].equals(p[0])); c.setOnClickListener(v -> { preset[0] = p[0]; d[0].run(); }); l.addView(c, Ui.lp(-2, -2, 0, 0, 0, 8, 0)); } };
        d[0].run();
        to.addView(h, Ui.fill(14));
    }

    void many(LinearLayout c, final Engine.Info r) {
        c.addView(Ui.text(a, Ui.count(r.entries.size(), "عنصر واحد", "عنصرين", "عناصر", "عنصر"), 14, Ui.MUTED, Ui.R), Ui.fill(8));
        presets(c);
        final TextView go = Ui.button(a, "", R.drawable.ic_down, Ui.ACC, Ui.ONACC), all = Ui.button(a, "", 0, Ui.SOFT, Ui.INK);
        LinearLayout b = Ui.row(a); b.addView(all, Ui.lp(0, -2, 2, 0, 0, 0, 0)); b.addView(go, Ui.lp(0, -2, 3, 10, 0, 0, 0));
        c.addView(b, Ui.fill(14));
        final ArrayList<ImageView> marks = new ArrayList<>();
        final Runnable up = () -> {
            int n = 0; for (int i = 0; i < r.entries.size(); i++) { boolean on = r.entries.get(i).on; if (on) n++; ImageView m = marks.get(i); m.setBackground(on ? Ui.shape(Ui.ACC, 9) : Ui.outline(0, Ui.LINE, 9)); m.setImageAlpha(on ? 255 : 0); }
            go.setText(n == 0 ? "علّم اللي عايزه" : "حمّل " + Ui.ar(n)); go.setAlpha(n == 0 ? .5f : 1); go.setEnabled(n > 0);
            all.setText(n == r.entries.size() ? "شيل الكل" : "علّم الكل");
        };
        for (final Engine.Entry e : r.entries) {
            LinearLayout l = Ui.row(a); l.setPadding(0, Ui.dp(7), 0, Ui.dp(7)); l.setMinimumHeight(Ui.dp(64));
            ImageView m = Ui.icon(a, R.drawable.ic_check, 0xFFFFFFFF, 26); m.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4)); marks.add(m); l.addView(m);
            ThumbView t = new ThumbView(a, 10); Thumbs.load(t, e.thumb, "", "", 180); l.addView(t, Ui.lp(80, 50, 0, 12, 0, 0, 0));
            LinearLayout w = Ui.col(a); TextView tt = Ui.text(a, e.title, 14, Ui.INK, Ui.R); tt.setMaxLines(2); tt.setEllipsize(android.text.TextUtils.TruncateAt.END); w.addView(tt);
            if (e.dur > 0) w.addView(Ui.text(a, Ui.clock(e.dur), 12, Ui.MUTED, Ui.R), Ui.fill(3));
            l.addView(w, Ui.grow(12)); l.setBackground(Ui.press(null, 12)); l.setClickable(true); l.setOnClickListener(v -> { e.on = !e.on; up.run(); });
            c.addView(l, Ui.fill(4));
        }
        all.setOnClickListener(v -> { boolean every = true; for (Engine.Entry e : r.entries) every &= e.on; for (Engine.Entry e : r.entries) e.on = !every; up.run(); });
        go.setOnClickListener(v -> {
            ArrayList<Job> l = new ArrayList<>();
            for (Engine.Entry e : r.entries) if (e.on) { Job j = Queue.make(e.url, preset[0]); j.title = e.title; j.thumb = e.thumb; j.dur = e.dur; j.items = e.items; l.add(j); }
            Collections.reverse(l); send(l);
        });
        up.run();
    }

    void batch(final ArrayList<String> ls) {
        LinearLayout c = card();
        LinearLayout h = Ui.row(a); h.addView(Ui.text(a, "لقيت " + Ui.count(ls.size(), "رابط", "رابطين", "روابط", "رابط"), 18, Ui.INK, Ui.B), Ui.grow(0));
        ImageView x = Ui.iconBtn(a, R.drawable.ic_close, "إغلاق", Ui.MUTED, 0); x.setOnClickListener(v -> clear()); h.addView(x);
        c.addView(h);
        for (String u : ls) { TextView t = Ui.text(a, u.replaceFirst("https?://(www\\.)?", ""), 13, Ui.MUTED, Ui.R); t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE); t.setTextDirection(View.TEXT_DIRECTION_LTR); c.addView(t, Ui.fill(8)); }
        presets(c);
        TextView go = Ui.button(a, "حمّلهم كلهم", R.drawable.ic_down, Ui.ACC, Ui.ONACC);
        go.setOnClickListener(v -> { ArrayList<Job> l = new ArrayList<>(); for (String u : ls) { Job j = Queue.make(u, preset[0]); if (Engine.IMG.matcher(u).find()) { j.q = "img"; j.direct = u; j.title = Engine.fileTitle(u); } l.add(j); } Collections.reverse(l); send(l); });
        c.addView(go, Ui.fill(14));
    }

    // ------------------------------------------------------------ resting state

    static final String[][] SITES = {{"يوتيوب", "https://m.youtube.com"}, {"فيسبوك", "https://m.facebook.com"}, {"إنستجرام", "https://www.instagram.com"}, {"تيك توك", "https://www.tiktok.com"}, {"إكس", "https://x.com"}, {"ساوند كلاود", "https://m.soundcloud.com"}, {"فيميو", "https://vimeo.com"}, {"ديلي موشن", "https://www.dailymotion.com"}};

    void fillRecent() {
        if (result.getChildCount() > 0) return;
        Ui.show(recent, true);
        recent.removeAllViews();
        ArrayList<Job> done = new ArrayList<>();
        for (Job j : Queue.get(a).list()) if (j.state == Job.DONE && done.size() < 10) done.add(j);
        if (done.isEmpty()) {
            LinearLayout h = Ui.col(a); h.setPadding(Ui.dp(20), Ui.dp(26), Ui.dp(20), 0);
            h.addView(Ui.text(a, "أسرع طريقة", 17, Ui.INK, Ui.B));
            h.addView(Ui.text(a, "من أي تطبيق اضغط «مشاركة» على الفيديو واختار Media Downloader. الرابط هيتفتح هنا على طول.", 15, Ui.MUTED, Ui.R), Ui.fill(8));
            recent.addView(h);
        } else {
            recent.addView(Ui.text(a, "آخر اللي حمّلته", 17, Ui.INK, Ui.B), Ui.lp(-1, -2, 0, 20, 26, 20, 12));
            HorizontalScrollView s = new HorizontalScrollView(a); s.setHorizontalScrollBarEnabled(false); s.setClipToPadding(false); s.setPadding(Ui.dp(12), 0, Ui.dp(12), 0);
            LinearLayout l = Ui.row(a); l.setGravity(Gravity.TOP); s.addView(l);
            for (final Job j : done) {
                LinearLayout w = Ui.col(a);
                ThumbView t = new ThumbView(a, 16); Thumbs.job(t, j); w.addView(t, Ui.lp(148, 96, 0, 0, 0, 0, 0));
                TextView n = Ui.text(a, j.name(), 13, Ui.INK, Ui.R); n.setMaxLines(2); n.setEllipsize(android.text.TextUtils.TruncateAt.END); w.addView(n, Ui.lp(148, -2, 0, 0, 8, 0, 0));
                w.setClickable(true); w.setContentDescription("افتح " + j.name()); w.setOnClickListener(v -> a.play(j));
                l.addView(w, Ui.lp(-2, -2, 0, 8, 0, 4, 0));
            }
            recent.addView(s);
        }
        recent.addView(Ui.text(a, "افتح موقع وحمّل منه", 17, Ui.INK, Ui.B), Ui.lp(-1, -2, 0, 20, 28, 20, 4));
        for (int i = 0; i < SITES.length; i += 4) {
            LinearLayout l = Ui.row(a);
            for (int k = i; k < i + 4; k++) { final String[] x = SITES[k]; TextView c = Ui.chip(a, x[0], false); c.setPadding(Ui.dp(4), 0, Ui.dp(4), 0); c.setTextSize(13); c.setBackground(Ui.press(Ui.shape(Ui.CARD, 14), 14)); c.setMinHeight(Ui.dp(50)); c.setOnClickListener(v -> a.browse(x[1])); l.addView(c, Ui.lp(0, -2, 1, 4, 0, 4, 0)); }
            recent.addView(l, Ui.lp(-1, -2, 0, 16, 8, 16, 0));
        }
    }
}
