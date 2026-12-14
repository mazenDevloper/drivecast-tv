package app.drivecast.tv;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 📺 Inputs, like HDMI 1/2/3: this TV shows another DriveCast TV's screen (its /screen viewer, the same one as the phone's
 * «الشاشة واللمس») and every key of this TV's remote goes to that TV. The saved screens come from the phone remote's
 * screens bar (POST /screens). The list is cards: each one holds the last picture of that screen (taken as the list opens,
 * or as we leave it). Back held, Home, or «هذا التلفزيون» = back to this TV.
 */
public class InputActivity extends Activity {
    static volatile InputActivity live;
    private final java.util.concurrent.ExecutorService net = java.util.concurrent.Executors.newSingleThreadExecutor();
    private WebView web;
    private FrameLayout root;
    private HorizontalScrollView cardsScroll;
    private LinearLayout cardsRow;
    private volatile String ip;
    private boolean longDone;
    private boolean cardsOn;
    private int sel;
    private final List<String> cardIps = new ArrayList<>();
    private final List<String> cardNames = new ArrayList<>();
    private final List<ImageView> cardImgs = new ArrayList<>();
    private volatile int liveGen;   // 📺 the cards' live pictures: a new list (or the list closed) stops the old ones

    /** ↩︎ held (the TV's remote or the phone's): here the screens list; shown another TV or the list = back to this TV */
    static void toggle(Context c) { InputActivity a = live; if (a != null) a.finish(); else open(c, ""); }

    static void open(Context c, String ip) {
        if (ip != null && !ip.isEmpty()) { start(c, ip); return; }
        // the list's first card is this TV's picture: taken from the screen that is on now, before this list covers it
        Window w = topWindow();
        if (w == null) { start(c, ""); return; }
        Snap.take(w, c, "self", () -> start(c, ""));
    }

