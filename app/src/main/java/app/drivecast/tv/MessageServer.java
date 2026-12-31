package app.drivecast.tv;

// Adapted from noor-tv (MIT, majedphotos): the phone page that writes or draws on the TV.

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * A tiny web page on port 8080: open http://<tv-ip>:8080 on a phone on the same Wi-Fi, then write a message
 * (shown in the middle of the TV for 20 seconds) or draw with a finger (drawn on the TV live, gone 15 seconds
 * after the last line). Only reachable from the home network.
 */
public class MessageServer extends Service {
    static final int PORT = 8080;
    static final int MAX = 200;
    static final long DRAW_IDLE = 15_000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private ServerSocket server; private volatile Thread srv;
    private View shown;
    private DrawLayer drawing;
    private final Runnable hideDrawing = this::hideDrawing;

    static void start(Context c) {
        try {
            c.startForegroundService(new Intent(c, MessageServer.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        lanReport();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("msg", "رسائل الجوال", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "msg")
                .setContentTitle("رسائل الجوال")
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .build();
        startForeground(1, n);
        srv = new Thread(this::serve, "msg-server"); srv.start();
        Access.watch(this);   // the mouse stays on, even when the TV switches it off
        Remote.start(this);   // the web version: DriveCast TV from anywhere, through DriveCast's hub
        Recorder.init(this);   // ⏺ nothing is recorded any more; what was kept is tidied away when its time ends
        MadarRelay.start(this);   // 📡 Madar's always-on link, kept here (boxes that never let Madar run it)
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        // 🩺 the watchdog: every start() (each time the home screen shows) brings the server back if its thread died —
        // it once stayed down with the service still alive, so the phone remote and the web version's pairing failed
        if (srv == null || !srv.isAlive()) { srv = new Thread(this::serve, "msg-server"); srv.start(); }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    static volatile boolean serving;
    /** each phone request on its own thread (a slow one — the reciters, a big board — no longer holds up the remote's keys),
     *  and the port bound again if it's lost (the Wi-Fi reconnecting, the server socket closed by the system) */
    private final java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(6);
    private void serve() {
        while (true) {
            try {
                server = new ServerSocket();
                server.setReuseAddress(true);
                server.bind(new java.net.InetSocketAddress(PORT));
                serving = true;
                while (!server.isClosed()) {
                    final Socket s = server.accept();
                    pool.execute(() -> {
                        try (Socket c = s) { c.setSoTimeout(15000); c.setTcpNoDelay(true); handle(c); } catch (Exception ignored) {}
                    });
                }
            } catch (Throwable e) {   // any failure (an Error too) → close and bind again, the thread never ends
                serving = false;
                Crash.note(this, "phone server: " + e);
                try { if (server != null) server.close(); } catch (Exception ignored) {}
                try { Thread.sleep(3000); } catch (InterruptedException ie) { return; }
            }
        }
    }

    private void handle(Socket s) throws Exception {
        InputStream in = s.getInputStream();
        String head = readHead(in);
        String first = head.split("\r\n", 2)[0];
        if (!first.startsWith("POST ")) {
            if (first.startsWith("GET /reciters")) reply(s.getOutputStream(), "application/json", reciters());
            else if (first.startsWith("GET /board")) reply(s.getOutputStream(), "application/json", HomeActivity.readBoard(this));
            else if (first.startsWith("GET /goaltest")) { String r = pageAsk("window.goalTest ? window.goalTest(" + (first.contains("photo=1") ? "1" : "0") + ") : 'no'", 4); reply(s.getOutputStream(), "application/json", "{\"ok\":" + (r != null && r.contains("ok")) + "}"); }   // 🧪 test mode: the goal card as a real goal draws it, over the channel playing
            else if (first.startsWith("GET /perf")) { String r = pageAsk("JSON.stringify({keys: window.__perf || [], fxoff: document.body.classList.contains('fx-off')})", 4); reply(s.getOutputStream(), "application/json", r == null ? "{}" : r); }   // ⚡ the arrow-key→frame times the page measured
            else if (first.startsWith("GET /pmode")) reply(s.getOutputStream(), "text/plain", PlayerActivity.pictureGet(this));
            else if (first.startsWith("GET /phrase")) reply(s.getOutputStream(), "text/plain", getSharedPreferences("ui", MODE_PRIVATE).getString("phrase", ""));
            else if (first.startsWith("GET /cloudkey")) reply(s.getOutputStream(), "application/json", "{\"tv\":\"" + Remote.id(this) + "\",\"key\":\"" + Remote.key(this) + "\"}");   // for the phone page's upload of an M3U file to the hub
            else if (first.startsWith("GET /matches")) { String r = pageAsk("window.remoteMatches ? remoteMatches() : '{}'", 6); if (r == null) r = RC_CACHE.get("matches"); if (r == null) r = HomeActivity.alive == null ? "{\"m\":[],\"off\":true}" : "{\"busy\":1}"; else if (r.length() > 20) RC_CACHE.put("matches", r); reply(s.getOutputStream(), "application/json", r); }
            else if (first.startsWith("GET /accts")) { String r = pageAsk("window.remoteAccts ? remoteAccts() : '{}'", 5); if (r == null) r = RC_CACHE.get("accts"); else if (r.length() > 10) RC_CACHE.put("accts", r); reply(s.getOutputStream(), "application/json", r == null ? "{}" : r); }   // 🔑 «حساباتي»: which services are linked (never who with)
            else if (first.startsWith("GET /sitehand")) reply(s.getOutputStream(), "application/json", System.currentTimeMillis() - HomeActivity.siteHandAt < 30 * 60_000L ? HomeActivity.siteHand : "{}");   // 🔑 is it the viewer's turn on a site's page (signing in)?
            else if (first.startsWith("GET /update")) reply(s.getOutputStream(), "application/json", Update.status(this));
            else if (first.startsWith("GET /adbsetup")) reply(s.getOutputStream(), "text/plain", SelfAdb.last);
            else if (first.startsWith("GET /regrant")) reply(s.getOutputStream(), "text/plain", Reminder.grantLast);   // 🔑 the last re-grant's report
            else if (first.startsWith("POST /regrant")) { Reminder.regrant(getApplicationContext(), true); reply(s.getOutputStream(), "text/plain", "ok"); }
            else if (first.startsWith("GET /status")) reply(s.getOutputStream(), "application/json", "{\"mouse\":" + (MouseService.on != null) + ",\"enabled\":" + Access.enabled(this) + ",\"force\":" + Access.canForce(this) + ",\"home\":" + (HomeActivity.front != null) + ",\"ip\":\"" + HomeActivity.lanIp() + "\",\"name\":" + org.json.JSONObject.quote(tvName()) + ",\"id\":\"" + Remote.id(this) + "\",\"wv\":\"" + wv() + "\",\"os\":" + android.os.Build.VERSION.SDK_INT + ",\"lite\":" + getPackageName().endsWith(".lite") + "}");
            else if (first.startsWith("GET /find")) reply(s.getOutputStream(), "application/json", find());   // 📺 the DriveCast TVs on the home network, for the phone's screens bar
            else if (first.startsWith("GET /apps")) reply(s.getOutputStream(), "application/json", appsJson());   // the phone's apps tab
            else if (first.startsWith("GET /pair")) pair(s.getOutputStream(), first);   // the web version pairs by the TV's address (home Wi-Fi)
            else if (first.startsWith("GET /web")) reply(s.getOutputStream(), "application/json", "{\"pin\":\"" + Remote.pin(this) + "\",\"id\":\"" + Remote.id(this) + "\",\"online\":" + Remote.online() + "}");   // on the home Wi-Fi only
            else if (first.startsWith("GET /adhan-log")) { android.content.SharedPreferences ap = getSharedPreferences("pset", MODE_PRIVATE); reply(s.getOutputStream(), "text/plain", "next " + ap.getString("next", "-") + "\n" + ap.getString("log", "")); }   // the adhan's last events (the test)
            // 📡 the TV's screen: /screen (the viewer: picture + taps + keys) and /screen.jpg (one picture) — with the TV's PIN
            else if (first.startsWith("GET /screen")) {
                if (!first.contains("pin=" + Remote.pin(this))) { reply(s.getOutputStream(), "text/plain", "PIN?"); return; }
                if (first.startsWith("GET /screen.h264")) {   // 🎞️ the video (2 viewers at most: each holds one of the server's 6 threads)
                    if (Cast.VIEW.size() >= 2) { s.getOutputStream().write("HTTP/1.1 503 Busy\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII)); return; }
                    try { s.setSendBufferSize(512 * 1024); } catch (Exception ignored) { }
                    Cast.stream(getApplicationContext(), s.getOutputStream());
                }
                else if (first.startsWith("GET /screen.pcm")) Cast.audio(getApplicationContext(), s.getOutputStream());   // 🔊 its sound, for another TV showing it
                else if (first.startsWith("GET /screen.jpg")) { byte[] j = Cast.frame(getApplicationContext()); replyBytes(s.getOutputStream(), j == null ? "text/plain" : "image/jpeg", j == null ? "wait".getBytes(StandardCharsets.UTF_8) : j); }
                else { Cast.frame(getApplicationContext()); try (InputStream a = getAssets().open("screen.html")) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b2 = new byte[8192]; int n; while ((n = a.read(b2)) > 0) o.write(b2, 0, n); reply(s.getOutputStream(), "text/html", o.toString("UTF-8")); } }
            }
            else if (first.startsWith("GET /recs")) reply(s.getOutputStream(), "application/json", Recorder.list(this));   // ⏺ «تسجيلاتي»
            else if (first.startsWith("GET /rec/")) {   // ⏺ a recording's playlist / segments, for the phone's player
                String p = first.split(" ")[1].substring(5); int q = p.indexOf('?'); if (q >= 0) p = p.substring(0, q); String[] a = p.split("/");
                java.io.File f = a.length == 2 ? Recorder.file(this, a[0], a[1]) : null;
                if (f == null) reply(s.getOutputStream(), "text/plain", "gone"); else replyFile(s.getOutputStream(), f);
            }
            else if (first.startsWith("GET /goalnow")) reply(s.getOutputStream(), "application/json", pageCall("window.remoteGoalNow ? remoteGoalNow() : '{\"g\":[]}'", true));   // ⚽ the last goals (🔔 matches)
            else if (first.startsWith("GET /goals")) reply(s.getOutputStream(), "application/json", pageCall("window.remoteGoals ? remoteGoals() : '{\"g\":[]}'", true));   // 🎬 the web remote's goals
            else if (first.startsWith("GET /madar")) reply(s.getOutputStream(), "text/plain", Access.set(this).getString("madarRelay", ""));   // the relay's code (sys-…)
            else if (first.startsWith("GET /now")) { org.json.JSONObject o = PlayerActivity.probe(); if (o == null) o = VodActivity.probe(); reply(s.getOutputStream(), "application/json", o == null ? "{}" : o.toString()); }   // what plays and whether its picture moves (an account's address never in it)
            else if (first.startsWith("GET /sitelog")) reply(s.getOutputStream(), "text/plain", Update.siteReport(this));
            else if (first.startsWith("GET /playtest.jpg")) { byte[] j = PlayTest.sheet(); replyBytes(s.getOutputStream(), j == null ? "text/plain" : "image/jpeg", j == null ? "none".getBytes(StandardCharsets.UTF_8) : j); }   // ▶️ the open channels' pictures from the last test
            else if (first.startsWith("GET /playtest")) reply(s.getOutputStream(), "application/json", PlayTest.state());
            else if (first.startsWith("GET /crash")) reply(s.getOutputStream(), "text/plain", Crash.read(this));   // the last problems (Crash.java)
            else reply(s.getOutputStream(), "text/html", page());
            return;
        }
        if (first.startsWith("POST /board")) {   // «لوحتي»: the whole board (notes, reminders, quotes, stickers, drawings) as JSON
            byte[] j = readBytes(in, head, 12 << 20);
            boolean ok = j.length > 1 && j[0] == '{';
            if (ok) {
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "board.json"))) { o.write(j); }
                main.post(() -> { HomeActivity h = HomeActivity.front; if (h != null) h.run("window.loadBoard && loadBoard()"); });
                Remote.event("board");
            }
            reply(s.getOutputStream(), "text/plain", ok ? "ok" : "bad");
            return;
        }
        if (first.startsWith("POST /font")) {   // the user's own font file (e.g. Thmanyah from its official page), kept on the TV only
            byte[] f = readBytes(in, head, 4 << 20);
            String ext = first.contains("ext=otf") ? "otf" : first.contains("ext=woff2") ? "woff2" : first.contains("ext=woff") ? "woff" : "ttf";
            boolean ok = f.length > 1000;
            String pre = first.contains("slot=title") ? "tfont." : "font.";   // the titles' font (e.g. Thmanyah Serif Display) or the text's
            if (ok) {
                for (String e : new String[]{"ttf", "otf", "woff", "woff2"}) new java.io.File(getFilesDir(), pre + e).delete();
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(getFilesDir(), pre + ext))) { o.write(f); }
                main.post(() -> { HomeActivity h = HomeActivity.front; if (h != null) h.run("window.loadFont && loadFont()"); });
            }
            reply(s.getOutputStream(), "text/plain", ok ? "ok" : "empty");
            return;
        }
        String body = readBody(in, head);
        if (first.startsWith("POST /send")) {
            String text = body.trim();
            if (text.length() > MAX) text = text.substring(0, MAX);
            if (!text.isEmpty()) {
                String t = text;
                main.post(() -> show(t));
            }
        } else if (first.startsWith("POST /draw")) {
            String segs = body;
            main.post(() -> draw(segs));
        } else if (first.startsWith("POST /mouse")) {
            String cmds = body;
            main.post(() -> { MouseService m = MouseService.on; if (m != null) for (String l : cmds.split("\n")) m.command(l); });
        } else if (first.startsWith("POST /quran")) {
            String[] q = body.trim().split("\\s+");
            String rec = q.length > 1 ? q[0] : "", n = q[q.length - 1];
            if (rec.matches("[a-z]{0,3}[0-9a-z.]{0,30}") && n.matches("\\d{1,3}")) main.post(() -> toHome("playRemote('" + rec + "'," + n + ")"));
        } else if (first.startsWith("POST /rc")) {   // the phone remote's questions (playlists, groups, channels, search, play, 🔔): answered by the home page
            String q = body.length() > 2000 ? body.substring(0, 2000) : body;
            // the page can be busy for seconds (its own heavy work): then the last good answer to the same question (lists never go blank), else «busy» and the phone asks again
            String r = pageAsk("window.remoteCall ? remoteCall(" + org.json.JSONObject.quote(q) + ") : '{}'", 6);
            if (r == null) { r = RC_CACHE.get(q); if (r == null) r = HomeActivity.alive == null ? "{\"busy\":1,\"off\":1}" : "{\"busy\":1}"; }   // off: the app is not open on the TV
            else if (q.contains("\"playlists\"") || q.contains("\"groups\"") || q.contains("\"channels\"") || q.contains("\"now\"") || q.contains("\"shorts\"")) { if (RC_CACHE.size() > 40) RC_CACHE.clear(); RC_CACHE.put(q, r); }
            reply(s.getOutputStream(), "application/json", r);
        } else if (first.startsWith("POST /recdel")) { Recorder.del(this, body.trim()); pageCall("window.recUi && recUi(1)", false); reply(s.getOutputStream(), "text/plain", "ok");
        } else if (first.startsWith("POST /recplay")) {   // ⏺ a recording on the TV (its media player)
            pageCall("window.recPlay && recPlay(" + org.json.JSONObject.quote(body.trim()) + ")", false); reply(s.getOutputStream(), "text/plain", "ok");
        } else if (first.startsWith("POST /goalreplay")) {   // ⏪ the phone: watch that goal on the TV (the carrier, wound back)
            pageCall("window.remoteGoalReplay && remoteGoalReplay(" + org.json.JSONObject.quote(body.trim()) + ")", false); reply(s.getOutputStream(), "text/plain", "ok");
        } else if (first.startsWith("POST /goalplay")) {   // 🎬 a goal / summary played on the TV
            pageCall("window.remoteGoalPlay && remoteGoalPlay(" + org.json.JSONObject.quote(body.trim()) + ")", false); reply(s.getOutputStream(), "text/plain", "ok");
        } else if (first.startsWith("POST /matchplay")) {   // «i k»: match i, its k-th channel, played on the TV
            String[] q = body.trim().split("\\s+");
            if (q.length == 2 && q[0].matches("\\d{1,3}") && q[1].matches("\\d{1,2}")) pageCall("window.remotePlayMatch && remotePlayMatch(" + q[0] + "," + q[1] + ")", false);
            reply(s.getOutputStream(), "text/plain", "ok");
        } else if (first.startsWith("POST /apkchunk")) {   // 📲 the phone's own download of the newest build, in parts: each part is saved; the last one installs it
            java.util.regex.Matcher q = java.util.regex.Pattern.compile("i=(\\d+)&n=(\\d+)").matcher(first);
            String res; try { res = q.find() ? Update.chunk(getApplicationContext(), Integer.parseInt(q.group(1)), Integer.parseInt(q.group(2)), body) : "bad"; } catch (Exception e) { res = "error " + e.getClass().getSimpleName(); }
            reply(s.getOutputStream(), "text/plain", res);
        } else if (first.startsWith("POST /update")) { Update.auto(getApplicationContext()); reply(s.getOutputStream(), "application/json", Update.status(this));
        } else if (first.startsWith("POST /adbsetup")) {   // ask the TV's debugging once («السماح» on the TV), in the background
            android.content.Context ctx = getApplicationContext(); SelfAdb.last = "wait";
            new Thread(() -> SelfAdb.ready(ctx, 90000), "adb-setup").start();
            reply(s.getOutputStream(), "text/plain", "ok");
        } else if (first.startsWith("POST /phrase")) {   // the line of the photo view, kept on the TV
            String t = body.trim(); if (t.length() > 120) t = t.substring(0, 120);
            getSharedPreferences("ui", MODE_PRIVATE).edit().putString("phrase", t).apply();
            main.post(() -> { HomeActivity h = HomeActivity.front; if (h != null) h.run("window.loadPhrase && loadPhrase()"); });
            Remote.event("phrase");
        } else if (first.startsWith("POST /ibada")) {   // the phone ticks one of the day's worship items
            String k = body.trim();
            if (k.matches("p[0-4]|am|pm|wird")) main.post(() -> { HomeActivity h = HomeActivity.front; if (h != null) h.run("window.onIbada && onIbada('" + k + "')"); });
        } else if (first.startsWith("POST /voice") || first.startsWith("POST /type")) {   // the phone: search & play / type into the TV's box
            String t = body.trim(); boolean type = first.startsWith("POST /type");
            if (!t.isEmpty() && t.length() <= 200) {
                String js = (type ? "window.typeText && typeText(" : "window.voiceQuery && voiceQuery(") + org.json.JSONObject.quote(t) + ")";
                main.post(() -> { HomeActivity h = HomeActivity.alive; if (h != null) h.run(js); });
            }
        } else if (first.startsWith("POST /m3uopen")) {   // the phone opens a channel list on the TV, to browse and filter (not kept)
            String u = body.trim();
            if (u.matches("https?://\\S{6,600}")) {
                String js = "window.onM3uOpen && onM3uOpen(" + org.json.JSONObject.quote(u) + ")";
                main.post(() -> { HomeActivity h = HomeActivity.front; if (h != null) h.run(js); });
            }
        } else if (first.startsWith("POST /m3u")) {   // the phone adds a channel list of the owner's (an M3U address) to the Channels tab
            String u = body.trim();
            if (u.matches("https?://\\S{6,600}")) {
                android.content.SharedPreferences st = Access.set(this); String old = st.getString("m3u", "");
                if (!java.util.Arrays.asList(old.split("\\s+")).contains(u)) st.edit().putString("m3u", (old + "\n" + u).trim()).apply();
                main.post(() -> { HomeActivity h = HomeActivity.alive; if (h != null) h.run("window.onM3u && onM3u()"); });
            }
        } else if (first.startsWith("POST /mouse-on")) {   // the phone's «شغّل الماوس»: on now if the adb grant is there
            main.post(() -> { if (!Access.force(this)) Access.openSettings(this); });
        } else if (first.startsWith("POST /adhan")) {   // try the Haram adhan / iqamah from the phone (body: adhan | iqama | stop)
            String w = body.trim();
            if (w.equals("stop")) main.post(Adhan::stop);
            else if (w.startsWith("alarm")) Adhan.test(this, 15, 25);   // the test: the real alarm, then the iqamah
            else new Thread(() -> { Adhan.sounds(this); main.post(() -> Adhan.fire(this, 3, true, w.equals("iqama"))); }, "adhan-try").start();
        } else if (first.startsWith("POST /open")) {   // the phone's apps tab: open one on the TV
            String pkg = body.trim();
            main.post(() -> openApp(pkg));
        } else if (first.startsWith("POST /screens")) {   // 📺 the phone remote's saved screens, for this TV's inputs list (InputActivity)
            String l = body.trim();
            if (l.startsWith("[") && l.length() < 4000) getSharedPreferences("ui", MODE_PRIVATE).edit().putString("screens", l).apply();
        } else if (first.startsWith("POST /input")) {   // 📺 show another TV here (its IP), the list (empty) or back to this TV («off»)
            String ip = body.trim();
            main.post(() -> { if (ip.equals("off")) { InputActivity a = InputActivity.live; if (a != null) a.finish(); } else InputActivity.open(this, ip); });
        } else if (first.startsWith("POST /pmode")) {   // ⚽ the picture mode, from the phone remote
            String pm = body.trim();
            main.post(() -> PlayerActivity.pictureSet(this, pm));
        } else if (first.startsWith("POST /acct")) {   // 🔑 «link tod» · «open tod» · «forget tod»: the TV opens that site's own sign-in page; what is typed there goes by /sitehand only
            String[] q = body.trim().split(" "); if (q.length == 2 && q[0].matches("link|open|forget|check") && q[1].matches("[a-z0-9]{1,20}")) pageCall("window.remoteAcct && remoteAcct('" + q[0] + "','" + q[1] + "')", false);
        } else if (first.startsWith("POST /sitehand")) {   // 📱 the phone as the pointer and the keyboard of that page: from the home's own network only (never through the hub: what is typed may be a password), handed on at once and kept nowhere
            if (!s.getInetAddress().isLoopbackAddress() && body.length() < 2000 && HomeActivity.siteHand.contains("\"on\":1")) sendBroadcast(new Intent("app.drivecast.SITE_DO").setPackage("app.drivecast.site").putExtra("do", body), "app.drivecast.SITE");
        } else if (first.startsWith("POST /key")) {
            String k = body.trim();
            main.post(() -> key(k));
        } else if (first.startsWith("POST /clear")) {
            main.post(this::hideDrawing);
        }
        reply(s.getOutputStream(), "text/plain", "ok");
    }

