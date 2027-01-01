package app.drivecast.site;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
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
 * of the official sites (TOD, Thmanyah, Alkass, Dubai+, STARZPLAY…). It wears the face of DriveCast's channel player (Face) and answers the same keys, so that a match of TOD's is
 * one more carrier among his channels, not another place (asked 31 Dec: «لا أريد أن أشعر أني دخلت موقع في مشغل القنوات»):
 *   ▲▼ the next match / channel · ◀▶ the match's next carrier · OK the channel list, held: the options · BACK the guide, the groups, the menu, as from any channel · HOME the corner.
 * DriveCast's player opens it with «eps» [the page] and «face» (the matches on now with their carriers, the channels round this one, the clock…); what is not a page goes back to that
 * player («resume», PlayerActivity), which opens where he asked. An episode: OK pause, ◀▶ wind, ▲▼ the episode before / after.
 * It says back where an episode stopped (app.drivecast.SITE_POS) and what became of a channel (app.drivecast.SITE_SAID). The remote never goes to the page — but when the viewer chooses
 * to sign in, or to press play himself once: then he has a pointer and a keyboard (Hand), types it himself, and the site remembers him on this TV. Advertisements play as they are.
 */
public class Main extends Activity implements Hand.Page {
    private static GeckoRuntime RT; private static final Handler X = new Handler(Looper.getMainLooper()); private static long exitAt; private static final Runnable EXIT = Main::exit;
    /** the engine goes. (A TV puts what nobody looks at to sleep: woken, this is long overdue, and it is woken because a channel is being opened. Then it is not the time to go) */
    private static void exit() { if (SystemClock.uptimeMillis() - exitAt > 2000) exitIn(60000); else System.exit(0); }
    private static void exitIn(long ms) { X.removeCallbacks(EXIT); exitAt = SystemClock.uptimeMillis() + ms; X.postDelayed(EXIT, ms); }
    private final Handler h = new Handler(Looper.getMainLooper());
    private JSONArray eps; private int i; private long pos, dur, sent; private boolean plays, ad, paused, fb; private int tall;
    private GeckoView v; private GeckoSession s, pop; private WebExtension ext; private WebExtension.Port port, old; private final List<WebExtension.Port> frames = new ArrayList<>();
    private FrameLayout root; private Face f; private Hand hand; private int d;
    private boolean heardPhone, secret; private String own = ""; private String now = "";   // the match the site itself has on, by its words
    private boolean live, typed, signing, picked, told, link, direct, led; private int step, cuts, part; private long handAt; private JSONArray found;
    private static final ArrayDeque<String> LOG = new ArrayDeque<>();
    private static final boolean TEST = false;   // (tools/try.sh turns it on for the made-up site of the tests)
    private static boolean web(String u) { return u.startsWith("https://") || TEST && u.startsWith("http://10.0.2.2:"); }
    private final Runnable slow = () -> { if (!plays) { if (live) why("none", null); else no("ما اشتغلت الحلقة", false); } };

