package app.drivecast.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.webkit.WebView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

/**
 * 📺 Inputs, like HDMI 1/2/3: this TV shows another DriveCast TV's screen (its /screen viewer, the same one as the phone's
 * «الشاشة واللمس») and every key of this TV's remote goes to that TV. The saved screens come from the phone remote's
 * screens bar (POST /screens). Back held, Home, or «هذا التلفزيون» in the list = back to this TV.
 */
public class InputActivity extends Activity {
    static volatile InputActivity live;
    private final java.util.concurrent.ExecutorService net = java.util.concurrent.Executors.newSingleThreadExecutor();
    private WebView web;
    private volatile String ip;
    private boolean longDone;
    private AlertDialog list;

    /** ↩︎ held (the TV's remote or the phone's): here the screens list; shown another TV or the list = back to this TV */
    static void toggle(Context c) { InputActivity a = live; if (a != null) a.finish(); else open(c, ""); }

    static void open(Context c, String ip) {
        c.startActivity(new Intent(c, InputActivity.class).putExtra("ip", ip == null ? "" : ip)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setFocusable(false);   // the keys are this activity's, sent on to the other TV (the viewer's own key handler would send them twice)
        web.setBackgroundColor(0xFF000000);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        setContentView(web);
        go(getIntent());
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); go(i); }
    @Override protected void onResume() { super.onResume(); live = this; }
    @Override protected void onPause() { if (live == this) live = null; super.onPause(); }
    @Override protected void onStop() { super.onStop(); finish(); }   // Home or another app: the other TV's stream stops
    @Override protected void onDestroy() { if (list != null) list.dismiss(); ip = null; java.net.HttpURLConnection c = pcm; if (c != null) new Thread(c::disconnect).start(); try { web.destroy(); } catch (Exception ignored) { } net.shutdownNow(); super.onDestroy(); }

    private void go(Intent i) {
        String to = i.getStringExtra("ip");
        if ("off".equals(to)) { finish(); return; }
        if (to == null || to.isEmpty()) pick(); else show(to);
    }

    /** the saved screens (all but this one) and «هذا التلفزيون» */
    void pick() {
        JSONArray l; try { l = new JSONArray(getSharedPreferences("ui", MODE_PRIVATE).getString("screens", "[]")); } catch (Exception e) { l = new JSONArray(); }
        String me = HomeActivity.lanIp();
        java.util.List<String> names = new java.util.ArrayList<>(), ips = new java.util.ArrayList<>();
        for (int k = 0; k < l.length(); k++) { JSONObject s = l.optJSONObject(k); if (s == null || s.optString("ip").equals(me) || s.optString("ip").isEmpty()) continue;
            names.add((s.optString("ip").equals(ip) ? "● " : "") + s.optString("n", s.optString("ip")) + "  ·  " + s.optString("ip")); ips.add(s.optString("ip")); }
        names.add("↩︎ هذا التلفزيون"); ips.add("");
        if (ips.size() == 1) Toast.makeText(this, "أضف الشاشات من ريموت الجوال (＋ شاشة)", Toast.LENGTH_LONG).show();
        if (list != null) list.dismiss();
        list = new AlertDialog.Builder(this).setTitle("📺 الشاشات").setItems(names.toArray(new String[0]), (d, w) -> { if (ips.get(w).isEmpty()) finish(); else show(ips.get(w)); })
            .setOnCancelListener(d -> { if (ip == null) finish(); }).show();
    }

    private void show(String to) {
        if (!to.matches("\\d{1,3}(\\.\\d{1,3}){3}")) { finish(); return; }
        ip = to;
        net.execute(() -> {   // its PIN, from itself (home Wi-Fi)
            String pin = null;
            try { pin = new JSONObject(http("GET", "/web", null)).optString("pin", null); } catch (Exception ignored) { }
            String p = pin;
            runOnUiThread(() -> {
                if (isFinishing() || !to.equals(ip)) return;
                if (p == null) { Toast.makeText(this, "ما وصلت لـ " + to + " — هالتلفزيون ما يشوفه على الشبكة (راوتر ثاني؟)", Toast.LENGTH_LONG).show(); ip = null; pick(); return; }
                web.loadUrl("http://" + to + ":8080/screen?pin=" + p + "&tv=1");
                sound(to, p);
            });
        });
    }