    private static volatile boolean lanOn;
    /** 🔗 tells DriveCast's server this TV's home-network address (name, id, 192.168.x.x) every 5 minutes, so the one link /tv/ finds it wherever its IP moved to;
     *  the server keeps it 2 days, filed under the home router's public address (only a phone on that same network can read it back) */
    private void lanReport() {
        if (lanOn) return; lanOn = true;
        final android.content.Context app = getApplicationContext();
        Thread t = new Thread(() -> { while (true) {
            try { String ip = HomeActivity.lanIp();
                if (ip.matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) {
                    byte[] body = new org.json.JSONObject().put("ip", ip).put("name", tvName()).put("id", Remote.id(app)).toString().getBytes("UTF-8");
                    // once over IPv4 (the home as the TVs without IPv6 report it), then as Android likes (IPv6 on some boxes: the TX) —
                    // the server ties the two, so a phone on either sees this TV
                    try { okhttp3.OkHttpClient v4 = new okhttp3.OkHttpClient.Builder().callTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                            .dns(h -> { java.util.List<java.net.InetAddress> all = okhttp3.Dns.SYSTEM.lookup(h), four = new java.util.ArrayList<>();
                                for (java.net.InetAddress x : all) if (x instanceof java.net.Inet4Address) four.add(x); return four.isEmpty() ? all : four; }).build();
                        v4.newCall(new okhttp3.Request.Builder().url("https://studio.c-p.workers.dev/lan").post(okhttp3.RequestBody.create(body, okhttp3.MediaType.get("application/json"))).build()).execute().close();
                    } catch (Exception ignored) { }
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://studio.c-p.workers.dev/lan").openConnection();
                    c.setRequestMethod("POST"); c.setDoOutput(true); c.setConnectTimeout(5000); c.setReadTimeout(5000); c.setRequestProperty("content-type", "application/json");
                    c.getOutputStream().write(body); c.getResponseCode(); c.disconnect();
                } } catch (Exception ignored) { }
            try { Thread.sleep(300000); } catch (InterruptedException e) { lanOn = false; return; } } }, "lan");
        t.setDaemon(true); t.start();
    }

