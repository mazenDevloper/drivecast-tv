package app.drivecast.site;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import org.mozilla.geckoview.*;

/**
 * 📺 The broadcasters' own pages, as they are, in a current Firefox engine, on a TV whose own browser is too old for them: Shahid's free episodes, and the channels and matches
 * of the official sites (Dubai+, Alkass, STARZPLAY, Thmanyah…). DriveCast TV opens it with «eps» [{url,name,st}] or [{url,name,live:1,site,sname,press,list,want,wait,ua}] and «i»;
 * it says back where an episode stopped (app.drivecast.SITE_POS) and what became of a channel (app.drivecast.SITE_SAID).
 * OK pause · ◀▶ 10 s · ▲▼ the strip of episodes / channels (◀▶ choose, OK open) · Back leaves. The remote never goes to the page — but once per site, when the viewer
 * chooses to sign in: then he has a pointer and a keyboard (Hand), types it himself, and the site remembers him on this TV. Advertisements play as they are.
 */
public class Main extends Activity implements Hand.Page {
    private static GeckoRuntime RT; private static final Handler X = new Handler(Looper.getMainLooper()); private static final Runnable EXIT = () -> System.exit(0);
    private final Handler h = new Handler(Looper.getMainLooper());
    private JSONArray eps; private int i, sel; private long pos, dur, sent; private boolean plays, ad, paused, fb;
    private GeckoView v; private GeckoSession s, pop; private WebExtension ext; private WebExtension.Port port, old; private final List<WebExtension.Port> frames = new ArrayList<>();
    private FrameLayout root; private LinearLayout bar, row, card, acts; private HorizontalScrollView strip; private TextView name, time, coverT, coverS, cardT, cardS; private FrameLayout cover; private ProgressBar line; private Hand hand; private int d;
    private boolean heardPhone, secret; private String own = ""; private String now = "";   // the match the site itself has on, by its words
    private boolean live, typed, signing, picked, told, link, direct, led; private int step, cuts, csel, part; private long handAt; private JSONArray found; private Runnable[] cact = {};
    private static final ArrayDeque<String> LOG = new ArrayDeque<>();
    private static final boolean TEST = false;   // (tools/try.sh turns it on for the made-up site of the tests)
    private static boolean web(String u) { return u.startsWith("https://") || TEST && u.startsWith("http://10.0.2.2:"); }
    private final Runnable hide = () -> { bar.setVisibility(View.GONE); strip.setVisibility(View.GONE); };
    private final Runnable slow = () -> { if (!plays) { if (live) why("none", null); else { say("⛔ شاهد ما شغّل الحلقة · اختر حلقة ثانية", 0); episodes(); } } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); X.removeCallbacks(EXIT);
        if (!read(getIntent())) { finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); d = Math.max(1, (int) getResources().getDisplayMetrics().density);
        root = new FrameLayout(this); v = new GeckoView(this); v.setFocusable(false); v.coverUntilFirstPaint(Color.BLACK); root.addView(v);
        cover = new FrameLayout(this); cover.setBackgroundColor(Color.BLACK); LinearLayout cl = new LinearLayout(this); cl.setOrientation(LinearLayout.VERTICAL); cl.setGravity(Gravity.CENTER); ProgressBar pb = new ProgressBar(this); cl.addView(pb, new LinearLayout.LayoutParams(46 * d, 46 * d)); coverT = text(20, Color.WHITE); coverT.setGravity(Gravity.CENTER); coverT.setPadding(40 * d, 16 * d, 40 * d, 0); cl.addView(coverT); coverS = text(14, 0xFF8A95A5); coverS.setGravity(Gravity.CENTER); coverS.setPadding(40 * d, 10 * d, 40 * d, 0); cl.addView(coverS); cover.addView(cl, new FrameLayout.LayoutParams(-1, -1)); cover.setVisibility(View.GONE); root.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        bar = new LinearLayout(this); bar.setOrientation(LinearLayout.VERTICAL); bar.setPadding(32 * d, 14 * d, 32 * d, 18 * d); bar.setBackgroundColor(0xCC0B0F16); bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        name = text(20, Color.WHITE); time = text(15, 0xFFB8C2D0);
        line = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); line.setMax(1000); line.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row = new LinearLayout(this); strip = new HorizontalScrollView(this); strip.setHorizontalScrollBarEnabled(false); strip.addView(row); strip.setVisibility(View.GONE);
        bar.addView(name); bar.addView(time); bar.addView(line, new LinearLayout.LayoutParams(-1, 6 * d)); bar.addView(strip);
        root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        hand = new Hand(this, this); root.addView(hand, new FrameLayout.LayoutParams(-1, -1)); makeCard(); setContentView(root); chips();

        if (RT == null) {
            float w = getResources().getDisplayMetrics().widthPixels;   // the page is laid out for a computer's screen, 1280 wide: what it says is written large enough for a TV, and nothing is hidden as on a phone
            RT = GeckoRuntime.create(getApplicationContext(), new GeckoRuntimeSettings.Builder().displayDensityOverride(Math.max(1f, w / 1280f)).build());
            // 🔊 a page may start with its sound here, as it does in a browser where the viewer allowed it
            try { GeckoPreferenceController.setGeckoPref("media.autoplay.default", 0, GeckoPreferenceController.PREF_BRANCH_USER); GeckoPreferenceController.setGeckoPref("media.autoplay.blocking_policy", 0, GeckoPreferenceController.PREF_BRANCH_USER); } catch (Throwable t) { log("pref " + t); }
            // 🪶 a TV's small processor: no glass (blur behind boxes) and no moving decoration on the pages, which some sign-in pages are made of; the video itself is not touched
            try { GeckoPreferenceController.setGeckoPref("layout.css.backdrop-filter.enabled", false, GeckoPreferenceController.PREF_BRANCH_USER); GeckoPreferenceController.setGeckoPref("ui.prefersReducedMotion", 1, GeckoPreferenceController.PREF_BRANCH_USER); } catch (Throwable t) { log("pref " + t); }
        }
        s = session(); s.open(RT); v.setSession(s);
        android.content.IntentFilter f = new android.content.IntentFilter("app.drivecast.SITE_DO"); if (Build.VERSION.SDK_INT >= 33) registerReceiver(phone, f, "app.drivecast.SITE", null, Context.RECEIVER_EXPORTED); else registerReceiver(phone, f, "app.drivecast.SITE", null); heardPhone = true;
        RT.getWebExtensionController().ensureBuiltIn("resource://android/assets/dc/", "dc@drivecast.app").accept(x -> h.post(() -> { ext = x; hear(s); open(); }), e -> { Log.e("DCS", "script: " + e); h.post(this::finish); });
    }
    private boolean read(Intent n) { try { eps = new JSONArray(n.getStringExtra("eps")); i = n.getIntExtra("i", 0); fb = n.getIntExtra("fb", 0) == 1; eps.getJSONObject(i); found = null; cuts = 0; return true; } catch (Exception e) { return false; } }
    @Override protected void onNewIntent(Intent n) { super.onNewIntent(n); if (read(n)) { setIntent(n); chips(); if (ext != null) open(); } }

    // ---- the engine
    private GeckoSession session() {
        GeckoSession q = new GeckoSession(new GeckoSessionSettings.Builder().userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP).viewportMode(GeckoSessionSettings.VIEWPORT_MODE_DESKTOP).build());
        q.setPermissionDelegate(new GeckoSession.PermissionDelegate() {   // sound and protected video only; no place, no notifications
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession g, ContentPermission p) {
                return GeckoResult.fromValue(p.permission == PERMISSION_MEDIA_KEY_SYSTEM_ACCESS || p.permission == PERMISSION_AUTOPLAY_AUDIBLE || p.permission == PERMISSION_AUTOPLAY_INAUDIBLE ? ContentPermission.VALUE_ALLOW : ContentPermission.VALUE_DENY);
            }
        });
        q.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onCrash(GeckoSession g) { Log.e("DCS", "page crashed"); if (g == pop) unpop(); else finish(); }
            @Override public void onKill(GeckoSession g) { Log.e("DCS", "page killed"); if (g == pop) unpop(); else finish(); }
            @Override public void onCloseRequest(GeckoSession g) { if (g == pop) { typed = true; unpop(); setup(); } }   // (its sign-in window has done its work)
        });
        q.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            /** a new window: the page's own link goes on in this one; another site's (signing in with Google, Apple…) opens over it, in the viewer's turn only. Otherwise none opens: that is how a page throws advertisements about */
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession g, String u) {
                log("window " + place(u)); if (!web(u) && !u.equals("about:blank")) return null; if (mate(u, ep().optString("url"))) { h.post(() -> g.loadUri(u)); return null; } if (!hand.on()) return null;
                GeckoSession n = session(); if (ext != null) hear(n); pop = n; h.post(() -> { v.releaseSession(); v.setSession(n); v.requestFocus(); }); return GeckoResult.fromValue(n);
            }
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession g, LoadRequest r) { return GeckoResult.fromValue(r.uri.matches("(?i)(https?|about|blob|data|resource|moz-extension):.*") ? AllowOrDeny.ALLOW : AllowOrDeny.DENY); }   // a page never opens another app
            @Override public GeckoResult<String> onLoadError(GeckoSession g, String u, WebRequestError e) { log("net " + e.code + " " + place(u)); if (g == s && !plays && !hand.on()) h.post(() -> why("net", null)); return null; }
        });
        q.setPromptDelegate(new Ask(this, () -> hand.on()));
        q.getTextInput().setDelegate(new GeckoSession.TextInputDelegate() {   // our own keyboard stands in for the box's: made for the remote, the same on every box
            @Override public void showSoftInput(GeckoSession g) { h.postDelayed(() -> { if (hand.on() && !hand.typing()) hand.field(true, false); }, 400); }
            @Override public void hideSoftInput(GeckoSession g) { }
            @Override public void restartInput(GeckoSession g, int why) { }
            @Override public void updateSelection(GeckoSession g, int a, int b, int c, int e) { }
            @Override public void updateExtractedText(GeckoSession g, android.view.inputmethod.ExtractedTextRequest a, android.view.inputmethod.ExtractedText b) { }
            @Override public void updateCursorAnchorInfo(GeckoSession g, android.view.inputmethod.CursorAnchorInfo a) { }
        });
        return q;
    }
    private void unpop() { GeckoSession p = pop; pop = null; if (p == null) return; h.post(() -> { v.releaseSession(); v.setSession(s); v.requestFocus(); try { p.close(); } catch (Throwable ignored) { } }); }
    private void hear(GeckoSession q) {
        q.getWebExtensionController().setMessageDelegate(ext, new WebExtension.MessageDelegate() {
            @Override public void onConnect(WebExtension.Port p) {
                boolean top = p.sender == null || p.sender.isTopLevel(); if (top) { if (q == s) { port = p; old = p; frames.clear(); } } else frames.add(p); post(p, "conf", conf());
                p.setDelegate(new WebExtension.PortDelegate() {
                    @Override public void onPortMessage(Object m, WebExtension.Port w) { if (m instanceof JSONObject && (top ? w == port || q == pop : frames.contains(w))) heard((JSONObject) m, w, top, q == pop); }
                    @Override public void onDisconnect(WebExtension.Port w) { frames.remove(w); if (w == port) port = null; if (w == old) old = null; }
                });
            }
        }, "dc");
    }
    private static void post(WebExtension.Port p, String k, Object o) { try { if (p != null) p.postMessage(new JSONObject().put(k, o)); } catch (Throwable t) { log("not sent: " + t); } }
    private void tell(String k, long n) { post(port, k, n); for (WebExtension.Port p : frames) post(p, k, n); }
    private JSONObject conf() {
        JSONObject o = ep(), c = new JSONObject(); try {
            c.put("mode", hand.on() ? "hand" : live ? "live" : "vod").put("from", o.optLong("st") / 1000).put("step", step).put("wait", o.optInt("wait", 60)).put("sign", signing).put("typed", typed).put("picked", picked).put("free", o.optInt("free") == 1).put("host", root(o.optString("url"))); if (direct) c.put("direct", 1); if (o.has("at")) c.put("at", o.optLong("at")); if (link) c.put("link", 1).put("led", led ? 1 : 0); JSONArray nu = nudges(); if (nu.length() > 0) c.put("nudge", nu);
            JSONObject l = learnt(); if (l != null) { if (!l.optString("press").isEmpty()) c.put("press", new JSONArray().put(exact(l.optString("press")))); }
            else { if (o.has("press")) c.put("press", o.getJSONArray("press")); if (o.has("list")) { JSONArray w = o.optJSONArray("want"), q = new JSONArray(); for (int k = 0; w != null && k < w.length(); k++) q.put(w.optJSONArray(k) == null ? w.optString(k) : w.getJSONArray(k).join("|").replace("\"", "")); c.put("list", o.getString("list")).put("want", q); } }   // (each side «name|name»: the engine takes no list inside a list)
        } catch (JSONException ignored) { } return c;
    }
    private void setup() { JSONObject c = conf(); post(port != null ? port : old, "conf", c); for (WebExtension.Port p : frames) post(p, "conf", c); }

    /** the words to press on the site's page when it waits: those he pressed himself there once, then the ones sources.json names */
    private JSONArray nudges() {
        JSONArray a = new JSONArray(), o = ep().optJSONArray("nudge"); try { JSONArray l = new JSONArray(kept().getString("nudge:" + ep().optString("site"), "[]")); for (int k = 0; l.length() > k && k < 4; k++) a.put(exact(l.optString(k))); } catch (JSONException ignored) { }
        for (int k = 0; o != null && k < o.length(); k++) a.put(o.optString(k)); return a;
    }
    private static String exact(String t) { return "^" + t.replaceAll("([\\\\.\\[\\]{}()*+?^$|])", "\\\\$1") + "$"; }

    // ---- what was shown to it once: the page (and the press on it) with which the viewer himself opened a channel. Never what he typed
    private SharedPreferences kept() { return getSharedPreferences("sites", MODE_PRIVATE); }
    private String key() { return "learn:" + ep().optString("site") + ":" + ep().optString("name"); }
    private JSONObject learnt() { if (!live || ep().has("want")) return null; try { String t = kept().getString(key(), null); return t == null ? null : new JSONObject(t); } catch (JSONException e) { return null; } }

    // ---- opening
    private JSONObject ep() { JSONObject o = eps.optJSONObject(i); return o == null ? new JSONObject() : o; }
    private String site() { return ep().optString("sname", live ? "الموقع" : "شاهد"); }
    private void open() {
        JSONObject o = ep(); String u = o.optString("url"); live = o.optInt("live") == 1; if (live ? !web(u) : !u.startsWith("https://shahid.mbc.net/")) { finish(); return; }
        link = live && o.optInt("link") == 1; direct = live && o.optInt("direct") == 1 && web(o.optString("page")); part = 0;
        JSONObject l = link ? null : learnt(); if (l != null && web(l.optString("u"))) u = l.optString("u");
        pos = dur = sent = 0; plays = ad = paused = typed = signing = told = led = false; picked = direct; own = direct ? u : ""; step = 0; found = null; go(u);
        now = ""; if (link) { turn(true); return; }
        if (live) { fill(null); hide.run(); veil("🌐 أفتح «" + o.optString("name") + "» من " + site() + "…"); } else say("📺 أفتح الحلقة من شاهد…", 0);
    }
    /** 🔑 his account linked: he has signed in (or says so). The site's page of matches is read once, and it is seen that it asks for nothing more; then back to DriveCast */
    private void linked() { part = 2; told = false; leave(); signing = false; String u = ep().optString("page"); go(web(u) ? u : ep().optString("url")); veil("🔑 أتأكد من دخولك في " + site() + "…"); }
    private void go(String u) {
        int m = ep().optString("ua").equals("own") ? GeckoSessionSettings.USER_AGENT_MODE_MOBILE : GeckoSessionSettings.USER_AGENT_MODE_DESKTOP; if (s.getSettings().getUserAgentMode() != m) s.getSettings().setUserAgentMode(m);
        unpop(); leave(); s.setActive(true); card.setVisibility(View.GONE); strip.setVisibility(View.GONE); port = null; frames.clear(); log("open " + place(u)); s.loadUri(u.replaceAll(live ? "#dcsite.*" : "#.*", ""));
        h.postDelayed(() -> { if (port == null && old != null) { port = old; setup(); } }, 3500);   // the same page with another «#…»: it is not loaded again, and is told what is wanted now
        h.removeCallbacks(slow); h.postDelayed(slow, live ? 130000 : 60000);
    }
    /** «العدالة ضد الزلفي. مباشر. 46:52. النتيجة 0 مقابل 0…» → the two sides */
    static String brief(String t) { String x = t.split("[.·|\\n]")[0].trim(); return x.length() > 5 ? x : t.length() > 60 ? t.substring(0, 60) : t; }
    private void veil(String t) { if (t == null) { cover.setVisibility(View.GONE); return; } coverT.setText(t); coverS.setText(live && !link && t.startsWith("🌐") ? "OK = أتحكم بالصفحة بنفسي   ·   رجوع = خروج" : ""); cover.getChildAt(0).setVisibility(View.VISIBLE); cover.setVisibility(View.VISIBLE); }
    static String place(String u) { try { android.net.Uri x = android.net.Uri.parse(u); return x.getHost() + x.getPath(); } catch (Throwable t) { return ""; } }
    /** shoof.alkass.net → alkass.net · maraya.sba.net.ae → sba.net.ae */
    static String root(String u) { try { String x = android.net.Uri.parse(u).getHost(); if (x.matches("[\\d.]+")) return x; String[] p = x.split("\\."); int n = p.length, k = n > 2 && p[n - 2].matches("com|net|org|gov|co|edu") && p[n - 1].length() == 2 ? 3 : 2; return String.join(".", Arrays.copyOfRange(p, Math.max(0, n - k), n)); } catch (Throwable t) { return ""; } }
    /** two addresses of one site (shoof.alkass.net and www.alkass.net) */
    static boolean mate(String a, String b) { String x = root(a); return !x.isEmpty() && x.equals(root(b)); }

    // ---- the page's word
    private void heard(JSONObject m, WebExtension.Port p, boolean top, boolean over) {
        String k = m.optString("k"); if (over && !k.equals("field")) return; if (!live) { episode(m); return; } if (k.equals("map")) { list(m.optJSONArray("l")); return; }
        switch (k) {
            case "field": secret = m.optBoolean("pw"); hand.field(m.optInt("on") == 1, m.optBoolean("low")); mine(); return;
            case "log": log(m.optString("t")); return;
            case "led": led = true; log("opened its sign-in"); return;   // (pressed for him once, on whichever page)
            case "step": step = m.optInt("n"); log("pressed «" + m.optString("t") + "»"); return;
            case "list": found = m.optJSONArray("l"); if (strip.getVisibility() != View.VISIBLE) chips(); return;
            case "go": picked = true; own = m.optString("u"); now = brief(m.optString("t")); log("chose «" + now + "»"); go(m.optString("u")); veil("🌐 " + now); return;
            case "why": if (top) why(m.optString("code"), m); return;
            case "his": learn(m); return;
            case "signed": log("signed in" + (m.optInt("was") == 1 ? " before" : "")); if (link) { linked(); return; } said("in"); Toast.makeText(this, "✅ تم الدخول — ينحفظ في هالتلفزيون", Toast.LENGTH_LONG).show(); open(); return;
            case "up": if (!top) post(port, "frame", p.sender == null ? "" : p.sender.url); up(); return;
            case "at": pos = m.optLong("t"); dur = m.optLong("d"); paused = m.optBoolean("p"); if (!plays) up(); if (ad) { ad = false; veil(null); } if (SystemClock.elapsedRealtime() - sent > 20000) { sent = SystemClock.elapsedRealtime(); log("plays " + pos + " s · " + (m.optBoolean("m") ? "silent" : "sound")); } if (bar.getVisibility() == View.VISIBLE) fill(null); return;
            default: if (m.optBoolean("ad")) { h.removeCallbacks(slow); if (!ad) { ad = true; veil(null); say("إعلان من " + site(), 3000); } }
        }
    }
    private void up() { if (plays) return; plays = true; if (live) kept().edit().putBoolean("ok:" + ep().optString("site"), true).apply(); paused = false; h.removeCallbacks(slow); veil(null); card.setVisibility(View.GONE); say(null, 4000); said("1"); }
    /** an episode, every second: {t, d, p: paused, ad, end} */
    private void episode(JSONObject m) {
        if (m.optString("k").equals("vpn")) { if (told) return; told = true; h.removeCallbacks(slow); log("answer vpn"); say("⛔ شاهد يقول إن النت عليه VPN — وقّفه وجرّب مرة ثانية", 0); return; }
        boolean was = ad; ad = m.optBoolean("ad");
        if (ad) { h.removeCallbacks(slow); if (!was) say("إعلان من شاهد", 3000); return; }
        if (m.optLong("d") <= 0) return;
        pos = m.optLong("t"); dur = m.optLong("d"); paused = m.optBoolean("p");
        if (!plays && !paused && pos > 0) { plays = true; h.removeCallbacks(slow); say(null, 4000); } else if (plays && bar.getVisibility() == View.VISIBLE && card.getVisibility() != View.VISIBLE) fill(null);
        if (m.optBoolean("end")) { pos = dur; report(); if (i + 1 < eps.length()) { i++; open(); } else finish(); }
        else if (SystemClock.elapsedRealtime() - sent > 15000) { report(); log("plays " + pos + " s · " + (m.optBoolean("m") ? "silent" : "sound")); }
    }
    private void report() {
        if (live || dur <= 0 || !plays) return; sent = SystemClock.elapsedRealtime();
        sendBroadcast(new Intent("app.drivecast.SITE_POS").putExtra("url", ep().optString("url")).putExtra("pos", pos * 1000).putExtra("dur", dur * 1000), "app.drivecast.SITE");
        try { ep().put("st", pos >= dur * .92 ? 0 : pos * 1000); } catch (JSONException ignored) { }
    }
    /** what became of a channel, to DriveCast: «1» it plays, else why not; with back = 1 DriveCast plays its own source of it now */
    private void said(String code) { said(code, false); }
    private void said(String code, boolean back) {
        if (!live) return; String l; synchronized (LOG) { l = String.join("\n", LOG); }
        sendBroadcast(new Intent("app.drivecast.SITE_SAID").putExtra("site", ep().optString("site")).putExtra("name", ep().optString("name")).putExtra("code", code).putExtra("back", back ? 1 : 0).putExtra("log", l), "app.drivecast.SITE");
    }
    static void log(String t) { t = t.replaceAll("[^\\s\"«»:,]+@[^\\s\"«»,]+", "…@…").replaceAll("\\+?\\d[\\d \\-]{7,}\\d", "…"); Log.i("DCS", t); synchronized (LOG) { LOG.add(new java.text.SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date()) + " " + (t.length() > 1500 ? t.substring(0, 1500) : t)); while (LOG.size() > 40) LOG.poll(); } }

    /** the addresses of the matches the site lists, to DriveCast: the next one is opened on its own page at once */
    private void list(JSONArray l) { if (l == null || l.length() == 0) return; log("lists " + l.length() + " matches"); try { sendBroadcast(new Intent("app.drivecast.SITE_LIST").putExtra("site", ep().optString("site")).putExtra("l", l.toString()), "app.drivecast.SITE"); } catch (Throwable t) { log("list: " + t); } }

    /** nothing plays: said in plain words, with what can be done about it */
    private void why(String code, JSONObject m) {
        if (link && hand.on() && code.equals("geo")) leave();   // (its sign-in page does not open from here at all)
        if (!live || hand.on() || told) return; told = true; h.removeCallbacks(slow); if (m != null) log("page: " + m); log("answer " + code); String n = ep().optString("name"), w = site(); plays = false;
        if (code.equals("linked")) { said("in"); Toast.makeText(this, "✅ انربط حسابك في " + w, Toast.LENGTH_LONG).show(); finish(); return; }
        if (link) { said(code); boolean s = code.equals("sign"); ask(s ? "🔑 " + w + " للحين ما دخلت" : "⛔ " + w, s ? "كمّل الدخول، وبعدها اضغط «خلّصت» من الجوال أو رجوع من الريموت" : w + " " + words(code), Arrays.asList(s ? "🔑 أكمل الدخول" : "🔁 أعد المحاولة", "بعدين"), Arrays.asList(this::open, this::finish)); return; }
        if (direct && code.matches("lost|choose|net")) { direct = picked = told = false; log("not on its own page: looked for on the site"); go(ep().optString("page")); veil("🔎 أدوّر المباراة في " + w + "…"); return; }   // (its address has changed since)
        if (code.equals("choose") && found != null && found.length() > 0) { veil(null); chips(); episodes(); say("اختر المباراة من " + w, 0); strip.setVisibility(View.VISIBLE); told = false; return; }
        if (code.equals("cut") && cuts++ < 2) { open(); return; }
        said(code); boolean new1 = code.matches("none|lost|choose") && !kept().getBoolean("ok:" + ep().optString("site"), false);   // it has never played here: he may show it how, once, before his own list is taken instead
        if (fb && !code.equals("sign") && !new1) { veil("⛔ " + w + " " + words(code) + " — أفتحها من قائمتك"); h.postDelayed(() -> { said(code, true); finish(); }, 2200); return; }
        List<String> l = new ArrayList<>(); List<Runnable> a = new ArrayList<>();
        if (code.equals("sign")) { l.add("🔑 أسجّل دخولي"); a.add(() -> turn(true)); }
        if (new1) { l.add("👆 أضغط التشغيل بنفسي"); a.add(() -> turn(false)); }
        if (fb) { l.add("📺 من قائمتي"); a.add(() -> { said(code, true); finish(); }); }
        if (!code.equals("sign")) { l.add("🔁 أعد المحاولة"); a.add(this::open); if (!new1 && !code.equals("net") && !code.equals("geo")) { l.add("👆 أتحكم بالصفحة"); a.add(() -> turn(false)); } }
        Intent ap = app(); if (ap != null && !code.equals("sign")) { l.add("📺 في تطبيق " + w); a.add(() -> { try { startActivity(ap); } catch (Throwable t) { log("app: " + t); } }); }
        if (eps.length() > 1) { l.add("▦ قناة ثانية"); a.add(() -> { card.setVisibility(View.GONE); episodes(); say("اختر قناة", 0); strip.setVisibility(View.VISIBLE); }); }
        ask(code.equals("sign") ? "🔑 " + w + " يطلب حسابك" : "⛔ " + n, code.equals("sign") ? "مرة وحدة بس: تكتبه أنت بالريموت، والموقع يتذكرك على هالتلفزيون. ما ينحفظ عندنا ولا يطلع من التلفزيون إلا للموقع." : new1 ? "أول مرة هنا: اضغط زر التشغيل في الصفحة مرة وحدة بالمؤشر (أو من جوالك)، وأحفظ الطريقة وأسويها بنفسي بعدين" : w + " " + words(code), l, a);
    }
    /** the same match in the service's own app, when it is on this TV and takes the page's address (asked of the TV each time) */
    private Intent app() { String p = ep().optString("app"); if (p.isEmpty() || own.isEmpty()) return null; try { Intent n = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(own)).setPackage(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); return getPackageManager().resolveActivity(n, 0) == null ? null : n; } catch (Throwable t) { return null; } }
    private static String words(String c) { switch (c) { case "geo": return "ما يفتح من هالنت أو هالبلد"; case "check": return "ما قبل متصفح التلفزيون"; case "lost": return "غيّر صفحته، ما لقيت القناة فيها"; case "promo": return "يعرض إعلان بدل القناة"; case "cut": return "انقطع بثه"; case "net": return "ما فتح — تأكد من النت"; case "vpn": return "يقول إن النت عليه VPN — وقّفه وجرّب"; default: return "ما بدأ البث"; } }

    // ---- 📱 (30 Dec: «ليش ما أسجل الدخول من الريموت») his phone is the pointer and the keyboard too, in his turn only: DriveCast's remote page on the home's own network hands each touch and
    // letter to DriveCast TV, and DriveCast TV to this player (app.drivecast.SITE_DO, heard only from an app signed with our key). Passed on to the page at once; nothing of it is kept or logged
    private final android.content.BroadcastReceiver phone = new android.content.BroadcastReceiver() { @Override public void onReceive(Context c, Intent n) {
        if (!hand.on()) return; for (String l : String.valueOf(n.getStringExtra("do")).split("\n")) try {
            if (l.startsWith("x ")) type(l.substring(2)); else if (l.startsWith("m ")) { String[] p = l.split(" "); hand.move(Float.parseFloat(p[1]), Float.parseFloat(p[2])); } else if (l.equals("t")) hand.tap();
            else if (l.startsWith("s ")) scroll((int) (Float.parseFloat(l.substring(2)) * 60 * d)); else if (l.equals("enter")) key(KeyEvent.KEYCODE_ENTER); else if (l.equals("del")) key(KeyEvent.KEYCODE_DEL); else if (l.equals("tab")) key(KeyEvent.KEYCODE_TAB); else if (l.equals("done")) { hand.field(false, false); done(); }
        } catch (Exception ignored) { }
    } };
    /** the phone's page is told that it is his turn (and whether a field waits for letters) */
    private void mine() { try { sendBroadcast(new Intent("app.drivecast.SITE_HAND").putExtra("on", hand.on() ? 1 : 0).putExtra("field", hand.typing() ? 1 : 0).putExtra("pw", secret ? 1 : 0).putExtra("site", site()), "app.drivecast.SITE"); } catch (Throwable ignored) { } }

    // ---- 👆 the viewer's turn
    private void turn(boolean sign) {
        s.setActive(true); signing = sign; typed = false; told = false; card.setVisibility(View.GONE); hide.run(); veil(null); handAt = SystemClock.elapsedRealtime(); v.setFocusable(true); v.setFocusableInTouchMode(true); v.requestFocus();
        hand.show(link ? "🔑 ادخل بحسابك في " + site() + "   ·   📱 من ريموت الجوال: لمس وكتابة   ·   رجوع = خلّصت" : "الأسهم تحرّك المؤشر · OK يضغط · رجوع = خلّصت   ·   📱 أو من ريموت الجوال: لمس وكتابة"); setup(); mine(); log(sign ? "signing in" : "by hand");
    }
    private void leave() { if (!hand.on()) return; hand.hide(); mine(); v.clearFocus(); v.setFocusable(false); v.setFocusableInTouchMode(false); handAt = SystemClock.elapsedRealtime(); }
    private void learn(JSONObject m) {
        String u = m.optString("u"), t = m.optString("press"); log("by hand: " + place(u) + " «" + t + "»");
        if (!ep().has("want") && web(u)) try { kept().edit().putString(key(), new JSONObject().put("u", u).put("press", u.replaceAll("#dcsite.*", "").equals(ep().optString("url").replaceAll("#dcsite.*", "")) ? t : "").toString()).apply(); } catch (JSONException ignored) { }
        else { JSONArray a = m.optJSONArray("all"), b = new JSONArray(); for (int k = a == null ? 0 : Math.max(0, a.length() - 4); a != null && k < a.length(); k++) if (a.optString(k).length() > 1) b.put(a.optString(k)); if (b.length() > 0) kept().edit().putString("nudge:" + ep().optString("site"), b.toString()).apply(); }   // a match: its page is new every time, what he pressed on it is not
        leave(); step = 99; picked = true; setup(); up(); Toast.makeText(this, "👍 حفظت الطريقة — المرة الجاية تفتح بنفسها", Toast.LENGTH_LONG).show();
    }
    @Override public void press(float x, float y) { long t = SystemClock.uptimeMillis(); for (int a : new int[] { MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP }) { MotionEvent e = MotionEvent.obtain(t, t + (a == MotionEvent.ACTION_DOWN ? 0 : 60), a, x, y, 0); e.setSource(InputDevice.SOURCE_TOUCHSCREEN); v.dispatchTouchEvent(e); e.recycle(); } }
    @Override public void over(float x, float y) { }
    @Override public void scroll(int dy) { GeckoSession q = pop != null ? pop : s; q.getPanZoomController().scrollBy(ScreenLength.zero(), ScreenLength.fromPixels(dy)); }
    @Override public void type(String t) {
        if (!typed) { typed = true; setup(); } SessionTextInput q = (pop != null ? pop : s).getTextInput(); KeyEvent[] l = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(t.toCharArray()); if (l == null) { post(port, "ins", t); return; }
        for (KeyEvent e : l) if (e.getAction() == KeyEvent.ACTION_DOWN) q.onKeyDown(e.getKeyCode(), e); else q.onKeyUp(e.getKeyCode(), e);
    }
    @Override public void key(int c) { typed = true; SessionTextInput q = (pop != null ? pop : s).getTextInput(); q.onKeyDown(c, new KeyEvent(KeyEvent.ACTION_DOWN, c)); q.onKeyUp(c, new KeyEvent(KeyEvent.ACTION_UP, c)); if (c == KeyEvent.KEYCODE_ENTER) setup(); }
    @Override public void done() { if (pop != null) { unpop(); return; } if (link) { linked(); return; } leave(); open(); }

    // ---- the player's own face
    private TextView text(int sp, int color) { TextView t = new TextView(this); t.setTextSize(sp); t.setTextColor(color); return t; }
    private void makeCard() {
        card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setGravity(Gravity.CENTER_HORIZONTAL); card.setBackgroundColor(0xF2121722); card.setPadding(34 * d, 24 * d, 34 * d, 24 * d); card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); card.setVisibility(View.GONE);
        cardT = text(24, Color.WHITE); cardT.setGravity(Gravity.CENTER); cardS = text(17, 0xFFB8C2D0); cardS.setGravity(Gravity.CENTER); cardS.setPadding(0, 10 * d, 0, 18 * d); acts = new LinearLayout(this); acts.setGravity(Gravity.CENTER);
        card.addView(cardT); card.addView(cardS); card.addView(acts); root.addView(card, new FrameLayout.LayoutParams(620 * d, -2, Gravity.CENTER));
    }
    private void ask(String t, String s, List<String> l, List<Runnable> a) {
        cover.getChildAt(0).setVisibility(View.INVISIBLE); cover.setVisibility(View.VISIBLE); hide.run(); cardT.setText(t); cardS.setText(s); acts.removeAllViews(); cact = a.toArray(new Runnable[0]); csel = 0;
        for (String x : l) { TextView b = text(17, Color.WHITE); b.setText(x); b.setPadding(18 * d, 10 * d, 18 * d, 10 * d); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(5 * d, 0, 5 * d, 0); acts.addView(b, p); }
        light(); card.setVisibility(View.VISIBLE); this.s.setActive(false);   // (the page rests behind the question: a small box has little to spare)
    }
    private void light() { for (int k = 0; k < acts.getChildCount(); k++) { TextView t = (TextView) acts.getChildAt(k); t.setBackgroundColor(k == csel ? Color.WHITE : 0x33FFFFFF); t.setTextColor(k == csel ? Color.BLACK : Color.WHITE); } }
    private static String clock(long t) { return t >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60) : String.format(Locale.ROOT, "%d:%02d", t / 60, t % 60); }
    private void fill(String note) {
        name.setText(live && !now.isEmpty() ? now : ep().optString("name")); line.setVisibility(live && dur <= 0 ? View.GONE : View.VISIBLE); String more = eps.length() > 1 || found != null ? "   ·   ▼ " + (live ? "القنوات" : "الحلقات") : "";
        time.setText(note != null ? note : (paused ? "⏸ " : "") + (live && dur <= 0 ? "🔴 مباشر من " + site() : clock(pos) + " / " + clock(dur)) + more); line.setProgress(dur > 0 ? (int) (pos * 1000 / dur) : 0);
    }
    private void say(String note, int ms) { fill(note); bar.setVisibility(View.VISIBLE); h.removeCallbacks(hide); if (ms > 0) h.postDelayed(hide, ms); }
    /** the strip: the episodes or channels given, or what the site itself has on now */
    private void chips() {
        row.removeAllViews(); int n = found != null ? found.length() : eps.length();
        for (int k = 0; k < n + (eps.optJSONObject(0) != null && eps.optJSONObject(0).optInt("live") == 1 ? 1 : 0); k++) {
            TextView t = text(16, Color.WHITE); t.setText(k == n ? "🔑 الحساب" : found != null ? (found.optJSONObject(k).optInt("live") == 1 ? "🔴 " : "") + brief(found.optJSONObject(k).optString("t")) : eps.optJSONObject(k).optString("name").replaceAll("^.* · ", "")); t.setMaxWidth(420 * d); t.setMaxLines(1); t.setPadding(18 * d, 9 * d, 18 * d, 9 * d);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(5 * d, 8 * d, 5 * d, 8 * d); row.addView(t, p);
        }
    }
    private void episodes() { sel = found != null ? 0 : i; strip.setVisibility(View.VISIBLE); pick(0); }
    private void pick(int by) {
        sel = Math.max(0, Math.min(row.getChildCount() - 1, sel + by));
        for (int k = 0; k < row.getChildCount(); k++) { TextView t = (TextView) row.getChildAt(k); t.setBackgroundColor(k == sel ? Color.WHITE : k == i && found == null ? 0xFF1F8A70 : 0x33FFFFFF); t.setTextColor(k == sel ? Color.BLACK : Color.WHITE); }
        View c = row.getChildAt(sel); if (c != null) strip.post(() -> strip.smoothScrollTo(c.getLeft() - (strip.getWidth() - c.getWidth()) / 2, 0));
    }
    private void take() {
        strip.setVisibility(View.GONE); int n = found != null ? found.length() : eps.length();
        if (sel >= n) { turn(true); return; }
        if (found != null) { JSONObject o = found.optJSONObject(sel); JSONArray l = found; plays = told = false; picked = true; own = o.optString("u"); now = brief(o.optString("t")); go(o.optString("u")); found = l; hide.run(); veil("🌐 " + now); return; }
        if (sel != i || !plays) { report(); i = sel; open(); } else say(null, 1500);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (hand.on()) return hand.on(e) || super.dispatchKeyEvent(e);
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && e.getRepeatCount() == 0, list = strip.getVisibility() == View.VISIBLE, asks = card.getVisibility() == View.VISIBLE; int hold = plays && !paused ? 6000 : 0;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (first && asks) { if (csel < cact.length) cact[csel].run(); }
                else if (first && list) take();
                else if (first && live && !link && !plays && !ad && cover.getVisibility() == View.VISIBLE) { h.removeCallbacks(slow); turn(false); }   // he would rather press it himself
                else if (first && plays && !ad) { paused = !paused; tell("pause", paused ? 1 : 0); say(null, paused ? 0 : 3000); } return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
                boolean right = e.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT;
                if (asks) { if (down && acts.getChildCount() > 0) { csel = Math.max(0, Math.min(acts.getChildCount() - 1, csel + (right ? -1 : 1))); light(); } return true; }
                if (down && live && !list) { episodes(); list = true; }
                if (down && list) { pick(right ? -1 : 1); say(plays ? null : time.getText().toString(), hold); }   // the strip reads from the right
                else if (down && plays && !ad) { pos = Math.max(0, Math.min(dur - 5, pos + (right ? 1 : -1) * (e.getRepeatCount() > 5 ? 30 : 10))); tell("to", pos); say(null, paused ? 0 : 3000); } return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                if (first && !asks) { if (list) strip.setVisibility(View.GONE); else episodes(); say(plays ? null : time.getText().toString(), hold); } return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed() { if (strip.getVisibility() == View.VISIBLE && plays) { hide.run(); return; } finish(); }
    @Override protected void onDestroy() { super.onDestroy(); if (heardPhone) try { unregisterReceiver(phone); } catch (Throwable ignored) { } }
    // left in any way: where it stopped is told, and the engine's memory goes back to the TV at once — but a sign-in made a moment ago is first written down by the engine
    @Override protected void onStop() {
        super.onStop(); report(); if (hand != null && hand.on()) { hand.hide(); mine(); } finish(); try { if (pop != null) pop.close(); if (s != null) { s.setActive(false); s.loadUri("about:blank"); } } catch (Throwable ignored) { }
        X.removeCallbacks(EXIT); X.postDelayed(EXIT, handAt > 0 && SystemClock.elapsedRealtime() - handAt < 20000 ? 7000 : 300);
    }
}
