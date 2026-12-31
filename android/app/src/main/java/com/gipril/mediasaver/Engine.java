package com.gipril.mediasaver;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.webkit.CookieManager;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** yt-dlp + ffmpeg: reads what a link offers and downloads it. Has no screen code. */
final class Engine {
    static final String UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";
    static volatile boolean ready, updating, fresh;
    static volatile String info = "";

    static class Entry { String title, url, thumb, items; double dur; boolean on; }

    /** What a link holds. */
    static class Info {
        String url, title = "", by = "", thumb = "", site = "", direct = "", kind = "video";
        double dur, audioSize;
        /** short side in pixels -> size in bytes (0 = unknown) */
        TreeMap<Integer, Double> res = new TreeMap<>();
        boolean hasAudio = true, hasVideo = true, inList, live;
        ArrayList<String> subs = new ArrayList<>(), autoSubs = new ArrayList<>();
        ArrayList<Entry> entries = new ArrayList<>();
    }

    interface Sink { void at(float pct, String msg); void title(String t); }

    // ---------------------------------------------------------------- engine set-up

    static synchronized void init(Context c) throws Exception {
        if (ready) return;
        Application ap = (Application) c.getApplicationContext();
        YoutubeDL.INSTANCE.init(ap);
        FFmpeg.INSTANCE.init(ap);
        ready = true;
    }

    static String version(Context c) { return c.getSharedPreferences("msengine", 0).getString("tag", "المدمجة مع البرنامج"); }

    /** Newest yt-dlp build straight from its GitHub releases. Returns null when fine, else what failed. */
    static synchronized String update(Context c) {
        SharedPreferences sp = c.getSharedPreferences("msengine", 0);
        String old = sp.getString("tag", "");
        updating = true;
        try {
            init(c);
            HttpURLConnection h = http("https://github.com/yt-dlp/yt-dlp-master-builds/releases/latest/download/yt-dlp", null);
            h.setInstanceFollowRedirects(false);
            int code = h.getResponseCode();
            String loc = h.getHeaderField("Location");
            if (code < 300 || code >= 400 || loc == null) throw new Exception("HTTP " + code);
            String tag = loc.replaceAll(".*/download/([^/]+)/.*", "$1");
            if (tag.equals(old)) { fresh = true; info = tag; return null; }
            File tmp = new File(c.getCacheDir(), "ytdlp.new");
            Files.pipe(http(loc, null).getInputStream(), new FileOutputStream(tmp));
            if (tmp.length() < 1000000L) throw new Exception("ملف المحرك ناقص");
            File dir = new File(new File(c.getNoBackupFilesDir(), "youtubedl-android"), "yt-dlp");
            dir.mkdirs();
            Files.pipe(new FileInputStream(tmp), new FileOutputStream(new File(dir, "yt-dlp")));
            tmp.delete();
            sp.edit().putString("tag", tag).apply();
            fresh = true; info = tag;
            return null;
        } catch (Throwable t) { info = version(c); return String.valueOf(t.getMessage()); }
        finally { updating = false; android.util.Log.i("msdl", "engine " + info); }
    }

    /** Runs once at app start so the first link is quick. */
    static void warm(Context c) {
        final Context ap = c.getApplicationContext();
        new Thread(() -> { try { init(ap); if (!fresh) update(ap); } catch (Throwable t) { android.util.Log.i("msdl", "warm " + t); } }).start();
    }