    /** this TV's name: the one set in Android's settings (Device name), else its model (T6, MiTV-AFKR0…) */
    private String tvName() {
        String n = null;
        try { n = android.provider.Settings.Global.getString(getContentResolver(), "device_name"); } catch (Exception ignored) { }
        return n == null || n.trim().isEmpty() ? android.os.Build.MODEL : n.trim();
    }

    private static volatile String findLast; private static volatile long findAt;
    /**
     * 📺 every DriveCast TV that answers /status on port 8080: this TV's /24, the saved screens' /24s and the usual home routers' ranges
     * (a second router puts its TVs on another /24: T6 on 192.168.68.x, TX on 192.168.100.x), ~10 s, kept for a minute
     */
    private String find() {
        if (findLast != null && System.currentTimeMillis() - findAt < 60000) return findLast;
        java.util.Set<String> nets = new java.util.LinkedHashSet<>();
        String me = HomeActivity.lanIp(); if (me.contains(".")) nets.add(me.substring(0, me.lastIndexOf('.')));
        try { org.json.JSONArray l = new org.json.JSONArray(getSharedPreferences("ui", MODE_PRIVATE).getString("screens", "[]"));
            for (int k = 0; k < l.length(); k++) { String ip = l.optJSONObject(k) == null ? "" : l.optJSONObject(k).optString("ip"); if (ip.matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) nets.add(ip.substring(0, ip.lastIndexOf('.'))); } } catch (Exception ignored) { }
        // shortcut: beyond this TV's and the saved screens' ranges only the usual home routers' ones; a wider sweep if a TV ever hides elsewhere
        java.util.Collections.addAll(nets, "192.168.0", "192.168.1", "192.168.68", "192.168.100");
        java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newFixedThreadPool(64);
        java.util.List<String> found = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        for (String n : nets) for (int h = 1; h < 255; h++) { String ip = n + "." + h; ex.execute(() -> {
            java.net.HttpURLConnection c = null;
            try { c = (java.net.HttpURLConnection) new java.net.URL("http://" + ip + ":" + PORT + "/status").openConnection(); c.setConnectTimeout(600); c.setReadTimeout(2000);
                try (InputStream in = c.getInputStream()) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[2048]; int r; while ((r = in.read(b)) > 0 && o.size() < 4096) o.write(b, 0, r);
                    org.json.JSONObject j = new org.json.JSONObject(o.toString("UTF-8")); if (j.has("mouse")) { j.put("ip", ip); found.add(j.toString()); } }
            } catch (Exception ignored) { } finally { if (c != null) c.disconnect(); } }); }
        ex.shutdown();
        try { ex.awaitTermination(25, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        findLast = "[" + android.text.TextUtils.join(",", found) + "]"; findAt = System.currentTimeMillis();
        return findLast;
    }

    private static String readHead(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c, state = 0;
        while ((c = in.read()) != -1 && b.size() < 8192) {
            b.write(c);
            state = (c == '\r' && (state == 0 || state == 2)) || (c == '\n' && (state == 1 || state == 3)) ? state + 1 : 0;
            if (state == 4) break;
        }
        return b.toString("UTF-8");
    }

    private static byte[] readBytes(InputStream in, String head, int max) throws Exception {
        int len = 0;
        for (String line : head.split("\r\n")) if (line.toLowerCase().startsWith("content-length:")) len = Integer.parseInt(line.substring(15).trim());
        byte[] b = new byte[Math.min(len, max)];
        int got = 0;
        while (got < b.length) { int r = in.read(b, got, b.length - got); if (r < 0) break; got += r; }
        return got == b.length ? b : java.util.Arrays.copyOf(b, got);
    }

    /** the browser inside the TV (its age says which sites can open) */
    private static String wv() { try { android.content.pm.PackageInfo p = android.webkit.WebView.getCurrentWebViewPackage(); return p == null ? "" : p.packageName + " " + p.versionName; } catch (Throwable t) { return ""; } }
    private static String readBody(InputStream in, String head) throws Exception {
        int len = 0;
        for (String line : head.split("\r\n")) {
            if (line.toLowerCase().startsWith("content-length:")) len = Integer.parseInt(line.substring(15).trim());
        }
        byte[] body = new byte[Math.min(len, head.startsWith("POST /apkchunk") ? 1 << 20 : 65536)];   // a part of the phone's update file: up to 1 MB
        int got = 0;
        while (got < body.length) {
            int r = in.read(body, got, body.length - got);
            if (r < 0) break;
            got += r;
        }
        return new String(body, 0, got, StandardCharsets.UTF_8);
    }

    /**
     * The web version (mazendevloper.github.io/drivecast-tv) pairs by the TV's address: the browser, on the home Wi-Fi, opens
     * http://<tv-ip>:8080/pair?back=<the web page>, and the TV sends it straight back with its id and code in the address's
     * #fragment (never sent to any server). Only back to the web version's own pages.
     */
    private void pair(OutputStream out, String first) throws Exception {
        String back = "";
        int q = first.indexOf("back=");
        if (q > 0) back = java.net.URLDecoder.decode(first.substring(q + 5).split("[ &]")[0], "UTF-8");
        if (!back.startsWith("https://mazendevloper.github.io/drivecast-tv/")) back = "https://mazendevloper.github.io/drivecast-tv/";
        back = back.split("#")[0] + "#pair=" + Remote.id(this) + "." + Remote.pin(this);
        byte[] b = ("<meta http-equiv=refresh content=\"0;url=" + back + "\"><a href=\"" + back + "\">DriveCast TV</a>").getBytes(StandardCharsets.UTF_8);
        out.write(("HTTP/1.1 302 Found\r\nLocation: " + back + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length
                + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(b);
        out.flush();
    }

    /** a recording's file, streamed (HLS: the playlist, then each 6-second piece) */
    private static void replyFile(OutputStream out, java.io.File f) throws Exception {
        String type = f.getName().endsWith(".m3u8") ? "application/vnd.apple.mpegurl" : "video/mp2t";
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: " + type + "\r\nCache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: " + f.length() + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        try (InputStream in = new java.io.FileInputStream(f)) { byte[] b = new byte[64 * 1024]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n); }
        out.flush();
    }
    private static void replyBytes(OutputStream out, String type, byte[] b) throws Exception {
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: " + type + "\r\nCache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(b); out.flush();
    }
    private static void reply(OutputStream out, String type, String body) throws Exception {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: " + type + "; charset=utf-8\r\nContent-Length: " + b.length
                + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(b);
        out.flush();
    }

    private static WindowManager.LayoutParams overlay(int size) {
        return new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
    }

    private void draw(String segs) {
        if (!Settings.canDrawOverlays(this)) return;
        if (drawing == null) {
            drawing = new DrawLayer(this);
            try {
                getSystemService(WindowManager.class).addView(drawing, overlay(WindowManager.LayoutParams.MATCH_PARENT));
            } catch (Exception e) {
                drawing = null;
                return;
            }
        }
        DrawLayer d = drawing;
        // The view has no size until its first layout; draw after it.
        d.post(() -> {
            for (String seg : segs.split("\n")) {
                if (!seg.isEmpty()) d.add(seg);
            }
        });
        main.removeCallbacks(hideDrawing);
        main.postDelayed(hideDrawing, DRAW_IDLE);
    }

    /**
     * The phone remote. Volume and play/pause reach any app; «home» brings DriveCast TV to the front;
     * the arrows, OK and back drive the home screen (another app's own menus need the TV's remote).
     */
    private void key(String k) {
        if (k.equals("long back")) { InputActivity.toggle(this); return; }   // 📺 the phone's ↩︎ held 2 s, like the TV's remote
        InputActivity in = InputActivity.live;
        if (in != null && in.listOpen()) {   // 📺 the screens cards on this TV: the phone's ◀ ▶ OK ↩︎ move and pick in them, like the TV's remote
            int c = keyCode(k);
            if (c != 0) { in.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, c)); in.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, c)); }
            return;
        }
        if (in != null && !k.matches("home|volup|voldown|mute")) { in.send(k); return; }   // 📺 another TV shown here: the phone's keys go to it too (the volume stays this TV's own)
        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        switch (k) {
            case "volup": am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI); return;
            case "voldown": am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI); return;
            case "mute": am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_TOGGLE_MUTE, android.media.AudioManager.FLAG_SHOW_UI); return;
            case "play": media(am, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); return;
            case "next": media(am, android.view.KeyEvent.KEYCODE_MEDIA_NEXT); return;
            case "prev": media(am, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS); return;
            case "home":
                try { startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); } catch (Exception ignored) { }
                return;
        }
        // «long ok», «long left»…: a long press, like holding the button of the TV's own remote
        boolean longp = k.startsWith("long ");
        String kk = longp ? k.substring(5) : k;
        if (kk.equals("voice")) { HomeActivity hv = HomeActivity.front; if (hv != null) HomeActivity.voice(hv, 77); else if (PlayerActivity.live != null) HomeActivity.voice(PlayerActivity.live, 78); return; }
        if (kk.equals("chup") || kk.equals("chdown")) kk = kk.equals("chup") ? "up" : "down";
        int code = keyCode(kk);
        // the channels' player in front: the key handed to it as a real key (its long OK opens its menu, ◀▶ its guide)
        PlayerActivity pl = PlayerActivity.live;
        if (pl != null && pl.hasWindowFocus() && code != 0) { press(pl, code, longp); return; }
        HomeActivity h = HomeActivity.front;
        if (h != null) { h.remote(longp ? (kk.equals("ok") ? "hold" : kk) : kk); return; }
        if (code != 0 && PlayerActivity.siteTell(new Intent().putExtra("key", code).putExtra("long", longp))) return;   // 🏛️ a broadcaster's page plays as one of the channels: the key goes to it at once, as to our own player
        // another app in front (YouTube, Shahid…): through the TV's own network debugging, where it was allowed once
        if (code != 0) {
            final int c = code; final boolean lp = longp;
            new Thread(() -> { try { SelfAdb.shell(this, "input keyevent " + (lp ? "--longpress " : "") + c, 0, 3000); } catch (Exception e) {
                MouseService m2 = MouseService.on; if (m2 != null && c == android.view.KeyEvent.KEYCODE_BACK) main.post(() -> m2.command("b")); } }, "key").start();
            return;
        }
        MouseService m = MouseService.on;
        if (m != null && k.equals("back")) { m.command("b"); return; }
        if (k.equals("screens")) { main.post(() -> InputActivity.open(this, "")); return; }   // 📺 the screens list over whatever is open (the phone's «الشاشات»)
        // another app is open: the shortcuts first bring the home screen back
        if (k.equals("ambient") || k.equals("board") || k.equals("quran") || k.equals("live") || k.equals("match")) {
            try { startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); } catch (Exception ignored) { }
            main.postDelayed(() -> { HomeActivity a = HomeActivity.front; if (a != null) a.remote(k); }, 900);
        }
    }

    /** a line run in the home page (HomeActivity's WebView); with wait, its string answer (up to 3 s) */
    private static final java.util.Map<String, String> RC_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    /** like pageCall (waiting) but null when the page did not answer in time */
    private String pageAsk(String js, int secs) {
        HomeActivity a = HomeActivity.alive; if (a == null || a.web == null) return null;
        final String[] out = { null }; final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        main.post(() -> { try { a.web.evaluateJavascript(js, v -> { out[0] = v; l.countDown(); }); } catch (Throwable t) { l.countDown(); } });
        try { if (!l.await(secs, java.util.concurrent.TimeUnit.SECONDS) || out[0] == null) return null; Object v = new org.json.JSONTokener(out[0]).nextValue(); return v instanceof String ? (String) v : null; } catch (Exception e) { return null; }
    }
    private String pageCall(String js, boolean wait) {
        HomeActivity a = HomeActivity.alive; if (a == null || a.web == null) return "{\"m\":[],\"off\":true}";
        final String[] out = { null }; final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        main.post(() -> { try { a.web.evaluateJavascript(js, v -> { out[0] = v; l.countDown(); }); } catch (Throwable t) { l.countDown(); } });
        if (!wait) return "";
        try { l.await(3, java.util.concurrent.TimeUnit.SECONDS); Object v = out[0] == null ? null : new org.json.JSONTokener(out[0]).nextValue(); return v instanceof String ? (String) v : "{\"m\":[]}"; }
        catch (Exception e) { return "{\"m\":[]}"; }
    }

    private static int keyCode(String k) {
        switch (k) {
            case "up": return android.view.KeyEvent.KEYCODE_DPAD_UP;
            case "down": return android.view.KeyEvent.KEYCODE_DPAD_DOWN;
            case "left": return android.view.KeyEvent.KEYCODE_DPAD_LEFT;
            case "right": return android.view.KeyEvent.KEYCODE_DPAD_RIGHT;
            case "ok": return android.view.KeyEvent.KEYCODE_DPAD_CENTER;
            case "back": return android.view.KeyEvent.KEYCODE_BACK;
            case "menu": return android.view.KeyEvent.KEYCODE_MENU;
            case "info": return android.view.KeyEvent.KEYCODE_INFO;
            case "guide": return android.view.KeyEvent.KEYCODE_GUIDE;
        }
        if (k.matches("[0-9]")) return android.view.KeyEvent.KEYCODE_0 + (k.charAt(0) - '0');
        return 0;
    }

    /** a key pressed in an activity of ours; a long press = held down (the repeats, then the long-press flag) */
    private void press(android.app.Activity a, int code, boolean longp) {
        long t = android.os.SystemClock.uptimeMillis();
        a.dispatchKeyEvent(new android.view.KeyEvent(t, t, android.view.KeyEvent.ACTION_DOWN, code, 0));
        if (!longp) { a.dispatchKeyEvent(new android.view.KeyEvent(t, t + 60, android.view.KeyEvent.ACTION_UP, code, 0)); return; }
        main.postDelayed(() -> {
            long n = android.os.SystemClock.uptimeMillis();
            a.dispatchKeyEvent(new android.view.KeyEvent(t, n, android.view.KeyEvent.ACTION_DOWN, code, 1, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0, android.view.KeyEvent.FLAG_LONG_PRESS));
            main.postDelayed(() -> a.dispatchKeyEvent(new android.view.KeyEvent(t, android.os.SystemClock.uptimeMillis(), android.view.KeyEvent.ACTION_UP, code, 0, 0, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0, android.view.KeyEvent.FLAG_CANCELED_LONG_PRESS)), 80);
        }, 550);
    }

    /** the TV's apps for the phone: the label, a small icon (the TV banner when it has one) */
    private String appsJson() {
        android.content.pm.PackageManager pm = getPackageManager();
        org.json.JSONArray out = new org.json.JSONArray();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String pkg = r.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
                try {
                    android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                    android.graphics.drawable.Drawable d = ai.loadBanner(pm); boolean banner = d != null;
                    if (d == null) d = ai.loadIcon(pm);
                    out.put(new org.json.JSONObject().put("pkg", pkg).put("label", String.valueOf(ai.loadLabel(pm))).put("art", HomeActivity.png(d, banner ? 192 : 96, banner ? 108 : 96)).put("banner", banner));
                } catch (Exception ignored) { }
            }
        }
        return out.toString();
    }

    private void openApp(String pkg) {
        android.content.pm.PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i != null) try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
    }

    /** bring the home screen to the front, then run a line of its page */
    private void toHome(String js) {
        HomeActivity h = HomeActivity.front;
        if (h != null) { h.run(js); return; }
        try { startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); } catch (Exception ignored) { }
        main.postDelayed(() -> { HomeActivity a = HomeActivity.front; if (a != null) a.run(js); }, 1200);
    }

    private String pageCache;
    private String page() {
        if (pageCache == null) {
            try (InputStream in = getAssets().open("phone/index.html")) {
                ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int r;
                while ((r = in.read(b)) > 0) o.write(b, 0, r);
                pageCache = o.toString("UTF-8");
            } catch (Exception e) { return "<h1>DriveCast TV</h1>"; }
        }
        return pageCache;
    }

    /** DriveCast's reciters (its cloud: quran.com through drivecast.c-p.workers.dev), kept for 6 hours */
    private String recCache; private long recAt;
    private String reciters() {
        if (recCache != null && System.currentTimeMillis() - recAt < 6 * 3600_000L) return recCache;
        for (String u : new String[]{"https://drivecast.c-p.workers.dev/api/quran?path=resources/recitations&language=ar",
                "https://api.quran.com/api/v4/resources/recitations?language=ar"}) {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(12000); c.setRequestProperty("User-Agent", "Mozilla/5.0 DriveCastTV");
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int r;
                    while ((r = in.read(b)) > 0) o.write(b, 0, r);
                    String t = o.toString("UTF-8");
                    if (t.contains("recitations")) { recCache = t; recAt = System.currentTimeMillis(); return t; }
                }
            } catch (Exception ignored) { }
        }
        return recCache != null ? recCache : "{\"recitations\":[]}";
    }

    private static void media(android.media.AudioManager am, int code) {
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
    }

    private void hideDrawing() {
        main.removeCallbacks(hideDrawing);
        if (drawing == null) return;
        DrawLayer d = drawing;
        drawing = null;
        d.animate().alpha(0f).setDuration(600).withEndAction(() -> {
            try {
                getSystemService(WindowManager.class).removeView(d);
            } catch (Exception ignored) {
            }
        }).start();
    }

    private void show(String text) {
        if (!Settings.canDrawOverlays(this)) return;
        WindowManager wm = getSystemService(WindowManager.class);
        if (shown != null) {
            try {
                wm.removeView(shown);
            } catch (Exception ignored) {
            }
        }
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextColor(Color.WHITE);
        v.setTextSize(54);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.CENTER);
        v.setPadding(80, 50, 80, 50);
        v.setMaxWidth(1500);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xD9101418);
        bg.setCornerRadius(48);
        bg.setStroke(3, 0x66FFFFFF);
        v.setBackground(bg);
        v.setAlpha(0f);
        WindowManager.LayoutParams lp = overlay(WindowManager.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        try {
            wm.addView(v, lp);
        } catch (Exception e) {
            return;
        }
        shown = v;
        v.animate().alpha(1f).setDuration(400).start();
        main.postDelayed(() -> v.animate().alpha(0f).setDuration(600).withEndAction(() -> {
            try {
                wm.removeView(v);
            } catch (Exception ignored) {
            }
            if (shown == v) shown = null;
        }).start(), 20_000);
    }

}
