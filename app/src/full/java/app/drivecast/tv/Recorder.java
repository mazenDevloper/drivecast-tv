package app.drivecast.tv;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/** ⏺ (asked 29 Dec) no recording at all: nothing here opens a channel, so no place of the subscription is ever taken.
 *  What was recorded before stays playable from «تسجيلاتي» until its own time ends (a goal an hour, a programme two days), then goes. */
final class Recorder {
    private static Context app; private static JSONArray jobs = new JSONArray();
    private static SharedPreferences prefs() { return app.getSharedPreferences("rec", Context.MODE_PRIVATE); }
    private static void save() { prefs().edit().putString("jobs", jobs.toString()).apply(); }
    private static void wipe(File f) { try { File[] k = f.listFiles(); if (k != null) for (File x : k) wipe(x); f.delete(); } catch (Throwable ignored) { } }

    static synchronized void init(Context c) {
        if (app != null) return;
        app = c.getApplicationContext();
        try { jobs = new JSONArray(prefs().getString("jobs", "[]")); } catch (Throwable e) { jobs = new JSONArray(); }
        tidy();
    }
    /** the goals' loop and the programmes not begun are dropped; one cut in the middle is closed where it stopped; what is past its time goes */
    private static void tidy() {
        long now = System.currentTimeMillis(); JSONArray keep = new JSONArray(); boolean changed = false;
        for (int k = 0; k < jobs.length(); k++) {
            JSONObject j = jobs.optJSONObject(k); if (j == null) { changed = true; continue; }
            String st = j.optString("st"), d = j.optString("dir");
            if ("buf".equals(j.optString("kind")) || "wait".equals(st) || now > j.optLong("keep")) { changed = true; if (!d.isEmpty()) drop(d); continue; }
            if ("rec".equals(st)) {
                changed = true;
                try { j.put("st", "done"); } catch (Throwable ignored) { }
                File f = new File(d, "index.m3u8");
                if (!d.isEmpty() && f.isFile()) try (OutputStream o = new FileOutputStream(f, true)) { o.write("#EXT-X-ENDLIST\n".getBytes("UTF-8")); } catch (Throwable ignored) { }
            }
            keep.put(j);
        }
        if (changed) { jobs = keep; save(); }
    }
    private static void drop(String dir) { final File f = new File(dir); new Thread(() -> wipe(f), "rec-wipe").start(); }

    static synchronized void del(Context c, String id) {
        init(c); JSONArray keep = new JSONArray();
        for (int k = 0; k < jobs.length(); k++) { JSONObject j = jobs.optJSONObject(k); if (j == null) continue; if (id.equals(j.optString("id"))) { if (!j.optString("dir").isEmpty()) drop(j.optString("dir")); } else keep.put(j); }
        jobs = keep; save();
    }
    static synchronized String list(Context c) {
        init(c); tidy(); JSONArray out = new JSONArray();
        try { for (int k = jobs.length() - 1; k >= 0; k--) { JSONObject o = new JSONObject(jobs.getJSONObject(k).toString()); o.remove("url"); o.remove("dir"); out.put(o); } } catch (Throwable ignored) { }
        return out.toString();
    }
    static synchronized File file(Context c, String id, String name) {
        init(c);
        if (!id.matches("[0-9a-z]{2,20}") || !name.matches("[0-9a-zA-Z_]{1,40}\\.(ts|m3u8)")) return null;
        for (int k = 0; k < jobs.length(); k++) { JSONObject j = jobs.optJSONObject(k); if (j == null || !id.equals(j.optString("id")) || j.optString("dir").isEmpty()) continue; File f = new File(j.optString("dir"), name); return f.isFile() ? f : null; }
        return null;
    }
    static synchronized String playUrl(Context c, String id) { File f = file(c, id, "index.m3u8"); return f == null ? "" : android.net.Uri.fromFile(f).toString(); }
}
