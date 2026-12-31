package com.gipril.mediasaver;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.regex.Pattern;

/** A small browser that notices the video and audio files a page plays. */
final class BrowserPage {
    static final Pattern MEDIA = Pattern.compile("\\.(mp4|m4v|webm|mp3|m4a|aac|ogg|oga|opus|wav|flac|mov|mkv|3gp)(\\?|#|$)", Pattern.CASE_INSENSITIVE);
    static final Pattern AUDIO = Pattern.compile("\\.(mp3|m4a|aac|ogg|oga|opus|wav|flac)(\\?|#|$)", Pattern.CASE_INSENSITIVE);
    static final Pattern STREAM = Pattern.compile("\\.(m3u8|mpd)(\\?|#|$)", Pattern.CASE_INSENSITIVE);

    static class Item { String url, kind; }

    final MainActivity a;
    final LinearLayout view;
    final FrameLayout stage;
    final WebView web;
    final EditText box;
    final TextView get;
    final View bar;
    final LinkedHashMap<String, Item> found = new LinkedHashMap<>();
    String page = "", title = "";
    boolean opened;
    View full; WebChromeClient.CustomViewCallback fullCb;

    BrowserPage(MainActivity a) {
        this.a = a;
        view = Ui.col(a);
        LinearLayout top = Ui.row(a); top.setPadding(Ui.dp(6), Ui.dp(8), Ui.dp(6), Ui.dp(8));
        ImageView back = Ui.iconBtn(a, R.drawable.ic_back, "رجوع", Ui.INK, 0), re = Ui.iconBtn(a, R.drawable.ic_retry, "تحديث", Ui.INK, 0);
        box = new EditText(a); box.setHint("اكتب موقع أو كلمة بحث"); box.setTypeface(Ui.R); box.setTextSize(15); box.setTextColor(Ui.INK); box.setHintTextColor(Ui.MUTED); box.setSingleLine(true); box.setSelectAllOnFocus(true);
        box.setBackground(Ui.shape(Ui.CARD, 16)); box.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        box.setRawInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI); box.setImeOptions(EditorInfo.IME_ACTION_GO); box.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        box.setOnEditorActionListener((v, x, e) -> { type(box.getText().toString().trim()); return true; });
        top.addView(back); top.addView(box, Ui.grow(0)); top.addView(re);
        view.addView(top);
        FrameLayout pb = new FrameLayout(a); bar = new View(a); bar.setBackgroundColor(Ui.ACC); bar.setPivotX(0); bar.setScaleX(0); pb.addView(bar, Ui.match());
        view.addView(pb, Ui.lp(-1, 3, 0, 0, 0, 0, 0));