    static HttpURLConnection http(String u, String referer) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(15000); h.setReadTimeout(30000);
        h.setRequestProperty("User-Agent", UA);
        h.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        if (referer != null && referer.length() > 0) h.setRequestProperty("Referer", referer);
        return h;
    }

    // ---------------------------------------------------------------- links

    static final Pattern LINK = Pattern.compile("https?://[^\\s<>\"'،]+");

    static ArrayList<String> links(String text) {
        ArrayList<String> out = new ArrayList<>();
        if (text == null) return out;
        Matcher m = LINK.matcher(text);
        while (m.find()) { String u = m.group().replaceAll("[)\\].,؛]+$", ""); if (!out.contains(u)) out.add(u); }
        String t = text.trim();
        if (out.isEmpty() && t.matches("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)+(/\\S*)?")) out.add("https://" + t);
        return out;
    }

    static String host(String url) {
        try { String h = Uri.parse(url).getHost(); return h == null ? "" : h.toLowerCase().replaceFirst("^(www|m|mobile|web)\\.", ""); } catch (Throwable t) { return ""; }
    }

    static String site(String url) {
        String h = host(url);
        String[][] k = {{"youtu", "يوتيوب"}, {"facebook", "فيسبوك"}, {"fb.", "فيسبوك"}, {"instagram", "إنستجرام"}, {"tiktok", "تيك توك"}, {"soundcloud", "ساوند كلاود"}, {"twitter", "إكس"}, {"x.com", "إكس"}, {"vimeo", "فيميو"}, {"dailymotion", "ديلي موشن"}, {"pinterest", "بنترست"}, {"reddit", "ريديت"}, {"snapchat", "سناب شات"}, {"t.me", "تليجرام"}};
        for (String[] p : k) if (h.equals(p[0]) || (h.contains(p[0]) && !p[0].equals("x.com") && !p[0].equals("t.me"))) return p[1];
        return h;
    }

    /** The person's own session from the in-app browser, for this link's site only. Null when there is none. */
    static File cookies(Context c, String url, String tag) {
        try {
            String h = host(url);
            if (h.contains("youtu.be")) h = "youtube.com"; else if (h.equals("fb.watch")) h = "facebook.com";
            String[] p = h.split("\\.");
            String base = p.length <= 2 ? h : p[p.length - 2].length() <= 3 && p[p.length - 1].length() == 2 ? p[p.length - 3] + "." + p[p.length - 2] + "." + p[p.length - 1] : p[p.length - 2] + "." + p[p.length - 1];
            String ck = CookieManager.getInstance().getCookie("https://www." + base + "/");
            if (ck == null || ck.length() == 0) ck = CookieManager.getInstance().getCookie(url);
            if (ck == null || ck.length() == 0) return null;
            StringBuilder b = new StringBuilder("# Netscape HTTP Cookie File\n");
            for (String kv : ck.split(";\\s*")) {
                int e = kv.indexOf('=');
                if (e > 0) b.append(".").append(base).append("\tTRUE\t/\tTRUE\t2147483000\t").append(kv, 0, e).append("\t").append(kv.substring(e + 1)).append("\n");
            }
            File f = new File(c.getCacheDir(), "ck_" + tag + ".txt");
            FileOutputStream o = new FileOutputStream(f); o.write(b.toString().getBytes("UTF-8")); o.close();
            return f;
        } catch (Throwable t) { return null; }
    }

    static String str(JSONObject o, String k) { return o.isNull(k) ? "" : o.optString(k, ""); }

    // ---------------------------------------------------------------- reading a link

    static final Pattern IMG = Pattern.compile("\\.(jpe?g|png|webp|gif)(\\?|#|$)", Pattern.CASE_INSENSITIVE);

    static String fileTitle(String u) {
        String n = null; try { n = Uri.parse(u).getLastPathSegment(); } catch (Throwable t) { }
        return n == null || n.length() == 0 ? "ملف" : tidy(n.replaceAll("\\.[A-Za-z0-9]{2,4}$", ""));
    }

    /** File names used as titles read better with spaces. */
    static String tidy(String s) { return s.contains(" ") ? s : s.replace('_', ' ').trim(); }

    static void cancelLook() { try { YoutubeDL.INSTANCE.destroyProcessById("look"); } catch (Throwable t) { } }

    /** Reads the link without downloading. wholeList: also list the playlist a video belongs to. */
    static Info look(Context c, String url, boolean wholeList) throws Exception {
        Info r = new Info(); r.url = url; r.site = site(url);
        if (IMG.matcher(url).find()) { Info im = image(url); if (im != null) return im; }
        init(c);
        long t0 = System.currentTimeMillis();
        while (updating && System.currentTimeMillis() - t0 < 45000) Thread.sleep(200);
        boolean inList = url.contains("list=") && host(url).contains("youtu") && (url.contains("v=") || url.contains("youtu.be/"));
        File ck = cookies(c, url, "look");
        try {
            YoutubeDLRequest q = new YoutubeDLRequest(url);
            q.addOption("-J"); q.addOption("--flat-playlist"); q.addOption("--no-warnings");
            q.addOption("--playlist-end", "300"); q.addOption("--socket-timeout", "20");
            q.addOption(inList && !wholeList ? "--no-playlist" : "--yes-playlist");
            if (ck != null) q.addOption("--cookies", ck.getAbsolutePath());
            if ((c.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) q.addOption("-v");
            String out = YoutubeDL.INSTANCE.execute(q, "look", null).getOut();
            int a = out.indexOf('{');
            parse(new JSONObject(a > 0 ? out.substring(a) : out), r);
            r.title = tidy(r.title); r.inList = inList && !wholeList;
            return r;
        } catch (Throwable t) {
            if (Thread.interrupted() || String.valueOf(t).contains("Cancel")) throw new InterruptedException();
            android.util.Log.i("msdl", "LOOK " + url + " " + t.getMessage());
            Info alt = null;
            if (host(url).equals("instagram.com")) alt = instagram(url);
            if (alt == null) alt = image(url);
            if (alt != null) return alt;
            throw t instanceof Exception ? (Exception) t : new Exception(t);
        } finally { if (ck != null) ck.delete(); }
    }

    static void parse(JSONObject o, Info r) {
        r.title = str(o, "title");
        r.by = str(o, "uploader").length() > 0 ? str(o, "uploader") : str(o, "channel");
        r.thumb = thumb(o);
        r.dur = o.optDouble("duration", 0); if (Double.isNaN(r.dur)) r.dur = 0;
        r.live = o.optBoolean("is_live", false);
        JSONArray es = o.optJSONArray("entries");
        if (es != null) {
            JSONObject only = null; int real = 0;
            for (int i = 0; i < es.length(); i++) if (es.optJSONObject(i) != null) { real++; only = es.optJSONObject(i); }
            if (real == 1 && only.optJSONArray("formats") != null) { String t = r.title; parse(only, r); if (r.title.length() == 0) r.title = t; return; }
            for (int i = 0; i < es.length(); i++) {
                JSONObject e = es.optJSONObject(i);
                if (e == null) continue;
                Entry x = new Entry();
                x.title = str(e, "title").length() > 0 ? str(e, "title") : "عنصر " + Ui.ar(i + 1);
                x.thumb = thumb(e);
                x.dur = e.optDouble("duration", 0); if (Double.isNaN(x.dur)) x.dur = 0;
                String u = str(e, "url");
                if (str(e, "_type").startsWith("url") && u.startsWith("http")) x.url = u;
                else { x.url = r.url; x.items = String.valueOf(i + 1); }
                x.on = es.length() <= 20;
                r.entries.add(x);
            }
            if (r.thumb.length() == 0 && !r.entries.isEmpty()) r.thumb = r.entries.get(0).thumb;
            return;
        }
        JSONArray fs = o.optJSONArray("formats");
        if (fs == null) { fs = new JSONArray(); fs.put(o); }
        boolean v = false, au = false, unknown = false;
        TreeMap<Integer, Double> h264 = new TreeMap<>(), any = new TreeMap<>();
        TreeMap<Integer, Boolean> muxed = new TreeMap<>();
        for (int i = 0; i < fs.length(); i++) {
            JSONObject f = fs.optJSONObject(i);
            if (f == null || "mhtml".equals(str(f, "ext"))) continue;
            String vc = str(f, "vcodec"), ac = str(f, "acodec");
            double sz = f.optDouble("filesize", 0); if (!(sz > 0)) sz = f.optDouble("filesize_approx", 0);
            if (!(sz > 0) && r.dur > 0) sz = f.optDouble("tbr", 0) * 125 * r.dur;
            if (!(sz > 0)) sz = 0;
            if ("none".equals(vc)) { if (!"none".equals(ac)) { au = true; r.audioSize = Math.max(r.audioSize, sz); } continue; }
            v = true;
            if (!"none".equals(ac)) au = true;
            if (vc.length() == 0 && ac.length() == 0) unknown = true;
            int h = f.optInt("height", 0), w = f.optInt("width", 0);
            int s = h > 0 && w > 0 ? Math.min(h, w) : h;
            if (s <= 0) continue;
            boolean mux = !"none".equals(ac);
            TreeMap<Integer, Double> m = vc.startsWith("avc") || vc.startsWith("h264") ? h264 : any;
            if (sz >= (m.containsKey(s) ? m.get(s) : -1)) { m.put(s, sz); if (m == h264 || !h264.containsKey(s)) muxed.put(s, mux); }
        }
        r.res.putAll(any); r.res.putAll(h264);
        for (Integer s : new ArrayList<>(r.res.keySet())) { double z = r.res.get(s); if (z > 0 && Boolean.FALSE.equals(muxed.get(s))) r.res.put(s, z + r.audioSize); }
        r.hasVideo = v; r.hasAudio = au || unknown || fs.length() == 0;
        String ext = str(o, "ext");
        if (Files.mime("x." + ext).startsWith("audio") && r.res.isEmpty()) r.hasVideo = false;
        if (!r.hasVideo) r.kind = "audio";
        subs(o.optJSONObject("subtitles"), r.subs, false); subs(o.optJSONObject("automatic_captions"), r.autoSubs, true);
    }

    static void subs(JSONObject o, ArrayList<String> to, boolean few) {
        if (o == null) return;
        for (java.util.Iterator<String> i = o.keys(); i.hasNext(); ) {
            String k = i.next();
            if (k.equals("live_chat") || k.equals("danmaku")) continue;
            if (few && !k.equals("ar") && !k.equals("en") && !k.endsWith("-orig")) continue;
            to.add(k);
        }
    }

    static String thumb(JSONObject o) {
        String t = str(o, "thumbnail");
        if (t.startsWith("http")) return t;
        JSONArray a = o.optJSONArray("thumbnails");
        String best = "";
        if (a != null) for (int i = 0; i < a.length(); i++) { JSONObject x = a.optJSONObject(i); if (x != null && str(x, "url").startsWith("http")) best = str(x, "url"); }
        return best;
    }

    static String attr(String html, String prop) {
        Matcher m = Pattern.compile("<meta[^>]+(?:property|name)=[\"']" + Pattern.quote(prop) + "[\"'][^>]*>", Pattern.CASE_INSENSITIVE).matcher(html);
        if (!m.find()) return "";
        Matcher c = Pattern.compile("content=(\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE).matcher(m.group());
        if (!c.find()) return "";
        String s = c.group(2) != null ? c.group(2) : c.group(3);
        return android.text.Html.fromHtml(s, 0).toString();
    }

    static String page(HttpURLConnection h, int max) throws Exception {
        InputStream in = h.getInputStream(); ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int n;
        while (b.size() < max && (n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }

    /** A picture link, or a post whose only media is a picture. */
    static Info image(String url) {
        try {
            HttpURLConnection h = http(url, null);
            if (h.getResponseCode() >= 400) return null;
            String ct = String.valueOf(h.getContentType()).toLowerCase();
            Info r = new Info(); r.url = url; r.site = site(url); r.kind = "image"; r.hasAudio = r.hasVideo = false;
            if (ct.startsWith("image/")) {
                r.direct = r.thumb = url;
                r.title = fileTitle(url);
                h.disconnect();
                return r;
            }
            if (!ct.contains("html")) return null;
            String html = page(h, 700000);
            if (attr(html, "og:video").length() > 0 || attr(html, "og:video:url").length() > 0 || attr(html, "og:type").toLowerCase().contains("video")) return null;
            String img = attr(html, "og:image");
            if (!img.startsWith("http") || img.contains("/rsrc")) return null;
            r.direct = r.thumb = img;
            r.title = attr(html, "og:title");
            if (r.title.length() == 0) r.title = "صورة من " + r.site;
            return r;
        } catch (Throwable t) { return null; }
    }

    /** Public Instagram posts: the embed page Instagram itself serves to any site. */
    static Info instagram(String url) {
        try {
            Matcher m = Pattern.compile("instagram\\.com/(?:[^/]+/)?(?:reels?|p|tv)/([A-Za-z0-9_-]+)").matcher(url);
            if (!m.find()) return null;
            HttpURLConnection h = http("https://www.instagram.com/p/" + m.group(1) + "/embed/captioned/", null);
            if (h.getResponseCode() != 200) return null;
            String html = page(h, 3000000), v = json(html, "video_url");
            if (v.length() == 0) return null;
            Info r = new Info(); r.url = url; r.site = site(url); r.direct = v; r.title = "إنستجرام " + m.group(1); r.thumb = json(html, "display_url");
            return r;
        } catch (Throwable t) { return null; }
    }

    static String json(String html, String key) {
        Matcher m = Pattern.compile("\\\\?\"" + key + "\\\\?\":\\s*\\\\?\"(http.*?)\\\\?\"").matcher(html);
        return m.find() ? m.group(1).replace("\\\\\\/", "/").replace("\\/", "/").replace("\\\\u0026", "&").replace("\\u0026", "&").replace("\\", "") : "";
    }

    // ---------------------------------------------------------------- downloading

    static File dir(Context c, Job j) { File d = new File(new File(c.getExternalFilesDir(null), "jobs"), j.id); d.mkdirs(); return d; }
    static void clean(Context c, Job j) { File d = dir(c, j); File[] fs = d.listFiles(); if (fs != null) for (File f : fs) f.delete(); d.delete(); }

    static void kill(Job j) { j.stop = true; try { YoutubeDL.INSTANCE.destroyProcessById(j.id); } catch (Throwable t) { } }

    static class Stopped extends Exception { }

    static YoutubeDLRequest request(Context c, Job j, File dir, File ck, boolean extras, int attempt) {
        YoutubeDLRequest q = new YoutubeDLRequest(j.url);
        if (j.items == null) q.addOption("--no-playlist"); else { q.addOption("--yes-playlist"); q.addOption("--playlist-items", j.items); }
        q.addOption("--windows-filenames"); q.addOption("--no-mtime"); q.addOption("--newline"); q.addOption("--no-warnings");
        q.addOption("--socket-timeout", "20"); q.addOption("--retries", "10"); q.addOption("--fragment-retries", "10");
        q.addOption("-N", "4");
        q.addOption("-o", dir.getAbsolutePath() + "/" + (j.cut.length() > 0 ? j.title.replaceAll("[\\\\/:*?\"<>|\\n\\r\\t]", " ").replace("%", "%%") : "%(title).80s") + ".%(ext)s");
        if (ck != null) q.addOption("--cookies", ck.getAbsolutePath());
        if (j.referer.length() > 0) q.addOption("--referer", j.referer);
        if (attempt == 1) q.addOption("--user-agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1");
        if (attempt == 2) q.addOption("--user-agent", UA);
        boolean tag = extras && Ui.sp(c).getBoolean("tags", true);
        if (j.q.equals("mp3") || j.q.equals("m4a")) {
            q.addOption("-x"); q.addOption("--audio-format", j.q); q.addOption("--audio-quality", "0");
            q.addOption("-f", (j.q.equals("mp3") ? "ba" : "ba[ext=m4a]/ba") + "/b[height<=480]/b[height<=720]/b");
            if (tag) { q.addOption("--embed-metadata"); q.addOption("--embed-thumbnail"); q.addOption("--convert-thumbnails", "jpg"); }
        } else {
            q.addOption("-f", "bv*+ba/b");
            q.addOption("-S", (j.q.equals("best") ? "res" : "res:" + j.q) + ",vcodec:h264,acodec:m4a");
            q.addOption("--merge-output-format", "mp4");
            if (tag) q.addOption("--embed-metadata");
            if (extras && j.sub.length() > 0) {
                q.addOption("--write-subs"); q.addOption("--write-auto-subs"); q.addOption("--sub-langs", j.sub);
                q.addOption("--convert-subs", "srt"); q.addOption("--embed-subs");
            }
        }
        if (j.cut.length() > 0) q.addOption("--download-sections", "*" + j.cut);
        return q;
    }

    static final Pattern SPEED = Pattern.compile("at\\s+~?\\s*([0-9.]+)([KMG]?)iB/s"), TOTAL = Pattern.compile("of\\s+~?\\s*([0-9.]+)([KMG]?)iB");
    static double num(Matcher m) { double v = Double.parseDouble(m.group(1)); return m.group(2).equals("K") ? v * 1024 : m.group(2).equals("M") ? v * 1048576 : m.group(2).equals("G") ? v * 1073741824 : v; }

    /** Downloads the job into its own folder, then publishes it. Throws Stopped when paused or cancelled. */
    static void download(Context c, Job j, Sink sink) throws Exception {
        File dir = dir(c, j);
        if (j.direct.length() > 0) direct(c, j, dir, sink);
        else engine(c, j, dir, sink);
        if (j.stop) throw new Stopped();
        sink.at(1, "بيتحفظ في الموبايل");
        File[] fs = dir.listFiles();
        JSONArray done = new JSONArray(), other = new JSONArray();
        long total = 0;
        if (fs != null) {
            Arrays.sort(fs, (x, y) -> x.getName().compareTo(y.getName()));
            for (File f : fs) {
                String n = f.getName(), mt = Files.mime(n);
                if (n.endsWith(".part") || n.endsWith(".ytdl") || n.contains(".part-") || n.contains(".temp.") || f.length() == 0) continue;
                boolean main = Files.media(mt) && (j.q.equals("img") || !mt.startsWith("image"));
                if (!main && !n.endsWith(".srt")) continue;
                JSONObject o = Files.save(c, f);
                total += o.optLong("size");
                (main ? done : other).put(o);
            }
        }
        if (done.length() == 0) throw new Exception("مفيش ملف اتنزل");
        for (int i = 0; i < other.length(); i++) done.put(other.get(i));
        j.files = done; j.size = total;
        clean(c, j);
    }

    static void engine(Context c, Job j, File dir, Sink sink) throws Exception {
        sink.at(-1, "بيجهّز المحرك");
        init(c);
        long t0 = System.currentTimeMillis();
        while (updating && !j.stop && System.currentTimeMillis() - t0 < 60000) Thread.sleep(300);
        final long[] beat = {System.currentTimeMillis()};
        final boolean[] fin = {false}, stuck = {false};
        final String[] last = {""};
        final int[] part = {0};
        final long quiet = j.cut.length() > 0 ? 1800000L : 180000L;
        Thread dog = new Thread(() -> {
            while (!fin[0]) {
                try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
                if (!fin[0] && System.currentTimeMillis() - beat[0] > quiet) { stuck[0] = true; try { YoutubeDL.INSTANCE.destroyProcessById(j.id); } catch (Throwable t) { } return; }
            }
        });
        dog.start();
        boolean extras = true;
        try {
            for (int attempt = 0; ; ) {
                if (j.stop) throw new Stopped();
                part[0] = 0;
                File ck = cookies(c, j.url, j.id);
                try {
                    sink.at(-1, j.cut.length() > 0 ? "بيقص الجزء اللي اخترته، ممكن ياخد وقت" : "بيقرا الرابط");
                    YoutubeDL.INSTANCE.execute(request(c, j, dir, ck, extras, attempt), j.id, (p, eta, line) -> {
                        beat[0] = System.currentTimeMillis();
                        String ln = line == null ? "" : line.trim();
                        if (ln.length() > 0) last[0] = ln;
                        if (ln.contains("Destination:") && ln.startsWith("[download]") && !ln.endsWith(".srt") && !ln.endsWith(".vtt")) {
                            part[0]++;
                            String n = new File(ln.substring(ln.indexOf("Destination:") + 12).trim()).getName();
                            sink.title(n.replaceAll("(\\.f[0-9A-Za-z_-]+)?\\.[A-Za-z0-9]{2,5}$", ""));
                        }
                        if (ln.startsWith("[Merger]")) sink.at(0.99f, "بيجمع الصورة مع الصوت");
                        else if (ln.startsWith("[ExtractAudio]")) sink.at(0.97f, "بيحوّل لصوت");
                        else if (ln.startsWith("[download]") && ln.contains("%") && p != null && p >= 0) {
                            Matcher s = SPEED.matcher(ln), o = TOTAL.matcher(ln);
                            String msg = "";
                            if (o.find()) { double z = num(o); msg = Ui.size(z * p / 100) + " من " + Ui.size(z); if (part[0] <= 1) j.size = (long) z; }
                            if (s.find()) msg += "، " + Ui.size(num(s)) + "/ث";
                            if (eta != null && eta > 0) msg += "، باقي " + Ui.clock(eta);
                            boolean two = !j.q.equals("mp3") && !j.q.equals("m4a");
                            float f = p / 100f;
                            sink.at(two ? (part[0] <= 1 ? f * 0.9f : 0.9f + f * 0.08f) : f * 0.95f, msg);
                        }
                        return kotlin.Unit.INSTANCE;
                    });
                    return;
                } catch (Throwable e) {
                    if (j.stop) throw new Stopped();
                    String raw = String.valueOf(e.getMessage()), em = raw.toLowerCase();
                    android.util.Log.i("msdl", "ERR " + raw);
                    if (stuck[0]) throw new Exception("المحرك وقف ومفيش تقدم.\n" + last[0]);
                    if (extras && (em.contains("postprocess") || em.contains("thumbnail") || em.contains("metadata") || em.contains("subtitle") || em.contains("mutagen") || em.contains("conversion failed"))) {
                        extras = false;
                        if (j.sub.length() > 0) j.note = "اتحمّل من غير الترجمة، الموقع ما سمحش بيها";
                        continue;
                    }
                    boolean again = attempt < 2 && (em.contains("rate-limit") || em.contains("429") || em.contains("too many") || em.contains("not available") || em.contains("unable to download"));
                    if (offline(em) || !again) throw e instanceof Exception ? (Exception) e : new Exception(e);
                    attempt++;
                    sink.at(-1, "الموقع رفض، بيحاول تاني");
                    beat[0] = System.currentTimeMillis();
                    for (int k = 0; k < 5 * attempt && !j.stop; k++) Thread.sleep(1000);
                    beat[0] = System.currentTimeMillis();
                } finally { if (ck != null) ck.delete(); }
            }
        } finally { fin[0] = true; dog.interrupt(); }
    }

    static void direct(Context c, Job j, File dir, Sink sink) throws Exception {
        sink.at(-1, "بيبدأ");
        String name = j.title.replaceAll("[\\\\/:*?\"<>|\\n\\r\\t]", " ").trim();
        if (name.length() == 0) name = "media";
        if (name.length() > 80) name = name.substring(0, 80).trim();
        File part = new File(dir, "file.part");
        long have = part.length();
        HttpURLConnection h = http(j.direct, j.referer);
        if (have > 0) h.setRequestProperty("Range", "bytes=" + have + "-");
        int code = h.getResponseCode();
        if (code == 416) { part.delete(); have = 0; h = http(j.direct, j.referer); code = h.getResponseCode(); }
        if (code >= 400) throw new Exception("HTTP Error " + code);
        if (code != 206) have = 0;
        String ct = String.valueOf(h.getContentType()).toLowerCase().split(";")[0].trim();
        long len = h.getContentLength(); if (len > 0) len += have;
        InputStream in = h.getInputStream();
        FileOutputStream out = new FileOutputStream(part, have > 0);
        byte[] b = new byte[65536]; int n; long got = have, t0 = System.currentTimeMillis(), g0 = got;
        try {
            while ((n = in.read(b)) > 0) {
                if (j.stop) throw new Stopped();
                out.write(b, 0, n); got += n;
                long dt = System.currentTimeMillis() - t0;
                if (dt > 500) { sink.at(len > 0 ? (float) got / len : -1, Ui.size(got) + (len > 0 ? " من " + Ui.size(len) : "") + "، " + Ui.size((got - g0) * 1000.0 / dt) + "/ث"); t0 += dt; g0 = got; }
            }
        } finally { out.close(); in.close(); }
        if (len > 0 && got < len) throw new Exception("connection lost");
        String ext = null;
        Matcher m = Pattern.compile("\\.([A-Za-z0-9]{3,4})(\\?|#|$)").matcher(j.direct);
        if (m.find() && Files.media(Files.mime("x." + m.group(1)))) ext = m.group(1).toLowerCase();
        if (ct.contains("png")) ext = "png"; else if (ct.contains("webp")) ext = "webp"; else if (ct.contains("gif")) ext = "gif"; else if (ct.equals("image/jpeg")) ext = "jpg";
        if (ext == null) ext = ct.startsWith("audio") ? (ct.contains("mpeg") ? "mp3" : "m4a") : ct.contains("webm") ? "webm" : "mp4";
        if (!part.renameTo(new File(dir, name + "." + ext))) throw new Exception("تعذّر حفظ الملف");
    }

    static boolean offline(String em) { return em.contains("resolve host") || em.contains("name resolution") || em.contains("no address associated") || em.contains("network is unreachable") || em.contains("connection lost") || em.contains("unable to connect") || em.contains("software caused connection abort"); }

    static boolean needsLogin(String raw) {
        String r = raw == null ? "" : raw.toLowerCase();
        return r.contains("login required") || r.contains("sign in") || r.contains("log in") || r.contains("logged-in") || r.contains("cookies") || r.contains("private") || r.contains("not a bot");
    }

    static String friendly(String raw) {
        String r = raw == null ? "" : raw.toLowerCase();
        if (r.contains("drm")) return "المحتوى ده محمي من صاحبه ومش بيتحمّل.";
        if (needsLogin(raw)) return "الموقع طالب تسجيل دخول. ادخل بحسابك من المتصفح وجرّب تاني.";
        if (r.contains("rate-limit") || r.contains("429") || r.contains("too many")) return "الموقع وقّف المحاولات شوية. جرّب بعد دقايق.";
        if (r.contains("unsupported url") || r.contains("no video") || r.contains("no media")) return "مالقيتش فيديو أو صوت في الرابط ده. افتحه في المتصفح وشغّله، والبرنامج هيلقطه.";
        if (offline(r) || r.contains("timed out") || r.contains("network")) return "النت قطع. لما يرجع اضغط إعادة.";
        if (r.contains("no space") || r.contains("enospc")) return "المساحة على الموبايل خلصت. امسح شوية ملفات وجرّب تاني.";
        if (r.contains("not available") || r.contains("unavailable") || r.contains("404") || r.contains("removed") || r.contains("deleted")) return "المحتوى ده اتشال أو مش متاح في بلدك.";
        if (r.contains("المحرك وقف")) return "التحميل وقف من غير تقدم. اضغط إعادة وهيكمّل من مكانه.";
        return "التحميل ما كملش. اضغط إعادة، ولو اتكرر حدّث المحرك من الإعدادات.";
    }
}
