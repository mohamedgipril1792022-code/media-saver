package com.gipril.mediasaver;

import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

/** WhatsApp statuses already watched on this phone, in a grid, ready to save. */
final class StatusPage {
    static final int REQ_TREE = 41;
    static class It { String name, mime; long size, mod; Uri uri; boolean video; String id() { return name + ":" + size; } }

    final MainActivity a;
    final LinearLayout view, tools, empty;
    final android.widget.GridView grid;
    final TextView info, all;
    final SharedPreferences sp;
    final Set<String> saved;
    List<It> items = new ArrayList<>(), shown = new ArrayList<>();
    int gen, kind;

    StatusPage(MainActivity a) {
        this.a = a;
        sp = a.getSharedPreferences("status", 0);
        saved = new HashSet<>(sp.getStringSet("saved", new HashSet<>()));
        view = Ui.col(a);
        LinearLayout top = Ui.row(a); top.setPadding(Ui.dp(20), Ui.dp(14), Ui.dp(12), 0);
        LinearLayout w = Ui.col(a); w.addView(Ui.text(a, "حالات واتساب", 24, Ui.INK, Ui.B)); info = Ui.text(a, "", 13, Ui.MUTED, Ui.R); w.addView(info, Ui.fill(4));
        top.addView(w, Ui.grow(0));
        ImageView re = Ui.iconBtn(a, R.drawable.ic_retry, "تحديث", Ui.INK, 0); re.setOnClickListener(v -> load()); top.addView(re);
        view.addView(top);
        tools = Ui.row(a); view.addView(tools, Ui.lp(-1, -2, 0, 16, 12, 16, 8));
        all = Ui.chip(a, "احفظ الكل", true); all.setOnClickListener(v -> saveAll());
        empty = Ui.col(a); empty.setPadding(Ui.dp(20), Ui.dp(32), Ui.dp(20), 0); view.addView(empty);
        grid = new android.widget.GridView(a); grid.setNumColumns(3); grid.setHorizontalSpacing(Ui.dp(6)); grid.setVerticalSpacing(Ui.dp(6)); grid.setPadding(Ui.dp(12), 0, Ui.dp(12), Ui.dp(16)); grid.setClipToPadding(false); grid.setVerticalScrollBarEnabled(false);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setAdapter(ad); view.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        drawTools();
    }

