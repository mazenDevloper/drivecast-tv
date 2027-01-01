package app.drivecast.tv;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ⬆️ DriveCast TV updates itself from GitHub: the «latest» release (built by .github/workflows/apk.yml, titled «… (build N)»)
 * against this install's version code (= the build number), its APK downloaded and handed to Android's installer — Android
 * asks the person to confirm (its rule for any app that installs). The same key signs every build, so it installs over this one.
 */
public class Update extends BroadcastReceiver {
    static final String API = "https://api.github.com/repos/mazenDevloper/drivecast-tv/releases/tags/latest";

    static long have(Context c) {
        try {
            android.content.pm.PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) { return 0; }
    }

    static final String REL = "https://github.com/mazenDevloper/drivecast-tv/releases/download/latest/";   // the «latest» tag itself: «releases/latest» is the newest release of any kind (the Windows one)
    /** {have, latest, url, newer, at} — or {error} */
    static String check(Context c) {
        // ⬆️ first the release's own small version.json (GitHub's file links: no API, so no 60-an-hour limit shared by every TV and
        // phone of the house — the limit that left the Mi «up to date» on an old build); the API only when that file is not there
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(REL + "version.json?t=" + System.currentTimeMillis()).openConnection();
            h.setRequestProperty("User-Agent", "DriveCastTV"); h.setInstanceFollowRedirects(true); h.setConnectTimeout(10000); h.setReadTimeout(15000); h.setUseCaches(false);
            JSONObject v; try (InputStream in = h.getInputStream()) { v = new JSONObject(new String(readAll(in), "UTF-8")); }
            long latest = v.optLong("build");
            if (latest > 0) {
                String url = REL + (BuildConfig.LITE ? "DriveCastTVLite.apk" : "DriveCastTV.apk");
                return new JSONObject().put("have", have(c)).put("latest", latest).put("url", url).put("newer", latest > have(c)).put("at", v.optString("at")).toString();
            }
        } catch (Exception ignored) { }
        JSONObject o = new JSONObject();
        try {
            o.put("have", have(c));
            HttpURLConnection h = (HttpURLConnection) new URL(API).openConnection();
            h.setRequestProperty("User-Agent", "DriveCastTV"); h.setRequestProperty("Accept", "application/vnd.github+json");
            h.setConnectTimeout(10000); h.setReadTimeout(15000);
            String body; try (InputStream in = h.getInputStream()) { body = new String(readAll(in), "UTF-8"); }
            JSONObject r = new JSONObject(body);
            Matcher m = Pattern.compile("build (\\d+)").matcher(r.optString("name"));
            long latest = m.find() ? Long.parseLong(m.group(1)) : 0;
            // the release carries both editions: DriveCastTV.apk (full, first) and DriveCastTVLite.apk
            String url = "", want = BuildConfig.LITE ? "DriveCastTVLite.apk" : "DriveCastTV.apk";
            org.json.JSONArray as = r.optJSONArray("assets");
            for (int k = 0; as != null && k < as.length(); k++) if (want.equals(as.getJSONObject(k).optString("name"))) url = as.getJSONObject(k).optString("browser_download_url");
            if (url.isEmpty() && !BuildConfig.LITE && as != null && as.length() > 0) url = as.getJSONObject(0).optString("browser_download_url");
            o.put("latest", latest).put("url", url).put("newer", latest > have(c) && !url.isEmpty()).put("at", r.optString("published_at"));
        } catch (Exception e) { try { o.put("error", String.valueOf(e.getMessage())); } catch (Exception ignored) { } }
        return o.toString();
    }

    interface Progress { void at(String state, int pct); }

    /** download the APK and start the install (Android's own confirm screen). Runs on a worker thread. */
    static void install(Context a, String url, Progress p) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
                p.at("allow", 0);   // the person allows «install unknown apps» for DriveCast TV once
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
            File f = download(a, url, p);
            p.at("install", 100);
            commit(a, f);
        } catch (Exception e) {
            Crash.note(a, "update: " + e);
            p.at("error", 0);
        }
    }

    /** the APK into the app's own folder on the TV's storage (which the TV's debugging shell can read too) */
    static File download(Context a, String url, Progress p) throws Exception {
            // 📥 the Downloads folder first: the TV's own debugging shell (pm) must read the file, and on Android 11 (the Mi) it may not
            // read the app's own folder under Android/data ("Can't open file"); the app's folder when Downloads cannot be written
            File f = null;
            try { File dl = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS); File t = new File(dl, "drivecast-update.apk");
                if (dl != null && (dl.isDirectory() || dl.mkdirs())) { new FileOutputStream(t).close(); f = t; } } catch (Exception ignored) { }
            if (f == null) { File dir = a.getExternalFilesDir(null); if (dir == null) dir = a.getCacheDir(); f = new File(dir, "update.apk"); }
            HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
            h.setInstanceFollowRedirects(true); h.setConnectTimeout(15000); h.setReadTimeout(30000);
            long len = h.getContentLengthLong(), got = 0; int last = -1;
            try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                byte[] b = new byte[64 * 1024]; int n;
                while ((n = in.read(b)) > 0) {
                    out.write(b, 0, n); got += n;
                    int pct = len > 0 ? (int) (got * 100 / len) : 0;
                    if (pct != last && pct % 5 == 0) { last = pct; p.at("down", pct); }
                }
            }
            if (len > 0 && got != len) throw new java.io.IOException("الملف ما وصل كامل (" + got + " من " + len + ")");
            // the right app, and newer than this one — a half or stale file never reaches the installer
            android.content.pm.PackageInfo pi = a.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(), 0);
            if (pi == null) throw new java.io.IOException("الملف مو تطبيق سليم");
            long vc = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            if (!a.getPackageName().equals(pi.packageName)) throw new java.io.IOException("الملف لنسخة ثانية: " + pi.packageName);
            if (vc <= have(a)) throw new java.io.IOException("الملف نفس النسخة اللي عندك (" + vc + ")");
            return f;
    }

    // ---- 🏛️ the site player (branch site-player: its own app, its own release): fetched and put on the TV the same way, when it is first needed or is older than its release
    static final String SITE = "app.drivecast.site", SITEREL = "https://github.com/mazenDevloper/drivecast-tv/releases/download/site-player/DriveCastSite.apk";
    /** 📋 what «انسخ تقرير المواقع» copies: what is on this TV, what became of the player's coming, and what the pages said (31 Dec: it had said «no report» when nothing could come at all). No address and no name in it */
    static String siteReport(Context c) {
        StringBuilder o = new StringBuilder("DriveCast " + BuildConfig.VERSION_CODE + (BuildConfig.LITE ? " lite" : "") + " · المشغّل ");
        try { android.content.pm.PackageInfo p = c.getPackageManager().getPackageInfo(SITE, 0); long v = Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode; o.append(v); } catch (Exception e) { o.append("غير موجود"); }
        o.append(" · Android ").append(Build.VERSION.RELEASE).append(" · ").append(Build.MODEL); try { android.os.StatFs s = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath()); long mb = s.getAvailableBytes() >> 20; o.append(" · فاضي ").append(mb).append(" MB"); } catch (Exception ignored) { } try { android.app.ActivityManager.MemoryInfo m = new android.app.ActivityManager.MemoryInfo(); ((android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m); o.append(" · الذاكرة ").append(m.availMem >> 20).append(" من ").append(m.totalMem >> 20).append(" · أنوية ").append(Runtime.getRuntime().availableProcessors()).append(" · ").append(Build.SUPPORTED_ABIS[0]).append(" ").append(Build.HARDWARE); } catch (Exception ignored) { } o.append(" · adb ").append(SelfAdb.last.isEmpty() ? "-" : SelfAdb.last).append(siteBusy ? " · ينزل الحين" : "").append('\n');
        int n = 0; for (String l : Crash.read(c).split("\n")) if (n < 8 && (l.contains("site player") || l.contains("site-get") || l.contains("site:"))) { n++; l = l.replaceAll("https?://\\S+", "…"); o.append(l.length() > 260 ? l.substring(0, 260) : l).append('\n'); }
        return o.append(PlayerActivity.siteLogs()).toString().trim();
    }
    private static volatile boolean siteBusy; static boolean siteBusy() { return siteBusy; }
    /** he is watching something: the line is his, 160 MB wait (1 Jan: «فيه شي يعيق القنوات والحلقات وستريميو») */
    private static boolean watching() { return PlayerActivity.live != null || VodActivity.live != null || PlayerActivity.siteOn(); }
    private static final class Later extends java.io.IOException { Later() { super("he watches"); } }
    /** one at a time: asked for again while it comes, the first goes on (its word goes to whatever page is on the screen) */
    static void site(Context a, Progress p) {
        synchronized (Update.class) { if (siteBusy) return; siteBusy = true; }
        try { siteCome(a, p); } finally { siteBusy = false; }
    }
    private static void siteCome(Context a, Progress p) {
        File f = null;
        try {
            p.at("down", 0); File dir = a.getExternalFilesDir(null); if (dir == null) dir = a.getCacheDir(); f = new File(dir, "site.apk");
            try { File dl = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), t = new File(dl, "drivecast-site.apk"); if (dl != null && (dl.isDirectory() || dl.mkdirs())) { new FileOutputStream(t, true).close(); f = t; } } catch (Exception ignored) { }   // (where the TV's debugging shell can read it: see download)
            long len = -1, got = 0, told = 0; int last = -1; String tag = null;
            for (int go = 0; ; go++) {
                for (int k = 0, free = 0; free < 2; k++) { free = watching() ? 0 : free + 1; if (free < 2 && (k > 0 || free == 0)) { if (k % 5 == 0) p.at("down", Math.max(0, last)); Thread.sleep(3000); } }   // (free twice in a row: between two channels is not free)
                // 160 MB over a house's Wi-Fi: cut in the middle, it goes on from where it was
                HttpURLConnection h = (HttpURLConnection) new URL(SITEREL + "?t=" + System.currentTimeMillis()).openConnection(); h.setInstanceFollowRedirects(true); h.setConnectTimeout(15000); h.setReadTimeout(30000); h.setRequestProperty("User-Agent", "DriveCastTV"); if (got > 0) { h.setRequestProperty("Range", "bytes=" + got + "-"); if (tag != null) h.setRequestProperty("If-Range", tag); }
                try {
                    int code = h.getResponseCode(); if (code == 200) { got = 0; len = h.getContentLengthLong(); if (len > 0 && f.length() == len && whole(a, f)) { got = len; break; } } else if (code != 206) throw new java.io.IOException("HTTP " + code); tag = h.getHeaderField("ETag");
                    try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(f, got > 0)) { byte[] b = new byte[128 * 1024]; int n; while ((n = in.read(b)) > 0) { out.write(b, 0, n); got += n; if (watching()) throw new Later(); int c = len > 0 ? (int) (got * 100 / len) : 0; long now = System.currentTimeMillis(); if (c != last && (now - told > 700 || c == 100)) { last = c; told = now; p.at("down", c); } } }
                    if (len <= 0 || got >= len) break; throw new java.io.IOException("short");
                } catch (Later e) { go--; } catch (java.io.IOException e) { if (go >= 7) throw e; Crash.note(a, "site player, again from " + got + ": " + e); Thread.sleep(2000L * (go + 1)); p.at("down", Math.max(0, last)); } finally { h.disconnect(); }
            }
            if (len > 0 && got != len) throw new java.io.IOException("الملف ما وصل كامل");
            // the right app, signed with our own key: nothing else is ever installed from here
            android.content.pm.PackageManager pm = a.getPackageManager(); @SuppressWarnings("deprecation") int fl = android.content.pm.PackageManager.GET_SIGNATURES | (Build.VERSION.SDK_INT >= 28 ? android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES : 0);   // (both: a file's are filled in for the old word only on some versions)
            android.content.pm.PackageInfo pi = pm.getPackageArchiveInfo(f.getAbsolutePath(), fl), me = pm.getPackageInfo(a.getPackageName(), fl);
            if (pi == null || !SITE.equals(pi.packageName)) throw new java.io.IOException("الملف مو مشغّل المواقع"); if (signs(pi).length == 0 || !java.util.Arrays.equals(signs(pi), signs(me))) throw new java.io.IOException("الملف مو بتوقيعنا");
            for (int k = 0; k < 900 && siteFront(a); k++) { if (k % 12 == 0) p.at("wait", 100); Thread.sleep(5000); }   // he is watching (or signing in) in it: it is not taken from under him
            p.at("install", 100); String q = f.getAbsolutePath().replace("'", ""), out = "";
            try {
                out = SelfAdb.shell(a, "cp '" + q + "' /data/local/tmp/dcsite.apk && chmod 644 /data/local/tmp/dcsite.apk && pm install -r -d /data/local/tmp/dcsite.apk 2>&1; rm -f /data/local/tmp/dcsite.apk", 60000, 240000).trim(); if (out.contains("Success")) { f.delete(); p.at("done", 100); return; } Crash.note(a, "site player (pm): " + head(out));
                if (out.contains("UPDATE_INCOMPATIBLE") || out.contains("signatures do not match")) {   // the one there was put on by hand from somewhere else, with another key: this file is ours (seen above), so it takes its place
                    out = SelfAdb.shell(a, "pm uninstall " + SITE + " >/dev/null 2>&1; cp '" + q + "' /data/local/tmp/dcsite.apk && chmod 644 /data/local/tmp/dcsite.apk && pm install -r -d /data/local/tmp/dcsite.apk 2>&1; rm -f /data/local/tmp/dcsite.apk", 60000, 240000).trim(); if (out.contains("Success")) { f.delete(); p.at("done", 100); return; } Crash.note(a, "site player (pm, anew): " + head(out)); }
                if (out.isEmpty() || out.contains("space") || out.contains("STORAGE")) { p.at("install", 100); out = SelfAdb.shell(a, "cat '" + q + "' | pm install -r -d -S " + f.length() + " 2>&1", 60000, 240000).trim(); if (out.contains("Success")) { f.delete(); p.at("done", 100); return; } Crash.note(a, "site player (pm, straight): " + head(out)); }   // (little room: without the second copy)
            } catch (Exception e) { Crash.note(a, "site player adb: " + e.getMessage()); }
            if (out.contains("STORAGE") || out.contains("space")) { f.delete(); p.at("error|مساحة التلفزيون ما تكفي — يحتاج نص جيجا فاضية، احذف تطبيق ما تستخدمه", 0); return; }
            if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) { p.at("error|اسمح لـ DriveCast TV بتثبيت التطبيقات من الشاشة اللي طلعت، ثم اضغط مرة ثانية", 0); a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
            p.at("confirm", 100); long vc = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode; commit(a, f, SITE);
            for (int k = 0; k < 90; k++) { Thread.sleep(2000); try { android.content.pm.PackageInfo now = pm.getPackageInfo(SITE, 0); if ((Build.VERSION.SDK_INT >= 28 ? now.getLongVersionCode() : now.versionCode) >= vc) { f.delete(); p.at("done", 100); return; } } catch (Exception ignored) { } }
            p.at("error|ما انوافق على التثبيت", 0);
        } catch (Exception e) { Crash.note(a, "site player: " + e); String m = String.valueOf(e.getMessage()); p.at("error|" + (m.startsWith("الملف") ? m : m.contains("ENOSPC") || m.contains("space") ? "مساحة التلفزيون ما تكفي — يحتاج نص جيجا فاضية" : "انقطع التنزيل — تأكد من النت"), 0); }
    }
    @SuppressWarnings("deprecation") private static android.content.pm.Signature[] signs(android.content.pm.PackageInfo p) { android.content.pm.Signature[] s = Build.VERSION.SDK_INT >= 28 && p.signingInfo != null ? p.signingInfo.getApkContentsSigners() : null; if (s == null || s.length == 0) s = p.signatures; return s == null ? new android.content.pm.Signature[0] : s; }
    /** it came whole already, and only its installing did not go through: not fetched a second time */
    private static boolean whole(Context a, File f) { try { android.content.pm.PackageInfo p = a.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(), 0), q = a.getPackageManager().getPackageInfo(SITE, 0); return p != null && SITE.equals(p.packageName) && (Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() > q.getLongVersionCode() : p.versionCode > q.versionCode); } catch (Exception e) { return false; } }
    /** is it on the screen now? (the older ones do not say so themselves: the TV is asked) */
    private static boolean siteFront(Context a) { if (PlayerActivity.siteOn()) return true; try { return SelfAdb.shell(a, "dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'", 3000, 8000).contains(SITE + "/"); } catch (Exception e) { return false; } }

    /** Android's installer: on Android 12+ an app updating itself needs no confirm; older ones show the confirm screen */
    /** 📲 one part of the update file the phone sent (base64); the last part is installed (Android's installer, the same as «تحديث») */
    static synchronized String chunk(Context c, int i, int n, String b64) throws Exception {
        File f = new File(c.getCacheDir(), "phone-update.apk");
        if (i == 0) f.delete();
        byte[] part = android.util.Base64.decode(b64.trim(), android.util.Base64.DEFAULT);
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f, true)) { o.write(part); }
        if (i + 1 < n) return "ok " + (i + 1);
        stage = "install"; note = "";
        commit(c, f);
        return "installing";
    }

    static void commit(Context a, File f) throws Exception { commit(a, f, a.getPackageName()); }
    static void commit(Context a, File f, String pkg) throws Exception {
            PackageInstaller pi = a.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            sp.setAppPackageName(pkg);
            if (Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            int id = pi.createSession(sp);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("app", 0, f.length())) {
                    byte[] b = new byte[64 * 1024]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n); s.fsync(out);
                }
                Intent done = new Intent(a, Update.class).setAction("app.drivecast.tv.UPDATED");
                int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                s.commit(PendingIntent.getBroadcast(a, id, done, fl).getIntentSender());
            }
    }

    // ---- ⬆️ «حدّث التلفزيون» from the phone remote (at home or through the hub): nobody needs to be at the TV
    static volatile String stage = "", note = "";
    static volatile int pct;
    private static volatile boolean running;

    /** {stage, pct, have, running, adb, note} for the remote's line */
    static String status(Context c) {
        try {
            return new JSONObject().put("stage", stage).put("pct", pct).put("have", have(c)).put("running", running).put("adb", SelfAdb.last).put("note", note)
                    .put("lite", BuildConfig.LITE).toString();
        } catch (Exception e) { return "{}"; }
    }

    static void auto(Context c) { auto(c, false); }
    /** after a background install: did it take? pm's own words go to «آخر مشكلة» when it did not */
    static void afterStart(Context c) {
        android.content.SharedPreferences sp = c.getSharedPreferences("upd", Context.MODE_PRIVATE);
        long at = sp.getLong("pending", 0), from = sp.getLong("from", 0); if (at == 0) return;
        sp.edit().remove("pending").apply();
        if (have(c) > from) return;   // ✅ it is the new build
        new Thread(() -> {
            String log = "";
            try { log = SelfAdb.shell(c, "cat /data/local/tmp/dctv.log 2>&1", 3000, 4000).trim(); } catch (Exception e) { log = String.valueOf(e.getMessage()); }
            Crash.note(c, "update (background) did not install: " + (log.isEmpty() ? "no answer from pm" : log));
        }, "upd-after").start();
    }
    /** quiet: the debugging shell only (999) — never Android's installer screen over what is playing */
    static void auto(Context c, boolean quiet) {
        if (running) return;
        running = true; note = ""; stage = "check"; pct = 0;
        new Thread(() -> {
            try {
                JSONObject j = new JSONObject(check(c));
                if (j.has("error")) { stage = "error"; note = j.optString("error"); return; }
                long hv = have(c), lt = j.optLong("latest"); note = hv + "|" + lt;
                if (!j.optBoolean("newer")) { stage = "latest"; pct = 100; return; }
                // 1) say what was found — «عندك نسخة N وفيه نسخة M» — for a moment, then the download
                stage = "found"; Thread.sleep(3000);
                File f = download(c, j.optString("url"), (st, n) -> { stage = st; pct = n; });
                stage = "install"; pct = 100;
                // 2) the TV's own debugging shell, in the foreground: pm installs it, Android closes this app at once to replace it
                // (that ends this thread too), and a small helper started first brings the home screen back the moment it is gone.
                // (The old way put the install itself in the background — it said «started» and nothing happened.)
                String p = f.getAbsolutePath().replace("'", "");
                try {
                    String pkg = c.getPackageName(), home = pkg + "/app.drivecast.tv.HomeActivity";
                    String back = "for i in $(seq 1 90); do sleep 1; pidof " + pkg + " > /dev/null 2>&1 || am start -n " + home + " > /dev/null 2>&1; done";
                    c.getSharedPreferences("upd", Context.MODE_PRIVATE).edit().putLong("pending", System.currentTimeMillis()).putLong("from", hv).commit();
                    String out = SelfAdb.shell(c, "cp '" + p + "' /data/local/tmp/dctv.apk && chmod 644 /data/local/tmp/dctv.apk && "
                            + "( (setsid sh -c '" + back + "' < /dev/null > /dev/null 2>&1 &) || true ); "
                            + "pm install -r -d /data/local/tmp/dctv.apk 2>&1; rm -f /data/local/tmp/dctv.apk", 60000, 180000).trim();
                    // still here: pm said no (its own words on the screen), or it took and Android has not closed this app yet
                    if (out.contains("Success")) { stage = "restart"; Thread.sleep(4000); android.os.Process.killProcess(android.os.Process.myPid()); return; }
                    // the FIRST words of pm's answer (where its real reason is), not the tail of a stack trace
                    note = out.isEmpty() ? "ما رد pm" : head(out);
                    Crash.note(c, "update (pm): " + (out.length() > 600 ? out.substring(0, 600) : out));
                    if (quiet) { stage = "error"; return; }
                } catch (Exception e) { note = String.valueOf(e.getMessage()); Crash.note(c, "update adb: " + e.getMessage()); }
                // no debugging shell: Android's own installer. «install unknown apps» must be allowed once (its screen opens), then press again
                if (Build.VERSION.SDK_INT >= 26 && !c.getPackageManager().canRequestPackageInstalls()) {
                    stage = "allow"; note = "";
                    c.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return;
                }
                // 2) Android's installer (Android 12+: no confirm; older: its confirm screen on the TV)
                stage = Build.VERSION.SDK_INT >= 31 ? "install" : "confirm";
                commit(c, f);
            } catch (Exception e) {
                stage = "error"; note = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
                Crash.note(c, "update auto: " + e);
            } finally { running = false; }
        }, "upd-auto").start();
    }

    /** the reason pm gave: from its first «Failure» / «Exception» word on, 200 characters */
    static String head(String out) {
        String t = out.replace('\n', ' ').trim();
        int i = Math.max(t.indexOf("Failure"), t.indexOf("Exception"));
        if (i > 0) t = t.substring(i);
        return t.length() > 200 ? t.substring(0, 200) : t;
    }

    /** Android's answer: its confirm screen to show, or the result */
    @Override
    public void onReceive(Context c, Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (st != PackageInstaller.STATUS_SUCCESS) {
            String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Crash.note(c, "update not installed: " + st + " " + m);
            c.getSharedPreferences("upd", Context.MODE_PRIVATE).edit().putString("fail", st == PackageInstaller.STATUS_FAILURE_CONFLICT || (m != null && m.contains("signatures")) ? "key" : String.valueOf(m)).apply();
        }
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n); return o.toByteArray();
    }
}
