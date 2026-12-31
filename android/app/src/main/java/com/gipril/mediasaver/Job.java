package com.gipril.mediasaver;

import org.json.JSONArray;
import org.json.JSONObject;

/** One download, waiting, running or finished. */
final class Job {
    static final int WAIT = 0, RUN = 1, PAUSED = 2, DONE = 3, FAIL = 4, NET = 5;

    String id, url, title = "", thumb = "", site = "", q = "best", items, sub = "", cut = "", referer = "", err = "", note = "";
    /** Direct file address: fetched as is, without the engine. */
    String direct = "";
    double dur;
    int state = WAIT;
    long at, size;
    JSONArray files = new JSONArray();

    // live only
    transient volatile float pct = -1;
    transient volatile String live = "";
    transient volatile boolean stop;

    boolean audio() { return q.equals("mp3") || q.equals("m4a") || (state == DONE && mime().startsWith("audio")); }
    boolean image() { return q.equals("img") || (state == DONE && mime().startsWith("image")); }
    boolean active() { return state == WAIT || state == RUN || state == NET; }

    JSONObject file(int i) { JSONObject o = files.optJSONObject(i); return o == null ? new JSONObject() : o; }
    String mime() { return file(0).optString("mime", ""); }
    String uri() { return file(0).optString("uri", ""); }

    String name() {
        if (title.length() > 0) return title;
        String n = file(0).optString("name", "");
        return n.length() > 0 ? n.replaceAll("\\.[A-Za-z0-9]{2,5}$", "") : url;
    }

    JSONObject json() {
        try {
            return new JSONObject().put("id", id).put("url", url).put("title", title).put("thumb", thumb).put("site", site).put("q", q)
                .put("items", items == null ? "" : items).put("sub", sub).put("cut", cut).put("referer", referer).put("err", err).put("note", note)
                .put("direct", direct).put("dur", dur).put("state", state).put("at", at).put("size", size).put("files", files);
        } catch (Exception e) { return new JSONObject(); }
    }

    static Job of(JSONObject o) {
        Job j = new Job();
        j.id = o.optString("id"); j.url = o.optString("url"); j.title = o.optString("title"); j.thumb = o.optString("thumb"); j.site = o.optString("site");
        j.q = o.optString("q", "best"); j.items = o.optString("items"); if (j.items.length() == 0) j.items = null;
        j.sub = o.optString("sub"); j.cut = o.optString("cut"); j.referer = o.optString("referer"); j.err = o.optString("err"); j.note = o.optString("note");
        j.direct = o.optString("direct"); j.dur = o.optDouble("dur", 0); j.state = o.optInt("state"); j.at = o.optLong("at"); j.size = o.optLong("size");
        if (o.optJSONArray("files") != null) j.files = o.optJSONArray("files");
        return j;
    }
}
