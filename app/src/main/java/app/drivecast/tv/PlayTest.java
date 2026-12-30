package app.drivecast.tv;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** ▶️ «جرّبها كلها» (30 Dec: «جرب تشغيلها كلها»): every OPEN channel in the player for a few seconds, one after the other, from this TV and this home: did its picture come and move.
 *  Asked for by a press only. 🪑 An account's address is never in it (here, and again in PlayerActivity.open). Any key of the remote ends it. */
final class PlayTest {
    static volatile boolean on; private static volatile boolean stop;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static JSONArray res = new JSONArray(); private static int all; private static String now = "";
    private static final List<Object[]> PIC = new ArrayList<>();   // {name, ok, picture}

    static void halt() { if (on) stop = true; }

    static synchronized String state() { try { return new JSONObject().put("on", on ? 1 : 0).put("n", res.length()).put("all", all).put("now", now).put("r", res).toString(); } catch (Exception e) { return "{}"; } }

    /** json: [{n: name, u: [addresses]}] */
    static synchronized boolean start(String json) {
        if (on) return false; final List<JSONObject> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(json); for (int k = 0; k < a.length() && l.size() < 80; k++) { JSONObject o = a.getJSONObject(k); JSONArray u = o.optJSONArray("u"), f = new JSONArray(); for (int q = 0; u != null && q < u.length(); q++) { String s = u.optString(q); if (s.startsWith("http") && !Iptv.seat(s)) f.put(s); } if (f.length() > 0) l.add(new JSONObject().put("n", o.optString("n")).put("u", f)); } } catch (Exception e) { return false; }
        if (l.isEmpty()) return false; on = true; stop = false; res = new JSONArray(); all = l.size(); synchronized (PIC) { PIC.clear(); }
        Thread t = new Thread(() -> { try { for (int k = 0; k < l.size() && !stop; k++) one(l.get(k), k + 1, l.size()); } catch (Throwable x) { Crash.note(HomeActivity.alive, "play test: " + x); } finally { done(); } }, "play-test"); t.setDaemon(true); t.start(); return true;
    }

    private static void done() {
        on = false; now = ""; final String r; synchronized (PlayTest.class) { r = res.toString(); } final boolean cut = stop;
        H.post(() -> { PlayerActivity p = PlayerActivity.live; if (p != null && !cut) p.finish(); HomeActivity a = HomeActivity.alive; if (a != null) a.run("window.playSaid&&playSaid(" + r + "," + (cut ? 1 : 0) + ")"); });
    }

    private static void one(JSONObject c, int k, int n) throws Exception {
        final String name = c.getString("n"), shown = k + "/" + n + " · " + name; final JSONArray u = c.getJSONArray("u"), alts = new JSONArray(); for (int q = 1; q < u.length(); q++) alts.put(u.get(q)); now = name;
        final JSONArray list = new JSONArray().put(new JSONObject().put("name", shown).put("url", u.get(0)).put("alts", alts).put("group", "🧪 تجربة القنوات المفتوحة").put("logo", ""));
        final HomeActivity a = HomeActivity.alive; if (a == null) { stop = true; return; }
        H.post(() -> { try { a.startActivity(HomeActivity.playerIntent(a, list, 0)); } catch (Exception ignored) { } });
        boolean site = false; for (int q = 0; q < u.length(); q++) site |= PlayerActivity.isSite(u.getString(q)); long t0 = System.currentTimeMillis(), lim = Math.min(42000, 13000 + Math.min(4, alts.length()) * 5000 + (site ? 24000 : 0)), first = 0; int f0 = 0, gone = 0; boolean ok = false; JSONObject p = null;
        while (System.currentTimeMillis() - t0 < lim && !stop) {
            Thread.sleep(500); JSONObject x = PlayerActivity.probe(); if (x == null) { if (System.currentTimeMillis() - t0 > 5000 && ++gone > 6) { stop = true; return; } continue; } gone = 0; if (!shown.equals(x.optString("name"))) continue; p = x;
            int f = x.optInt("frames"); if (x.optInt("siteOk") == 1) { if (first == 0) first = System.currentTimeMillis(); else if (System.currentTimeMillis() - first > 3000) { ok = true; break; } continue; }
            if (f <= 0) { first = 0; continue; } if (first == 0 || f < f0) { first = System.currentTimeMillis(); f0 = f; } else if (f - f0 >= 40 && System.currentTimeMillis() - first > 2500) { ok = true; break; }
            if (x.optString("note").startsWith("⛔") && alts.length() == 0) break;
        }
        if (stop) return; Bitmap b1 = shot(), b2 = null; int moved = -1; if (ok) { Thread.sleep(1500); b2 = shot(); moved = diff(b1, b2); }
        JSONObject r = new JSONObject().put("n", name).put("ok", ok ? 1 : 0).put("ms", ok ? first - t0 : 0).put("moved", moved).put("u", p == null ? u.get(0) : p.optString("raw", u.getString(0))); if (p != null) r.put("w", p.optInt("w")).put("h", p.optInt("h")).put("note", ok ? "" : p.optString("note")).put("site", p.optInt("site"));
        synchronized (PlayTest.class) { res.put(r); } synchronized (PIC) { PIC.add(new Object[] { name, ok, b2 != null ? b2 : b1 }); }
    }

    private static Bitmap shot() {
        final Bitmap b = Bitmap.createBitmap(256, 144, Bitmap.Config.ARGB_8888); final CountDownLatch l = new CountDownLatch(1); final boolean[] ok = { false };
        H.post(() -> { try { PlayerActivity p = PlayerActivity.live; if (p == null || !p.shot(b, z -> { ok[0] = z; l.countDown(); })) l.countDown(); } catch (Throwable t) { l.countDown(); } });
        try { l.await(2500, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { } return ok[0] ? b : null;
    }
    /** how much of the picture changed (%), -1 when it could not be read */
    private static int diff(Bitmap a, Bitmap b) {
        if (a == null || b == null) return -1; int n = 0, c = 0; for (int y = 4; y < 144; y += 6) for (int x = 4; x < 256; x += 6) { int p = a.getPixel(x, y), q = b.getPixel(x, y); n++; if (Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) > 8 || Math.abs((p & 255) - (q & 255)) > 10) c++; } return c * 100 / n;
    }
    /** every channel's picture on one sheet (JPEG), its name under it */
    static byte[] sheet() {
        synchronized (PIC) {
            if (PIC.isEmpty()) return null; int cols = 5, rows = (PIC.size() + cols - 1) / cols; Bitmap s = Bitmap.createBitmap(cols * 256, rows * 170, Bitmap.Config.RGB_565); Canvas g = new Canvas(s); g.drawColor(0xff101018); Paint t = new Paint(Paint.ANTI_ALIAS_FLAG); t.setTextSize(17);
            for (int k = 0; k < PIC.size(); k++) { Object[] o = PIC.get(k); int x = k % cols * 256, y = k / cols * 170; if (o[2] != null) g.drawBitmap((Bitmap) o[2], x, y, null); t.setColor((Boolean) o[1] ? 0xff34d058 : 0xffff6b6b); g.drawText(((Boolean) o[1] ? "OK " : "-- ") + o[0], x + 6, y + 162, t); }
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); s.compress(Bitmap.CompressFormat.JPEG, 78, o); s.recycle(); return o.toByteArray();
        }
    }
}