    void drawTools() {
        tools.removeAllViews();
        String[] n = {"الكل", "فيديو", "صور"};
        for (int i = 0; i < 3; i++) { final int k = i; TextView c = Ui.chip(a, n[i], kind == i); if (kind != i) c.setBackground(Ui.press(Ui.shape(Ui.CARD, 21), 21)); c.setOnClickListener(v -> { kind = k; drawTools(); draw(""); }); tools.addView(c, Ui.lp(-2, -2, 0, 0, 0, 8, 0)); }
        tools.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1)); tools.addView(all);
    }

    void askFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        try { i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", Build.VERSION.SDK_INT >= 30 ? "primary:Android/media" : "primary:")); } catch (Throwable t) { }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try { a.startActivityForResult(i, REQ_TREE); } catch (Throwable t) { Toast.makeText(a, "تعذّر فتح اختيار المجلدات", Toast.LENGTH_LONG).show(); }
    }

    void picked(Intent d) {
        try { a.getContentResolver().takePersistableUriPermission(d.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Throwable t) { }
        sp.edit().putString("tree", d.getData().toString()).apply(); load();
    }

    static boolean media(String n) { String m = Files.mime(n); return m.startsWith("image") || m.startsWith("video"); }

    void load() {
        final int my = ++gen;
        info.setText("بيقرا الحالات");
        Thumbs.pool.execute(() -> {
            final List<It> out = new ArrayList<>(); String why = "";
            try {
                Set<String> seen = new HashSet<>();
                File ext = Environment.getExternalStorageDirectory();
                for (String p : new String[]{"Android/media/com.whatsapp/WhatsApp/Media/.Statuses", "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses", "WhatsApp/Media/.Statuses", "WhatsApp Business/Media/.Statuses"}) {
                    File[] fs = null; try { fs = new File(ext, p).listFiles(); } catch (Throwable t) { }
                    if (fs != null) for (File f : fs) {
                        if (!f.isFile() || !media(f.getName()) || !seen.add(f.getName() + ":" + f.length())) continue;
                        It it = new It(); it.name = f.getName(); it.size = f.length(); it.mod = f.lastModified(); it.uri = Uri.fromFile(f); it.mime = Files.mime(it.name); it.video = it.mime.startsWith("video"); out.add(it);
                    }
                }
                String t = sp.getString("tree", null);
                if (out.isEmpty() && t != null) why = tree(Uri.parse(t), out);
            } catch (Throwable e) { why = "تعذّرت قراءة الحالات: " + e.getMessage(); }
            java.util.Collections.sort(out, (x, y) -> Long.compare(y.mod, x.mod));
            final String w = why;
            a.runOnUiThread(() -> { if (my == gen) { items = out; draw(w); } });
        });
    }

    /** Walks the picked folder looking for .Statuses. Returns a note when it is not there. */
    String tree(Uri tree, List<It> out) {
        ContentResolver cr = a.getContentResolver();
        String root; try { root = DocumentsContract.getTreeDocumentId(tree); } catch (Throwable t) { return "المجلد المحفوظ مش صالح، اختاره تاني."; }
        ArrayList<String> st = new ArrayList<>(); if (root.endsWith(".Statuses")) st.add(root);
        LinkedList<String[]> q = new LinkedList<>(); if (st.isEmpty()) q.add(new String[]{root, "0"});
        boolean open = false;
        while (!q.isEmpty()) {
            String[] cur = q.removeFirst(); int depth = Integer.parseInt(cur[1]);
            try (Cursor c = cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, cur[0]), new String[]{"document_id", "_display_name", "mime_type"}, null, null, null)) {
                open = open || c != null;
                while (c != null && c.moveToNext()) {
                    if (!DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2))) continue;
                    String nm = c.getString(1);
                    if (".Statuses".equals(nm)) st.add(c.getString(0));
                    else if (depth < 4 && !nm.startsWith("WhatsApp ") || nm.equals("WhatsApp Business")) q.add(new String[]{c.getString(0), String.valueOf(depth + 1)});
                }
            } catch (Throwable t) { }
        }
        if (st.isEmpty()) return open || root.endsWith(".Statuses") ? "مالقيتش مجلد الحالات جوه المجلد اللي اخترته." : "الإذن على المجلد راح، اختاره تاني.";
        for (String id : st) try (Cursor c = cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), new String[]{"document_id", "_display_name", "_size", "last_modified"}, null, null, null)) {
            while (c != null && c.moveToNext()) {
                String nm = c.getString(1); if (nm == null || !media(nm)) continue;
                It it = new It(); it.name = nm; it.size = c.getLong(2); it.mod = c.getLong(3); it.uri = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)); it.mime = Files.mime(nm); it.video = it.mime.startsWith("video"); out.add(it);
            }
        } catch (Throwable t) { return "تعذّرت قراءة المجلد."; }
        return "";
    }

    void draw(String why) {
        shown = new ArrayList<>(); for (It i : items) if (kind == 0 || (kind == 1) == i.video) shown.add(i);
        boolean none = items.isEmpty(), has = sp.getString("tree", null) != null;
        info.setText(none ? "" : Ui.count(shown.size(), "حالة واحدة", "حالتين", "حالات", "حالة"));
        Ui.show(tools, !none); Ui.show(grid, !none); Ui.show(empty, none); empty.removeAllViews();
        if (none) {
            boolean ask = !has || why.length() > 0;
            empty.addView(Ui.text(a, ask ? "محتاج إذن مرة واحدة" : "مفيش حالات دلوقتي", 18, Ui.INK, Ui.B));
            empty.addView(Ui.text(a, why.length() > 0 ? why : ask ? "هيفتح لك مجلدات الموبايل على Android/media. ادخل com.whatsapp واضغط «استخدام هذا المجلد» تحت." : "اتفرج على الحالة في واتساب الأول، وبعدها ارجع هنا واضغط تحديث.", 15, Ui.MUTED, Ui.R), Ui.fill(8));
            TextView b = Ui.button(a, ask ? "اختار المجلد" : "تحديث", 0, Ui.ACC, Ui.ONACC); b.setOnClickListener(v -> { if (ask) askFolder(); else load(); }); empty.addView(b, Ui.lp(-2, -2, 0, 0, 18, 0, 0));
        }
        ad.notifyDataSetChanged();
    }

    final android.widget.BaseAdapter ad = new android.widget.BaseAdapter() {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View v, android.view.ViewGroup p) { Cell c = v == null ? new Cell() : (Cell) v.getTag(); c.bind(shown.get(i)); return c.f; }
    };

    final class Cell {
        final FrameLayout f = new FrameLayout(a);
        final ThumbView t = new ThumbView(a, 14);
        final ImageView play = Ui.icon(a, R.drawable.ic_play, 0xFFFFFFFF, 26), save = Ui.iconBtn(a, R.drawable.ic_down, "احفظ", 0xFFFFFFFF, 0);
        It it;
        Cell() {
            f.setTag(this);
            f.addView(t, new FrameLayout.LayoutParams(-1, Ui.dp(168)));
            play.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4)); play.setBackground(Ui.shape(0x9915183C, 13));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.dp(26), Ui.dp(26), Gravity.TOP | Gravity.START); p.setMargins(Ui.dp(8), Ui.dp(8), Ui.dp(8), 0); f.addView(play, p);
            FrameLayout.LayoutParams s = new FrameLayout.LayoutParams(Ui.dp(44), Ui.dp(44), Gravity.BOTTOM | Gravity.END); s.setMargins(Ui.dp(6), 0, Ui.dp(6), Ui.dp(6)); save.setPadding(Ui.dp(11), Ui.dp(11), Ui.dp(11), Ui.dp(11)); f.addView(save, s);
            t.setOnClickListener(v -> PlayerActivity.open(a, it.uri.toString(), it.mime, "حالة", ""));
            save.setOnClickListener(v -> save(it));
        }
        void bind(It x) {
            it = x; t.icon(x.video ? R.drawable.ic_play : R.drawable.ic_image); Thumbs.load(t, "", x.uri.toString(), x.mime, 240);
            Ui.show(play, x.video);
            boolean ok = saved.contains(x.id()); save.setImageResource(ok ? R.drawable.ic_check : R.drawable.ic_down); save.setBackground(Ui.press(Ui.shape(ok ? Ui.OK : Ui.ACC, 22), 22)); save.setContentDescription(ok ? "اتحفظت" : "احفظ");
        }
    }

    String copy(It it) {
        try {
            String nm = "status_" + (it.mod > 0 ? it.mod : System.currentTimeMillis()) + "_" + it.name;
            org.json.JSONObject o = Files.save(a, a.getContentResolver().openInputStream(it.uri), nm, it.mime);
            Queue.get(a).addDone(o, "حالة واتساب");
            synchronized (saved) { saved.add(it.id()); sp.edit().putStringSet("saved", new HashSet<>(saved)).apply(); }
            return null;
        } catch (Throwable t) { return String.valueOf(t.getMessage()); }
    }

    void save(final It it) {
        if (saved.contains(it.id())) { Toast.makeText(a, "محفوظة قبل كده", Toast.LENGTH_SHORT).show(); return; }
        Thumbs.pool.execute(() -> { final String e = copy(it); a.runOnUiThread(() -> { ad.notifyDataSetChanged(); Toast.makeText(a, e == null ? "اتحفظت" : "ما اتحفظتش: " + e, Toast.LENGTH_SHORT).show(); }); });
    }

    void saveAll() {
        final List<It> l = new ArrayList<>(); for (It i : shown) if (!saved.contains(i.id())) l.add(i);
        if (l.isEmpty()) { Toast.makeText(a, "كلهم محفوظين", Toast.LENGTH_SHORT).show(); return; }
        Thumbs.pool.execute(() -> { int ok = 0; for (It i : l) if (copy(i) == null) ok++; final int n = ok; a.runOnUiThread(() -> { ad.notifyDataSetChanged(); Toast.makeText(a, "اتحفظ " + Ui.ar(n) + " من " + Ui.ar(l.size()), Toast.LENGTH_LONG).show(); }); });
    }
}