    /** 🔊 the other TV's sound here, at this TV's own volume (its own keeps playing at its own); again after a drop */
    private void sound(String to, String pin) {
        new Thread(() -> {
            int ch = android.media.AudioFormat.CHANNEL_OUT_STEREO, enc = android.media.AudioFormat.ENCODING_PCM_16BIT;
            while (to.equals(ip) && !isFinishing()) {
                android.media.AudioTrack t = null; java.net.HttpURLConnection c = null;
                try {
                    c = (java.net.HttpURLConnection) new java.net.URL("http://" + to + ":8080/screen.pcm?pin=" + pin).openConnection();
                    c.setConnectTimeout(3000); c.setReadTimeout(8000); pcm = c;
                    if (c.getResponseCode() != 200) throw new java.io.IOException("wait");
                    t = new android.media.AudioTrack.Builder()
                        .setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE).build())
                        .setAudioFormat(new android.media.AudioFormat.Builder().setEncoding(enc).setSampleRate(48000).setChannelMask(ch).build())
                        .setBufferSizeInBytes(Math.max(android.media.AudioTrack.getMinBufferSize(48000, ch, enc), 15360)).setTransferMode(android.media.AudioTrack.MODE_STREAM).build();
                    t.play();
                    try (java.io.InputStream in = c.getInputStream()) {
                        byte[] b = new byte[3840]; int n, odd = 0;
                        while (to.equals(ip) && !isFinishing() && (n = in.read(b, odd, b.length - odd)) > 0) { n += odd; odd = n % 4; t.write(b, 0, n - odd); if (odd > 0) System.arraycopy(b, n - odd, b, 0, odd); }
                    }
                } catch (Exception ignored) {
                } finally { if (t != null) { try { t.stop(); } catch (Exception ignored) { } t.release(); } if (c != null) c.disconnect(); }
                try { Thread.sleep(1500); } catch (InterruptedException e) { return; }
            }
        }, "input-sound").start();
    }
    private volatile java.net.HttpURLConnection pcm;

    private String http(String method, String path, String body) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("http://" + ip + ":8080" + path).openConnection();
        c.setConnectTimeout(2500); c.setReadTimeout(4000); c.setRequestMethod(method);
        if (body != null) { c.setDoOutput(true); c.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8)); }
        try (java.io.InputStream in = c.getInputStream()) { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); return o.toString("UTF-8"); }
        finally { c.disconnect(); }
    }

    /** a key for the other TV, as the phone remote names it (up, ok, back, volup, «long ok»…) */
    void send(String k) { if (ip == null) return; net.execute(() -> { try { http("POST", "/key", k); } catch (Exception ignored) { } }); }

    static String keyName(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: return "up";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "down";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "left";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "right";
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: return "ok";
            case KeyEvent.KEYCODE_BACK: return "back";
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE: return "play";
            case KeyEvent.KEYCODE_MEDIA_NEXT: return "next";
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: return "prev";
            case KeyEvent.KEYCODE_CHANNEL_UP: return "chup";
            case KeyEvent.KEYCODE_CHANNEL_DOWN: return "chdown";
            case KeyEvent.KEYCODE_MENU: return "menu";
        }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) return String.valueOf(code - KeyEvent.KEYCODE_0);
        return null;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        String k = keyName(e.getKeyCode());
        if (k == null || ip == null) return super.dispatchKeyEvent(e);
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k.equals("back") || k.equals("ok")) {   // sent on release; held: Back = back to this TV, OK = «long ok» (the menus)
            if (down && e.getRepeatCount() == 0) longDone = false;
            else if (down && !longDone && e.getRepeatCount() >= 8) { longDone = true; if (k.equals("back")) finish(); else send("long ok"); }
            else if (!down && !longDone) send(k);
            return true;
        }
        if (down) send(k);   // arrows, volume…: each repeat too, like holding the button
        return true;
    }
    @Override public void onBackPressed() { if (ip == null) super.onBackPressed(); else send("back"); }   // the box's IR guard hands Back over as a global action
}
