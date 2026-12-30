package app.drivecast.site;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import org.json.*;
import org.mozilla.geckoview.*;

/**
 * 📺 Shahid's free episodes on a TV whose own browser is too old for Shahid: Shahid's page, as it is, in a current Firefox engine.
 * DriveCast TV opens it with «eps» [{url,name,st}] and «i», and hears where each episode stopped (app.drivecast.SITE_POS).
 * OK pause · ◀▶ 10 s · ▲▼ the strip of episodes (◀▶ choose, OK open) · Back leaves. Shahid's advertisements play as they are.
 */
public class Main extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private JSONArray eps; private int i, sel; private long pos, dur, sent; private boolean plays, ad, paused;
    private GeckoSession s; private WebExtension.Port port;
    private LinearLayout bar, row; private HorizontalScrollView strip; private TextView name, time; private ProgressBar line; private int d;
    private final Runnable hide = () -> { bar.setVisibility(View.GONE); strip.setVisibility(View.GONE); };
    private final Runnable slow = () -> { if (!plays) { say("⛔ شاهد ما شغّل الحلقة · اختر حلقة ثانية", 0); episodes(); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { eps = new JSONArray(getIntent().getStringExtra("eps")); i = getIntent().getIntExtra("i", 0); eps.getJSONObject(i); } catch (Exception e) { finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this); GeckoView v = new GeckoView(this); v.setFocusable(false); v.coverUntilFirstPaint(Color.BLACK); root.addView(v);
        d = Math.max(1, (int) getResources().getDisplayMetrics().density);
        bar = new LinearLayout(this); bar.setOrientation(LinearLayout.VERTICAL); bar.setPadding(32 * d, 14 * d, 32 * d, 18 * d); bar.setBackgroundColor(0xCC0B0F16); bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        name = text(20, Color.WHITE); time = text(15, 0xFFB8C2D0);
        line = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); line.setMax(1000); line.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row = new LinearLayout(this); strip = new HorizontalScrollView(this); strip.setHorizontalScrollBarEnabled(false); strip.addView(row); strip.setVisibility(View.GONE);
        for (int k = 0; k < eps.length(); k++) {
            TextView t = text(16, Color.WHITE); t.setText(eps.optJSONObject(k).optString("name").replaceAll("^.* · ", "")); t.setPadding(18 * d, 9 * d, 18 * d, 9 * d);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(5 * d, 8 * d, 5 * d, 8 * d); row.addView(t, p);
        }
        bar.addView(name); bar.addView(time); bar.addView(line, new LinearLayout.LayoutParams(-1, 6 * d)); bar.addView(strip);
        root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); setContentView(root);

        GeckoRuntime rt = GeckoRuntime.create(this);
        s = new GeckoSession(new GeckoSessionSettings.Builder().userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP).viewportMode(GeckoSessionSettings.VIEWPORT_MODE_DESKTOP).build());
        s.setPermissionDelegate(new GeckoSession.PermissionDelegate() {   // sound and protected video only; no place, no notifications
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession q, ContentPermission p) {
                return GeckoResult.fromValue(p.permission == PERMISSION_MEDIA_KEY_SYSTEM_ACCESS || p.permission == PERMISSION_AUTOPLAY_AUDIBLE || p.permission == PERMISSION_AUTOPLAY_INAUDIBLE ? ContentPermission.VALUE_ALLOW : ContentPermission.VALUE_DENY);
            }
        });
        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onCrash(GeckoSession q) { Log.e("DCS", "page crashed"); finish(); }
            @Override public void onKill(GeckoSession q) { Log.e("DCS", "page killed"); finish(); }
        });
        s.open(rt); v.setSession(s);
        rt.getWebExtensionController().ensureBuiltIn("resource://android/assets/dc/", "dc@drivecast.app").accept(x -> h.post(() -> {
            s.getWebExtensionController().setMessageDelegate(x, new WebExtension.MessageDelegate() {
                @Override public void onConnect(WebExtension.Port p) {
                    port = p; tell("from", ep().optLong("st") / 1000);
                    p.setDelegate(new WebExtension.PortDelegate() {
                        @Override public void onPortMessage(Object m, WebExtension.Port q) { if (q == port && m instanceof JSONObject) heard((JSONObject) m); }
                        @Override public void onDisconnect(WebExtension.Port q) { if (q == port) port = null; }
                    });
                }
            }, "dc");
            open();
        }), e -> { Log.e("DCS", "script: " + e); h.post(this::finish); });
    }
    private TextView text(int sp, int color) { TextView t = new TextView(this); t.setTextSize(sp); t.setTextColor(color); return t; }
    private JSONObject ep() { JSONObject o = eps.optJSONObject(i); return o == null ? new JSONObject() : o; }
    private void open() {
        String u = ep().optString("url"); if (!u.startsWith("https://shahid.mbc.net/")) { finish(); return; }
        pos = dur = sent = 0; plays = ad = paused = false; port = null; strip.setVisibility(View.GONE); say("📺 أفتح الحلقة من شاهد…", 0);
        s.loadUri(u.replaceAll("#.*", "")); h.removeCallbacks(slow); h.postDelayed(slow, 60000);
    }
    /** the page's word every second: {t, d, p: paused, ad, end} */
    private void heard(JSONObject m) {
        boolean was = ad; ad = m.optBoolean("ad");
        if (ad) { h.removeCallbacks(slow); if (!was) say("إعلان من شاهد", 3000); return; }
        if (m.optLong("d") <= 0) return;
        pos = m.optLong("t"); dur = m.optLong("d"); paused = m.optBoolean("p");
        if (!plays && !paused && pos > 0) { plays = true; h.removeCallbacks(slow); say(null, 4000); } else if (plays && bar.getVisibility() == View.VISIBLE) fill(null);
        if (m.optBoolean("end")) { pos = dur; report(); if (i + 1 < eps.length()) { i++; open(); } else finish(); }
        else if (SystemClock.elapsedRealtime() - sent > 15000) report();
    }
    private void report() {
        if (dur <= 0 || !plays) return; sent = SystemClock.elapsedRealtime();
        sendBroadcast(new Intent("app.drivecast.SITE_POS").putExtra("url", ep().optString("url")).putExtra("pos", pos * 1000).putExtra("dur", dur * 1000), "app.drivecast.SITE");
        try { ep().put("st", pos >= dur * .92 ? 0 : pos * 1000); } catch (JSONException ignored) { }
    }
    private void tell(String k, long v) { try { if (port != null) port.postMessage(new JSONObject().put(k, v)); } catch (JSONException ignored) { } }
    private static String clock(long t) { return t >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60) : String.format(Locale.ROOT, "%d:%02d", t / 60, t % 60); }
    private void fill(String note) {
        name.setText(ep().optString("name")); time.setText(note != null ? note : (paused ? "⏸ " : "") + clock(pos) + " / " + clock(dur) + "   ·   ▼ الحلقات"); line.setProgress(dur > 0 ? (int) (pos * 1000 / dur) : 0);
    }
    private void say(String note, int ms) { fill(note); bar.setVisibility(View.VISIBLE); h.removeCallbacks(hide); if (ms > 0) h.postDelayed(hide, ms); }
    private void episodes() { sel = i; strip.setVisibility(View.VISIBLE); pick(0); }
    private void pick(int by) {
        sel = Math.max(0, Math.min(eps.length() - 1, sel + by));
        for (int k = 0; k < row.getChildCount(); k++) { TextView t = (TextView) row.getChildAt(k); t.setBackgroundColor(k == sel ? Color.WHITE : k == i ? 0xFF1F8A70 : 0x33FFFFFF); t.setTextColor(k == sel ? Color.BLACK : Color.WHITE); }
        View c = row.getChildAt(sel); strip.post(() -> strip.smoothScrollTo(c.getLeft() - (strip.getWidth() - c.getWidth()) / 2, 0));
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && e.getRepeatCount() == 0, list = strip.getVisibility() == View.VISIBLE; int hold = plays && !paused ? 6000 : 0;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (first && list) { strip.setVisibility(View.GONE); if (sel != i || !plays) { report(); i = sel; open(); } else say(null, 1500); }
                else if (first && plays && !ad) { paused = !paused; tell("pause", paused ? 1 : 0); say(null, paused ? 0 : 3000); } return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
                boolean right = e.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT;
                if (down && list) { pick(right ? -1 : 1); say(plays ? null : time.getText().toString(), hold); }   // the strip reads from the right
                else if (down && plays && !ad) { pos = Math.max(0, Math.min(dur - 5, pos + (right ? 1 : -1) * (e.getRepeatCount() > 5 ? 30 : 10))); tell("to", pos); say(null, paused ? 0 : 3000); } return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                if (first) { if (list) strip.setVisibility(View.GONE); else episodes(); say(plays ? null : time.getText().toString(), hold); } return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed() { if (strip.getVisibility() == View.VISIBLE && plays) { hide.run(); return; } finish(); }
    // left in any way: where it stopped is told, and the engine's memory goes back to the TV at once
    @Override protected void onStop() { super.onStop(); report(); finish(); h.postDelayed(() -> System.exit(0), 300); }
}
