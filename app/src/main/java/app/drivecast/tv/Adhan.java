package app.drivecast.tv;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Calendar;
import java.util.Locale;

/**
 * The adhan at each prayer time, then the iqamah after DriveCast's iqamah gap. With the home screen up and nothing playing they are
 * heard — the Masjid al-Haram adhan (its own Fajr adhan at Fajr) and a Haram iqamah, fetched once from the Internet Archive into the
 * app's files (Music/adhan.mp3 on the TV, if there is one, still wins); while a film, a channel or HDMI is on only the banner
 * shows, so nothing is cut off.
 * Adapted from noor-tv (MIT, majedphotos): the city now comes from the home screen's settings (City).
 */
public class Adhan extends BroadcastReceiver {
    static final String FIRE = "app.drivecast.tv.ADHAN", IQAMA = "app.drivecast.tv.IQAMA", VERSE = "app.drivecast.tv.VERSE", REMIND = "app.drivecast.tv.REMIND";
    /** minutes after the prayer time for the reminder sound: Fajr 15, Maghrib 2, the four-rak'ah prayers 10. At the time itself the adhan is silent (countdown only) */
    private static final int[] REMIND_MIN = {15, 10, 10, 2, 10};
    // the Haram recordings (Internet Archive): downloaded once in the background, kept in the app's files
    private static final String[][] SOUNDS = {
        {"adhan.mp3", "https://archive.org/download/Mp3CollectionAdzan/Adzan%20Makkah.mp3"},
        {"adhan-fajr.mp3", "https://archive.org/download/Mp3CollectionAdzan/Adzan-SubuhMakkah1.mp3"},
        {"iqama.mp3", "https://archive.org/download/IqamaMakkahIsha3111434SheikhMajedAbbas/Iqama%20-%20Makkah%20Isha%20%5B3-11-1434%5D%20Sheikh%20Majed%20Abbas.mp3"}};
    private static final int[] IQAMA_MIN = {25, 20, 20, 10, 20};
    static final String HOME = BuildConfig.APPLICATION_ID;   // this app is the home screen (app.drivecast.tv / .lite)
    private static final String[] KEYS = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
    static final String[] NAMES = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};

    private static MediaPlayer player;

    /** Sets the alarm for the next prayer; fetches today's and tomorrow's times in the background. */
    static void schedule(Context c) {
        Context app = c.getApplicationContext();
        new Thread(() -> {
            sounds(app);
            Calendar now = Calendar.getInstance();
            for (int dayOffset = 0; dayOffset < 2; dayOffset++) {
                Calendar day = (Calendar) now.clone();
                day.add(Calendar.DAY_OF_YEAR, dayOffset);
                String[] times = times(app, day);
                if (times == null) continue;
                for (int i = 0; i < KEYS.length; i++) {
                    String[] hm = times[i].split(":");
                    Calendar at = (Calendar) day.clone();
                    at.set(Calendar.HOUR_OF_DAY, Integer.parseInt(hm[0]));
                    at.set(Calendar.MINUTE, Integer.parseInt(hm[1]));
                    at.set(Calendar.SECOND, 0);
                    at.set(Calendar.MILLISECOND, 0);
                    at.add(Calendar.MINUTE, setting(app, i, "offsetMinutes", 0));   // DriveCast's own shift, as the home screen shows it
                    if (at.getTimeInMillis() > now.getTimeInMillis() + 30_000) {
                        set(app, at.getTimeInMillis(), i);
                        return;
                    }
                }
            }
        }, "adhan").start();
    }

    /** fetch the Haram adhan / iqamah once (and again only if a file is missing or broken) */
    static void sounds(Context c) {
        for (String[] s : SOUNDS) {
            java.io.File f = new java.io.File(c.getFilesDir(), s[0]);
            if (f.length() > 50_000) continue;
            java.io.File tmp = new java.io.File(c.getFilesDir(), s[0] + ".part");
            try {
                HttpURLConnection con = (HttpURLConnection) new URL(s[1]).openConnection();
                con.setInstanceFollowRedirects(true); con.setConnectTimeout(15000); con.setReadTimeout(30000);
                con.setRequestProperty("User-Agent", "Mozilla/5.0 DriveCastTV");
                int code = con.getResponseCode(), hops = 0;
                while ((code == 301 || code == 302 || code == 303 || code == 307 || code == 308) && hops++ < 5) {   // archive.org → its file server
                    String loc = con.getHeaderField("Location"); con.disconnect();
                    con = (HttpURLConnection) new URL(new URL(s[1]), loc).openConnection();
                    con.setConnectTimeout(15000); con.setReadTimeout(30000); code = con.getResponseCode();
                }
                try (InputStream in = con.getInputStream(); java.io.FileOutputStream o = new java.io.FileOutputStream(tmp)) {
                    byte[] buf = new byte[16384]; int n; while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                }
                if (tmp.length() > 50_000) tmp.renameTo(f); else tmp.delete();
            } catch (Exception e) { tmp.delete(); }
        }
    }

    /** the sound for this moment: the Haram recordings (its own Fajr adhan at Fajr), or Music/adhan.mp3 when «ملفي» is chosen */
    private static java.io.File sound(Context c, boolean iqama, int prayer) {
        if (!iqama) {
            java.io.File mine = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC), "adhan.mp3");
            String as = Access.set(c).getString("asound", "mazn");
            if ("mine".equals(as) && mine.canRead()) return mine;   // «ملفي» in the settings
            java.io.File fajr = new java.io.File(c.getFilesDir(), "adhan-fajr.mp3");
            if (prayer == 0 && fajr.length() > 50_000) return fajr;   // Fajr keeps the Haram's Fajr adhan («الصلاة خير من النوم»)
            if ("mazn".equals(as)) { java.io.File v = voice(c); if (v != null) return v; }   // 🎙️ the default: Mazn's own adhan, in the app
        }
        java.io.File f = new java.io.File(c.getFilesDir(), iqama ? "iqama.mp3" : "adhan.mp3");
        return f.length() > 50_000 ? f : null;
    }

    /** 🎙️ the adhan recorded by the app's owner (assets/adhan/mazn.m4a), copied once into the app's files for MediaPlayer */
    private static java.io.File voice(Context c) {
        java.io.File f = new java.io.File(c.getFilesDir(), "adhan-mazn.m4a");
        if (f.length() > 50_000) return f;
        try (InputStream in = c.getAssets().open("adhan/mazn.m4a"); java.io.FileOutputStream o = new java.io.FileOutputStream(f)) {
            byte[] buf = new byte[16384]; int n; while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        } catch (Exception e) { f.delete(); return null; }
        return f.length() > 50_000 ? f : null;
    }

    /** DriveCast's iqamah gap for the prayer (master bin prayerSettings: iqamahDuration), else the usual Oman gaps */
    static int iqamaMinutes(Context c, int prayer) {
        SharedPreferences st = Access.set(c);
        if ("custom".equals(st.getString("iqsrc", "dc"))) {
            try { return Integer.parseInt(st.getString("iq" + prayer, String.valueOf(IQAMA_MIN[prayer]))); } catch (Exception ignored) { }
        }
        return setting(c, prayer, "iqamahDuration", IQAMA_MIN[prayer]);
    }

    /** a value of DriveCast's prayer settings (master bin prayerSettings), kept on the TV so it holds with no Internet; re-read every 3 h */
    static synchronized int setting(Context c, int prayer, String key, int dflt) {
        SharedPreferences p = c.getSharedPreferences("pset", Context.MODE_PRIVATE);
        String body = p.getString("body", null);
        if (body == null || System.currentTimeMillis() - p.getLong("at", 0) > 3 * 3600_000L) {
            try {
                org.json.JSONArray a = new JSONObject(get("https://studio.c-p.workers.dev/bin/69c782cbb7ec241ddcb0b99a")).optJSONArray("prayerSettings");
                if (a != null) { body = a.toString(); p.edit().putString("body", body).putLong("at", System.currentTimeMillis()).apply(); }
            } catch (Exception ignored) { }
        }
        try {
            org.json.JSONArray a = new org.json.JSONArray(body);
            String id = MY_KEYS[prayer];
            for (int k = 0; k < a.length(); k++) {
                JSONObject r = a.optJSONObject(k);
                if (r != null && id.equals(r.optString("id")) && r.has(key)) return r.optInt(key, dflt);
            }
        } catch (Exception ignored) { }
        return dflt;
    }

    /** the iqamah: <minutes> after the adhan's own time (not after the moment the alarm happened to run) */
    private static void setIqama(Context c, int prayer, long adhanAt, double minutes) {
        long when = Math.max(adhanAt, System.currentTimeMillis() - 60_000L) + (long) (minutes * 60_000L);
        Intent fire = new Intent(c, Adhan.class).setAction(IQAMA).putExtra("p", prayer);
        PendingIntent pi = PendingIntent.getBroadcast(c, 2, fire, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        exact(c, when, pi);
        c.getSharedPreferences("pset", Context.MODE_PRIVATE).edit().putString("iqnext", prayer + "@" + when).apply();
    }

    private static void set(Context c, long when, int prayer) {
        Intent fire = new Intent(c, Adhan.class).setAction(FIRE).putExtra("p", prayer).putExtra("at", when);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, fire,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        exact(c, when, pi);
        c.getSharedPreferences("pset", Context.MODE_PRIVATE).edit().putString("next", prayer + "@" + when).apply();
    }

    /** to the minute, also in deep sleep; on Android 12+ without the exact-alarm right, as close as the system allows (never a crash) */
    private static void exact(Context c, long when, PendingIntent pi) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        } catch (Exception e) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi); } catch (Exception ignored) { }
        }
    }

    /** the test (tools/tv-test.sh): the real alarm path — the adhan of «prayer» in <sec> seconds, its iqamah <iqSec> after it */
    static void test(Context c, int sec, int iqSec) {
        Context app = c.getApplicationContext();
        app.getSharedPreferences("pset", Context.MODE_PRIVATE).edit().putInt("testIq", iqSec).apply();
        set(app, System.currentTimeMillis() + sec * 1000L, 3);
    }

    /** "HH:mm" for Fajr..Isha on that day, from Aladhan (noor.method), cached per day for offline days. */
    static String[] times(Context c, Calendar day) {
        String date = String.format(Locale.US, "%02d-%02d-%d", day.get(Calendar.DAY_OF_MONTH),
                day.get(Calendar.MONTH) + 1, day.get(Calendar.YEAR));
        if (City.mine(c)) {   // Salalah: the user's own Ministry table, the same one DriveCast and Madar show
            String[] mine = mine(c, String.format(Locale.US, "%d-%02d-%02d", day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH)));
            if (mine != null) return mine;
        }
        SharedPreferences p = c.getSharedPreferences("adhan" + City.key(c), Context.MODE_PRIVATE);
        String cached = p.getString(date, null);
        if (cached != null) return cached.split(",");
        try {
            JSONObject t = new JSONObject(get("https://api.aladhan.com/v1/timings/" + date + "?latitude=" + City.lat(c)
                    + "&longitude=" + City.lon(c) + "&method=" + City.method(c))).getJSONObject("data").getJSONObject("timings");
            String[] out = new String[KEYS.length];
            for (int i = 0; i < KEYS.length; i++) out[i] = t.getString(KEYS[i]).substring(0, 5);
            p.edit().putString(date, String.join(",", out)).apply();
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /** the sunrise (الشروق) for the day: the user's own table for Salalah, else Aladhan's (cached like the prayers) */
    static String sunrise(Context c, Calendar day) {
        String ymd = String.format(Locale.US, "%d-%02d-%02d", day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH));
        if (City.mine(c)) {
            mine(c, ymd);   // refreshes the cached bin if old
            String body = c.getSharedPreferences("mytimes", Context.MODE_PRIVATE).getString("body", null);
            try {
                org.json.JSONArray a = new org.json.JSONArray(body);
                for (int i = 0; i < a.length(); i++) { JSONObject r = a.optJSONObject(i); if (r != null && ymd.equals(r.optString("date")) && r.has("sunrise")) return r.getString("sunrise").substring(0, 5); }
            } catch (Exception ignored) { }
            String[] m = mara(c, ymd);
            if (m != null) return m[1];
        }
        String date = String.format(Locale.US, "%02d-%02d-%d", day.get(Calendar.DAY_OF_MONTH), day.get(Calendar.MONTH) + 1, day.get(Calendar.YEAR));
        SharedPreferences p = c.getSharedPreferences("sunrise" + City.key(c), Context.MODE_PRIVATE);
        String cached = p.getString(date, null);
        if (cached != null) return cached;
        try {
            String v = new JSONObject(get("https://api.aladhan.com/v1/timings/" + date + "?latitude=" + City.lat(c) + "&longitude=" + City.lon(c)
                    + "&method=" + City.method(c))).getJSONObject("data").getJSONObject("timings").getString("Sunrise").substring(0, 5);
            p.edit().putString(date, v).apply();
            return v;
        } catch (Exception e) { return null; }
    }

    /** DriveCast's prayer-times bin (Cloudflare copy), re-read every 3 hours so an edit there reaches the TV the same day. */
    static final String MY_BIN = "https://studio.c-p.workers.dev/bin/69a00f6eae596e708f4b7291";
    private static final String[] MY_KEYS = {"fajr", "dhuhr", "asr", "maghrib", "isha"};
    static synchronized String[] mine(Context c, String ymd) {
        SharedPreferences p = c.getSharedPreferences("mytimes", Context.MODE_PRIVATE);
        String body = p.getString("body", null);
        if (body == null || System.currentTimeMillis() - p.getLong("at", 0) > 3 * 3600_000L) {
            try { body = get(MY_BIN); new org.json.JSONArray(body); p.edit().putString("body", body).putLong("at", System.currentTimeMillis()).apply(); }
            catch (Exception e) { body = p.getString("body", null); }
        }
        if (body != null) try {
            org.json.JSONArray a = new org.json.JSONArray(body);
            for (int i = 0; i < a.length(); i++) {
                JSONObject r = a.optJSONObject(i);
                if (r == null || !ymd.equals(r.optString("date"))) continue;
                String[] out = new String[MY_KEYS.length];
                for (int k = 0; k < MY_KEYS.length; k++) out[k] = r.getString(MY_KEYS[k]).substring(0, 5);
                return out;
            }
        } catch (Exception ignored) { }
        String[] m = mara(c, ymd);   // a day the table doesn't have: the Ministry's own calendar, then Aladhan
        return m == null ? null : new String[]{m[0], m[2], m[3], m[4], m[5]};
    }

    /** the Ministry of Awqaf's calendar for Salalah (mara.gov.om, CityID 56), read a month at a time, re-read daily, cached per day for offline days.
     *  Returns fajr, sunrise, dhuhr, asr, maghrib, isha as 24-hour "HH:mm", or null. */
    static synchronized String[] mara(Context c, String ymd) {
        SharedPreferences p = c.getSharedPreferences("mara", Context.MODE_PRIVATE);
        String ym = ymd.substring(0, 7);
        if (p.getString(ymd, null) == null || System.currentTimeMillis() - p.getLong(ym, 0) > 24 * 3600_000L) {
            try {
                java.util.Map<String, String> rows = parseMara(get("https://www.mara.gov.om/arabic/calendar_page2.asp",
                        "year=" + ym.substring(0, 4) + "&month=" + Integer.parseInt(ym.substring(5)) + "&CityID=56"));
                if (rows.size() >= 28) {
                    SharedPreferences.Editor e = p.edit().putLong(ym, System.currentTimeMillis());
                    for (java.util.Map.Entry<String, String> r : rows.entrySet()) e.putString(r.getKey(), r.getValue());
                    e.apply();
                }
            } catch (Exception ignored) { }
        }
        String v = p.getString(ymd, null);
        return v == null ? null : v.split(",");
    }

    /** the Ministry page's table → "yyyy-MM-dd" → "fajr,sunrise,dhuhr,asr,maghrib,isha"; the page writes asr/maghrib/isha in 12-hour time */
    static java.util.Map<String, String> parseMara(String html) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{1,2})/(\\d{1,2})/(\\d{4})((?:\\s+\\d{1,2}:\\d\\d){6})").matcher(html.replaceAll("<[^>]*>", " "));
        while (m.find()) {
            String[] t = m.group(4).trim().split("\\s+");
            for (int i = 0; i < 6; i++) {
                int h = Integer.parseInt(t[i].split(":")[0]);
                if (i >= 3 && h < 12) h += 12;
                t[i] = String.format(Locale.US, "%02d:%s", h, t[i].split(":")[1]);
            }
            out.put(String.format(Locale.US, "%s-%02d-%02d", m.group(3), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1))), String.join(",", t));
        }
        return out;
    }

    @Override
    public void onReceive(Context c, Intent i) {
        boolean iqama = IQAMA.equals(i.getAction());
        Context app = c.getApplicationContext();
        if (VERSE.equals(i.getAction())) { verse(app); return; }
        if (REMIND.equals(i.getAction())) {   // ⏰ the reminder after the prayer time: a bell (not the adhan)
            if (!"off".equals(Access.set(app).getString("adhan", "sound"))) { try { android.media.RingtoneManager.getRingtone(app, android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)).play(); } catch (Exception e) { Crash.note(app, "remind: " + e); } }
            return;
        }
        if (!FIRE.equals(i.getAction()) && !iqama) return;
        int prayer = i.getIntExtra("p", 1);
        SharedPreferences st = Access.set(app);
        String mode = st.getString(iqama ? "iqama" : "adhan", "sound");
        if (!iqama) {
            schedule(app);
            long at = i.getLongExtra("at", System.currentTimeMillis());
            PendingIntent rp = PendingIntent.getBroadcast(app, 40 + prayer, new Intent(app, Adhan.class).setAction(REMIND).putExtra("p", prayer), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            exact(app, Math.max(at, System.currentTimeMillis() - 60_000L) + REMIND_MIN[prayer] * 60_000L, rp);
            if (!"off".equals(st.getString("pverse", "on"))) {   // 📖 10 minutes after the adhan: «إن الصلاة كانت على المؤمنين كتابا موقوتا»
                PendingIntent vp = PendingIntent.getBroadcast(app, 3, new Intent(app, Adhan.class).setAction(VERSE), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                exact(app, Math.max(at, System.currentTimeMillis() - 60_000L) + 10 * 60_000L, vp);
            }
            SharedPreferences ps = app.getSharedPreferences("pset", Context.MODE_PRIVATE);
            int testIq = ps.getInt("testIq", 0);
            if (testIq > 0) ps.edit().remove("testIq").apply();
            if (!"off".equals(st.getString("iqama", "sound"))) {
                PendingResult pr = goAsync();   // the iqamah gap may need the network: off the main thread, the receiver kept alive
                new Thread(() -> { try { setIqama(app, prayer, at, testIq > 0 ? testIq / 60.0 : iqamaMinutes(app, prayer)); } finally { pr.finish(); } }, "iqama").start();
            }
        }
        if ("off".equals(mode)) return;
        if (!app.getSystemService(PowerManager.class).isInteractive()) { log(app, (iqama ? "iqama" : "adhan") + " — the TV is off"); return; }
        // the adhan at its time is silent now (the countdown only); the reminder bell comes after REMIND_MIN, the iqamah keeps its sound
        boolean loud = iqama && "sound".equals(mode);
        // a channel playing in DriveCast's own player: the adhan is heard and the channel's sound is muted until it ends
        fire(app, prayer, loud && (PlayerActivity.playing() || idle(app)), iqama);
    }

    /** the home screen is in front and nothing else is playing (usage access may be missing: then the home screen's own word) */
    static boolean idle(Context app) {
        String top = topApp(app);
        boolean home = HOME.equals(top) || (top == null && HomeActivity.front != null);
        return home && !app.getSystemService(AudioManager.class).isMusicActive();
    }

    /** Banner always; the adhan itself only when play is true. */
    static void fire(Context app, int prayer, boolean play) { fire(app, prayer, play, false); }

    static void fire(Context app, int prayer, boolean play, boolean iqama) {
        String text = iqama ? "🕌 أُقيمت صلاة " + NAMES[prayer] : "🕌 حان الآن موعد أذان " + NAMES[prayer];
        if (!play) {
            log(app, (iqama ? "iqama " : "adhan ") + NAMES[prayer] + " — banner only (something else is playing or the home screen is not in front)");
            banner(app, text, iqama ? 15_000 : 30_000);
            return;
        }
        stop();
        ctx = app;
        java.io.File f = sound(app, iqama, prayer);
        log(app, (iqama ? "iqama " : "adhan ") + NAMES[prayer] + (f == null ? " — no sound file yet" : " — " + f.getName()));
        try {
            if (f != null) {
                player = new MediaPlayer();
                player.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                player.setDataSource(f.getPath());
                player.prepare();
            }
        } catch (Exception e) {
            player = null;
        }
        if (player == null) {
            banner(app, text, 30_000);
            return;
        }
        audible(app);
        PlayerActivity.hush(true, (iqama ? "🕌 إقامة صلاة " : "🕌 أذان ") + NAMES[prayer] + " — صوت القناة مكتوم لين يخلص");
        player.setOnCompletionListener(mp -> stop());
        try { float v = Integer.parseInt(Access.set(app).getString("vol", "100")) / 100f; player.setVolume(v, v); } catch (Exception ignored) { }
        player.start();
        if (!PlayerActivity.playing()) banner(app, text, player.getDuration());   // over a channel in our player: the sound only, no banner
        watch(app);
    }

    /** Stops the adhan as soon as an app is opened over the home screen. */
    private static void watch(Context app) {
        Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (player == null) return;
                String top = topApp(app);
                if (top != null && !HOME.equals(top)) {
                    stop();
                    return;
                }
                h.postDelayed(this, 1500);
            }
        }, 1500);
    }

    private static int volBefore = -1;
    /** the TV box's media volume muted or almost silent: raised to half for the adhan (put back in stop()) */
    private static void audible(Context app) {
        AudioManager am = app.getSystemService(AudioManager.class);
        try {
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), v = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            boolean muted = android.os.Build.VERSION.SDK_INT >= 23 && am.isStreamMute(AudioManager.STREAM_MUSIC);
            if (muted || v < max * 0.2) {
                volBefore = muted ? 0 : v;
                if (muted) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
                am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(1, max / 2), 0);
            }
        } catch (Exception ignored) { }
        log(app, "adhan sound: volume " + am.getStreamVolume(AudioManager.STREAM_MUSIC) + "/" + am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }

    /** the last adhan / iqamah events, for the test and for «آخر مشكلة» */
    static void log(Context c, String s) {
        SharedPreferences p = c.getSharedPreferences("pset", Context.MODE_PRIVATE);
        String old = p.getString("log", "");
        String line = new java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(new java.util.Date()) + " " + s;
        p.edit().putString("log", (line + "\n" + old).substring(0, Math.min(2000, (line + "\n" + old).length()))).apply();
    }

    static void stop() {
        if (player == null) return;
        try {
            player.stop();
        } catch (Exception ignored) {
        }
        player.release();
        player = null;
        PlayerActivity.hush(false, null);
        if (volBefore >= 0 && ctx != null) {
            try { ctx.getSystemService(AudioManager.class).setStreamVolume(AudioManager.STREAM_MUSIC, volBefore, 0); } catch (Exception ignored) { }
            volBefore = -1;
        }
    }
    private static Context ctx;

    /** The app in front, from usage events (GET_USAGE_STATS is granted over adb), or null if unknown. */
    static String topApp(Context c) {
        UsageStatsManager usm = c.getSystemService(UsageStatsManager.class);
        long now = System.currentTimeMillis();
        UsageEvents ev = usm.queryEvents(now - 24 * 3600_000L, now);
        UsageEvents.Event e = new UsageEvents.Event();
        String top = null;
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) top = e.getPackageName();
        }
        return top;
    }

    /** 📖 An-Nisa 103 in the middle of the screen: white, in Amiri Quran, no box behind it (a soft shadow only), for 25 s */
    private static void verse(Context c) {
        if (!Settings.canDrawOverlays(c) || !c.getSystemService(PowerManager.class).isInteractive()) return;
        new Handler(Looper.getMainLooper()).post(() -> {
            WindowManager wm = c.getSystemService(WindowManager.class);
            TextView v = new TextView(c);
            v.setText("إِنَّ ٱلصَّلَوٰةَ كَانَتۡ عَلَى ٱلۡمُؤۡمِنِينَ كِتَٰبٗا مَّوۡقُوتٗا ﴿١٠٣﴾");
            v.setTextColor(Color.WHITE); v.setTextSize(44); v.setGravity(Gravity.CENTER);
            try { v.setTypeface(Typeface.createFromAsset(c.getAssets(), "fonts/AmiriQuran.ttf")); } catch (Exception ignored) { }
            v.setShadowLayer(18, 0, 3, 0xCC000000);
            v.setPadding(60, 30, 60, 30);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.CENTER;
            try { wm.addView(v, lp); } catch (Exception e) { return; }
            v.setAlpha(0f); v.animate().alpha(1f).setDuration(1200);
            new Handler(Looper.getMainLooper()).postDelayed(() -> v.animate().alpha(0f).setDuration(1200).withEndAction(() -> { try { wm.removeView(v); } catch (Exception ignored) { } }), 25_000);
        });
    }

    private static void banner(Context c, String text, int ms) {
        if (!Settings.canDrawOverlays(c)) return;
        new Handler(Looper.getMainLooper()).post(() -> {
            WindowManager wm = c.getSystemService(WindowManager.class);
            TextView v = new TextView(c);
            v.setText(text);
            v.setTextColor(Color.WHITE);
            v.setTextSize(30);
            v.setTypeface(Typeface.DEFAULT_BOLD);
            v.setPadding(56, 24, 56, 24);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xE60F3D2E);
            bg.setCornerRadius(48);
            bg.setStroke(3, 0xFFFFE08A);
            v.setBackground(bg);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = 215; // below the clock block, so the weather and next prayer stay readable
            try {
                wm.addView(v, lp);
            } catch (Exception e) {
                return;
            }
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    wm.removeView(v);
                } catch (Exception ignored) {
                }
            }, ms);
        });
    }

    private static String get(String url) throws Exception { return get(url, null); }

    /** a GET, or a form POST when form is given */
    private static String get(String url, String form) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        if (form != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (java.io.OutputStream o = c.getOutputStream()) { o.write(form.getBytes("UTF-8")); }
        }
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
