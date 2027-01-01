package app.drivecast.tv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The home screen: one WebView showing assets/home/index.html (the DriveCast-style shelves), with a small bridge
 * («TV») for what a page cannot do: list and open the installed apps, open a video in YouTube, the prayer times,
 * the city, the phone page's address. Pressing Home always comes back here.
 */
public class HomeActivity extends Activity {
    WebView web;   // Remote: «كمّل على التلفزيون» asks through the page
    /** the home screen while it is in front (the phone remote drives it); null when another app is open */
    static volatile HomeActivity front;
    /** the home screen while it exists at all (the web version calls its bridge even when a film is in front) */
    static volatile HomeActivity alive;
    Bridge bridge;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // 🏠 one home: when this app IS the TV's home screen and was opened another way (adb, the restart after an update, a remote
        // key), it goes to the home task's own copy — two copies, each with its own page, looked like the page reloading on Home / Back
        Intent in = getIntent();
        if (in == null || !in.hasCategory(Intent.CATEGORY_HOME)) try {
            android.content.pm.ResolveInfo h = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            if (h != null && h.activityInfo != null && getPackageName().equals(h.activityInfo.packageName)) {
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                finish(); return;
            }
        } catch (Throwable ignored) { }
        cover();   // 🖼 the first thing on the screen: the home's last picture
        Net.warm(this);   // 🌐 the players' Cronet built in the background, ready before the first channel
        Iptv.init(this);
        Crash.install(this);
        alive = this;
        Update.afterStart(getApplicationContext());
        Reminder.schedule(this);
        Adhan.schedule(this);
        MessageServer.start(this);
        bridge = new Bridge();
        makeWeb();
        if (!booted) { booted = true; if (android.os.SystemClock.elapsedRealtime() < 5 * 60_000L) wake = "boot"; }
        if (waker == null) {
            waker = new android.content.BroadcastReceiver() {
                @Override public void onReceive(android.content.Context c, Intent i) {
                    HomeActivity a = front;
                    if (a != null && a.web != null) a.web.postDelayed(() -> { if (front == a && a.web != null) a.web.evaluateJavascript("window.onTvWake && onTvWake('screen')", null); }, 2500);
                }
            };
            getApplicationContext().registerReceiver(waker, new android.content.IntentFilter(Intent.ACTION_SCREEN_ON));
            getApplicationContext().registerReceiver(sitePos, siteWords(), "app.drivecast.SITE", null, android.os.Build.VERSION.SDK_INT >= 33 ? 2 : 0);   // 2 = RECEIVER_EXPORTED: heard only from an app signed with our key
        }
    }
    static boolean booted; static String wake = ""; static android.content.BroadcastReceiver waker;

    /**
     * The page's WebView. While a channel plays, Android may stop the WebView's drawing process to free memory (a TV box
     * has little); unhandled, that took the whole app down and the TV jumped back to the home screen in the middle of
     * zapping. Now the dead view is dropped and a new one is made when the home screen is next shown.
     */
    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    /** 🔇 no clicks when the focus moves: the system's navigation sounds off for this view and all inside it */
    static void quiet(android.view.View v) {
        if (v == null) return;
        v.setSoundEffectsEnabled(false);
        if (v instanceof android.view.ViewGroup) { android.view.ViewGroup g = (android.view.ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) quiet(g.getChildAt(i)); }
    }

    /** ⬛→🖼 (28 Dec: a long black screen on coming back from the player and after an update) making the page holds this thread for seconds on a small box, and nothing was
     *  drawn before it was done. Now the last picture of the home is on the screen first, and the page is made behind it */
    private boolean making;
    private void makeWeb() {
        cover(); if (making) return; making = true;
        box.postDelayed(() -> { making = false; if (web == null && !isFinishing() && !isDestroyed()) makeWeb0(); }, 60);
    }
    private android.widget.FrameLayout box;
    private static android.graphics.Bitmap SNAP;   // the home as it was left, in memory (the file is for a new start)
    private int covers; private boolean ready;
    private void cover() {
        if (box == null) { box = new android.widget.FrameLayout(this); box.setBackgroundColor(0xFF120E17); setContentView(box); }
        if (splash != null) return; android.view.View sp = null; covers++;
        try { android.graphics.Bitmap bm = SNAP;
            if (bm == null) { java.io.File f = snapFile(this); if (f.isFile()) { android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565; bm = android.graphics.BitmapFactory.decodeFile(f.getPath(), o); } }
            if (bm != null) { android.widget.ImageView iv = new android.widget.ImageView(this); iv.setScaleType(android.widget.ImageView.ScaleType.FIT_XY); iv.setImageBitmap(bm); sp = iv; } } catch (Throwable ignored) { }
        if (sp == null) sp = new Skeleton(this);
        sp.setSoundEffectsEnabled(false); box.addView(sp, new android.widget.FrameLayout.LayoutParams(-1, -1)); splash = sp;
        coverMax(30_000);
    }
    /** the cover goes after that long whatever happens (this one, not a later one) */
    private void coverMax(long ms) { final int n = covers; h2.postDelayed(() -> { if (n == covers) coverGone(); }, ms); }
    private void makeWeb0() {
        ready = false; web = new WebView(this);
        web.setSoundEffectsEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        // the page is laid out for 1920×1080 and scaled to the screen: the TV's own «font size» setting must not make
        // its text bigger again (that wrapped the clock, the date and the salawat line word by word)
        s.setTextZoom(100);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        web.setBackgroundColor(0xFF0A0E13);
        // ⚡ the home answers the remote first: drawn on the GPU, its renderer kept at the top priority (not dropped to save
        // memory while it is in front), the parts just off the screen drawn ahead so a move never waits for them
        web.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null);
        if (android.os.Build.VERSION.SDK_INT >= 23) s.setOffscreenPreRaster(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) { web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true); s.setSafeBrowsingEnabled(false); }   // 🎞️ important in front; given up while hidden (the player first)
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        if (IMGS == null) IMGS = new ImgStore(new java.io.File(getFilesDir(), "img"));
        web.setWebViewClient(new WebViewClient() {
            // 🖼 Mi: a picture seen once comes from the device (ImgStore); one not here yet is loaded the usual way, and saved behind
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, android.webkit.WebResourceRequest r) {
                if (!BuildConfig.LITE || r.isForMainFrame() || !"GET".equals(r.getMethod())) return null;
                try {
                    String u = r.getUrl().toString(), ac = r.getRequestHeaders() == null ? null : r.getRequestHeaders().get("Accept");
                    if (!u.startsWith("http") || ac == null || !ac.startsWith("image/")) return null;
                    java.io.File f = IMGS.get(u); if (f == null) { IMGS.want(u); return null; }
                    String m = f.length() == 0 ? null : ImgStore.mimeOf(f); java.util.Map<String, String> h = new java.util.HashMap<>(); h.put("Cache-Control", "max-age=31536000"); h.put("Access-Control-Allow-Origin", "*");
                    if (m == null) return new android.webkit.WebResourceResponse("text/plain", "utf-8", 404, "Not Found", h, new java.io.ByteArrayInputStream(new byte[0]));
                    return new android.webkit.WebResourceResponse(m, null, 200, "OK", h, new java.io.BufferedInputStream(new java.io.FileInputStream(f)));
                } catch (Throwable t) { return null; }
            }
            @Override public void onPageFinished(WebView v, String u) { for (String js; (js = PlayerActivity.OWED.poll()) != null; ) v.evaluateJavascript(js, null); coverMax(12_000); }
            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail d) {
                Crash.note(HomeActivity.this, "page " + (d.didCrash() ? "crashed" : "stopped to free memory"));
                if (view == web) {
                    android.view.ViewGroup p = (android.view.ViewGroup) view.getParent();
                    if (p != null) p.removeView(view);
                    view.destroy();
                    web = null; cover();   // (already there when the player closes)
                    if (front == HomeActivity.this) makeWeb();   // in front: back at once; else on the next onResume
                }
                return true;
            }
        });
        web.addJavascriptInterface(bridge, "TV");
        // the page's DevTools only while the TV's own adb debugging is on (whoever has adb has the TV already): to look into a
        // problem on the TV itself
        try { android.webkit.WebView.setWebContentsDebuggingEnabled(android.provider.Settings.Global.getInt(getContentResolver(), android.provider.Settings.Global.ADB_ENABLED, 0) == 1); } catch (Throwable ignored) { }
        web.loadUrl("file:///android_asset/home/index.html");
        cover(); box.addView(web, 0, new android.widget.FrameLayout.LayoutParams(-1, -1));   // behind the cover
        quiet(box); web.setSoundEffectsEnabled(false);   // no navigation clicks
        web.requestFocus();
    }

    private android.view.View splash;
    // 🖼 no «loading» screen on Home: the system sometimes takes the page's memory back (a 2 GB box) and the page starts again — meanwhile
    // the last picture of the home covers it (taken a few seconds after the home settles), so Home looks instant; it fades once the
    // page has drawn its rows (TV.ready). No picture yet (just installed): Google TV-like empty cards
    private static ImgStore IMGS;
    static java.io.File snapFile(android.content.Context c) { return new java.io.File(c.getFilesDir(), "home-cover.jpg"); }   // (not in the cache: «تنظيف» empties that)
    private void coverOff() {
        ready = true; if (splash == null) return; final int n = covers;
        // once what the page has now is really drawn (its layers may have been dropped while it was hidden)
        try { web.postVisualStateCallback(n, new WebView.VisualStateCallback() { @Override public void onComplete(long id) { h2.postDelayed(() -> { if (n == covers) coverGone(); }, 60); } }); } catch (Throwable t) { coverGone(); }
        coverMax(2500);
    }
    private void coverGone() {
        final android.view.View sp = splash; if (sp == null) return; splash = null;
        sp.animate().alpha(0f).setDuration(140).withEndAction(() -> { if (sp instanceof android.widget.ImageView) ((android.widget.ImageView) sp).setImageDrawable(null); box.removeView(sp); }).start();
        getWindow().setBackgroundDrawable(null); snapSoon(4000);
    }
    private void snapSoon(long ms) { new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> { if (front != this || web == null) return;
        // the file is the home itself: not while a panel, a message or another page is open
        web.evaluateJavascript("!!document.querySelector('#p-home.on')&&!document.querySelector('#panel.on,#ctx.on,#serV.on,#ytp.on,#bedit.on,.player.on,#news,#news.on')&&!document.body.classList.contains('ambient')", v -> { if (front == this && "true".equals(v)) snap(true); }); }, ms); }
    /** the home's picture: kept in memory, and (keep) on the device for a new start */
    private void snap(boolean keep) {
        if (!ready || web == null || splash != null || android.os.Build.VERSION.SDK_INT < 26) return;
        final android.view.View root = getWindow().getDecorView(); int w = root.getWidth(), hh = root.getHeight(); if (w < 100 || hh < 100) return;
        try {
            final android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(w / 2, hh / 2, android.graphics.Bitmap.Config.ARGB_8888);
            android.view.PixelCopy.request(getWindow(), bm, r -> {
                if (r != android.view.PixelCopy.SUCCESS) { bm.recycle(); return; }
                SNAP = bm; if (!keep) return;
                new Thread(() -> { java.io.File f = snapFile(this), t = new java.io.File(f.getPath() + ".tmp");
                    try (java.io.FileOutputStream o = new java.io.FileOutputStream(t)) { bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, o); } catch (Throwable ignored) { }
                    if (t.length() > 0) t.renameTo(f); }, "home-cover").start();
            }, new android.os.Handler(android.os.Looper.getMainLooper()));
        } catch (Throwable ignored) { }
    }
    /** Google TV's home as empty shapes (1920×1080 measures, scaled): the bar, a row of cards, a row of app circles, a row of cards */
    static final class Skeleton extends android.view.View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        Skeleton(android.content.Context c) { super(c); setBackgroundColor(0xFF120E17); }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float k = getWidth() / 1920f; c.save(); c.scale(k, k);
            p.setColor(0xFF2A2533);
            c.drawRoundRect(940, 36, 1855, 134, 49, 49, p);   // the bar
            p.setColor(0xFF221E2A);
            c.drawRoundRect(1660, 200, 1803, 228, 10, 10, p); c.drawRoundRect(1700, 552, 1803, 580, 10, 10, p); c.drawRoundRect(1660, 830, 1803, 858, 10, 10, p);   // the rows' titles
            for (int i = 0; i < 5; i++) { float r = 1803 - i * 431; c.drawRoundRect(r - 391, 272, r, 492, 20, 20, p); c.drawRoundRect(r - 391, 900, r, 1120, 20, 20, p); }   // the cards
            for (int i = 0; i < 11; i++) { float cx = 1803 - 75 - i * 182; c.drawCircle(cx, 695, 75, p); }   // the apps
            c.restore();
        }
    }
    @Override
    protected void onDestroy() {
        if (alive == this) alive = null;
        super.onDestroy();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (web != null && level >= TRIM_MEMORY_RUNNING_LOW) web.evaluateJavascript("window.onTvLowMemory && onTvLowMemory()", null);
    }

    /** the TV's address on the home network: the Wi-Fi's, or the cable's (Ethernet) when the TV isn't on Wi-Fi */
    /** the TV's address on ZeroTier (the ZeroTier One app running on the TV: a VPN, «tun0»/«zt…») — the phone remote from anywhere */
    static String ztIp() {
        String lan = lanIp();
        try {
            for (java.net.NetworkInterface n : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                String nm = n.getName();
                if (!n.isUp() || !(nm.startsWith("tun") || nm.startsWith("zt") || nm.startsWith("ppp"))) continue;
                for (java.net.InetAddress ad : java.util.Collections.list(n.getInetAddresses()))
                    if (ad instanceof java.net.Inet4Address && !ad.getHostAddress().equals(lan)) return ad.getHostAddress();
            }
        } catch (Exception ignored) {}
        return "";
    }

    static String lanIp() {
        try {
            for (java.net.NetworkInterface n : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback() || n.isVirtual()) continue;
                String nm = n.getName();
                if (!(nm.startsWith("wlan") || nm.startsWith("eth") || nm.startsWith("en") || nm.startsWith("wl"))) continue;
                for (java.net.InetAddress ad : java.util.Collections.list(n.getInetAddresses()))
                    if (ad instanceof java.net.Inet4Address && ad.isSiteLocalAddress()) return ad.getHostAddress();
            }
            for (java.net.NetworkInterface n : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces()))
                if (n.isUp() && !n.isLoopback()) for (java.net.InetAddress ad : java.util.Collections.list(n.getInetAddresses()))
                    if (ad instanceof java.net.Inet4Address && ad.isSiteLocalAddress()) return ad.getHostAddress();
        } catch (Exception ignored) {}
        return "";
    }

    @Override
    protected void onResume() {
        super.onResume();
        Access.keep(this);   // the mouse / remote keys service back in the list if anything took it out
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> { if (front != null) Access.madar(getApplicationContext()); }, 6000);   // 📡 Madar reachable (once per update / boot)
        MessageServer.start(this);   // the phone remote's server: back if the system stopped it while the TV slept
        Reminder.regrant(getApplicationContext());   // 🔑 the box may have taken the apps' permissions back
        quiet(getWindow().getDecorView());
        front = this;
        alive = this;
        if (web == null) makeWeb();
        Access.keep(this);
        if (web != null) web.evaluateJavascript("window.onTvResume && onTvResume()", null);
        if (web != null && ready && splash != null) coverOff();   // back on a page that is still alive: the cover goes as soon as it is drawn again
        if (splash == null) snapSoon(5000);   // 🖼 the home's picture kept fresh for the next restart
    }

    @Override
    protected void onPause() {
        if (front == this) front = null;
        snap(false);   // as it is left: what covers the page when it comes back
        super.onPause();
    }
    @Override protected void onStop() { super.onStop(); if (web != null && ready && SNAP != null && !isFinishing()) cover(); }

    /** a page from the Internet as text, with the headers each site wants (the page's getText; the web version too) */
    /** the page a channel's own site plays its stream from: some CDNs answer only with it (Referer / Origin), and a browser's name */
    static String siteOf(String url) {
        if (url == null) return null;
        if (url.contains("alkassdigital.net")) return "https://www.alkass.net";
        if (url.contains("cdn.mangomolo.com") || url.contains("cdn.mgmlcdn.com")) {
            String h = android.net.Uri.parse(url).getHost();
            return h != null && h.startsWith("adm") ? "https://adtv.ae" : h != null && h.startsWith("dmi") ? "https://www.dubaisports.ae" : "https://www.awaan.ae";
        }
        return null;
    }
    static final String BROWSER = "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    static String download(String url) { return download(url, 0); }
    // ⚡ the home's data hosts through Chrome's own network stack (Cronet: HTTP/2 / QUIC, one warm connection per host, already built
    // for the players) instead of a new HTTP/1.1 connection each time; anything else, or Cronet failing, the plain way as before
    private static final java.util.regex.Pattern CRO_HOSTS = java.util.regex.Pattern.compile("(studio|drivecast)\\.c-p\\.workers\\.dev|raw\\.githubusercontent\\.com|www\\.winwin\\.com|webws\\.365scores\\.com|imagecache\\.365scores\\.com");
    static String download(String url, int hops) {
        org.chromium.net.CronetEngine ce = Net.eng;
        if (ce != null && !Net.off) try {
            java.net.URL u = new java.net.URL(url);
            if (CRO_HOSTS.matcher(u.getHost()).matches()) { String r = download(url, hops, (java.net.HttpURLConnection) ce.openConnection(u)); if (r != null) return r; }
        } catch (Throwable ignored) { }
        try { return download(url, hops, (java.net.HttpURLConnection) new java.net.URL(url).openConnection()); } catch (Exception e) { return null; }
    }
    /** (a redirect from http to https — some channel sites send one — is followed by hand: Java does not cross protocols) */
    static String download(String url, int hops, java.net.HttpURLConnection c) {
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(12000); c.setReadTimeout(30000);
            if (url.contains("youtube.com/")) {   // YouTube (its search, a channel's «Live» tab): the normal page, in Arabic
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36");
                c.setRequestProperty("Accept-Language", "ar,en;q=0.8"); c.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI");
            } else if (url.contains("365scores.com")) {   // the fixtures API answers a browser
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120 Safari/537.36");
                c.setRequestProperty("Origin", "https://www.365scores.com"); c.setRequestProperty("Referer", "https://www.365scores.com/");
            } else if (siteOf(url) != null) {
                c.setConnectTimeout(6000); c.setReadTimeout(8000);
                Iptv.apply(c, url);
            } else Iptv.apply(c, url);   // 📡 an IPTV list / stream: as an IPTV player (or the list's own headers)
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && hops < 5) { String to = c.getHeaderField("Location"); c.disconnect(); return to == null ? null : download(new java.net.URL(new java.net.URL(url), to).toString(), hops + 1); }
            java.io.InputStream in = new java.io.BufferedInputStream(c.getInputStream());
            in.mark(2);
            int b0 = in.read(), b1 = in.read();
            in.reset();
            if (b0 == 0x1f && b1 == 0x8b) in = new java.util.zip.GZIPInputStream(in);
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384]; int r; long total = 0;
            while ((r = in.read(buf)) > 0 && total < 12_000_000) { o.write(buf, 0, r); total += r; }
            return o.toString("UTF-8");
        } catch (Exception e) { return null; }
    }

    /** «لوحتي» as JSON (an empty board when none yet) */
    static String readBoard(Context c) {
        java.io.File f = new java.io.File(c.getFilesDir(), "board.json");
        if (!f.exists()) return "{\"bg\":\"paper\",\"items\":[]}";
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()]; int got = 0, r;
            while (got < b.length && (r = in.read(b, got, b.length - got)) > 0) got += r;
            return new String(b, 0, got, "UTF-8");
        } catch (Exception e) { return "{\"items\":[]}"; }
    }

    /** a line of the page's script (the phone remote's Quran) */
    private final Runnable watch = new Runnable() { public void run() { if (hasWindowFocus()) { Reminder.remoteWatch(HomeActivity.this); pageCheck(); } h2.postDelayed(this, 60_000); } };
    /** ⬛ a black screen: the page's renderer was stopped for memory and the new one never came up (the page left blank,
     *  no second callback). Every minute while in front: no page code → the page made again */
    private int blank;
    private void pageCheck() {
        if (web == null) { makeWeb(); return; }
        try {
            web.evaluateJavascript("typeof loadMatches", v -> {
                if (v != null && v.contains("function")) { blank = 0; return; }
                if (++blank < 2) return;   // twice in a row (a page still starting is not blank)
                blank = 0; Crash.note(this, "page blank (" + v + ") — made again");
                try { android.view.ViewGroup p = (android.view.ViewGroup) web.getParent(); if (p != null) p.removeView(web); web.destroy(); } catch (Throwable ignored) { }
                web = null; makeWeb();
            });
        } catch (Throwable t) { }
    }
    private final android.os.Handler h2 = new android.os.Handler(android.os.Looper.getMainLooper());
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); h2.removeCallbacks(watch); if (f) h2.postDelayed(watch, 20_000); }
    /** where an episode stopped in the Shahid player: kept like the lists' own (vodPos) */
    /** the site player's words: where an episode stopped · what became of a channel · that it is the viewer's turn on the page (his phone may then be its pointer and keyboard) */
    private static android.content.IntentFilter siteWords() { android.content.IntentFilter f = new android.content.IntentFilter("app.drivecast.SITE_POS"); f.addAction("app.drivecast.SITE_SAID"); f.addAction("app.drivecast.SITE_HAND"); f.addAction("app.drivecast.SITE_LIST"); f.addAction("app.drivecast.SITE_ASK"); f.addAction("app.drivecast.SITE_LOG"); return f; }
    static volatile String siteHand = "{}"; static volatile long siteHandAt;
    private static final android.content.BroadcastReceiver sitePos = new android.content.BroadcastReceiver() { @Override public void onReceive(android.content.Context c, Intent in) {
        HomeActivity a = alive; String act = String.valueOf(in.getAction());
        if (act.endsWith("SITE_HAND")) { try { siteHand = new JSONObject().put("on", in.getIntExtra("on", 0)).put("field", in.getIntExtra("field", 0)).put("pw", in.getIntExtra("pw", 0)).put("pick", in.getIntExtra("pick", 0)).put("site", in.getStringExtra("site")).toString(); siteHandAt = System.currentTimeMillis(); } catch (org.json.JSONException ignored) { } return; }
        if (act.endsWith("SITE_LOG")) { PlayerActivity.siteLines(in.getStringExtra("log")); return; }   // (its last lines alone, for his report)
        if (act.endsWith("SITE_ASK")) {   // 🏛️ a broadcaster's page plays as one of the channels: it asks for the whole list, and every 20 s for what a playing channel asks of this page (the scores, the goals, the matches that start)
            String w = String.valueOf(in.getStringExtra("what")); PlayerActivity.siteBeat(!w.equals("bye")); if (w.equals("list")) PlayerActivity.siteRows(c); else if (w.equals("kick") && a != null) a.run("window.remindLoop && remindLoop();try{matchAlerts()}catch(e){}"); return;
        }
        if (act.endsWith("SITE_LIST")) { String ls = in.getStringExtra("site"), ll = in.getStringExtra("l"); if (ls != null && ll != null && ll.length() < 90000) try { android.content.SharedPreferences p = Access.set(c); JSONObject o = new JSONObject(p.getString("sitelists", "{}")); o.put(ls, new org.json.JSONArray(ll)); p.edit().putString("sitelists", o.toString()).apply(); } catch (org.json.JSONException ignored) { } if (a != null) a.run("window.siteList && siteList(" + JSONObject.quote(String.valueOf(in.getStringExtra("site"))) + "," + JSONObject.quote(String.valueOf(in.getStringExtra("l"))) + ")"); return; }   // 🔗 the addresses of the matches that site lists (public pages)
        if (act.endsWith("SITE_SAID")) { siteAcc(c, in.getStringExtra("site"), in.getStringExtra("code")); PlayerActivity.sitePlays = "1".equals(in.getStringExtra("code")); PlayerActivity.siteName = String.valueOf(in.getStringExtra("name")); PlayerActivity.siteLines(in.getStringExtra("log"));
            if (a != null) a.run("window.siteTold && siteTold(" + JSONObject.quote(String.valueOf(in.getStringExtra("site"))) + "," + JSONObject.quote(String.valueOf(in.getStringExtra("name"))) + "," + JSONObject.quote(String.valueOf(in.getStringExtra("code"))) + "," + (in.getIntExtra("back", 0) == 1) + ")"); return; }
        String u = in.getStringExtra("url"); if (u == null) return; long p = in.getLongExtra("pos", 0), d = in.getLongExtra("dur", 0);
        try { Access.set(c).edit().putString("sitelast", new JSONObject().put("url", u).put("pos", p).put("dur", d).put("at", System.currentTimeMillis()).toString()).apply(); } catch (org.json.JSONException ignored) { }   // the page may be away (the TV took its memory): it reads this when it is back
        if (a != null) a.run("window.vodPos && vodPos(" + JSONObject.quote(u) + "," + p + "," + d + ")");
    } };
    /** 🔑 what the sites say of his accounts, kept by the app itself. The page used to keep it; but while a site's page is open the TV takes this page's memory, and the word «linked» found nobody (1 Jan: four accounts
     *  linked, each of them told, one remembered). «in» and «1» (it plays): his; «sign»: it asks for him again; «out»: forgotten */
    static void siteAcc(android.content.Context c, String k, String code) {
        if (k == null || k.isEmpty() || code == null || !code.matches("in|1|sign|out")) return;
        try {
            android.content.SharedPreferences p = Access.set(c); JSONObject o = new JSONObject(p.getString("siteacc", "{}")), x = o.optJSONObject(k); if (x == null) x = new JSONObject(); long t = System.currentTimeMillis();
            if (code.equals("out")) o.remove(k); else { if (code.equals("sign")) x.put("sign", t); else { x.put("in", 1).put("at", t); x.remove("sign"); } o.put(k, x); } p.edit().putString("siteacc", o.toString()).commit();
        } catch (org.json.JSONException ignored) { }
    }
    /** the page is spoken to on the screen's own thread only, whoever speaks (31 Dec: the site player's download spoke from its own thread: Android closed the app at its first word, and «اربطه» did nothing) */
    void run(String js) { if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) { runOnUiThread(() -> run(js)); return; } if (web != null) web.evaluateJavascript(js, null); }
    /** a list read from its server into its store when nothing is kept or it is due (the page's m3uBuild, the player's search of sources); what went wrong, "" = nothing */
    static String m3uPull(java.io.File d, String file) {
        String err = "";
        synchronized (M3uStore.class) {
            // three tries: a list that did not answer once must not be lost for the day
            for (int go = 0; go < 3 && M3uStore.at(d) <= M3uStore.DUE; go++) {
                if (go > 0) try { Thread.sleep(3000L * go); } catch (InterruptedException e) { break; }
                java.net.HttpURLConnection c = null;
                try {
                    String u = file; int code = 0;
                    for (int hop = 0; hop < 6; hop++) {
                        c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection(); c.setInstanceFollowRedirects(false);
                        c.setConnectTimeout(12000); c.setReadTimeout(45000); Iptv.apply(c, u);
                        code = c.getResponseCode(); if (code < 300 || code >= 400) break;
                        String to = c.getHeaderField("Location"); c.disconnect(); if (to == null) break; u = new java.net.URL(new java.net.URL(u), to).toString();
                    }
                    if (code != 200) throw new java.io.IOException("HTTP " + code);
                    java.io.InputStream in = new java.io.BufferedInputStream(c.getInputStream()); in.mark(2); int b0 = in.read(), b1 = in.read(); in.reset();
                    if (b0 == 0x1f && b1 == 0x8b) in = new java.util.zip.GZIPInputStream(in);
                    if (M3uStore.build(in, d) == 0) { err = "empty"; break; }
                    err = "";
                    break;
                } catch (Throwable t) { err = t instanceof java.net.SocketTimeoutException ? "timeout" : t instanceof java.net.UnknownHostException ? "host" : t instanceof java.io.IOException && String.valueOf(t.getMessage()).startsWith("HTTP ") ? t.getMessage() : t.getClass().getSimpleName(); }
                finally { if (c != null) c.disconnect(); }
            }
            if (!err.isEmpty()) M3uStore.tried(d);
        }
        return err;
    }
    /** 🎞️ a channel / an episode plays (or stopped): the page holds its heavy background work meanwhile */
    static void playing(boolean on) { try { HomeActivity a = alive; if (a != null) a.run("window.onTvPlaying && onTvPlaying(" + on + ")"); } catch (Throwable ignored) { } }

    /** a key from the phone remote: up/down/left/right/ok/back/menu/ambient/quran/live/match/stop */
    void remote(String k) {
        if (web != null && k.matches("[a-z]{1,10}")) web.evaluateJavascript("window.onRemote && onRemote('" + k + "')", null);
    }

    /** Back on the home screen does nothing (it is home); the page closes its own panels first. */
    @Override
    public void onBackPressed() {
        if (web != null) web.evaluateJavascript("window.onTvBack ? onTvBack() : false", null);
    }

    private boolean colorEaten;
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        // 📺 the screens list: Menu, or Back held 1 s — timed by the press itself (T6's IR remote sends no repeats); the settings stay in the ⚙ tab
        if (e.getKeyCode() == KeyEvent.KEYCODE_MENU) { if (e.getAction() == KeyEvent.ACTION_UP) InputActivity.toggle(this); return true; }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP && e.getEventTime() - e.getDownTime() >= 1000) { InputActivity.toggle(this); return true; }
        // 🎙️ the remote's mic / search key: speech recognition in Arabic
        if (e.getKeyCode() == KeyEvent.KEYCODE_SEARCH) { if (e.getAction() == KeyEvent.ACTION_UP) voice(this, 77); return true; }
        // the colour keys (the Hisense remote over CEC): red YouTube, green the channels, yellow the Quran, blue the matches
        int ck = e.getKeyCode();
        if (ck == KeyEvent.KEYCODE_PROG_RED || ck == KeyEvent.KEYCODE_PROG_GREEN || ck == KeyEvent.KEYCODE_PROG_YELLOW || ck == KeyEvent.KEYCODE_PROG_BLUE) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && PlayerActivity.colorBack(this, ck)) { colorEaten = true; return true; }   // T6 sent the player away: back to it
            if (colorEaten) { if (e.getAction() == KeyEvent.ACTION_UP) colorEaten = false; return true; }
            if (e.getAction() == KeyEvent.ACTION_UP && web != null) web.evaluateJavascript("window.onTvColor && onTvColor('" + (ck == KeyEvent.KEYCODE_PROG_RED ? "red" : ck == KeyEvent.KEYCODE_PROG_GREEN ? "green" : ck == KeyEvent.KEYCODE_PROG_YELLOW ? "yellow" : "blue") + "')", null);
            return true;
        }
        // the remote's Menu key opens the page's settings
        if (e.getKeyCode() == KeyEvent.KEYCODE_MENU && e.getAction() == KeyEvent.ACTION_UP) {
            if (web != null) web.evaluateJavascript("window.onTvMenu && onTvMenu()", null);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** 🎙️ Android's speech recognition in Arabic (the TV's own, usually Google's); none on the box → the page says so */
    static void voice(android.app.Activity a, int code) {
        try {
            Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-SA").putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "قل اسم القناة أو المباراة أو البرنامج").putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            a.startActivityForResult(i, code);
        } catch (Exception e) { HomeActivity h = alive; if (h != null) h.run("window.voiceNone && voiceNone()"); }
    }
    /** the words heard → the page's voiceQuery (the best guesses, in order) */
    static void voiceResult(Intent data) {
        if (data == null) return;
        java.util.ArrayList<String> r = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (r == null || r.isEmpty()) return;
        HomeActivity h = alive; if (h != null) h.run("window.voiceQuery && voiceQuery(" + new JSONArray(r) + ")");
    }
    /** 📡 the screen capture for the phone / browser (Cast): Android grants it with no dialog once PROJECT_MEDIA is allowed */
    private boolean casting; private long castAsk;
    void askCapture() {
        // asked again after 10 s with no answer (Android sometimes never answers: the capture then stayed «wait» until a restart)
        if (Cast.grant != null || (casting && System.currentTimeMillis() - castAsk < 10000)) return; casting = true; castAsk = System.currentTimeMillis();
        try { startActivityForResult(getSystemService(android.media.projection.MediaProjectionManager.class).createScreenCaptureIntent(), 88); }
        catch (Exception e) { casting = false; Crash.note(this, "cast ask: " + e); }
    }
    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 77 && res == RESULT_OK) voiceResult(data);
        if (req == 88) { if (res == RESULT_OK && data != null) { Cast.grant = data; Cast.start(this); } else Crash.note(this, "cast: capture refused (" + res + ")"); casting = false; }
    }

    /** the player for a list of channels [{url,name,logo,group,cc,ua,ref,org,epg,alts}] — from the page, or from the player itself
     *  (a match's channels: the player opens them without the home page, which Android may have put away) */
    static Intent playerIntent(android.content.Context ctx, JSONArray a, int index) throws org.json.JSONException {
        int n = a.length(); String[] us = new String[n], ns = new String[n], ls = new String[n], gs = new String[n], cs = new String[n], ps = new String[n], tm = new String[n], mt = new String[n], mk = new String[n], cm = new String[n], mx = new String[n];
        java.util.Map<String, JSONArray> epg = new HashMap<>(); java.util.Map<String, String[]> alts = new HashMap<>();
        for (int k = 0; k < n; k++) { JSONObject c = a.getJSONObject(k); us[k] = c.optString("url"); ns[k] = c.optString("name"); ls[k] = c.optString("logo"); gs[k] = c.optString("group"); ps[k] = c.optString("pl"); cs[k] = c.optString("cc"); tm[k] = c.optString("tm"); mt[k] = c.optString("mt"); mk[k] = c.optString("mk"); cm[k] = c.optString("cm"); mx[k] = c.optString("mx");
            if (!c.optString("ua").isEmpty() || !c.optString("ref").isEmpty() || !c.optString("org").isEmpty()) Iptv.HDR.put(us[k], new String[]{c.optString("ua"), c.optString("ref"), c.optString("org")});
            JSONArray e = c.optJSONArray("epg"); if (e != null && e.length() > 0) epg.put(us[k], e);
            JSONArray al = c.optJSONArray("alts"); if (al != null && al.length() > 0) { String[] x = new String[al.length()]; for (int q = 0; q < x.length; q++) x[q] = al.optString(q); alts.put(us[k], x); } }
        PlayerActivity.EPG = epg; PlayerActivity.ALTS = alts;
        boolean auto = n > 0 && a.getJSONObject(0).optInt("auto") == 1;
        long[] st = new long[n]; int[] vd = new int[n]; for (int k = 0; k < n; k++) { st[k] = a.getJSONObject(k).optLong("st", 0); vd[k] = a.getJSONObject(k).optInt("vod", 0); }   // 🎞️ an episode resumes where it stopped
        return PlayerActivity.big(ctx, new Intent().putExtra("starts", st).putExtra("vods", vd).putExtra("auto", auto).putExtra("urls", us).putExtra("names", ns).putExtra("logos", ls).putExtra("groups", gs).putExtra("pls", ps).putExtra("ccs", cs).putExtra("tms", tm).putExtra("ring", n > 0 ? a.getJSONObject(0).optInt("ring", 0) : 0).putExtra("rk", n > 0 ? a.getJSONObject(0).optString("rk") : "").putExtra("mt", mt).putExtra("mk", mk).putExtra("cm", cm).putExtra("mx", mx).putExtra("i", index));
    }

    class Bridge {
        /** 📜 a text file of the app's own assets (home/leagues.json …), "" when it is not there */
        @JavascriptInterface public String asset(String p) {
            if (p == null || !p.startsWith("home/") || p.contains("..")) return "";
            try (java.io.InputStream in = getAssets().open(p)) { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); return o.toString("UTF-8"); } catch (Exception e) { return ""; }
        }
        /** 📺 the screens list, from the home's first match card (a Mi remote has no Menu key and its Back cannot be held) */
        @JavascriptInterface public void screens() { runOnUiThread(() -> InputActivity.open(HomeActivity.this, "")); }
        /** 🎛️ the remote's keys: learn the next key pressed (→ keyLearned(id, name, src)), the map {"src:code": action}, the guard, the last keys */
        @JavascriptInterface public boolean keyLearn() { if (MouseService.on == null) return false; Keys.learn = true; return true; }
        @JavascriptInterface public void keyLearnStop() { Keys.learn = false; }
        @JavascriptInterface public String keyMap() { return Access.set(HomeActivity.this).getString("keymap", "{}"); }
        @JavascriptInterface public void keyMapSet(String j) { Access.set(HomeActivity.this).edit().putString("keymap", j).apply(); }
        @JavascriptInterface public String keyGuard() { return Access.set(HomeActivity.this).getString("irguard", "on"); }
        @JavascriptInterface public void keyGuardSet(String v) { Access.set(HomeActivity.this).edit().putString("irguard", v).apply(); }
        @JavascriptInterface public String keyLog() { return Keys.log(); }
        /** 🎙️ the page's mic button */
        @JavascriptInterface
        public void voice() { runOnUiThread(() -> HomeActivity.voice(HomeActivity.this, 77)); }

        /** the lite edition (Arabic channels only, the radio tab, وضع المسلسلات first) */
        @JavascriptInterface
        public boolean lite() { return BuildConfig.LITE; }
        /** a Google TV box (the Xiaomi MiTV…): Lite shows Google TV's home there, the classic one elsewhere */
        @JavascriptInterface
        public boolean gtv() { return android.os.Build.MODEL.toUpperCase(java.util.Locale.ROOT).startsWith("MITV"); }
        /** ▶ the player plays YouTube itself (YouTube's own embedded player inside it) */
        @JavascriptInterface
        public boolean ytIn() { return true; }
        /** "boot" once, just after the TV started; then "" */
        @JavascriptInterface
        public String wake() { String w = wake; wake = ""; return w; }
        /** installed apps that can be opened: [{pkg, label, art (PNG data URL: TV banner, else icon), tv}] */
        @JavascriptInterface
        public String apps() {
            PackageManager pm = getPackageManager();
            JSONArray out = new JSONArray();
            Set<String> seen = new HashSet<>();
            for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
                List<ResolveInfo> l = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0);
                for (ResolveInfo r : l) {
                    String pkg = r.activityInfo.packageName;
                    if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
                    try {
                        ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                        Drawable art = ai.loadBanner(pm);
                        boolean banner = art != null;
                        if (art == null) art = ai.loadIcon(pm);
                        out.put(new JSONObject().put("pkg", pkg).put("label", String.valueOf(ai.loadLabel(pm)))
                                .put("art", png(art, banner ? 320 : 128, banner ? 180 : 128)).put("tv", cat.equals(Intent.CATEGORY_LEANBACK_LAUNCHER))
                                .put("ico", banner ? png(ai.loadIcon(pm), 128, 128) : null));   // 🪶 Lite's round app icons
                    } catch (Exception ignored) {
                    }
                }
            }
            return out.toString();
        }

        @JavascriptInterface
        public boolean open(String pkg) {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }

        /** a YouTube video (Quran, adhkar) in the YouTube TV app, else any player */
        @JavascriptInterface
        public void youtube(String id) {
            Uri v = Uri.parse("https://www.youtube.com/watch?v=" + id);
            try { startActivity(new Intent(Intent.ACTION_VIEW, v).setPackage("com.google.android.youtube.tv").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception e) { try { startActivity(new Intent(Intent.ACTION_VIEW, v).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { } }
        }

        @JavascriptInterface
        public void link(String url) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
        }

        /** today's prayer times «HH:mm» ×5 and the city, as JSON; null times while offline on a first day */
        @JavascriptInterface
        public String prayers() {
            try {
                String[] t = Adhan.times(HomeActivity.this, Calendar.getInstance());
                Calendar tm = Calendar.getInstance(); tm.add(Calendar.DAY_OF_YEAR, 1);
                String[] n = Adhan.times(HomeActivity.this, tm);
                return new JSONObject().put("today", t == null ? JSONObject.NULL : new JSONArray(t))
                        .put("tomorrow", n == null ? JSONObject.NULL : new JSONArray(n)).put("city", City.name(HomeActivity.this))
                        .put("sunrise", String.valueOf(Adhan.sunrise(HomeActivity.this, Calendar.getInstance())))
                        .put("lat", City.lat(HomeActivity.this)).put("lon", City.lon(HomeActivity.this)).put("method", City.method(HomeActivity.this)).toString();
            } catch (Exception e) { return "{}"; }
        }

        @JavascriptInterface
        public void setCity(String lat, String lon, int method, String name) {
            City.set(HomeActivity.this, Double.parseDouble(lat), Double.parseDouble(lon), method, name);
            Adhan.schedule(HomeActivity.this);
            Remote.event("city");
        }

        /** the phone page's address, http://<tv-ip>:8080 */
        @JavascriptInterface
        public String ztUrl() { String a = ztIp(); return a.isEmpty() ? "" : "http://" + a + ":" + MessageServer.PORT; }
        @JavascriptInterface
        public String phoneUrl() {
            String a = lanIp();
            return a.isEmpty() ? "" : "http://" + a + ":" + MessageServer.PORT;
        }

        /** a YouTube channel (the subscriptions from DriveCast) */
        @JavascriptInterface
        public void channel(String id) { link("https://www.youtube.com/channel/" + id); }

        /** IPTV: the player with the whole list, up / down change channel */
        @JavascriptInterface
        public void watch(String urlsJson, String namesJson, int index) {
            try {
                JSONArray u = new JSONArray(urlsJson), n = new JSONArray(namesJson);
                String[] us = new String[u.length()], ns = new String[u.length()];
                for (int k = 0; k < us.length; k++) { us[k] = u.getString(k); ns[k] = n.optString(k, ""); }
                startActivity(PlayerActivity.big(HomeActivity.this, new Intent().putExtra("urls", us).putExtra("names", ns).putExtra("i", index)));
            } catch (Exception ignored) { }
        }

        /** 🎞️ episodes and films in the media player (VodActivity), not the channels' player: [{url,name,st}] */
        @JavascriptInterface
        public void vod(String itemsJson, int index) { try { startActivity(VodActivity.of(HomeActivity.this, itemsJson, index)); } catch (Exception e) { Crash.note(HomeActivity.this, "vod: " + e); } }

        /** 🦊 Shahid's free episodes where this TV's own browser is too old for Shahid: DriveCast's Shahid player (branch site-player), when installed */
        @JavascriptInterface
        public boolean siteOn() { try { getPackageManager().getPackageInfo("app.drivecast.site", 0); return true; } catch (Exception e) { return false; } }
        /** 🏛️ its version here (0: none): from 3 on it opens channels and matches too, not only Shahid's episodes */
        @JavascriptInterface
        public int siteVer() { try { android.content.pm.PackageInfo p = getPackageManager().getPackageInfo("app.drivecast.site", 0); return (int) (android.os.Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode); } catch (Exception e) { return 0; } }
        /** channels and matches on their broadcasters' own sites; back = 1: when the site does not play it says so, and the page plays his own source (siteTold) */
        @JavascriptInterface
        public void siteOpen(String itemsJson, int index, int back) {
            runOnUiThread(() -> { try { PlayerActivity.giveOwn(); startActivity(new Intent().setClassName("app.drivecast.site", "app.drivecast.site.Main").putExtra("from", getPackageName()).putExtra("eps", itemsJson).putExtra("i", index).putExtra("fb", back)); } catch (Exception e) { Crash.note(HomeActivity.this, "site: " + e); run("window.toast && toast('⛔ مشغّل المواقع ما انفتح')"); } });
        }
        /** what the sites said of his accounts, and the matches they listed, whether the page was there to hear it or not */
        @JavascriptInterface
        public String siteAcc() { return Access.set(HomeActivity.this).getString("siteacc", "{}"); }
        @JavascriptInterface
        public void siteKeep(String k, String code) { HomeActivity.siteAcc(HomeActivity.this, k, code); }
        @JavascriptInterface
        public String siteLists() { return Access.set(HomeActivity.this).getString("sitelists", "{}"); }
        /** the site player from its own release on GitHub, put on this TV as the app's own updates are (siteGot hears how it goes) */
        @JavascriptInterface
        public void siteGet() { new Thread(() -> Update.site(getApplicationContext(), (st, pct) -> { String[] w = st.split("\\|", 2); HomeActivity h = alive; if (h != null) h.run("window.siteGot && siteGot(" + JSONObject.quote(w[0]) + "," + pct + "," + JSONObject.quote(w.length > 1 ? w[1] : "") + ")"); }), "site-get").start(); }
        @JavascriptInterface
        public void sitePlay(String itemsJson, int index) {
            runOnUiThread(() -> { try { PlayerActivity.giveOwn(); startActivity(new Intent().setClassName("app.drivecast.site", "app.drivecast.site.Main").putExtra("from", getPackageName()).putExtra("eps", itemsJson).putExtra("i", index)); } catch (Exception e) { Crash.note(HomeActivity.this, "site: " + e); run("window.toast && toast('⛔ مشغّل شاهد ما انفتح')"); } });
        }

        /** IPTV with each channel's logo and group too (the player's info bar): [{url,name,logo,group}] */
        @JavascriptInterface
        public void watchFull(String channelsJson, int index) {
            try { startActivity(playerIntent(HomeActivity.this, new JSONArray(channelsJson), index)); } catch (Exception ignored) { }
        }
        private void watchFullOld(String channelsJson, int index) {
            try {
                JSONArray a = new JSONArray(channelsJson);
                int n = a.length(); String[] us = new String[n], ns = new String[n], ls = new String[n], gs = new String[n], cs = new String[n], ps = new String[n];
                for (int k = 0; k < n; k++) { JSONObject c = a.getJSONObject(k); us[k] = c.optString("url"); ns[k] = c.optString("name"); ls[k] = c.optString("logo"); gs[k] = c.optString("group"); ps[k] = c.optString("pl"); cs[k] = c.optString("cc");
                    if (!c.optString("ua").isEmpty() || !c.optString("ref").isEmpty() || !c.optString("org").isEmpty()) Iptv.HDR.put(us[k], new String[]{c.optString("ua"), c.optString("ref"), c.optString("org")}); }
                PlayerActivity.EPG = new HashMap<>();
                for (int k = 0; k < n; k++) { JSONArray e = a.getJSONObject(k).optJSONArray("epg"); if (e != null && e.length() > 0) PlayerActivity.EPG.put(us[k], e); }
                PlayerActivity.ALTS = new HashMap<>();
                for (int k = 0; k < n; k++) { JSONArray al = a.getJSONObject(k).optJSONArray("alts"); if (al == null || al.length() == 0) continue; String[] x = new String[al.length()]; for (int q = 0; q < x.length; q++) x[q] = al.optString(q); PlayerActivity.ALTS.put(us[k], x); }
                startActivity(PlayerActivity.big(HomeActivity.this, new Intent().putExtra("urls", us).putExtra("names", ns).putExtra("logos", ls).putExtra("groups", gs).putExtra("pls", ps).putExtra("ccs", cs).putExtra("i", index)));
            } catch (Exception ignored) { }
        }

        /** a text from the internet without the page's CORS limits (IPTV lists, DriveCast's data); answers cb(text|null) */
        @JavascriptInterface public String board() { return readBoard(HomeActivity.this); }
        @JavascriptInterface public void saveBoard(String json) {
            if (json == null || !json.startsWith("{")) return;
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "board.json"))) { o.write(json.getBytes("UTF-8")); } catch (Exception ignored) { }
            Remote.event("board");
        }

        /** the line the user wrote for the photo view (phone page → «اكتب») */
        @JavascriptInterface
        public String phrase() { return getSharedPreferences("ui", MODE_PRIVATE).getString("phrase", ""); }

        /** the font the user sent from the phone page, as a data URL (empty when none) */
        @JavascriptInterface
        public String font() { return fontFile("font."); }
        /** the titles' font the user sent (Thmanyah Serif Display…), as a data URL (empty when none) */
        @JavascriptInterface
        public String titleFont() { return fontFile("tfont."); }
        private String fontFile(String pre) {
            for (String e : new String[]{"ttf", "otf", "woff2", "woff"}) {
                java.io.File f = new java.io.File(getFilesDir(), pre + e);
                if (!f.exists()) continue;
                try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                    byte[] b = new byte[(int) f.length()]; int got = 0, r;
                    while (got < b.length && (r = in.read(b, got, b.length - got)) > 0) got += r;
                    String mime = e.equals("otf") ? "font/otf" : e.equals("woff2") ? "font/woff2" : e.equals("woff") ? "font/woff" : "font/ttf";
                    return "data:" + mime + ";base64," + android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP);
                } catch (Exception ignored) { }
            }
            return "";
        }

        /** 📡 the channels' own headers from their lists: {"url": ["ua", "referer", "origin"]} */
        @JavascriptInterface
        public void iptvHeaders(String json) { Iptv.put(json); }

        /** 🧹 one press: background apps stopped, every app's cache trimmed, lighter animations (clean.sh through the app's adb), cb(text) */
        @JavascriptInterface
        public void clean(String cb) {
            new Thread(() -> {
                String r;
                try (java.io.InputStream in = getAssets().open("clean.sh")) {
                    java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n);
                    r = SelfAdb.shell(HomeActivity.this, o.toString("UTF-8"), 0, 120_000);
                } catch (Exception e) { r = "ERR " + e.getMessage(); }
                final String js = cb + "(" + JSONObject.quote(r == null ? "" : r) + ")";
                runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
            }, "clean").start();
        }

        @JavascriptInterface
        public void fetch(String url, String cb) {
            new Thread(() -> {
                String text = download(url);
                final String js = cb + "(" + (text == null ? "null" : JSONObject.quote(text)) + ")";
                runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
            }, "fetch").start();
        }

        /** 📚 the whole M3U list kept on the device (M3uStore), read from its server when nothing is kept or it was marked due (m3uStale): cb(its groups, a line each) — `file` is the list's own address when `url` is a page of lists */
        @JavascriptInterface public void m3uBuild(String url, String file, String cb) {
            new Thread(() -> {
                java.io.File d = M3uStore.dir(getCacheDir(), url); String err = m3uPull(d, file);
                String g = M3uStore.groups(d);   // (a failed read: the groups kept from before)
                final String js = cb + "(" + JSONObject.quote(g) + "," + JSONObject.quote(err) + ")";
                runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
            }, "m3u-store").start();
        }
        /** 🔄 the list is to be asked of its server at the next m3uBuild; what is kept stays until a whole new one has come */
        @JavascriptInterface public void m3uStale(String url) { M3uStore.stale(M3uStore.dir(getCacheDir(), url)); }
        /** what is kept of a list, as one number ("" = nothing) */
        @JavascriptInterface public String m3uSig(String url) { long s = M3uStore.sig(M3uStore.dir(getCacheDir(), url)); return s == 0 ? "" : String.valueOf(s); }
        /** 🔎 channels by name in every group of a kept list, off the page's thread: cb(M3U text) */
        @JavascriptInterface public void m3uFind(String url, String re, int max, String cb) {
            new Thread(() -> { final String js = cb + "(" + JSONObject.quote(M3uStore.find(M3uStore.dir(getCacheDir(), url), re, max)) + ")"; runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); }); }, "m3u-find").start();
        }
        /** one group of a kept list as M3U text ("" = every group) */
        @JavascriptInterface public String m3uGroup(String url, String name) { return M3uStore.group(M3uStore.dir(getCacheDir(), url), name == null || name.isEmpty() ? null : name); }
        /** every group of every list for the player's «المجموعات» and «القوائم»: [[name, count, [[list, count]…]]…]; its channels are asked for when it is opened (grpGive) */
        @JavascriptInterface public void grpIndex(String json) {
            PlayerActivity.gxSet(HomeActivity.this, json);
        }
        /** 📂 a list's card on the home: the next player opens its panel on that list's groups */
        @JavascriptInterface public void plNext(String name) { PlayerActivity.plNext = name; PlayerActivity.listNext = true; }

        /** ⭐ the favourite channels, shared with DriveCast: saved in its IPTV favourites (that one cloud list only), cb(true|false) */
        @JavascriptInterface
        public void saveFavs(String json, String cb) {
            new Thread(() -> {
                boolean ok = false;
                try {
                    new JSONObject(json);
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://studio.c-p.workers.dev/bin/69a87b8bd0ea881f40eeec0c?from=dctv-" + Remote.id(HomeActivity.this)).openConnection();
                    c.setRequestMethod("PUT"); c.setDoOutput(true); c.setConnectTimeout(10000); c.setReadTimeout(15000);
                    c.setRequestProperty("Content-Type", "application/json");
                    try (java.io.OutputStream o = c.getOutputStream()) { o.write(json.getBytes("UTF-8")); }
                    ok = c.getResponseCode() == 200; c.disconnect();
                } catch (Exception ignored) { }
                final String js = cb + "(" + ok + ")";
                runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
            }, "favs").start();
        }

        /** the daily channel scan: starts it when the last one is over a day old (or force), true if it started */
        /** 🔗 a match's links looked at once as it starts (page: kickCheck): cb({url: 1|0}); not kept with the daily scan */
        /** 🔎 an account's own page with the server's exact answer (Iptv.ask) */
        @JavascriptInterface public void ask(String api, String cb) { new Thread(() -> { String r = Iptv.ask(api); runOnUiThread(() -> { if (web != null) web.evaluateJavascript("window." + cb + "&&" + cb + "(" + JSONObject.quote(r) + ")", null); }); }, "acct-ask").start(); }
        /** ▶️ «جرّبها كلها»: every open channel for real, a few seconds each */
        @JavascriptInterface public boolean playTest(String json) { return PlayTest.start(json); }
        @JavascriptInterface public String playState() { return PlayTest.state(); }
        @JavascriptInterface public void kick(String urlsJson, String cb) { Scan.kick(urlsJson, r -> runOnUiThread(() -> { if (web != null) web.evaluateJavascript("window." + cb + "&&" + cb + "(" + r + ")", null); })); }
        @JavascriptInterface
        public boolean scanStart(String urlsJson, boolean force) { return Scan.start(HomeActivity.this, urlsJson, force); }

        /** the scan waits while the arrows are in use (ms from now) */
        @JavascriptInterface
        public void scanHold(int ms) { Scan.holdUntil = System.currentTimeMillis() + Math.max(0, Math.min(ms, 60000)); }

        /** {t, running, done, total, r: {url: 1|0}} */
        @JavascriptInterface
        public String scanState() { return Scan.state(HomeActivity.this); }

        /** every setting of the TV's settings panel, as JSON (the adhan, the player and the mouse read them too) */
        @JavascriptInterface
        public String prefs() { return new JSONObject(Access.set(HomeActivity.this).getAll()).toString(); }

        @JavascriptInterface
        public void setPref(String k, String v) {
            if (k == null || !k.matches("[a-z0-9-]{1,20}") || k.startsWith("webpin") || k.equals("webid")) return;
            Access.set(HomeActivity.this).edit().putString(k, v == null ? "" : v).apply();
            if ("force".equals(k)) Access.keep(HomeActivity.this);
            if ("web".equals(k)) { if ("off".equals(v)) Remote.stop(); else Remote.start(HomeActivity.this); }
            Remote.event("prefs");
        }

        /** the web version: {pin, online, url} for the settings */
        @JavascriptInterface
        public String webInfo() {
            try {
                return new JSONObject().put("pin", Remote.pin(HomeActivity.this)).put("online", Remote.online()).put("id", Remote.id(HomeActivity.this))
                        .put("url", "https://mazendevloper.github.io/drivecast-tv/").toString();
            } catch (Exception e) { return "{}"; }
        }

        /** the last problem the app met (Crash.java), for the settings */
        @JavascriptInterface
        public void jsError(String m) { if (m != null && !m.isEmpty()) Crash.note(HomeActivity.this, "page: " + m.substring(0, Math.min(400, m.length()))); }
        @JavascriptInterface
        public String lastProblem() { String c = Crash.read(HomeActivity.this); int n = c.indexOf('\n'); return n < 0 ? c : c.substring(0, Math.min(n, 220)); }

        @JavascriptInterface
        public String webNewPin() { return Remote.newPin(HomeActivity.this); }

        /** the mouse: {on: switched on in Android, live: connected now, force: the adb grant is there} */
        @JavascriptInterface
        public String mouse() {
            return "{\"on\":" + Access.enabled(HomeActivity.this) + ",\"live\":" + (MouseService.on != null) + ",\"force\":" + Access.canForce(HomeActivity.this) + "}";
        }

        @JavascriptInterface
        public boolean mouseOn() {
            boolean ok = Access.force(HomeActivity.this);
            if (!ok) runOnUiThread(() -> Access.openSettings(HomeActivity.this));
            return ok;
        }

        @JavascriptInterface
        public void accessSettings() { runOnUiThread(() -> Access.openSettings(HomeActivity.this)); }

        /** «جرّب» in the settings: the adhan or the iqamah now */
        @JavascriptInterface
        public void tryAdhan(String what) {
            Context app = getApplicationContext();
            if ("stop".equals(what)) { runOnUiThread(Adhan::stop); return; }
            new Thread(() -> { Adhan.sounds(app); runOnUiThread(() -> Adhan.fire(app, 3, true, "iqama".equals(what))); }, "adhan-try").start();
        }

        /** 🔢 a channel's own 3-digit shortcut: {name, url} or "" */
        /** 🔢 every channel's own number: {code: {name, url}} (033 lists them in that order) */
        @JavascriptInterface public String chNums() { return Access.set(HomeActivity.this).getString("chnum", "{}"); }
        @JavascriptInterface
        public String chNum(String code) { org.json.JSONObject j = PlayerActivity.chNumGet(HomeActivity.this, code); return j == null ? "" : j.toString(); }
        /** ⬆️ 999: the newest build installed with nothing to press (the TV's own debugging shell, like the remote's «تحديث تلقائي») */
        @JavascriptInterface
        /** 📂 the player that opens next shows its side list, on the first channel */
        public void listNext() { PlayerActivity.listNext = true; }
        @JavascriptInterface
        /** explicit = the person pressed «تحديث» (Android's installer may follow); else the quiet one for the remote's 999 */
        public void updAuto(boolean explicit) { Update.auto(getApplicationContext(), !explicit); }
        @JavascriptInterface
        public String updStatus() { return Update.status(getApplicationContext()); }

        /** ⬆️ is there a newer build on GitHub? cb(json {have, latest, newer, url}) */
        @JavascriptInterface
        public void updCheck(String cb) {
            new Thread(() -> { String j = Update.check(HomeActivity.this); runOnUiThread(() -> { if (web != null) web.evaluateJavascript(cb + "(" + j + ")", null); }); }, "upd").start();
        }
        /** ⬆️ download it and hand it to Android's installer; cb('down', pct) … cb('install', 100) / cb('allow') / cb('error') */
        @JavascriptInterface
        public void updGo(String url, String cb) {
            if (url == null || !url.startsWith("https://github.com/mazenDevloper/drivecast-tv/releases/")) return;   // only our own releases
            new Thread(() -> Update.install(HomeActivity.this, url, (st, pct) -> runOnUiThread(() -> { if (web != null) web.evaluateJavascript(cb + "('" + st + "'," + pct + ")", null); })), "upd").start();
        }
        @JavascriptInterface
        public String updFail() { String f = getSharedPreferences("upd", MODE_PRIVATE).getString("fail", ""); getSharedPreferences("upd", MODE_PRIVATE).edit().remove("fail").apply(); return f; }
        /** an app's page in the TV's store (Google Play), else on the web */
        @JavascriptInterface
        public void setMatches(String j) { PlayerActivity.MATCHES = j == null ? "[]" : j; if (PlayerActivity.siteOn()) try { JSONArray a = new JSONArray(PlayerActivity.MATCHES), o = new JSONArray(); for (int k = 0; k < a.length(); k++) { JSONObject m = a.getJSONObject(k); o.put(new JSONObject().put("k", m.optString("k")).put("t", m.optString("t")).put("sc", m.optString("sc"))); } PlayerActivity.siteTell(new Intent().putExtra("matches", o.toString())); } catch (org.json.JSONException ignored) { } }

        @JavascriptInterface
        public void setTicker(String t) {
            // the page sends the live list as JSON (logos and all): the corner's bar gets it as is, the player's ticker gets its plain text
            String plain = t == null ? "" : t;
            if (plain.startsWith("[")) try {
                org.json.JSONArray a = new org.json.JSONArray(plain); StringBuilder sb = new StringBuilder();
                for (int k = 0; k < a.length(); k++) { org.json.JSONObject x = a.optJSONObject(k); if (x == null) continue; if (sb.length() > 0) sb.append("     ⚽     ");
                    sb.append(x.optString("h")).append(' ').append(x.optString("s")).append(' ').append(x.optString("a")); if (!x.optString("t").isEmpty()) sb.append(' ').append(x.optString("t")); }
                plain = sb.toString();
            } catch (Exception ignored) { }
            PlayerActivity.TICKER = plain.length() > 600 ? plain.substring(0, 600) : plain;
            ScoreBar.set(getApplicationContext(), t == null ? "" : t);
        }

        /** ⚽ the live scores of the 🔔 matches for the player's bottom-left corner: a JSON array of lines */
        @JavascriptInterface
        public void playerScores(String j) { runOnUiThread(() -> PlayerActivity.scores(j)); }
        @JavascriptInterface
        public void playerScoresClear() { runOnUiThread(PlayerActivity::clearScores); }
        /** 🖼 the home is drawn: the cover (the last picture of the home) fades */
        @JavascriptInterface public void ready() { runOnUiThread(HomeActivity.this::coverOff); }

        /** ⏺ «تسجيلاتي»: the list, a guide programme to record ({t,ch,logo,url,s,e}), one deleted, the live 🔔 matches' carriers
         *  (their goals cut into clips), a goal */
        @JavascriptInterface public String recList() { return Recorder.list(HomeActivity.this); }
        @JavascriptInterface public void recDel(String id) { Recorder.del(HomeActivity.this, id); }
        @JavascriptInterface public String recUrl(String id) { return Recorder.playUrl(HomeActivity.this, id); }

        /** ⏪ «شاهد الهدف»: the channel that opens next (or the one playing) winds back ~75 s, to the goal */
        @JavascriptInterface
        public void replayNext() { PlayerActivity.replayAt = System.currentTimeMillis(); runOnUiThread(PlayerActivity::replaySoon); }

        /** ⚽ a goal over a playing channel: the card with «حوّل للقناة» (OK), gone after 6 s; false when no channel plays */
        @JavascriptInterface
        public boolean playerGoal(String t, String logo, String photo) {
            if (PlayerActivity.live == null) return PlayerActivity.siteGoal(t, logo, photo, "", "", "", "");
            runOnUiThread(() -> PlayerActivity.goal(t, logo, photo)); return true;
        }
        @JavascriptInterface
        public boolean playerGoal(String t, String logo, String photo, String sc, String logo2, String sub, String side) {
            if (PlayerActivity.live == null) return PlayerActivity.siteGoal(t, logo, photo, sc, logo2, sub, side);
            runOnUiThread(() -> PlayerActivity.goal(t, logo, photo, sc, logo2, sub, side)); return true;
        }

        /** the launcher's alert over a playing channel: true when a channel is playing (the alert went there) */
        @JavascriptInterface
        public boolean playerAlert(String t) {
            if (PlayerActivity.live == null) return PlayerActivity.siteTell(new Intent().putExtra("offer", t));
            runOnUiThread(() -> PlayerActivity.offer(t)); return true;
        }

        @JavascriptInterface
        public String watchStats() { return PlayerActivity.stats(HomeActivity.this); }

        /** an app's page in the TV's store, by a search */
        @JavascriptInterface
        public void storeFind(String q) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?c=apps&q=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception e) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?c=apps&q=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { } }
        }

        /** an app's page in the store */
        @JavascriptInterface
        public void store(String pkg) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception e) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { } }
        }

        /** the settings' time simulation: the adhan / iqamah of that prayer (its own sound: the fajr adhan for fajr) */
        @JavascriptInterface
        public void tryAdhanFor(String what, int prayer) {
            Context app = getApplicationContext();
            int p = Math.max(0, Math.min(4, prayer));
            new Thread(() -> { Adhan.sounds(app); runOnUiThread(() -> Adhan.fire(app, p, true, "iqama".equals(what))); }, "adhan-sim").start();
        }

        /** OK held on a channel: the stream in another player on the TV (VLC, MX…), YouTube links in YouTube */
        @JavascriptInterface
        public void external(String url) {
            runOnUiThread(() -> {
                try {
                    if (url.contains("youtu")) { link(url); return; }
                    Intent v = new Intent(Intent.ACTION_VIEW).setDataAndType(android.net.Uri.parse(url), "video/*");
                    startActivity(Intent.createChooser(v, "شغّل القناة في…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) { android.widget.Toast.makeText(HomeActivity.this, "ما فيه مشغّل ثاني على التلفزيون", android.widget.Toast.LENGTH_LONG).show(); }
            });
        }

        @JavascriptInterface
        public boolean canOverlay() { return Settings.canDrawOverlays(HomeActivity.this); }

        @JavascriptInterface
        public void settings() {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
        }
    }

    static String png(Drawable d, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 90, o);
        return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
    }
}
