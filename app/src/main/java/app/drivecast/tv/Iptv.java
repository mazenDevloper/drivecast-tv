package app.drivecast.tv;

import android.content.Context;

import java.net.HttpURLConnection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 📡 How DriveCast TV asks IPTV servers for lists and streams: as an IPTV player, not a web browser (many IPTV panels and
 * CDNs refuse a browser), and with each channel's own headers when its list gives them (#EXTVLCOPT:http-user-agent /
 * http-referrer / http-origin, #EXTHTTP, «url|User-Agent=…&Referer=…»). The player, the scan and the list downloads all ask
 * the same way, so a channel that plays is also found working by the scan.
 */
final class Iptv {
    static final String VLC = "VLC/3.0.20 LibVLC/3.0.20";
    private static Context app;
    /** a channel's own headers from its list: its address → {user agent, referer, origin} (each may be empty) */
    static final Map<String, String[]> HDR = new ConcurrentHashMap<>();

    private Iptv() { }
    private static final java.util.regex.Pattern XT = java.util.regex.Pattern.compile("^(https?://[^/]+)/(?:(?:live|movie|series)/)?([^/]+)/([^/]+)/\\d+(?:\\.\\w+)?(?:\\?.*)?$");
    private static final java.util.regex.Pattern SEATQ = java.util.regex.Pattern.compile("(?i)[?&](username|user|password|pass|mac|token)=");
    /** 🪑 THE RULE (29 Dec, the owner's red line): a subscription is one person on one connection. An address that carries an account is opened only by the player, for the
     *  channel being watched — never by a scan, a check, a warm-up or a second player. Anything that opens a channel's address asks here first */
    static boolean seat(String url) { return url != null && url.startsWith("http") && (XT.matcher(url).find() || SEATQ.matcher(url).find()); }
    /** 🧪 (30 Dec) the tests' TV on GitHub is an emulator with the home of any TV, the owner's favourites in it: opening one there would be a second person on his account. An emulator never opens
     *  an account's address and never asks its server (its own made-up server, 10.0.2.2, is what the tests of dead channels use) */
    static final boolean EMU = android.os.Build.HARDWARE.matches("(?i).*(ranchu|goldfish).*");
    static boolean barred(String url) { return EMU && seat(url) && !url.startsWith("http://10.0.2.2"); }
    /** 🔎 what the list's server says of the account of this channel (no stream is opened), in a few words; "" when the address is not an account's. Not on the UI's thread */
    static String account(String url) {
        java.util.regex.Matcher m = XT.matcher(url == null ? "" : url); if (!m.find() || barred(url)) return "";
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new java.net.URL(m.group(1) + "/player_api.php?username=" + m.group(2) + "&password=" + m.group(3)).openConnection();
            h.setConnectTimeout(8000); h.setReadTimeout(8000); h.setRequestProperty("User-Agent", uaFor(url)); int code = h.getResponseCode(); if (code != 200) return "السيرفر رفض السؤال عن الحساب (رمز " + code + ")";
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; try (java.io.InputStream in = h.getInputStream()) { while ((n = in.read(b)) > 0 && o.size() < 256 * 1024) o.write(b, 0, n); }
            org.json.JSONObject u = new org.json.JSONObject(o.toString("UTF-8")).optJSONObject("user_info"); if (u == null) return "السيرفر ما عطى حالة الحساب";
            String st = u.optString("status"); if (u.optInt("auth", 1) == 0) return "السيرفر ما يقبل هالحساب";
            if (!st.isEmpty() && !"active".equalsIgnoreCase(st)) return "الاشتراك موقوف من السيرفر: " + ("expired".equalsIgnoreCase(st) ? "منتهي" : "banned".equalsIgnoreCase(st) ? "محظور" : "disabled".equalsIgnoreCase(st) ? "معطّل" : st);
            int on = num(u.optString("active_cons")), max = num(u.optString("max_connections"));
            if (max > 0 && on >= max) return "الحساب مستخدم الآن على " + on + " من " + max + " — أغلق الأجهزة الثانية";
            return "الحساب شغّال" + (max > 0 ? " (" + on + " من " + max + ")" : "") + " — العطل من هالقناة";
        } catch (Throwable t) { return "سيرفر القائمة ما يرد من نت البيت"; } finally { if (h != null) h.disconnect(); }
    }
    /** 🔎 (30 Dec: the T6's two servers «ما يرد») the account's own page (player_api: no channel), with what the server answered: its code, how fast, and to which client name. Asked as an IPTV player,
     *  and when that is refused once more as a browser. {code, ms, ua, body} — code 0: no answer, `err` says how */
    static String ask(String api) {
        org.json.JSONObject o = new org.json.JSONObject(); if (api == null || !api.matches("https?://[^/\\s]+/player_api\\.php\\?\\S+") || api.contains("action=")) return "{}";
        for (String a : new String[] { ua(), HomeActivity.BROWSER }) { HttpURLConnection h = null; long t = System.currentTimeMillis();
            try { h = (HttpURLConnection) new java.net.URL(api).openConnection(); h.setConnectTimeout(7000); h.setReadTimeout(8000); h.setRequestProperty("User-Agent", a); h.setRequestProperty("Accept", "*/*"); int code = h.getResponseCode(); o.put("code", code).put("ua", a.equals(HomeActivity.BROWSER) ? "browser" : "player").put("server", String.valueOf(h.getHeaderField("Server"))).put("ms", System.currentTimeMillis() - t); o.remove("err");
                if (code == 200) { java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); byte[] x = new byte[8192]; int n; try (java.io.InputStream in = h.getInputStream()) { while ((n = in.read(x)) > 0 && b.size() < 256 * 1024) b.write(x, 0, n); } o.put("body", b.toString("UTF-8")); break; }
            } catch (Throwable e) { try { if (o.optInt("code") == 0) o.put("code", 0).put("err", e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).replaceAll("(username|password)=[^&\\s]+", "$1=***")).put("ms", System.currentTimeMillis() - t); } catch (Exception ignored) { } if (o.optInt("code") == 0) break; } finally { if (h != null) h.disconnect(); }
        }
        return o.toString();
    }
    private static int num(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; } }

    static void init(Context c) { if (c != null) app = c.getApplicationContext(); }

    /** the client the servers are told (setting «ua»): an IPTV player (VLC's — the most widely accepted) by default */
    static String ua() {
        String w = app == null ? "vlc" : Access.set(app).getString("ua", "vlc");
        if ("app".equals(w)) return "DriveCastTV/" + BuildConfig.VERSION_NAME + " (Linux; Android " + android.os.Build.VERSION.RELEASE + "; TV) IPTV";
        if ("browser".equals(w)) return HomeActivity.BROWSER;
        return VLC;
    }

    /** the user agent for this address: its list's own, else the channel site's browser (siteOf), else the IPTV player */
    static String uaFor(String url) {
        String[] h = url == null ? null : HDR.get(url);
        if (h != null && h[0] != null && !h[0].isEmpty()) return h[0];
        return HomeActivity.siteOf(url) != null ? HomeActivity.BROWSER : ua();
    }

    /** in HDR: no Referer / Origin said at all (a server that turns away a site it no longer knows) */
    static final String NONE = "-";
    /** Referer / Origin for this address (its list's own, else the channel's site); null when none */
    static String refererFor(String url) {
        String[] h = url == null ? null : HDR.get(url);
        if (h != null && h[1] != null && !h[1].isEmpty()) return NONE.equals(h[1]) ? null : h[1];
        String s = HomeActivity.siteOf(url); return s == null ? null : s + "/";
    }
    static String originFor(String url) {
        String[] h = url == null ? null : HDR.get(url);
        if (h != null && h[2] != null && !h[2].isEmpty()) return NONE.equals(h[2]) ? null : h[2];
        return HomeActivity.siteOf(url);
    }

    /** a connection asks as the player would */
    static void apply(HttpURLConnection c, String url) {
        c.setRequestProperty("User-Agent", uaFor(url));
        String r = refererFor(url), o = originFor(url);
        if (r != null) c.setRequestProperty("Referer", r);
        if (o != null) c.setRequestProperty("Origin", o);
    }

    /** the page tells the channels' own headers: {"url": ["ua", "referer", "origin"], …} */
    static void put(String json) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(json);
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String u = it.next(); org.json.JSONArray a = o.optJSONArray(u); if (a == null) continue;
                HDR.put(u, new String[]{a.optString(0, ""), a.optString(1, ""), a.optString(2, "")});
            }
        } catch (Exception ignored) { }
    }
}