    private static void start(Context c, String ip) {
        c.startActivity(new Intent(c, InputActivity.class).putExtra("ip", ip == null ? "" : ip)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    /** the window of the screen on now: the player's, else the home's */
    private static Window topWindow() {
        PlayerActivity p = PlayerActivity.live; if (p != null) return p.getWindow();
        HomeActivity h = HomeActivity.alive; if (h != null) return h.getWindow();
        return null;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new FrameLayout(this);
        web = new WebView(this);
        web.setFocusable(false);   // the keys are this activity's, sent on to the other TV (the viewer's own key handler would send them twice)
        web.setBackgroundColor(0xFF000000);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cardsScroll = new HorizontalScrollView(this);
        cardsScroll.setHorizontalScrollBarEnabled(false);
        cardsScroll.setBackgroundColor(0xE6000000);
        cardsScroll.setVisibility(View.GONE);
        cardsRow = new LinearLayout(this);
        cardsRow.setOrientation(LinearLayout.HORIZONTAL);
        cardsRow.setGravity(Gravity.CENTER_VERTICAL);
        cardsRow.setPadding(dp(24), dp(20), dp(24), dp(20));
        cardsScroll.addView(cardsRow, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(cardsScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        go(getIntent());
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); go(i); }
    @Override protected void onResume() { super.onResume(); live = this; }
    @Override protected void onPause() { if (live == this) live = null; super.onPause(); }
    @Override protected void onStop() { super.onStop(); finish(); }   // Home or another app: the other TV's stream stops
    @Override protected void onDestroy() {
        ip = null; liveGen++; java.net.HttpURLConnection c = pcm; if (c != null) new Thread(c::disconnect).start();
        try { web.destroy(); } catch (Exception ignored) { }
        net.shutdownNow(); super.onDestroy();
    }

    private void go(Intent i) {
        String to = i.getStringExtra("ip");
        if ("off".equals(to)) { finish(); return; }
        if (to == null || to.isEmpty()) pick(); else show(to);
    }

    /** the cards: the saved screens (all but this one), then «هذا التلفزيون»; each with its last picture */
    void pick() {
        // leaving another TV: its picture is kept first, while its screen is still under the cards
        if (ip != null && !ip.isEmpty()) { String k = ip; Snap.take(getWindow(), this, k, this::showCards); }
        else showCards();
    }

    private void showCards() {
        if (isFinishing()) return;
        JSONArray l; try { l = new JSONArray(getSharedPreferences("ui", MODE_PRIVATE).getString("screens", "[]")); } catch (Exception e) { l = new JSONArray(); }
        String me = HomeActivity.lanIp();
        cardIps.clear(); cardNames.clear();
        for (int k = 0; k < l.length(); k++) { JSONObject s = l.optJSONObject(k); if (s == null || s.optString("ip").equals(me) || s.optString("ip").isEmpty()) continue;
            cardIps.add(s.optString("ip")); cardNames.add(s.optString("n", s.optString("ip"))); }
        cardIps.add(""); cardNames.add("هذا التلفزيون");
        if (cardIps.size() == 2) Toast.makeText(this, "أضف الشاشات من ريموت الجوال (＋ شاشة)", Toast.LENGTH_LONG).show();
        cardsRow.removeAllViews(); cardImgs.clear();
        int cw = (getResources().getDisplayMetrics().widthPixels - dp(48) - dp(60)) / 3;   // three full cards on the screen (margins included), more to the side
        for (int k = 0; k < cardIps.size(); k++) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cw, ViewGroup.LayoutParams.WRAP_CONTENT); lp.setMargins(dp(10), 0, dp(10), 0); cardsRow.addView(card(k, cw), lp); }
        sel = Math.max(0, cardIps.indexOf(ip == null ? "" : ip));
        if (sel < 0 || sel >= cardIps.size()) sel = 0;
        cardsScroll.setVisibility(View.VISIBLE); cardsOn = true; web.setVisibility(View.INVISIBLE);
        paint(); live();
    }

    /** 📺 every other TV's card shows its screen live (its /screen.jpg about twice a second, each TV on its own thread) */
    private void live() {
        int g = ++liveGen;
        for (int k = 0; k < cardIps.size(); k++) { String to = cardIps.get(k); ImageView iv = cardImgs.get(k); if (to.isEmpty()) continue;
            new Thread(() -> { String pin = null;
                while (g == liveGen && !isFinishing()) {
                    try {
                        if (pin == null) pin = new JSONObject(new String(get(to, "/web"), StandardCharsets.UTF_8)).optString("pin", null);
                        byte[] j = get(to, "/screen.jpg?pin=" + pin);
                        BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 2;   // a card is a third of the screen
                        Bitmap b = BitmapFactory.decodeByteArray(j, 0, j.length, o);
                        if (b != null) runOnUiThread(() -> { if (g == liveGen) iv.setImageBitmap(b); });
                        Thread.sleep(b == null ? 1000 : 450);   // null: its capture is still starting
                    } catch (Exception e) { try { Thread.sleep(2500); } catch (InterruptedException ie) { return; } }
                } }, "card-live").start(); }
    }
    private static byte[] get(String to, String path) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("http://" + to + ":8080" + path).openConnection();
        c.setConnectTimeout(2500); c.setReadTimeout(4000);
        try (java.io.InputStream in = c.getInputStream()) { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); return o.toByteArray(); }
        finally { c.disconnect(); }
    }

    /** one card: rounded, its picture on top, the name and IP under it (● = the screen on now) */
    private View card(int k, int cw) {
        String ipK = cardIps.get(k);
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setClipToOutline(true);
        c.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(22)); } });
        c.setTag(k);
        ImageView img = new ImageView(this); img.setScaleType(ImageView.ScaleType.CENTER_CROP); img.setBackgroundColor(0xFF1B2330);
        File f = Snap.file(this, ipK.isEmpty() ? "self" : ipK);
        Bitmap bm = f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
        if (bm != null) img.setImageBitmap(bm); else { img.setImageDrawable(null); }
        c.addView(img, new LinearLayout.LayoutParams(cw, cw * 9 / 16)); cardImgs.add(img);
        TextView t = new TextView(this); t.setTextColor(Color.WHITE); t.setTextSize(18); t.setGravity(Gravity.CENTER); t.setSingleLine(true);
        boolean onNow = ipK.isEmpty() ? (ip == null || ip.isEmpty()) : ipK.equals(ip);
        t.setText((onNow ? "● " : "") + cardNames.get(k) + (ipK.isEmpty() ? "" : "  ·  " + ipK));
        t.setPadding(dp(8), dp(10), dp(8), dp(10)); t.setBackgroundColor(0xFF121A26);
        c.addView(t, new LinearLayout.LayoutParams(cw, ViewGroup.LayoutParams.WRAP_CONTENT));
        return c;
    }

    /** the selected card gets the blue frame; the cards scroll to keep it in view */
    private void paint() {
        for (int k = 0; k < cardsRow.getChildCount(); k++) {
            View c = cardsRow.getChildAt(k);
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(22)); g.setColor(0xFF121A26);
            g.setStroke(k == sel ? dp(4) : dp(1), k == sel ? 0xFF3DA5FF : 0x33FFFFFF);
            c.setBackground(g);
            c.setScaleX(k == sel ? 1.04f : 1f); c.setScaleY(k == sel ? 1.04f : 1f);
        }
        View s = cardsRow.getChildCount() > sel ? cardsRow.getChildAt(sel) : null;
        if (s != null) cardsScroll.smoothScrollTo(Math.max(0, s.getLeft() - dp(24) - (cardsScroll.getWidth() - s.getWidth()) / 2), 0);
    }

    private void hideCards() { liveGen++; cardsOn = false; cardsScroll.setVisibility(View.GONE); web.setVisibility(View.VISIBLE); }

    private void choose(int k) {
        String to = cardIps.get(k);
        if (to.isEmpty()) { finish(); return; }   // «هذا التلفزيون»: back to this TV
        hideCards(); show(to);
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
        try (java.io.InputStream in = c.getInputStream()) { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); return new String(o.toByteArray(), StandardCharsets.UTF_8); }
        finally { c.disconnect(); }
    }

    /** a key for the other TV, as the phone remote names it (up, ok, back, volup, «long ok»…) */
    boolean listOpen() { return cardsOn; }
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
        if (e.getKeyCode() == KeyEvent.KEYCODE_MENU) { if (e.getAction() == KeyEvent.ACTION_UP) finish(); return true; }   // 📺 Menu: back to this TV
        String k = keyName(e.getKeyCode());
        if (cardsOn) {   // the cards: left/right move, OK picks, Back closes the list (this TV's keys are not sent anywhere)
            if (e.getAction() != KeyEvent.ACTION_DOWN || k == null) return true;
            if (k.equals("left") && sel > 0) { sel--; paint(); }
            else if (k.equals("right") && sel < cardIps.size() - 1) { sel++; paint(); }
            else if (k.equals("ok")) choose(sel);
            else if (k.equals("back")) onBackPressed();
            return true;
        }
        if (k == null || ip == null) return super.dispatchKeyEvent(e);
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k.equals("back") || k.equals("ok")) {   // sent on release; held: Back = back to this TV, OK = «long ok» (the menus)
            if (down && e.getRepeatCount() == 0) longDone = false;
            else if (down && !longDone && e.getRepeatCount() >= 8) { longDone = true; if (k.equals("back")) finish(); else send("long ok"); }
            else if (!down && !longDone && k.equals("back") && e.getEventTime() - e.getDownTime() >= 1000) finish();   // held, on a remote with no repeats
            else if (!down && !longDone) send(k);
            return true;
        }
        if (down) send(k);   // arrows, volume…: each repeat too, like holding the button
        return true;
    }
    @Override public void onBackPressed() {
        if (cardsOn) { if (ip == null || ip.isEmpty()) { finish(); return; } hideCards(); return; }
        if (ip == null) super.onBackPressed(); else send("back");
    }   // the box's IR guard hands Back over as a global action

    private int dp(int v) { return Math.round(getResources().getDisplayMetrics().density * v); }

    /** the screens' pictures: one JPEG per screen (key «self» = this TV), 480 px wide, kept in the app's cache */
    static final class Snap {
        static File file(Context c, String key) {
            File d = new File(c.getCacheDir(), "snaps"); d.mkdirs();
            return new File(d, "screen_" + key.replaceAll("[^0-9A-Za-z]", "_") + ".jpg");
        }
        /** the window's picture as it is now (PixelCopy: video included), then done on the main thread */
        static void take(Window w, Context c, String key, Runnable done) {
            if (w == null || android.os.Build.VERSION.SDK_INT < 26 || w.getDecorView().getWidth() <= 0) { if (done != null) done.run(); return; }
            View v = w.getDecorView();
            Bitmap bm = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
            Context app = c.getApplicationContext();
            try {
                PixelCopy.request(w, bm, r -> {
                    if (r == PixelCopy.SUCCESS) new Thread(() -> save(app, key, bm), "snap").start();
                    if (done != null) done.run();
                }, new Handler(Looper.getMainLooper()));
            } catch (Exception e) { if (done != null) done.run(); }
        }
        private static void save(Context c, String key, Bitmap bm) {
            try {
                int w = 480, h = Math.max(1, bm.getHeight() * 480 / Math.max(1, bm.getWidth()));
                Bitmap small = Bitmap.createScaledBitmap(bm, w, h, true);
                try (FileOutputStream o = new FileOutputStream(file(c, key))) { small.compress(Bitmap.CompressFormat.JPEG, 80, o); }
            } catch (Exception ignored) { }
        }
    }
}