        stage = new FrameLayout(a);
        web = new WebView(a);
        stage.addView(web, Ui.match());
        get = Ui.button(a, "", R.drawable.ic_down, Ui.ACC, Ui.ONACC); get.setElevation(Ui.dp(6)); get.setMinHeight(Ui.dp(54));
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); gp.bottomMargin = Ui.dp(18);
        stage.addView(get, gp); Ui.show(get, false);
        view.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
        back.setOnClickListener(v -> { if (web.canGoBack()) web.goBack(); else a.tab(0); });
        re.setOnClickListener(v -> web.reload());
        get.setOnClickListener(v -> choose());
        setup();
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    void setup() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(true); s.setLoadWithOverviewMode(true); s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false);
        CookieManager.getInstance().setAcceptCookie(true); CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.addJavascriptInterface(new Object() { @JavascriptInterface public void found(String d) { for (String l : d.split("\n")) { String[] p = l.split("\t"); if (p[0].length() > 0) sort(p[0], p.length > 1 ? p[1] : ""); } } }, "MS");
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView v, String t) { title = t == null ? "" : t; }
            @Override public void onProgressChanged(WebView v, int p) { bar.setScaleX(p >= 100 ? 0 : p / 100f); }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) { full = v; fullCb = cb; v.setBackgroundColor(0xFF000000); a.full(v); }
            @Override public void onHideCustomView() { leaveFull(); }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { if ("GET".equalsIgnoreCase(r.getMethod())) sort(r.getUrl().toString(), ""); return null; }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { String u = r.getUrl().toString(); return !u.startsWith("http"); }
            @Override public void onPageStarted(WebView v, String u, android.graphics.Bitmap f) { synchronized (found) { found.clear(); } at(u); }
            @Override public void doUpdateVisitedHistory(WebView v, String u, boolean r) { if (!u.equals(page)) { synchronized (found) { found.clear(); } at(u); } }
            @Override public void onPageFinished(WebView v, String u) { at(u); scan(); }
        });
        web.setDownloadListener((u, ua, cd, mime, len) -> {
            if (u == null || !u.startsWith("http")) { Toast.makeText(a, "الموقع ده بيحمّل بطريقة مش مدعومة", Toast.LENGTH_LONG).show(); return; }
            String name = android.webkit.URLUtil.guessFileName(u, cd, mime).replaceAll("[\\\\/:*?\"<>|]", "_");
            String m = mime == null || mime.contains("octet") ? Files.mime(name) : mime;
            if (Files.media(m)) { Job j = Queue.make(u, m.startsWith("image") ? "img" : m.startsWith("audio") ? "m4a" : "best"); j.direct = u; j.title = name.replaceAll("\\.[A-Za-z0-9]{2,4}$", ""); j.referer = page; j.site = Engine.site(page); Queue.get(a).add(j); a.tab(1); return; }
            try {
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(u)).setTitle(name).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, Files.DIR + "/" + name);
                String ck = CookieManager.getInstance().getCookie(u); if (ck != null) r.addRequestHeader("Cookie", ck);
                r.addRequestHeader("User-Agent", ua); if (page.length() > 0) r.addRequestHeader("Referer", page);
                ((DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(r);
                Toast.makeText(a, "بدأ تحميل " + name + "، تابعه من الإشعارات", Toast.LENGTH_LONG).show();
            } catch (Throwable t) { Toast.makeText(a, "تعذّر بدء التحميل", Toast.LENGTH_LONG).show(); }
        });
    }

    void leaveFull() { if (full == null) return; a.unfull(full); full = null; if (fullCb != null) fullCb.onCustomViewHidden(); fullCb = null; }

    void at(String u) { page = u; if (!box.isFocused()) box.setText(u.startsWith("about:") ? "" : u); count(); }

    void type(String t) {
        if (t.length() == 0) return;
        ArrayList<String> l = Engine.links(t);
        open(!l.isEmpty() && !t.contains(" ") ? l.get(0) : "https://www.google.com/search?q=" + Uri.encode(t));
    }

    void open(String u) {
        opened = true;
        ((InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(box.getWindowToken(), 0); box.clearFocus();
        box.setText(u); web.loadUrl(u);
    }

    void shown() { if (!opened && page.length() == 0) open("https://www.google.com"); }

    boolean back() { if (full != null) { leaveFull(); return true; } if (web.canGoBack()) { web.goBack(); return true; } return false; }

    void scan() {
        web.evaluateJavascript("(function(){var o=[];function add(u,t){if(u)o.push(u+'\\t'+t)}"
            + "document.querySelectorAll('video,audio').forEach(function(m){var t=m.tagName.toLowerCase();add(m.currentSrc||m.src,t);m.querySelectorAll('source').forEach(function(s){add(s.src,t)})});"
            + "document.querySelectorAll('meta[property=\"og:video\"],meta[property=\"og:video:url\"],meta[property=\"og:audio\"]').forEach(function(x){if(/\\.(mp4|webm|mp3|m4a|m3u8)/i.test(x.content))add(x.content,'og')});"
            + "document.querySelectorAll('a[href]').forEach(function(a){if(/\\.(mp4|m4v|webm|mp3|m4a|aac|ogg|wav|flac|mov|mkv|3gp)(\\?|#|$)/i.test(a.href))add(a.href,'link')});"
            + "MS.found(o.join('\\n'))})()", null);
    }

    void sort(String u, String from) {
        if (u == null || !u.startsWith("http")) return;
        String k = STREAM.matcher(u).find() ? "stream" : AUDIO.matcher(u).find() || from.equals("audio") ? "audio" : MEDIA.matcher(u).find() || from.equals("video") ? "video" : null;
        if (k == null || u.contains("googlevideo.com") || u.contains("youtube.com/s/")) return;
        synchronized (found) { if (found.containsKey(u) || found.size() > 80) return; Item i = new Item(); i.url = u; i.kind = k; found.put(u, i); }
        a.runOnUiThread(this::count);
    }

    /** Sites the engine reads best from the page address itself. */
    boolean known() {
        String h = Engine.host(page), p; try { p = String.valueOf(Uri.parse(page).getPath()) + "?" + Uri.parse(page).getQuery(); } catch (Throwable t) { return false; }
        if (h.contains("youtube")) return p.contains("v=") || p.contains("/shorts/") || p.contains("list=");
        if (h.contains("instagram")) return p.matches(".*/(p|reel|reels|tv)/[^/]+.*");
        if (h.contains("tiktok")) return p.contains("/video/");
        if (h.contains("facebook")) return p.matches(".*(/watch|/videos/|/reel/|/share/|v=).*");
        if (h.equals("x.com") || h.contains("twitter")) return p.contains("/status/");
        if (h.contains("vimeo")) return p.matches("/\\d+.*");
        if (h.contains("dailymotion")) return p.contains("/video/");
        if (h.contains("soundcloud")) return p.matches("/[^/]+/[^/?]+.*") && !p.startsWith("/discover") && !p.startsWith("/search");
        return false;
    }

    void count() {
        int n; synchronized (found) { n = found.size(); }
        boolean k = known();
        Ui.show(get, k || n > 0);
        get.setText(k ? "حمّل من هنا" : "لقيت " + Ui.count(n, "ملف", "ملفين", "ملفات", "ملف"));
    }

    void choose() {
        if (known()) { a.look(page, page); return; }
        scan();
        final ArrayList<Item> l; synchronized (found) { l = new ArrayList<>(found.values()); }
        Sheet s = new Sheet(a, "الملفات اللي في الصفحة");
        s.item(R.drawable.ic_search, "اقرا الصفحة كلها بالمحرك", Ui.ACC, () -> a.look(page, page));
        for (final Item i : l) {
            String nm = Uri.parse(i.url).getLastPathSegment(); if (nm == null || nm.length() == 0) nm = Engine.host(i.url);
            if (nm.length() > 60) nm = nm.substring(0, 28) + "…" + nm.substring(nm.length() - 28);
            final String name = nm;
            s.item(i.kind.equals("audio") ? R.drawable.ic_music : R.drawable.ic_play, i.kind.equals("stream") ? "بث: " + name : name, Ui.INK, () -> {
                if (i.kind.equals("stream")) { a.look(i.url, page); return; }
                Job j = Queue.make(i.url, i.kind.equals("audio") ? "m4a" : "best"); j.direct = i.url; j.referer = page; j.site = Engine.site(page);
                j.title = title.length() > 0 && l.size() < 4 ? title : name.replaceAll("\\.[A-Za-z0-9]{2,4}$", "");
                a.home.start(j); a.tab(1);
            });
        }
        s.show();
    }
}