    // ---- what stands round the picture: the matches on now with their carriers (ring), or the channels before and after this one (zap)
    static final class Ent { int i, c; String n, l, cm, g; JSONObject it; JSONArray e; Match m; }   // i: its place in DriveCast's lists · c: its place among its match's carriers · it: its page (null: DriveCast's own player plays it)
    static final class Match { String t, k, a, b, sc; final List<Ent> l = new ArrayList<>(); }
    private final List<Match> ring = new ArrayList<>(); private final List<Ent> zap = new ArrayList<>(); private final Map<String, Integer> left = new HashMap<>(); private Ent cur; private int prev = -1, bad, total; private boolean home, pip, leaving, asked; private String from = "app.drivecast.tv";   // the edition that opened it
    int playing() { return cur == null ? i : cur.i; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); X.removeCallbacks(EXIT); overridePendingTransition(0, 0);
        if (!read(getIntent())) { finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); d = Math.max(1, (int) getResources().getDisplayMetrics().density);
        root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK); v = new GeckoView(this); v.setFocusable(false); v.coverUntilFirstPaint(Color.BLACK); root.addView(v);
        f = new Face(this, root); hand = new Hand(this, this); root.addView(hand, new FrameLayout.LayoutParams(-1, -1)); setContentView(root); wear(); dress(); ask("up"); h.postDelayed(beat, 20000);
        android.content.IntentFilter q = new android.content.IntentFilter("app.drivecast.SITE_DO"); if (Build.VERSION.SDK_INT >= 33) registerReceiver(phone, q, "app.drivecast.SITE", null, Context.RECEIVER_EXPORTED); else registerReceiver(phone, q, "app.drivecast.SITE", null); heardPhone = true;
        // the sheet is on the screen first (as when any channel is changed), the engine starts behind it
        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() { @Override public boolean onPreDraw() { root.getViewTreeObserver().removeOnPreDrawListener(this); h.postDelayed(Main.this::solid, 60); h.postDelayed(Main.this::engine, 30); return true; } });
    }
    /** (Android 12: res/values-v31) it opened see-through, so that DriveCast's sheet stayed until its own was drawn: solid from now on, what is under it rests */
    private void solid() { if (Build.VERSION.SDK_INT >= 31 && !isFinishing()) try { setTranslucent(false); } catch (Throwable t) { log("solid: " + t); } }
    private Bitmap behind; private long pressed;   // (when he pressed OK, by the TV's own clock: the engine's start is a part of what he waits)
    private void engine() {
        if (isFinishing()) return; final long t0 = SystemClock.elapsedRealtime(); final boolean cold = RT == null;
        if (RT == null) {
            float w = getResources().getDisplayMetrics().widthPixels;   // the page is laid out for a computer's screen, 1280 wide: what it says is written large enough for a TV, and nothing is hidden as on a phone
            RT = GeckoRuntime.create(getApplicationContext(), new GeckoRuntimeSettings.Builder().displayDensityOverride(Math.max(1f, w / 1280f)).build());
            // 🔊 a page may start with its sound here, as it does in a browser where the viewer allowed it
            try { GeckoPreferenceController.setGeckoPref("media.autoplay.default", 0, GeckoPreferenceController.PREF_BRANCH_USER); GeckoPreferenceController.setGeckoPref("media.autoplay.blocking_policy", 0, GeckoPreferenceController.PREF_BRANCH_USER); } catch (Throwable t) { log("pref " + t); }
            // ⚡ a page's scripts are kept ready-made from the first visit on (by itself the engine does so from the fifth): a TV's processor needs seconds to make them out again
            try { GeckoPreferenceController.setGeckoPref("dom.script_loader.bytecode_cache.strategy", -1, GeckoPreferenceController.PREF_BRANCH_USER); } catch (Throwable t) { log("pref " + t); }
            // 🪶 a TV's small processor: no glass (blur behind boxes) and no moving decoration on the pages, which some sign-in pages are made of; the video itself is not touched
            try { GeckoPreferenceController.setGeckoPref("layout.css.backdrop-filter.enabled", false, GeckoPreferenceController.PREF_BRANCH_USER); GeckoPreferenceController.setGeckoPref("ui.prefersReducedMotion", 1, GeckoPreferenceController.PREF_BRANCH_USER); } catch (Throwable t) { log("pref " + t); }
        }
        s = session(); s.open(RT); v.setSession(s);
        RT.getWebExtensionController().ensureBuiltIn("resource://android/assets/dc/", "dc@drivecast.app").accept(x -> h.post(() -> { ext = x; hear(s); log("engine " + (cold ? "started" : "there") + " in " + (SystemClock.elapsedRealtime() - t0) + " ms" + (pressed > 0 ? ", " + (SystemClock.elapsedRealtime() - pressed) + " ms after OK" : "")); open(); }), e -> { Log.e("DCS", "script: " + e); h.post(this::finish); });
    }
    private boolean read(Intent n) {
        try { eps = new JSONArray(n.getStringExtra("eps")); i = n.getIntExtra("i", 0); fb = n.getIntExtra("fb", 0) == 1; pressed = n.getLongExtra("ok", 0); if (Math.abs(SystemClock.elapsedRealtime() - pressed) > 60000) pressed = 0; JSONObject o = eps.getJSONObject(i); found = null; cuts = 0; leaving = false; if (n.hasExtra("from")) from = String.valueOf(n.getStringExtra("from")); byte[] sb = n.getByteArrayExtra("still"); behind = sb == null ? null : android.graphics.BitmapFactory.decodeByteArray(sb, 0, sb.length); round(n.getStringExtra("face"), o); return true; } catch (Exception e) { return false; }
    }
    /** «face»: {ring:[{t,k,a,b,sc,c:[entry]}], zap:[entry], at, prev, left:{match: place}, bad, total, clock, pip, iq, ad, pray} with an entry {i,n,l,cm,g,it,e} */
    private JSONObject face;
    private void round(String t, JSONObject o) throws JSONException {
        ring.clear(); zap.clear(); left.clear(); cur = null; asked = false; home = t != null && !t.isEmpty(); JSONObject q = home ? new JSONObject(t) : new JSONObject(); face = q; JSONArray a = q.optJSONArray("ring");
        for (int k = 0; a != null && k < a.length(); k++) { JSONObject x = a.getJSONObject(k); Match m = new Match(); m.t = x.optString("t"); m.k = x.optString("k"); m.a = x.optString("a"); m.b = x.optString("b"); m.sc = x.optString("sc"); JSONArray c = x.optJSONArray("c"); for (int z = 0; c != null && z < c.length(); z++) { Ent e = ent(c.getJSONObject(z)); e.m = m; e.c = z; m.l.add(e); } if (!m.l.isEmpty()) ring.add(m); }
        a = q.optJSONArray("zap"); for (int k = 0; a != null && k < a.length(); k++) zap.add(ent(a.getJSONObject(k)));
        if (!home && o.optInt("live") == 1) for (int k = 0; k < eps.length(); k++) { Ent e = ent(new JSONObject().put("i", k).put("n", eps.getJSONObject(k).optString("name")).put("it", eps.getJSONObject(k))); zap.add(e); }   // (opened by itself: the site's own channels are what stands round it)
        int at = q.optInt("at", i); for (Match m : ring) for (Ent e : m.l) if (e.i == at) cur = e; if (cur == null) for (Ent e : zap) if (e.i == at) cur = e;
        prev = q.optInt("prev", -1); bad = q.optInt("bad"); total = q.optInt("total", zap.size()); pip = q.optInt("pip") == 1; JSONObject w = q.optJSONObject("left"); if (w != null) for (Iterator<String> z = w.keys(); z.hasNext(); ) { String k = z.next(); left.put(k, w.optInt(k)); }
    }
    private static Ent ent(JSONObject x) { Ent e = new Ent(); e.i = x.optInt("i"); e.n = x.optString("n"); e.l = x.optString("l"); e.cm = x.optString("cm"); e.g = x.optString("g"); e.it = x.optJSONObject("it"); e.e = x.optJSONArray("e"); return e; }
    @Override protected void onNewIntent(Intent n) { super.onNewIntent(n); overridePendingTransition(0, 0); if (read(n)) { setIntent(n); wear(); dress(); if (ext != null) open(); } }

    // ---- the face of what is opened
    /** the clock, the prayers, and the channels round this one until DriveCast has sent the whole list */
    private void wear() {
        live = ep().optInt("live") == 1; f.times(face); List<Face.Row> l = new ArrayList<>(); for (Match m : ring) for (Ent e : m.l) l.add(row(e)); for (Ent e : zap) if (find(e.i) == e) l.add(row(e));
        Map<String, Integer> c = new HashMap<>(); c.put("الكل", l.size()); f.rows(l, Collections.singletonList("الكل"), c);
    }
    private static Face.Row row(Ent e) { Face.Row r = new Face.Row(); r.k = e.i; r.n = e.n; r.g = e.g; r.e = e.e; return r; }
    private Ent find(int k) { for (Match m : ring) for (Ent e : m.l) if (e.i == k) return e; for (Ent e : zap) if (e.i == k) return e; return null; }
    private String sub() {
        if (cur == null) return ""; if (cur.m == null) return home ? (cur.g.isEmpty() ? "" : cur.g + " · ") + (cur.i + 1) + " من " + total : zap.size() > 1 ? (cur.i + 1) + " من " + zap.size() : "";
        int c = cur.m.l.size(), n = ring.size(); return cur.n + (cur.cm.isEmpty() ? "" : "  ·  🎙 " + cur.cm) + (c > 1 ? "  ·  \u2067◀▶ ناقل " + (cur.c + 1) + " من " + c + "\u200F\u2069" : "") + (n > 1 ? "  ·  \u2067▲▼ مباراة " + (ring.indexOf(cur.m) + 1) + " من " + n + "\u200F\u2069" : "");
    }
    private String title() { return cur != null && cur.m != null ? "⚽  " + cur.m.t : live && !now.isEmpty() ? now : cur != null ? cur.n : ep().optString("name"); }
    /** the sheet and what stands behind it until the picture comes: the same as when any channel is changed */
    private void dress() {
        if (ep().optInt("link") == 1) { veil(coming()); return; } JSONObject o = ep();
        if (live) { f.who(cur == null ? "" : String.valueOf(cur.i + 1), title(), sub(), cur == null ? "" : cur.l); f.guide(cur == null ? null : cur.e); if (cur != null && cur.m != null) f.coverMatch(cur.m.a, cur.m.b, cur.m.sc); else f.coverOne(cur == null ? "" : cur.l, "", cur != null && cur.l.isEmpty() ? title() : ""); }
        else { String img = o.optString("img", o.optString("logo")); f.who("", o.optString("name"), eps.length() > 1 ? "الحلقة " + (i + 1) + " من " + eps.length() + "  ·  \u2067▲▼ الحلقات\u2069" : "", img); f.where(0, 0); f.coverOne("", img, o.optString("name")); }
        if (behind != null) f.behind(behind); f.note(null); f.state(false, false, false, 0); f.show(0);
    }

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
            @Override public void onFirstContentfulPaint(GeckoSession g) { if (g == s) { seenPage = true; if (hand.on()) f.uncover(false); } }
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
            if (!live) { java.util.regex.Matcher q = java.util.regex.Pattern.compile("/id-(\\d+)").matcher(o.optString("url")); if (q.find()) c.put("id", q.group(1)); }
            c.put("q", turn).put("mode", hand.on() ? "hand" : live ? "live" : "vod").put("from", o.optLong("st") / 1000).put("step", step).put("wait", o.optInt("wait", 60)).put("sign", signing).put("typed", typed).put("mine", o.optInt("mine")).put("picked", picked).put("free", o.optInt("free") == 1).put("host", root(o.optString("url"))); if (direct) c.put("direct", 1); if (o.has("at")) c.put("at", o.optLong("at")); if (live && !link) who(c, o); if (link) c.put("link", 1).put("led", led ? 1 : 0); JSONArray nu = nudges(); if (nu.length() > 0) c.put("nudge", nu);
            JSONObject l = learnt(); if (o.has("same")) c.put("same", o.optString("same")); if (live && !link && !hand.on() && kept().getInt("guide:" + o.optString("site"), 0) != ver()) c.put("tell", 1); if (stay) { c.put("stay", 1); try { c.put("page", String.valueOf(android.net.Uri.parse(where()).getPath()).replaceAll("/$", "")); } catch (Throwable ignored) { } } if (l != null && l.has("sg")) c.put("press", steps(l.getJSONArray("sg"))); else if (stay && named()) c.put("brief", 1).put("press", new JSONArray().put(o.optString("same"))); else if (stay && !o.has("press") && nu.length() > 0) c.put("press", new JSONArray().put(nu.getString(0))); else if (l != null) { if (!l.optString("press").isEmpty()) c.put("press", new JSONArray().put(exact(l.optString("press")))); }
            else { if (o.has("press")) c.put("press", o.getJSONArray("press")); if (o.has("list")) { JSONArray w = o.optJSONArray("want"), q = new JSONArray(); for (int k = 0; w != null && k < w.length(); k++) q.put(w.optJSONArray(k) == null ? w.optString(k) : w.getJSONArray(k).join("|").replace("\"", "")); c.put("list", o.getString("list")).put("want", q); } }   // (each side «name|name»: the engine takes no list inside a list)
        } catch (JSONException ignored) { } return c;
    }
    /** 🎯 (1 Jan, match day: «لا أريد أي خطأ أو قناة في غير اسمها») what the page is held to before its picture is shown: the channel's names, the site's other ones, its own place in the guide (must: it has to be pressed there), the address it was opened with */
    private void who(JSONObject c, JSONObject o) throws JSONException {
        c.put("url", loaded.replaceAll("#dcsite.*", "")); if (chosen) c.put("hand1", 1); if (watched) c.put("watched", 1); if (!sure) c.put("hold1", 1); if (o.has("list")) return;
        JSONArray a = new JSONArray().put(o.optString("name")), b = o.optJSONArray("names"); if (!o.optString("en").isEmpty()) a.put(o.optString("en")); for (int k = 0; b != null && k < b.length(); k++) a.put(b.optString(k)); c.put("names", a); if (o.optJSONArray("not") != null) c.put("not", o.getJSONArray("not"));
        JSONObject l = learnt(); JSONArray p = l != null && l.has("sg") && l.getJSONArray("sg").length() > 0 ? steps(l.getJSONArray("sg")) : o.optJSONArray("press"), n = o.optJSONArray("nudge"); String t = p != null && p.length() > 0 ? p.optString(p.length() - 1) : n != null && n.optString(0).startsWith("img:") ? n.optString(0) : ""; if (t.startsWith("?")) t = t.substring(1);
        if (!t.isEmpty()) c.put("tile", t).put("must", 1); else if (o.has("same")) c.put("tile", o.optString("same"));
    }
    private boolean sure, chosen, watched;
    private void setup() { JSONObject c = conf(); post(port != null ? port : old, "conf", c); for (WebExtension.Port p : frames) post(p, "conf", c); }

    /** the words to press on the site's page when it waits: those he pressed himself there once, then the ones sources.json names */
    private JSONArray nudges() {
        JSONArray a = new JSONArray(), o = ep().optJSONArray("nudge"); try { JSONArray l = ep().has("want") ? new JSONArray(kept().getString("nudge:" + ep().optString("site"), "[]")) : new JSONArray(); for (int k = 0; l.length() > k && k < 4; k++) if (PLAY.matcher(l.optString(k)).find()) a.put(exact(l.optString(k))); } catch (JSONException ignored) { }
        for (int k = 0; o != null && k < o.length(); k++) a.put(o.optString(k)); return a;
    }
    /** («a team's name» he pressed on the way to one match is no word for the next one) */
    private static final java.util.regex.Pattern PLAY = java.util.regex.Pattern.compile("^.{0,12}(شاهد|مشاهد|تشغيل|شغ[ّ]?ل|ابدأ|استمر|أكمل|متابعة|تابع|مباشر|watch|play|start|resume|continue|live)(?!.*( ضد | vs\\.? |×)).{0,24}$", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static String exact(String t) { return "^" + t.replaceAll("([\\\\.\\[\\]{}()*+?^$|])", "\\\\$1") + "$"; }

    // ---- what was shown to it once: the page (and the press on it) with which the viewer himself opened a channel. Never what he typed
    private SharedPreferences kept() { return getSharedPreferences("sites", MODE_PRIVATE); }
    private String key() { return "learn:" + ep().optString("site") + ":" + ep().optString("name"); }
    private JSONObject learnt() { if (!live || ep().has("want")) return null; try { String t = kept().getString(key(), null); JSONObject o = t == null ? null : new JSONObject(t); return o == null || (!o.has("sg") && (ep().has("press") || ep().has("nudge"))) ? null : o; } catch (JSONException e) { return null; } }   // (what was learnt before the 10th knew words only: «رياضات» was a guide's tab, not the channel)
    /** what he pressed, in its order: the last one is the channel, those before it (a tab, a notice put away) only when they are there */
    private static JSONArray steps(JSONArray g) throws JSONException { JSONArray a = new JSONArray(); for (int k = 0; k < g.length(); k++) a.put((k + 1 < g.length() ? "?" : "") + "sig:" + g.getString(k)); return a; }
    /** where this one opens: the page he showed, else its own address */
    private String where() { JSONObject l = link ? null : learnt(); return l != null && web(l.optString("u")) ? l.optString("u") : ep().optString("url"); }
    private String took() { return String.format(Locale.ROOT, "%.1f s", (SystemClock.elapsedRealtime() - okAt) / 1000f); } private long okAt = SystemClock.elapsedRealtime();
    /** another channel of the guide that is open: pressed there, as one would, the page is not loaded again (a slow box needs ten seconds for one). It has it no more: opened anew */
    /** a channel with an address of its own, on a site whose page may show its other channels too (Alkass): the next one is looked for there by its name, and pressed. Not there, or nothing comes of it: its own address, as ever;
     *  after two such times this version does not try it again on that site */
    private boolean named() { JSONObject o = ep(); return o.has("same") && !o.has("press") && !o.has("nudge") && learnt() == null; }
    private boolean stiff() { return kept().getInt("stiff:" + ep().optString("site"), 0) >= ver() * 10 + 2; }
    private void stiff(boolean yes) { String k = "stiff:" + ep().optString("site"); kept().edit().putInt(k, yes ? Math.max(kept().getInt(k, 0), ver() * 10) + 1 : 0).apply(); }
    private static int VER; private int ver() { if (VER == 0) try { android.content.pm.PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), 0); VER = Build.VERSION.SDK_INT >= 28 ? (int) p.getLongVersionCode() : p.versionCode; } catch (Throwable t) { VER = 1; } return VER; }
    private int turn = 1; private boolean stay; private String loaded = ""; private static String base(String u) { return u.replaceAll("[?#].*$", ""); }

    // ---- opening
    private JSONObject ep() { JSONObject o = eps.optJSONObject(i); return o == null ? new JSONObject() : o; }
    private String site() { return ep().optString("sname", live ? "الموقع" : "شاهد"); }
    private void open() {
        JSONObject o = ep(); String u = o.optString("url"); live = o.optInt("live") == 1; if (live ? !web(u) : !u.startsWith("https://shahid.mbc.net/")) { finish(); return; }
        link = live && o.optInt("link") == 1; direct = live && o.optInt("direct") == 1 && web(o.optString("page")); part = 0;
        u = live ? where() : u; boolean guide = live && !link && !direct && port != null && base(u).equals(base(loaded)) && plays && (o.has("press") || o.has("nudge") || learnt() != null || (named() && !stiff())); stay = guide; turn++; okAt = pressed > 0 ? pressed : SystemClock.elapsedRealtime(); pressed = 0;
        pos = dur = sent = 0; tall = same = good = 0; dry = aim = false; h.removeCallbacks(seek); plays = ad = paused = typed = signing = told = led = false; picked = direct; sure = chosen = false; own = direct ? u : ""; step = 0; found = null; now = ""; if (link && ep().optInt("check") == 1) { linked(); return; } if (stay) { loaded = u; s.setActive(true); f.menu(false); log("on its page: " + o.optString("name")); setup(); h.removeCallbacks(slow); h.postDelayed(slow, Math.max(60, o.optInt("wait", 60)) * 1000L + 35000); } else go(u);
        if (link) { turn(true); return; } dress(); if (live && home && !asked) h.postDelayed(this::whole, 45000);
    }
    /** 🔑 his account linked: he has signed in (or says so). The site's page of matches is read once, and it is seen that it asks for nothing more; then back to DriveCast */
    private void linked() { part = 2; told = false; leave(); signing = false; String u = ep().optString("page"); go(web(u) ? u : ep().optString("url")); veil("🔑 أتأكد من دخولك في " + site() + "…" + (ep().optInt("check") == 1 && eps.length() > 1 ? "\n\n" + (i + 1) + " من " + eps.length() : "")); }
    /** «تأكد من حساباتي»: each site he may have signed in to is looked at in turn; then what was found is said, with what is left to do */
    private final List<String> yes = new ArrayList<>(); private final List<Integer> miss = new ArrayList<>();
    private void tally(String code) {
        if (i == 0) { yes.clear(); miss.clear(); } if (code.equals("linked")) { said("in"); yes.add(site()); } else miss.add(i); if (i + 1 < eps.length()) { i++; open(); return; }
        List<String> l = new ArrayList<>(), w = new ArrayList<>(); List<Runnable> a = new ArrayList<>(); for (int k : miss) { JSONObject o = eps.optJSONObject(k); w.add(o.optString("sname")); l.add("🔑  أدخل في " + o.optString("sname")); a.add(() -> { i = k; o.remove("check"); f.menu(false); open(); }); }
        l.add(miss.isEmpty() ? "👍  تمام" : "بعدين"); a.add(this::finish); f.coverOne("", "", " ");
        question(yes.isEmpty() ? "🔑 ما لقيت دخولك في ولا واحد" : "✅ مربوط: " + String.join("، ", yes), miss.isEmpty() ? "مبارياتها تفتح منها مباشرة." : "يحتاج دخولك: " + String.join("، ", w) + ". مرة وحدة، وينحفظ على هالتلفزيون.", l, a);
    }
    private void go(String u) {
        int m = ep().optString("ua").equals("own") ? GeckoSessionSettings.USER_AGENT_MODE_MOBILE : GeckoSessionSettings.USER_AGENT_MODE_DESKTOP; if (s.getSettings().getUserAgentMode() != m) s.getSettings().setUserAgentMode(m);
        unpop(); leave(); s.setActive(true); f.menu(false); seenPage = watched = false; port = null; frames.clear(); log("open " + place(u)); loaded = u; s.loadUri(u.replaceAll(live ? "#dcsite.*" : "#.*", ""));
        h.postDelayed(() -> { if (port == null && old != null) { port = old; setup(); } }, 3500);   // the same page with another «#…»: it is not loaded again, and is told what is wanted now
        h.removeCallbacks(slow); h.postDelayed(slow, live ? Math.max(60, ep().optInt("wait", 60)) * 1000L + 35000 : 60000);   // (the page itself says sooner; this is for one that says nothing)
    }
    /** «العدالة ضد الزلفي. مباشر. 46:52. النتيجة 0 مقابل 0…» → the two sides */
    static String brief(String t) { String x = t.split("[.·|\\n]")[0].trim(); return x.length() > 5 ? x : t.length() > 60 ? t.substring(0, 60) : t; }
    /** words alone on the black (linking an account) */
    private void veil(String t) { f.gone(); f.coverOne("", "", t); }
    static String place(String u) { try { android.net.Uri x = android.net.Uri.parse(u); return x.getHost() + x.getPath(); } catch (Throwable t) { return ""; } }
    /** shoof.alkass.net → alkass.net · maraya.sba.net.ae → sba.net.ae */
    static String root(String u) { try { String x = android.net.Uri.parse(u).getHost(); if (x.matches("[\\d.]+")) return x; String[] p = x.split("\\."); int n = p.length, k = n > 2 && p[n - 2].matches("com|net|org|gov|co|edu") && p[n - 1].length() == 2 ? 3 : 2; return String.join(".", Arrays.copyOfRange(p, Math.max(0, n - k), n)); } catch (Throwable t) { return ""; } }
    /** two addresses of one site (shoof.alkass.net and www.alkass.net) */
    static boolean mate(String a, String b) { String x = root(a); return !x.isEmpty() && x.equals(root(b)); }

    // ---- the page's word
    private void heard(JSONObject m, WebExtension.Port p, boolean top, boolean over) {
        String k = m.optString("k"); if (m.optInt("q", turn) != turn && !k.equals("log")) return; if (over && !k.equals("field")) return; if (!live) { episode(m); return; } if (k.equals("map")) { list(m.optJSONArray("l")); return; }
        switch (k) {
            case "field": secret = m.optBoolean("pw"); hand.field(m.optInt("on") == 1, m.optBoolean("low")); mine(); return;
            case "log": if (m.optInt("raw") == 1) note(m.optString("t")); else log(m.optString("t")); if (m.optInt("told") == 1) { kept().edit().putInt("guide:" + ep().optString("site"), ver()).apply(); h.postDelayed(this::logs, 1500); } return;
            case "led": led = true; log("opened its sign-in"); return;   // (pressed for him once, on whichever page)
            case "step": step = m.optInt("n"); return;
            case "tap": press((float) (m.optDouble("x") * v.getWidth()), (float) (m.optDouble("y") * v.getWidth())); return;   // (what he would touch: the engine takes it as a hand's, whatever the page is made with)
            case "anew": log("not on this page" + (m.optInt("dumb") == 1 ? " (pressed, and nothing came)" : "") + ": opened anew"); if (named()) stiff(true); stay = false; go(where()); return;
            case "quit": leave(); open(); return;
            case "list": found = m.optJSONArray("l"); return;
            case "go": picked = true; own = m.optString("u"); now = brief(m.optString("t")); log("chose «" + now + "»"); go(m.optString("u")); f.title(title()); return;
            case "why": if (top) why(m.optString("code"), m); return;
            case "his": learn(m); return;
            case "watch": watched = true; return;
            case "fup": log("its picture is in a frame"); post(port, "fr", 1); return;   // (not shown, nor heard, before the page around it is known to be the one asked for)
            case "sure": sure = true; for (WebExtension.Port w : frames) post(w, "free", 1); return;
            case "forget": log("what was shown by hand for it was another channel: forgotten"); kept().edit().remove(key()).apply(); stay = false; step = 0; go(where()); return;
            case "notit": log("by hand: «" + m.optString("t") + "» is not «" + ep().optString("name") + "»"); hit = null; Toast.makeText(this, "هذي «" + m.optString("t") + "»، مو «" + ep().optString("name") + "» — اضغط القناة الصح", Toast.LENGTH_LONG).show(); return;
            case "hit": hit = m; hitAt = base(String.valueOf(loaded)); return;   // what he pressed, told at once: the page may go to another one, which knows nothing of it
            case "rolled": pan((int) (m.optDouble("dy") * v.getHeight())); return;
            case "signed": log("signed in" + (m.optInt("was") == 1 ? " before" : "")); if (link) { said("in"); linked(); return; } said("in"); Toast.makeText(this, "✅ تم الدخول — ينحفظ في هالتلفزيون", Toast.LENGTH_LONG).show(); open(); return;
            case "up": if (!top) post(port, "frame", p.sender == null ? "" : p.sender.url); if (!plays) log("picture " + took() + " after OK" + (stay ? ", on the same page" : "") + (m.has("s") ? " (" + m.optDouble("s") + " s on the page)" : "") + " · " + m.optInt("w")); up(); return;
            case "wait": if (plays && !paused) dry(true); return;
            case "at": dry(false); pos = m.optLong("t"); dur = m.optLong("d"); boolean was = paused; paused = m.optBoolean("p"); int tl = m.optInt("h"); if (!plays) up(); if (ad || was != paused || tl != tall) { ad = false; tall = tl; f.state(true, paused, false, tall); } if (SystemClock.elapsedRealtime() - sent > 20000) { sent = SystemClock.elapsedRealtime(); log("plays " + pos + " s · " + (m.optBoolean("m") ? "silent" : "sound") + " · " + tall); } return;
            default: if (m.optBoolean("ad")) { h.removeCallbacks(slow); if (!ad) { ad = true; f.uncover(false); f.state(true, false, true, 0); f.show(3000); } }
        }
    }
    private void up() {
        if (plays) return; plays = true; bad = 0; if (stay && named()) stiff(false); if (live) kept().edit().putBoolean("ok:" + ep().optString("site"), true).apply(); paused = false; h.removeCallbacks(slow); f.menu(false); f.note(null); f.state(true, false, false, tall); f.uncover(true); if (!f.listed()) f.show(live ? 5500 : 4000); said("1"); if (live && home && !asked) h.postDelayed(this::whole, 2500);
    }
    /** his whole channel list for the side list (six thousand of them): once the picture is on, or he opens the list. A small box has the page to bring first */
    private void whole() { if (!asked && home) { asked = true; ask("list"); } }
    /** the picture stands still, waiting for the network: said as the channels' player says it, and gone with the first picture */
    private int again, good; private boolean dry; private int same; private void dry(boolean on) { if (dry == on) return; dry = on; f.state(!on, paused, false, tall); if (!f.listed() && !f.asking()) f.show(on ? 0 : 1200); }
    /** an episode that is not given: said over its poster, and the site's page (its front page, its offers) is put away */
    private void no(String t, boolean away) { h.removeCallbacks(slow); told = true; plays = ad = false; if (away) { port = null; s.loadUri("about:blank"); } dress(); f.off(); f.still(true); f.note("⛔ " + t + (eps.length() > 1 ? " · ▲▼ حلقة ثانية" : "")); }
    /** an episode, every second: {t, d, p: paused, ad, end} */
    private void episode(JSONObject m) {
        String k = m.optString("k"); if (k.equals("log")) { log(m.optString("t")); return; }
        if (k.equals("again")) { if (again++ < 2) { log("opened anew at " + m.optInt("t") + " s"); try { ep().put("st", m.optLong("t") * 1000); } catch (JSONException ignored) { } open(); } else no("الحلقة واقفة — OK يعيد المحاولة", false); return; }   // (the page's player has lost its way)
        if (k.matches("vpn|vip|geo")) { if (told || plays) return; told = true; h.removeCallbacks(slow); log("answer " + k); no(k.equals("vpn") ? "شاهد يقول إن النت عليه VPN — وقّفه وجرّب مرة ثانية" : k.equals("vip") ? "هذي الحلقة لمشتركين شاهد VIP" : "شاهد ما يعرض هذي الحلقة هنا", true); return; }
        boolean was = ad, wp = paused; ad = m.optBoolean("ad");
        if (ad) { h.removeCallbacks(slow); if (!was) { f.uncover(false); f.state(true, false, true, 0); f.show(3000); } return; }
        if (m.optLong("d") <= 0) return;
        if (aim && m.optLong("d") > 0 && !m.optBoolean("end")) return;   // (he is still choosing the place)
        same = plays && !paused && m.optLong("t") == pos ? same + 1 : 0; pos = m.optLong("t"); dur = m.optLong("d"); paused = m.optBoolean("p"); if (f.shown()) f.where(pos, dur); if (same == 0) { dry(false); if (++good > 240) again = 0; } else if (same == 4) dry(true);
        if (!plays && !paused && pos > 0) { plays = true; h.removeCallbacks(slow); f.note(null); f.state(true, false, false, m.optInt("h")); f.uncover(true); f.show(4000); } else if (plays && (was || wp != paused)) f.state(true, paused, false, m.optInt("h"));
        if (m.optBoolean("end")) { pos = dur; report(); if (i + 1 < eps.length()) { i++; again = 0; open(); } else finish(); }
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
    /** its last lines alone, for his report: nothing is said of the channel */
    private void logs() { String l; synchronized (LOG) { l = String.join("\n", LOG); } try { sendBroadcast(new Intent("app.drivecast.SITE_LOG").putExtra("log", l), "app.drivecast.SITE"); } catch (Throwable ignored) { } }
    static void log(String t) { note(t.replaceAll("[^\\s\"«»:,]+@[^\\s\"«»,]+", "…@…").replaceAll("\\+?\\d[\\d \\-]{7,}\\d", "…")); }
    /** (as it is: how a guide is made, the files of its pictures; nothing of a person is in it) */
    private static void note(String t) { Log.i("DCS", t); synchronized (LOG) { LOG.add(new java.text.SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date()) + " " + (t.length() > 1500 ? t.substring(0, 1500) : t)); while (LOG.size() > 40) LOG.poll(); } }

    /** the addresses of the matches the site lists, to DriveCast: the next one is opened on its own page at once */
    private void list(JSONArray l) { if (l == null || l.length() == 0) return; log("lists " + l.length() + " matches"); try { sendBroadcast(new Intent("app.drivecast.SITE_LIST").putExtra("site", ep().optString("site")).putExtra("l", l.toString()), "app.drivecast.SITE"); } catch (Throwable t) { log("list: " + t); } }

    /** the same match's next carrier, each of them once (null: this is the only one, or all were tried) */
    private Ent other() { return cur == null || cur.m == null || cur.m.l.size() < 2 || bad + 1 >= cur.m.l.size() ? null : cur.m.l.get((cur.c + 1) % cur.m.l.size()); }
    /** nothing plays: said in the sheet, in plain words, and the match goes on from its next carrier, as when any channel is dead; else what can be done about it */
    private void why(String code, JSONObject m) {
        if (link && hand.on() && code.equals("geo")) leave();   // (its sign-in page does not open from here at all)
        if (!live || hand.on() || told) return; if (stay && !link) { if (named()) stiff(true); stay = false; step = 0; log("answer " + code + ": the page opened anew"); go(where()); return; } told = true; h.removeCallbacks(slow); if (m != null) log("page: " + m); log("answer " + code); String w = site(); plays = false; List<String> l = new ArrayList<>(); List<Runnable> a = new ArrayList<>();
        if (link && ep().optInt("check") == 1) { tally(code); return; }
        if (code.equals("linked")) { said("in"); Toast.makeText(this, "✅ انربط حسابك في " + w, Toast.LENGTH_LONG).show(); finish(); return; }
        if (link) {   // the site does not say plainly that it knows him: he does
            boolean s = code.matches("sign|unsure"); if (!code.equals("unsure")) said(code); f.uncover(false); f.coverOne("", "", " "); f.still(true);
            if (s) { l.add("✅  دخلت خلاص — اربطه"); a.add(() -> { said("in"); Toast.makeText(this, "✅ انربط حسابك في " + w, Toast.LENGTH_LONG).show(); finish(); }); } l.add(s ? "🔑  أكمل الدخول" : "🔁  أعد المحاولة"); a.add(this::open); l.add("بعدين"); a.add(this::finish);
            question(s ? "🔑 دخلت بحسابك في " + w + "؟" : "⛔ " + w, s ? "ما قدرت أتأكد من صفحته" : w + " " + words(code), l, a); return; }
        if (direct && code.matches("lost|choose|net|other")) { direct = picked = told = false; log("not on its own page: looked for on the site"); go(ep().optString("page")); return; }   // (its address has changed since)
        if (code.equals("cut") && cuts++ < 2) { open(); return; }
        Ent o = other(); boolean new1 = code.matches("none|lost|choose|other") && !kept().getBoolean("ok:" + ep().optString("site"), false);   // it has never played here: he may show it how, once, before the next carrier is taken instead
        boolean list = fb && !home && !code.equals("sign") && !new1; said(code, list); f.state(false, false, false, 0); f.still(true); if (list) { finish(); return; }   // (opened by an edition before the 495th: it plays his own source itself)
        if (o != null && !code.equals("sign") && !new1) { bad++; f.note(w + " " + words(code) + " — الناقل التالي"); f.show(0); h.postDelayed(() -> { if (!leaving && !plays) to(o, false); }, 1400); return; }
        // (1 Jan) a match was asked for and is not there: the others are named under it, never under his finger — one more OK would have opened Al-Nassr × Al-Hilal for Neom × Al-Ahli
        boolean named = code.equals("choose") && ep().optJSONArray("want") != null && ep().optJSONArray("want").length() > 0; Runnable rest = () -> { if (code.equals("choose") && found != null) for (int pass = 1; pass >= 0; pass--) for (int k = 0; k < found.length() && l.size() < 7; k++) { JSONObject x = found.optJSONObject(k); if (x.optInt("live") != pass) continue; l.add((pass == 1 ? "🔴  " : "") + brief(x.optString("t"))); a.add(() -> { plays = told = false; picked = true; own = x.optString("u"); now = brief(x.optString("t")); chosen = true; go(own); dress(); }); } };
        if (!named) rest.run();
        if (code.equals("sign")) { l.add("🔑  أسجّل دخولي"); a.add(() -> turn(true)); }
        if (code.equals("plan")) { l.add("🔑  أسجّل دخولي من جديد"); a.add(() -> turn(true)); }   // (a page that has forgotten him speaks the same words)
        if (new1) { l.add("👆  أضغطها بنفسي"); a.add(() -> turn(false)); }
        if (o != null) { l.add("📺  " + o.n); a.add(() -> { bad++; to(o, false); }); } else if (fb && !home) { l.add("📺  من قائمتي"); a.add(() -> { said(code, true); finish(); }); }
        if (!code.equals("sign")) { l.add("🔁  أعد المحاولة"); a.add(this::open); if (!new1 && !code.equals("net") && !code.equals("geo")) { l.add("👆  أشغّلها بالمؤشر"); a.add(() -> turn(false)); } }
        Intent ap = app(); if (ap != null && !code.equals("sign")) { l.add("📺  في تطبيق " + w); a.add(() -> { try { startActivity(ap); } catch (Throwable t) { log("app: " + t); } }); }
        if (named) rest.run();
        if (cur != null && (ring.size() > 1 || zap.size() > 1)) { l.add("☰  قناة ثانية"); a.add(() -> { whole(); f.list(true); }); }
        question(code.equals("sign") ? "🔑 " + w + " يطلب حسابك" : named ? "⛔ ما لقيت «" + ep().optString("name") + "» في " + w : code.equals("choose") ? "اختر المباراة" : "⛔ " + ep().optString("name"), code.equals("sign") ? "مرة وحدة بس: تكتبه أنت بالريموت أو من جوالك، ويتذكرك على هالتلفزيون. ما ينحفظ عندنا." : code.equals("choose") ? named && found != null && found.length() > 0 ? "الموجود هناك الحين تحت" : "" : code.equals("other") ? w + " عرض غيرها، فما شغّلتها" + (new1 ? ". اضغطها مرة وحدة بنفسك، وأحفظها للمرات الجاية" : "") : new1 ? "أول مرة نشغّل من " + w + ": اضغط القناة مرة وحدة، وأحفظها للمرات الجاية" : w + " " + words(code), l, a);
    }
    private void question(String t, String x, List<String> l, List<Runnable> a) { f.menu(t, x, l, a, true); s.setActive(false); }   // (the page rests behind the question: a small box has little to spare)
    /** the same match in the service's own app, when it is on this TV and takes the page's address (asked of the TV each time) */
    private Intent app() { String p = ep().optString("app"); if (p.isEmpty() || own.isEmpty()) return null; try { Intent n = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(own)).setPackage(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION); return getPackageManager().resolveActivity(n, 0) == null ? null : n; } catch (Throwable t) { return null; } }
    private static String words(String c) { switch (c) { case "geo": return "ما يفتح من هالنت أو هالبلد"; case "check": return "ما قبل متصفح التلفزيون"; case "plan": return "يقول إنها مو في باقتك"; case "lost": return "غيّر صفحته، ما لقيت القناة فيها"; case "other": return "عرض غيرها، فما شغّلتها"; case "promo": return "يعرض إعلان بدل القناة"; case "cut": return "انقطع بثه"; case "net": return "ما فتح — تأكد من النت"; case "vpn": return "يقول إن النت عليه VPN — وقّفه وجرّب"; default: return "ما بدأ البث"; } }

    // ---- 📱 (30 Dec: «ليش ما أسجل الدخول من الريموت») his phone is the pointer and the keyboard too, in his turn only: DriveCast's remote page on the home's own network hands each touch and
    // letter to DriveCast TV, and DriveCast TV to this player (app.drivecast.SITE_DO, heard only from an app signed with our key). Passed on to the page at once; nothing of it is kept or logged
    private final android.content.BroadcastReceiver phone = new android.content.BroadcastReceiver() { @Override public void onReceive(Context c, Intent n) {
        String o = n.getStringExtra("do"); if (o == null) { told(n); return; } if (!hand.on()) return; for (String l : o.split("\n")) try {
            if (l.startsWith("x ")) type(l.substring(2)); else if (l.startsWith("m ")) { String[] p = l.split(" "); hand.move(Float.parseFloat(p[1]), Float.parseFloat(p[2])); } else if (l.equals("t")) hand.tap();
            else if (l.startsWith("s ")) scroll((int) (Float.parseFloat(l.substring(2)) * 60 * d)); else if (l.equals("enter")) key(KeyEvent.KEYCODE_ENTER); else if (l.equals("del")) key(KeyEvent.KEYCODE_DEL); else if (l.equals("tab")) key(KeyEvent.KEYCODE_TAB); else if (l.equals("done")) { hand.field(false, false); done(); }
        } catch (Exception ignored) { }
    } };
    /** DriveCast's word while this is in front: its whole channel list, the scores, a goal, a match that starts, the adhan's silence, or «give way» */
    private void told(Intent n) {
        try {
            if (n.hasExtra("list")) { byte[] b = n.getByteArrayExtra("list"); new Thread(() -> unpack(b), "list").start(); }
            if (n.hasExtra("goal")) f.goal(new JSONObject(n.getStringExtra("goal")));
            if (n.hasExtra("offer") && plays) { offer = System.currentTimeMillis() + 25000; f.flash(n.getStringExtra("offer") + "  ·  OK يشغّلها", 25000); }
            if (n.hasExtra("matches")) { JSONArray a = new JSONArray(n.getStringExtra("matches")); for (int k = 0; k < a.length(); k++) { JSONObject x = a.optJSONObject(k); for (Match m : ring) if (x != null && m.k.equals(x.optString("k"))) { m.t = x.optString("t", m.t); m.sc = x.optString("sc", m.sc); } } if (live) f.title(title()); }
            if (n.hasExtra("hush")) tell("hush", n.getIntExtra("hush", 0));
            if (n.hasExtra("key")) key(n.getIntExtra("key", 0), n.getBooleanExtra("long", false));
            if (n.hasExtra("close")) finish();
        } catch (Throwable t) { log("told: " + t); }
    }
    /** a key of his phone's remote: as if the TV's own had been pressed (long: held) */
    private void key(int c, boolean held) { long t = SystemClock.uptimeMillis(); dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, c, 0)); if (held) for (int k = 1; k < 8; k++) dispatchKeyEvent(new KeyEvent(t, t + k * 60, KeyEvent.ACTION_DOWN, c, k)); dispatchKeyEvent(new KeyEvent(t, t + (held ? 520 : 40), KeyEvent.ACTION_UP, c, 0)); }
    private final Runnable beat = new Runnable() { @Override public void run() { ask("kick"); h.postDelayed(this, 20000); } };   // «I am here»: DriveCast sends the scores, the goals and the phone's keys here
    private long offer;
    private void unpack(byte[] b) {
        try {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] q = new byte[16384]; int c; try (java.util.zip.GZIPInputStream in = new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(b))) { while ((c = in.read(q)) > 0) o.write(q, 0, c); }
            JSONObject x = new JSONObject(o.toString("UTF-8")); JSONArray r = x.getJSONArray("rows"), g = x.getJSONArray("groups"); List<Face.Row> l = new ArrayList<>(r.length()); List<String> gs = new ArrayList<>(); Map<String, Integer> cs = new HashMap<>();
            for (int k = 0; k < g.length(); k++) { JSONArray z = g.getJSONArray(k); gs.add(z.getString(0)); cs.put(z.getString(0), z.getInt(1)); }
            for (int k = 0; k < r.length(); k++) { JSONArray z = r.getJSONArray(k); Face.Row w = new Face.Row(); w.k = z.getInt(0); w.n = z.optString(1); w.cc = z.optString(2); w.tm = z.optString(3); w.g = z.optInt(4, -1) >= 0 ? gs.get(z.getInt(4)) : ""; w.fav = z.optInt(5) == 1; w.e = z.optJSONArray(6); if (w.e != null) { long t = System.currentTimeMillis() / 1000; for (int y = 0; y < w.e.length(); y++) { JSONArray p = w.e.optJSONArray(y); if (p != null && p.optLong(0) <= t && p.optLong(1) > t) w.on = p.optString(2); } } l.add(w); }
            h.post(() -> f.rows(l, gs, cs)); log("list " + l.size());
        } catch (Throwable t) { log("list: " + t); }
    }
    private void ask(String what) { try { sendBroadcast(new Intent("app.drivecast.SITE_ASK").setPackage(from).putExtra("what", what), "app.drivecast.SITE"); } catch (Throwable ignored) { } }

    /** the phone's page is told that it is his turn (and whether a field waits for letters) */
    private void mine() { try { sendBroadcast(new Intent("app.drivecast.SITE_HAND").putExtra("on", hand.on() ? 1 : 0).putExtra("field", hand.typing() ? 1 : 0).putExtra("pw", secret ? 1 : 0).putExtra("pick", signing ? 0 : 1).putExtra("site", site()), "app.drivecast.SITE"); } catch (Throwable ignored) { } }

    // ---- 👆 the viewer's turn
    private boolean seenPage; private String coming() { return "🔑 أفتح صفحة الدخول في " + site() + "…\n\n📱 جوالك يصير لمس وكتابة:\nالريموت  ←  🔑 حساباتي"; }
    private void turn(boolean sign) {
        s.setActive(true); hit = null; signing = sign; typed = false; told = false; f.menu(false); f.list(false); f.gone(); if (seenPage) f.uncover(false); else { veil(coming()); h.postDelayed(() -> { if (hand.on()) f.uncover(false); }, 20000); }   // (words until the page has something on it: a small box takes its time)
        handAt = SystemClock.elapsedRealtime(); v.setFocusable(true); v.setFocusableInTouchMode(true); v.requestFocus();
        hand.show(sign ? "🔑 ادخل بحسابك في " + site() + " مرة وحدة   ·   📱 من ريموت الجوال: لمس وكتابة   ·   رجوع = خلّصت" : "👆 حط المؤشر على قناتك واضغط OK، ولما تشتغل: رجوع = أحفظها   ·   قنوات أكثر: انزل بالسهم لآخر الشاشة أو زر CH   ·   📱 أو من ريموت الجوال"); setup(); mine(); log(sign ? "signing in" : "by hand");
    }
    private void leave() { if (!hand.on()) return; hand.hide(); mine(); v.clearFocus(); v.setFocusable(false); v.setFocusableInTouchMode(false); handAt = SystemClock.elapsedRealtime(); }
    /** the press led nowhere else: the same page has to be pressed on the next time too */
    private boolean same(String u) { return base(u).equals(base(ep().optString("url"))); }
    private JSONObject hit; private String hitAt = "";
    private void learn(JSONObject m) {
        try { if (hit != null && (m.optJSONArray("sg") == null || m.getJSONArray("sg").length() == 0)) m.put("sg", hit.optJSONArray("sg")).put("press", hit.optString("t")).put("all", hit.optJSONArray("all")); } catch (JSONException ignored) { } hit = null;
        boolean blind = m.optInt("blind") == 1, none = m.optJSONArray("sg") == null || m.optJSONArray("sg").length() == 0;
        if (blind && none && same(m.optString("u"))) { log("by hand: nothing was pressed"); leave(); Toast.makeText(this, "ما ضغطت أي قناة، فما حفظت شي", Toast.LENGTH_LONG).show(); open(); return; }
        String u = m.optString("u"), t = m.optString("press"); log("by hand: " + place(u) + " «" + t + "»" + (blind ? " (its picture not seen from here)" : ""));
        if (!ep().has("want") && web(u)) try { kept().edit().putString(key(), new JSONObject().put("u", u).put("press", u.replaceAll("#dcsite.*", "").equals(ep().optString("url").replaceAll("#dcsite.*", "")) ? t : "").put("sg", same(u) && m.optJSONArray("sg") != null ? m.getJSONArray("sg") : new JSONArray()).toString()).apply(); } catch (JSONException ignored) { }
        else { JSONArray a = m.optJSONArray("all"), b = new JSONArray(); for (int k = a == null ? 0 : Math.max(0, a.length() - 4); a != null && k < a.length(); k++) if (PLAY.matcher(a.optString(k)).find()) b.put(a.optString(k)); if (b.length() > 0) kept().edit().putString("nudge:" + ep().optString("site"), b.toString()).apply(); }   // a match: its page is new every time, what he pressed on it is not
        leave(); if (blind) { stay = false; plays = false; Toast.makeText(this, "👍 حفظت القناة — أفتحها الحين بنفسي", Toast.LENGTH_LONG).show(); loaded = ""; open(); return; } step = 99; picked = chosen = sure = true; setup(); up(); Toast.makeText(this, "👍 حفظت الطريقة — المرة الجاية تفتح بنفسها", Toast.LENGTH_LONG).show();
    }
    @Override public void press(float x, float y) { long t = SystemClock.uptimeMillis(); for (int a : new int[] { MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP }) { MotionEvent e = MotionEvent.obtain(t, t + (a == MotionEvent.ACTION_DOWN ? 0 : 60), a, x, y, 0); e.setSource(InputDevice.SOURCE_TOUCHSCREEN); v.dispatchTouchEvent(e); e.recycle(); } }
    @Override public void over(float x, float y) { }
    /** the list under the pointer (a guide's channels are in a list of their own); where the page has none, the page */
    @Override public void scroll(int dy) { float[] at = hand.at(); int w = Math.max(1, v.getWidth()), q = Math.max(1, v.getHeight()); if (pop != null || port == null) { pan(dy); return; } try { post(port, "roll", new JSONObject().put("x", at[0] / w).put("y", at[1] / q).put("y2", dy / (double) q)); } catch (JSONException e) { pan(dy); } }
    private void pan(int dy) { GeckoSession q = pop != null ? pop : s; q.getPanZoomController().scrollBy(ScreenLength.zero(), ScreenLength.fromPixels(dy)); }
    @Override public void type(String t) {
        if (!typed) { typed = true; setup(); } SessionTextInput q = (pop != null ? pop : s).getTextInput(); KeyEvent[] l = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(t.toCharArray()); if (l == null) { post(port, "ins", t); return; }
        for (KeyEvent e : l) if (e.getAction() == KeyEvent.ACTION_DOWN) q.onKeyDown(e.getKeyCode(), e); else q.onKeyUp(e.getKeyCode(), e);
    }
    @Override public void key(int c) { typed = true; SessionTextInput q = (pop != null ? pop : s).getTextInput(); q.onKeyDown(c, new KeyEvent(KeyEvent.ACTION_DOWN, c)); q.onKeyUp(c, new KeyEvent(KeyEvent.ACTION_UP, c)); if (c == KeyEvent.KEYCODE_ENTER) setup(); }
    /** through, he says. He wrote something: he is believed at once; the site is then asked, and only its own form says otherwise */
    @Override public void done() { if (pop != null) { unpop(); return; } if (link) { if (typed) said("in"); linked(); return; } if (!signing) { post(port, "fin", 1); h.postDelayed(() -> { if (hand.on()) { leave(); open(); } }, 1800); return; } leave(); open(); }

    // ---- the remote: the channel player's own keys
    /** ▲▼ : the match after / before, on the carrier it was left on; with one match, its carriers; a channel: the one after / before */
    private void step(int by) {
        bad = 0; if (cur == null) return; if (cur.m != null) {
            int n = ring.size(); if (n < 2) { if (cur.m.l.size() < 2) { f.flash("⚽ ما فيه مباراة مباشرة ثانية الحين · OK لبقية القنوات", 2500); return; } side(by); return; }
            Match m = ring.get((ring.indexOf(cur.m) + by + n) % n); Integer at = left.get(m.k); Ent e = m.l.get(0); if (at != null) for (Ent x : m.l) if (x.i == at) e = x; to(e, true); return; }
        int p = zap.indexOf(cur), q = p + by; if (!home && zap.size() > 1) q = (q + zap.size()) % zap.size(); if (p >= 0 && q >= 0 && q < zap.size()) { if (zap.get(q) != cur) to(zap.get(q), true); } else back("zap:" + by);
    }
    /** ◀▶ : the match's next carrier */
    private void side(int by) {
        if (cur == null || cur.m == null) { f.guide(cur == null ? null : cur.e); f.show(6000); return; } bad = 0; int c = cur.m.l.size(); if (c < 2) { f.flash("⚽ هذا الناقل الوحيد لهالمباراة · ▲▼ لمباراة ثانية", 2500); return; } to(cur.m.l.get((cur.c + by + c) % c), true);
    }
    /** a channel chosen in the list */
    void go(Face.Row r) { to(near(r.k), true); }
    /** any channel of the lists: one of those round the page, else what the list says of it (DriveCast's own player plays it) */
    private Ent near(int k) { Ent e = find(k); if (e != null) return e; e = new Ent(); e.i = k; e.l = e.cm = ""; Face.Row r = f.row(k); e.n = r == null ? "" : r.n; e.g = r == null ? "" : r.g; e.e = r == null ? null : r.e; return e; }
    private void hush() { tell("pause", 1); }
    /** another one: a page is opened here, in the engine that is already up; anything else is DriveCast's own player's. Either way its name and its picture are on the screen at once */
    private void to(Ent e, boolean mine) {
        if (cur != null && e.i != cur.i) prev = cur.i; cur = e; cuts = 0; now = ""; behind = null; if (e.m != null) left.put(e.m.k, e.i); f.list(false); f.menu(false); h.removeCallbacks(slow); if (mine) bad = 0;
        if (e.it != null) { eps = new JSONArray().put(e.it); i = 0; if (ext != null) open(); else dress(); return; }
        hush(); plays = false; dress(); back("go:" + e.i);
    }
    private void recall() { if (prev < 0 || prev == playing()) f.flash("ما فيه قناة سابقة بعد", 2500); else to(near(prev), true); }
    /** what is not here (another channel, the guide, the groups, the search) is DriveCast's player's: it opens where he asked, with the picture as it stood behind it. A place left for good is let go of first */
    void back(String what) {
        if (leaving) return; if (!home) { finish(); return; } leaving = true; h.removeCallbacks(slow); boolean pic = plays && !what.matches("(go|zap|num):.*|fail.*"); boolean[] sent = { false };
        java.util.function.Consumer<Bitmap> go = b -> { if (sent[0] || isFinishing()) return; sent[0] = true; Intent n = new Intent().setClassName(from, "app.drivecast.tv.PlayerActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra("resume", what).putExtra("at", playing()).putExtra("prev", prev).putExtra("bad", bad);
            try { if (b != null) { Bitmap c = Bitmap.createScaledBitmap(b, 800, Math.max(1, 800 * b.getHeight() / Math.max(1, b.getWidth())), true); java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); c.compress(Bitmap.CompressFormat.JPEG, 72, o); if (o.size() < 400_000) n.putExtra("still", o.toByteArray()); } } catch (Throwable t) { log("still: " + t); }
            try { startActivity(n, android.app.ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()); h.postDelayed(this::finish, 3000); } catch (Throwable t) { log("back: " + t); finish(); } };
        if (!pic) { go.accept(null); return; } h.postDelayed(() -> go.accept(null), 700); try { v.capturePixels().accept(b -> h.post(() -> go.accept(b)), e -> h.post(() -> go.accept(null))); } catch (Throwable t) { go.accept(null); }
    }
    private void episode(int by) { int k = i + by; if (k < 0 || k >= eps.length()) { f.flash(by > 0 ? "هذي آخر حلقة موجودة" : "هذي أول حلقة", 2500); return; } report(); i = k; again = 0; open(); }
    private void pause(boolean p) { if (!plays || ad) return; paused = p; tell("pause", p ? 1 : 0); f.state(true, p, false, tall); if (!live) f.where(pos, dur); f.show(p ? 0 : 3000); }
    // ◀▶ in an episode: a tap 10 s, taps close together step further; held, one step every ~0.4 s (PlayerActivity: vodWind)
    private static final int[] STEPS = { 10, 10, 30, 60, 120, 300 }; private int vix; private long vat;
    private void wind(boolean on, KeyEvent e) { if (!plays || ad || dur <= 0) return; long t = System.currentTimeMillis(); int rc = e.getRepeatCount(); if (rc == 0) { vix = t - vat < 1500 ? Math.min(STEPS.length - 1, vix + 1) : 0; vat = t; } else if (rc % 4 != 0) return; else vix = Math.max(1, vix); pos = Math.max(0, Math.min(dur - 5, pos + (on ? 1 : -1) * STEPS[vix])); aim = true; h.removeCallbacks(seek); h.postDelayed(seek, 420); f.where(pos, dur); f.show(paused ? 0 : 3000); }
    private boolean aim; private final Runnable seek = () -> { aim = false; tell("to", pos); };   // the place he stopped at only: the page's player loses its way when it is moved ten times in a second
    private static final String[] FITS = { "كامل", "يملى الشاشة", "ممطوط" }; private int fit;
    private void size() { fit = (fit + 1) % 3; tell("fit", fit); f.flash("حجم الصورة: " + FITS[fit] + "  ▶ مطوّلاً", 2500); }

    /** OK held: what can be done with this one. What concerns the page itself is here and nowhere else */
    private void options() {
        List<String> l = new ArrayList<>(); List<Runnable> a = new ArrayList<>(); String w = site();
        if (!live) { l.add("⏮  من البداية"); a.add(() -> { pos = 0; tell("to", 0); f.where(0, dur); f.show(3000); }); if (i + 1 < eps.length()) { l.add("⏭  الحلقة التالية"); a.add(() -> episode(1)); } }
        if (live && home) { l.add("📺  قائمة القنوات"); a.add(() -> { whole(); f.list(true); }); l.add("⚽  المباريات الآن"); a.add(() -> back("red")); l.add("📅  دليل البرامج"); a.add(() -> back("back")); if (prev >= 0 && prev != playing()) { String b = near(prev).n; l.add("⏮  القناة السابقة" + (b.isEmpty() ? "" : ": " + b)); a.add(this::recall); } }
        l.add("📐  حجم الصورة: " + FITS[fit]); a.add(this::size); l.add("🔁  أعد التشغيل"); a.add(this::open); if (live) { l.add("👆  أشغّلها بالمؤشر"); a.add(() -> turn(false)); l.add("🔑  حسابي في " + w); a.add(() -> turn(true)); }
        Intent ap = live ? app() : null; if (ap != null) { l.add("📺  في تطبيق " + w); a.add(() -> { try { startActivity(ap); } catch (Throwable t) { log("app: " + t); } }); } f.menu("☰  " + (live ? title() : ep().optString("name")), "", l, a, false);
    }
    private boolean okD, okH, lrH; private int lrC; private String digits = ""; private final Runnable jump = () -> { String t = digits; digits = ""; f.digits(""); if (!t.isEmpty()) back("num:" + t); };
    private void tap() {
        if (f.goalUntil > System.currentTimeMillis() || offer > System.currentTimeMillis()) { offer = 0; f.goalOff(); back("offer"); return; } if (paused && plays) { pause(false); return; } if (!live) { if (told && !plays) { again = 0; open(); } else pause(true); return; } if (cur != null && (home || zap.size() > 1)) { whole(); f.list(true); } else f.show(6000);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (hand.on()) return hand.on(e) || super.dispatchKeyEvent(e); if (f == null || leaving) return true;
        int c = e.getKeyCode(), rc = e.getRepeatCount(); boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && rc == 0, ok = c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER, lr = c == KeyEvent.KEYCODE_DPAD_LEFT || c == KeyEvent.KEYCODE_DPAD_RIGHT, right = c == KeyEvent.KEYCODE_DPAD_RIGHT, bk = c == KeyEvent.KEYCODE_BACK || c == KeyEvent.KEYCODE_ESCAPE;
        if (!down) {
            if (ok && okD) { okD = false; if (!okH && !f.asking() && !f.listed()) tap(); } else if (lr && lrC == c) { lrC = 0; if (!lrH && !f.asking() && !f.listed()) side(right ? 1 : -1); } else if (!ok && !lr && !bk) return super.dispatchKeyEvent(e); return true;
        }
        if (f.asking() && f.menuKey(c, e)) return true; if (f.listed() && f.listKey(c, e)) return true;
        if (ok) { if (first) { okD = true; okH = false; } else if (okD && !okH && (rc >= 5 || e.isLongPress())) { okH = true; options(); } return true; }
        if (bk) { if (!first) return true; if (f.goalUntil > System.currentTimeMillis()) { f.goalOff(); return true; } if (live && home) back("back"); else finish(); return true; }
        if (lr) { if (!live) { wind(right, e); return true; } if (first) { lrC = c; lrH = false; } else if (lrC == c && !lrH && (rc >= 4 || e.isLongPress())) { lrH = true; if (right) size(); else recall(); } return true; }
        if (c >= KeyEvent.KEYCODE_0 && c <= KeyEvent.KEYCODE_9) { if (!first || !home) return true; digits += (c - KeyEvent.KEYCODE_0); f.digits(digits); h.removeCallbacks(jump); h.postDelayed(jump, digits.length() >= 3 ? 600 : 1300); return true; }
        switch (c) {
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_MEDIA_NEXT: if (first) { if (live) step(1); else episode(1); } return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_MEDIA_PREVIOUS: if (first) { if (live) step(-1); else episode(-1); } return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_SPACE: if (first) pause(!paused); return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY: if (first) pause(false); return true; case KeyEvent.KEYCODE_MEDIA_PAUSE: if (first) pause(true); return true; case KeyEvent.KEYCODE_MEDIA_STOP: finish(); return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: case KeyEvent.KEYCODE_MEDIA_REWIND: if (!live) wind(c == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, e); else if (first) step(c == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ? 1 : -1); return true;
            case KeyEvent.KEYCODE_LAST_CHANNEL: case KeyEvent.KEYCODE_POUND: case KeyEvent.KEYCODE_PROG_YELLOW: if (first && live) recall(); return true; case KeyEvent.KEYCODE_STAR: if (first && live) back("offer"); return true;
            case KeyEvent.KEYCODE_INFO: f.show(6000); return true; case KeyEvent.KEYCODE_MENU: if (first) { if (live) f.show(12000); else options(); } return true;
            case KeyEvent.KEYCODE_PROG_RED: if (first && live) back("red"); return true; case KeyEvent.KEYCODE_PROG_GREEN: case KeyEvent.KEYCODE_GUIDE: if (first && live) back("green"); return true; case KeyEvent.KEYCODE_PROG_BLUE: case KeyEvent.KEYCODE_SEARCH: if (first && live) back("blue"); return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed() { if (hand.on()) return; if (live && home) back("back"); else finish(); }

    // ---- 📺 HOME: the picture goes on in a corner over the home, as a channel's does
    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint(); if (!pip || !plays || paused || leaving || hand.on() || !getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return;
        try { enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16, 9)).build()); } catch (Throwable t) { log("pip: " + t); }
    }
    @Override public void onPictureInPictureModeChanged(boolean on, android.content.res.Configuration c) { super.onPictureInPictureModeChanged(on, c); f.small(on); if (!on && !isFinishing()) f.show(3000); }
    @Override protected void onDestroy() { super.onDestroy(); if (f != null) f.end(); if (warm) try { s.close(); } catch (Throwable ignored) { } if (heardPhone) try { unregisterReceiver(phone); } catch (Throwable ignored) { } }
    /** 🪶 left: the engine goes at once, whatever room the TV has. Kept for half an hour (v16, 1 Jan) it went on using most of a processor's core and hundreds of MB behind the channel, the episode or Stremio's film that came after it */
    private boolean warm;
    // left in any way: where it stopped is told, and the engine's memory goes back to the TV at once — but a sign-in made a moment ago is first written down by the engine
    @Override protected void onStop() {
        super.onStop(); h.removeCallbacksAndMessages(null); report(); if (live) logs(); if (!leaving) ask("bye"); if (hand != null && hand.on()) { hand.hide(); mine(); } finish(); try { if (pop != null) pop.close(); if (s != null) { s.setActive(false); s.loadUri("about:blank"); } } catch (Throwable ignored) { }
        exitIn(link || handAt > 0 && SystemClock.elapsedRealtime() - handAt < 20000 ? 7000 : 300);   // (what a site keeps of his signing in is written down first)
    }
}
