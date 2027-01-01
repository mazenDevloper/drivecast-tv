package app.drivecast.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.media3.common.C;
import androidx.media3.common.ColorInfo;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DecoderReuseEvaluation;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * IPTV on the TV, like a satellite receiver with tvOS's glass: up / down (or CH+/−, or the channel's number on the
 * remote's digits) change channel; each change shows the channel's bar — its number, logo, name, group — and what is
 * really coming in: resolution, codec and profile, bit depth, frame rate, HDR, bitrate, audio, the decoder (hardware or
 * software) and a signal meter from the connection's speed. OK shows the bar again; OK held: another player (VLC, MX…).
 * A stream that drops or stalls is reconnected quietly (3 / 6 / 10 times, from the settings) before another player is offered.
 */
@UnstableApi
public class PlayerActivity extends Activity {
    private ExoPlayer player;
    // 🎞️ episodes: where each one starts (resume), and where it stopped — told to the page (vodPos) for «كمّل المشاهدة»
    private long[] starts; private String reportUrl;
    private int[] vods; private long hideAt; private int tk; private String lastSig;
    /** 🎞️ an episode (the page marks them): a list player — wind, pause, play, the episode before / after, its own progress bar */
    private boolean vod() { return vods != null && i >= 0 && i < vods.length && vods[i] == 1; }
    private int vIdx; private long vAt;
    private static final int[] V_STEPS = {10, 30, 60, 120, 300};
    /** ◀ ▶ in an episode: a tap 10 s, taps close together step further (30 s · 1 · 2 · 5 min); held, one step every ~0.4 s */
    private void vodWind(boolean right, KeyEvent e) {
        long now = System.currentTimeMillis(); int rc = e.getRepeatCount();
        if (rc == 0) { vIdx = now - vAt < 1500 ? Math.min(V_STEPS.length - 1, vIdx + 1) : 0; vAt = now; }
        else if (rc % 4 != 0) return; else vIdx = Math.max(1, vIdx);
        wind((right ? 1 : -1) * V_STEPS[vIdx] * 1000L);
    }
    private void vodReport() {
        try {
            if (ytVod()) { if (ytDur > 60_000 && reportUrl != null) { final String y = "window.vodPos && vodPos(" + org.json.JSONObject.quote(reportUrl) + "," + ytPos + "," + ytDur + ")"; HomeActivity ya = HomeActivity.alive; if (ya != null && ya.web != null) ya.web.post(() -> ya.web.evaluateJavascript(y, null)); } return; }
            if (player == null || reportUrl == null || player.isCurrentMediaItemLive() || player.getDuration() == C.TIME_UNSET || player.getDuration() < 60_000) return;
            final String js = "window.vodPos && vodPos(" + org.json.JSONObject.quote(reportUrl) + "," + player.getCurrentPosition() + "," + player.getDuration() + ")";
            HomeActivity a = HomeActivity.alive; if (a != null && a.web != null) a.web.post(() -> a.web.evaluateJavascript(js, null));
        } catch (Throwable ignored) { }
    }
    private DefaultBandwidthMeter meter;
    String[] urls, names, logos, groups, ccs, pls, tms;   // tms: a match's kick-off (Muscat) or LIVE, from the Stremio rows
    int i;
    private final Handler h = new Handler(Looper.getMainLooper());      // the bar
    private final Handler net = new Handler(Looper.getMainLooper());    // reconnects, the stall watchdog
    static volatile PlayerActivity live;   // read from the server and bridge threads too
    // ---- ⚽ the launcher's live scores (sent by its page every minute): MENU / GUIDE shows them along the bottom for a while
    static volatile String TICKER = "";
    static volatile String MATCHES = "[]";   // ⚽ the matches on now, with their channels (the home page's)
    private TextView ticker;
    private final Runnable tickerHide = () -> { if (ticker != null) ticker.animate().alpha(0f).setDuration(300).withEndAction(() -> ticker.setVisibility(View.GONE)); };
    private void tickerShow() {
        if (ticker == null) return;
        String t = TICKER == null || TICKER.isEmpty() ? "⚽ ما فيه مباريات مباشرة الحين" : TICKER;
        ticker.setText(t); ticker.setSelected(true); ticker.setAlpha(0f); ticker.setVisibility(View.VISIBLE); ticker.animate().alpha(1f).setDuration(250);
        h.removeCallbacks(tickerHide); h.postDelayed(tickerHide, 12000);
    }
    // ---- ⏰ «a match of yours starts»: the launcher's alert over the channel; OK within 25 s plays it
    private static long offerUntil, goalAt;
    // ---- ⚽ the scores of your 🔔 matches (and your teams'), live, in the bottom-left corner (the bottom-right one is «التالي»)
    static String SCORES = "[]";
    private LinearLayout sbox;
    // ⚽ two feeds fill the corner (the hub's minute push and the page's own 20 s loop); one of them answering with nothing for a
    // moment (a list reloading, a failed fetch) used to blank it for up to a minute — an empty answer now only clears it when
    // the last real one is older than 4 minutes, or when the page says there are no 🔔 left (clearScores)
    static long scoresAt = 0;
    static void scores(String json) {
        String j = json == null ? "[]" : json;
        long now = System.currentTimeMillis();
        if ("[]".equals(j)) { if (now - scoresAt < 4 * 60_000L) return; }
        else scoresAt = now;
        SCORES = j;
        PlayerActivity p = live; if (p != null) p.scoresFill();
    }
    /** the hub's minute push: the score and minute of a match the corner already has (same two names), nothing added */
    static void hubScores(String json) {
        try {
            org.json.JSONArray in = new org.json.JSONArray(json), a = new org.json.JSONArray(SCORES); boolean hit = false;
            for (int k = 0; k < a.length(); k++) { org.json.JSONObject o = a.optJSONObject(k); if (o == null) continue;
                for (int j = 0; j < in.length(); j++) { org.json.JSONObject x = in.optJSONObject(j); if (x == null || !x.optString("h").equals(o.optString("h")) || !x.optString("a").equals(o.optString("a"))) continue;
                    for (String f : new String[] { "s", "t", "e", "at" }) o.put(f, x.opt(f)); hit = true; } }
            if (hit) scores(a.toString());
        } catch (Exception ignored) { }
    }
    static void clearScores() {
        scoresAt = 0; SCORES = "[]";
        PlayerActivity p = live; if (p != null) p.scoresFill();
    }
    // ✕ hides the corner till it is shown again (☰ → «النتائج في الزاوية»)
    static boolean scoresOff = false;
    /** the goal pill sits ABOVE the score corner (not over it): lifted by the corner's height while that is showing */
    private void goalPlace() {
        if (gbox == null || gbox.getVisibility() != View.VISIBLE) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) gbox.getLayoutParams();
        int want = (int) dp(30) + (sbox != null && sbox.getVisibility() == View.VISIBLE && sbox.getChildCount() > 0 ? sbox.getHeight() + (int) dp(12) : 0);
        if (lp.bottomMargin != want) { lp.bottomMargin = want; gbox.setLayoutParams(lp); }
    }
    private void scoresFill() {
        if (sbox == null) return;
        sbox.removeAllViews();
        boolean busy = scoresOff;   // the corner stays through OK, the long-OK options, the channel bar and zapping (only ✕ hides it)
        try {
            org.json.JSONArray a = new org.json.JSONArray(SCORES);
            for (int k = 0; k < a.length() && k < 5; k++) {
                org.json.JSONObject o = a.optJSONObject(k);
                LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
                row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                GradientDrawable b = new GradientDrawable(); b.setColor(0xB8101216); b.setCornerRadius(dp(18)); b.setStroke((int) dp(1), 0x33FFFFFF); row.setBackground(b);
                row.setPadding((int) dp(10), (int) dp(5), (int) dp(8), (int) dp(5));
                if (o == null) { TextView t = text(16, Typeface.DEFAULT_BOLD, 0xFFFFFFFF); t.setText(a.optString(k)); row.addView(t); }
                else {
                    // the home's logo, the score, the away's logo (logos, not names: a narrow corner), the minute
                    ImageView hl = new ImageView(this), al = new ImageView(this); int L = (int) dp(30);
                    TextView sc = text(19, Typeface.create("sans-serif-condensed", Typeface.BOLD), 0xFFFFFFFF); sc.setText(o.optString("s")); sc.setPadding((int) dp(8), 0, (int) dp(8), 0);
                    TextView mi = text(13, Typeface.DEFAULT_BOLD, 0xFFFF7B7B); mi.setText(minuteOf(o)); mi.setPadding((int) dp(8), 0, 0, 0);
                    row.addView(hl, new LinearLayout.LayoutParams(L, L)); row.addView(sc); row.addView(al, new LinearLayout.LayoutParams(L, L)); row.addView(mi);
                    logoInto(hl, o.optString("hl"), o.optString("h")); logoInto(al, o.optString("al"), o.optString("a"));
                }
                TextView x = text(14, Typeface.DEFAULT_BOLD, 0x99FFFFFF); x.setText("✕"); x.setPadding((int) dp(10), 0, (int) dp(2), 0);
                x.setOnClickListener(v -> { scoresOff = true; scoresFill(); flash("⚽ النتائج انخفت · ☰ ← «النتائج في الزاوية» ترجعها"); }); x.setFocusable(false);   // (a touch only: the remote's OK landed on it in the guide and hid the score instead of opening the channel)
                row.addView(x);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.topMargin = (int) dp(6);
                sbox.addView(row, lp);
            }
        } catch (Throwable ignored) { }
        sbox.setVisibility(busy || sbox.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }
    /** ⏱ the minute, moving between two answers: 365's minute (e) + the minutes since it was read (at), never past the half's
     *  end (45 / 90 / 120); a word instead of a minute («استراحة») as it came */
    static String minuteOf(org.json.JSONObject o) {
        int e = o.optInt("e", 0); long at = o.optLong("at", 0);
        if (e <= 0 || at <= 0) return o.optString("t");
        int cap = e <= 45 ? 45 : e <= 90 ? 90 : 120;
        long since = Math.max(0, (System.currentTimeMillis() - at) / 60_000L);
        return Math.max(e, (int) Math.min(cap, e + since)) + "′";
    }
    // ⚽ with a channel in front the home page sleeps (its timers wait while it is hidden), so the corner froze on the minute and
    // the score it had when the channel opened: the player asks the page for fresh scores itself every 20 s, and moves the minute
    private int ringN;
    private final Handler sk = new Handler(Looper.getMainLooper());
    private final Runnable scoresKick = new Runnable() { public void run() {
        try { HomeActivity a = HomeActivity.alive; if (a != null && a.web != null) a.web.evaluateJavascript("window.remindLoop && remindLoop()" + (inRing() && ++ringN % 3 == 0 ? ";try{matchAlerts()}catch(e){}" : ""), null); } catch (Throwable ignored) { }
        scoresFill(); if (inRing()) ringBar();
        sk.postDelayed(this, 20_000);
    } };
    private void logoInto(ImageView v, String u, String name) {
        v.setContentDescription(name);
        if (u == null || u.isEmpty()) return;
        Bitmap c0 = LOGOS.get(u); if (c0 != null) { v.setImageBitmap(c0); return; }
        new Thread(() -> {
            try {
                java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                con.setConnectTimeout(6000); con.setReadTimeout(8000);
                Bitmap bm = small(con.getInputStream(), 96);
                if (bm != null) { LOGOS.put(u, bm); runOnUiThread(() -> v.setImageBitmap(bm)); }
            } catch (Exception ignored) { }
        }, "slogo").start();
    }
    // ---- ⚽ a goal in a 🔔 match: a card with «حوّل للقناة» ready for OK; untouched, it goes after 20 s (a remote key set to «آخر هدف» brings it back any time)
    private LinearLayout gbox; private TextView gtxt, gscore; private ImageView glogo, glogo2, gphoto;
    private final Runnable goalHide = () -> { if (gbox != null) gbox.animate().alpha(0f).setDuration(300).withEndAction(() -> { gbox.setVisibility(View.GONE); scoresFill(); }); if (System.currentTimeMillis() < offerUntil) offerUntil = 0; };
    static void goal(String text, String logo) { goal(text, logo, "", "", "", "", ""); }
    static void goal(String text, String logo, String photo) { goal(text, logo, photo, "", "", "", ""); }
    /** ⚽ the goal pill (wide, bottom-left): [«شاهد الهدف»] [conceding team's logo, small] [score] [«هدف!» + who · minute] [scorer's photo] [scorer's team logo];
     *  sc = "home-away" after the goal, side = which number scored (it is shown green) */
    static void goal(String text, String logo, String photo, String sc, String logo2, String sub, String side) {
        PlayerActivity p = live; if (p == null || p.gbox == null) return;
        offerUntil = System.currentTimeMillis() + 20000; goalAt = System.currentTimeMillis();
        p.gtxt.setText(sub != null && !sub.isEmpty() ? sub : (text == null ? "" : text.replace('\n', ' ').replace("⚽ ", "")));
        boolean has = logo != null && !logo.isEmpty(); p.glogo.setVisibility(has ? View.VISIBLE : View.GONE); if (has) { p.glogo.setImageDrawable(null); ScoreBar.logo(p.glogo, logo); }
        boolean hp = photo != null && !photo.isEmpty(); p.gphoto.setVisibility(hp ? View.VISIBLE : View.GONE); if (hp) { p.gphoto.setImageDrawable(null); ScoreBar.logo(p.gphoto, photo); }   // the photo beside the logo, the same size
        boolean h2 = logo2 != null && !logo2.isEmpty(); p.glogo2.setVisibility(h2 ? View.VISIBLE : View.GONE); if (h2) { p.glogo2.setImageDrawable(null); ScoreBar.logo(p.glogo2, logo2); }
        boolean hs = sc != null && sc.matches("\\d+-\\d+");
        p.gscore.setVisibility(hs ? View.VISIBLE : View.GONE);
        if (hs) { String[] ab = sc.split("-"); android.text.SpannableString sp = new android.text.SpannableString(ab[0] + " – " + ab[1]);
            if ("home".equals(side)) sp.setSpan(new android.text.style.ForegroundColorSpan(0xFF34C759), 0, ab[0].length(), 0);
            else if ("away".equals(side)) sp.setSpan(new android.text.style.ForegroundColorSpan(0xFF34C759), ab[0].length() + 3, sp.length(), 0);
            p.gscore.setText(sp); }
        if (p.gbox.getVisibility() != View.VISIBLE || p.gbox.getAlpha() < 0.5f) { p.gbox.animate().cancel(); p.gbox.setAlpha(0f); p.gbox.setVisibility(View.VISIBLE); p.gbox.animate().alpha(1f).setDuration(250); }   // the second call (the scorer arriving) changes the card in place, no new fade
        p.h.removeCallbacks(p.goalHide); p.h.postDelayed(p.goalHide, 20000);
        p.scoresFill();
        if (p.sbox != null) p.sbox.post(p::goalPlace); p.gbox.post(p::goalPlace);
    }
    private void goalBuild(FrameLayout root) {
        gbox = new LinearLayout(this); gbox.setOrientation(LinearLayout.HORIZONTAL); gbox.setGravity(Gravity.CENTER_VERTICAL); gbox.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        GradientDrawable b = new GradientDrawable(); b.setColor(0xEE101216); b.setCornerRadius(dp(40)); b.setStroke((int) dp(2), 0xFF34C759); gbox.setBackground(b);
        gbox.setPadding((int) dp(12), (int) dp(9), (int) dp(14), (int) dp(9));
        TextView btn = text(13, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFF101216); btn.setText("⏪  شاهد الهدف"); btn.setGravity(Gravity.CENTER);
        GradientDrawable bb = new GradientDrawable(); bb.setColor(0xFFFFFFFF); bb.setCornerRadius(dp(40)); btn.setBackground(bb);   // a white pill, drawn as the focused button: OK does it (or *)
        btn.setPadding((int) dp(14), (int) dp(9), (int) dp(14), (int) dp(9));
        gbox.addView(btn, new LinearLayout.LayoutParams(-2, -2));
        glogo2 = new ImageView(this); glogo2.setVisibility(View.GONE); glogo2.setPadding((int) dp(2), (int) dp(2), (int) dp(2), (int) dp(2)); glogo2.setAlpha(0.92f);
        GradientDrawable l2 = new GradientDrawable(); l2.setColor(0xCC000000); l2.setCornerRadius(dp(8)); glogo2.setBackground(l2);
        LinearLayout.LayoutParams l2p = new LinearLayout.LayoutParams((int) dp(30), (int) dp(30)); l2p.leftMargin = (int) dp(14); gbox.addView(glogo2, l2p);   // the conceding team: smaller
        gscore = text(23, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF); gscore.setVisibility(View.GONE); gscore.setTextDirection(View.TEXT_DIRECTION_LTR);
        LinearLayout.LayoutParams scp = new LinearLayout.LayoutParams(-2, -2); scp.leftMargin = (int) dp(10); gbox.addView(gscore, scp);
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView gl = text(22, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFF34C759); gl.setText("هدف!"); gl.setGravity(Gravity.CENTER); col.addView(gl);
        gtxt = text(11, Typeface.create("sans-serif-medium", Typeface.NORMAL), 0xFFB5C2BA); gtxt.setGravity(Gravity.CENTER); gtxt.setTextDirection(View.TEXT_DIRECTION_RTL); gtxt.setSingleLine(true); gtxt.setEllipsize(android.text.TextUtils.TruncateAt.END); gtxt.setMaxWidth((int) dp(200)); col.addView(gtxt);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2); cp.leftMargin = (int) dp(10); cp.rightMargin = (int) dp(10); gbox.addView(col, cp);
        gphoto = new ImageView(this); gphoto.setVisibility(View.GONE); gphoto.setScaleType(ImageView.ScaleType.CENTER_CROP); gphoto.setBackgroundColor(0xFF1B2330);
        gphoto.setClipToOutline(true); gphoto.setOutlineProvider(new android.view.ViewOutlineProvider() { @Override public void getOutline(View v, android.graphics.Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); } });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams((int) dp(50), (int) dp(50)); pp.rightMargin = (int) dp(8); gbox.addView(gphoto, pp);   // the scorer's photo: the logo's size, on its left
        glogo = new ImageView(this); glogo.setVisibility(View.GONE); glogo.setPadding((int) dp(4), (int) dp(4), (int) dp(4), (int) dp(4));
        GradientDrawable lb = new GradientDrawable(); lb.setColor(0xCC000000); lb.setCornerRadius(dp(12)); glogo.setBackground(lb);   // the black behind it at 20% transparency
        gbox.addView(glogo, new LinearLayout.LayoutParams((int) dp(50), (int) dp(50)));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT); lp.setMargins((int) dp(36), 0, 0, (int) dp(30));
        root.addView(gbox, lp); gbox.setVisibility(View.GONE);
        sbox = new LinearLayout(this); sbox.setOrientation(LinearLayout.VERTICAL); sbox.setGravity(Gravity.LEFT);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT); sp.setMargins((int) dp(36), 0, 0, (int) dp(30));
        root.addView(sbox, sp); sbox.setVisibility(View.GONE);
        scoresFill();
        sk.removeCallbacks(scoresKick); sk.postDelayed(scoresKick, 1500);
    }
    // ⏪ «شاهد الهدف»: once the carrier is ready, back ~75 s — through the stream's own window (most live HLS keep minutes), else
    // the channel's recording; said plainly when neither is there
    static volatile long replayAt;
    /** the channel (or episode) on screen now: the scan leaves its server alone */
    static String nowUrl() { PlayerActivity p = live; try { if (p != null && p.urls != null && p.i >= 0 && p.i < p.urls.length) return p.urls[p.i]; } catch (Throwable ignored) { } return VodActivity.playing; }
    private boolean siteOk;
    /** what the player does at this moment, asked from any thread: its channel, the pictures drawn so far, the page's own answer (the test, and /now) */
    static org.json.JSONObject probe() {
        final PlayerActivity p = live; if (p == null && siteOn()) try { return new org.json.JSONObject().put("name", siteName).put("site", 1).put("siteOk", sitePlays ? 1 : 0).put("playing", sitePlays ? 1 : 0); } catch (org.json.JSONException ignored) { } if (p == null) return null; final org.json.JSONObject o = new org.json.JSONObject(); final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        p.runOnUiThread(() -> { try { String u = p.urls[p.i]; o.put("name", p.names[p.i]).put("site", p.siteNow != null ? 1 : 0).put("siteOk", p.siteNow != null && p.siteOk ? 1 : 0).put("note", p.note.getVisibility() == View.VISIBLE ? String.valueOf(p.note.getText()) : "").put("seat", Iptv.seat(u) ? 1 : 0); if (!Iptv.seat(u)) o.put("raw", u); o.put("host", hostOf(u));
            if (p.player != null) { androidx.media3.exoplayer.DecoderCounters d = p.player.getVideoDecoderCounters(); o.put("frames", d == null ? 0 : d.renderedOutputBufferCount).put("dropped", d == null ? 0 : d.droppedBufferCount).put("state", p.player.getPlaybackState()).put("playing", p.player.isPlaying() ? 1 : 0).put("pos", p.player.getCurrentPosition()).put("buf", p.player.getTotalBufferedDuration()).put("w", p.player.getVideoSize().width).put("h", p.player.getVideoSize().height); androidx.media3.common.PlaybackException e = p.player.getPlayerError(); if (e != null) o.put("err", e.getErrorCodeName()); } } catch (Throwable ignored) { } l.countDown(); });
        try { l.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { } return o;
    }
    /** the picture itself, small: the video's own surface, or the window where a page plays */
    boolean shot(android.graphics.Bitmap b, java.util.function.Consumer<Boolean> done) {
        android.view.PixelCopy.OnPixelCopyFinishedListener f = r -> done.accept(r == android.view.PixelCopy.SUCCESS); if (siteNow != null) { android.view.PixelCopy.request(getWindow(), null, b, f, h); return true; }
        if (capTex != null && capOn) { capTex.getBitmap(b); done.accept(true); return true; } View v = view.getVideoSurfaceView(); if (!(v instanceof android.view.SurfaceView) || !((android.view.SurfaceView) v).getHolder().getSurface().isValid()) return false; android.view.PixelCopy.request((android.view.SurfaceView) v, b, f, h); return true;
    }
    /** 📂 the next player that opens shows its side list at once, on the channel playing (Lite's group cards) */
    static volatile boolean listNext;
    static void replaySoon() { PlayerActivity p = live; if (p != null) p.h.postDelayed(p::replayTry, 2500); }
    private void replayTry() {
        if (replayAt == 0 || System.currentTimeMillis() - replayAt > 45000 || player == null) return;
        if (player.getPlaybackState() != Player.STATE_READY) return;   // the ready event tries again
        replayAt = 0;
        if (canWind()) { long d = player.getDuration(); player.seekTo(Math.max(0, d - 75_000)); flash("⏪ إعادة الهدف · ▶ لين المباشر"); return; }
        flash("📺 هذا البث ما يسمح بالرجوع — مباشر الآن");
    }
    static void offer(String text) {
        PlayerActivity p = live; if (p == null) return;
        offerUntil = System.currentTimeMillis() + 25000;
        p.setNote(text + "  ·  OK يشغّلها"); p.showBar(25000);
    }
    // ---- 🔥 what is watched: minutes per channel (and per part of the day), kept on the TV — the launcher's «الأكثر مشاهدة»
    private long since; private String sinceName;
    static int part() { int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY); return h >= 5 && h < 12 ? 0 : h < 17 && h >= 12 ? 1 : h >= 17 && h < 22 ? 2 : 3; }
    private void tally() {
        try {
            if (sinceName == null || since == 0) return;
            long ms = Math.min(System.currentTimeMillis() - since, 6 * 3600_000L); String nm = sinceName; since = 0; sinceName = null;
            if (ms < 60_000L || nm.isEmpty()) return;
            android.content.SharedPreferences p = getSharedPreferences("watch", MODE_PRIVATE);
            org.json.JSONObject all = new org.json.JSONObject(p.getString("s", "{}"));
            org.json.JSONObject o = all.optJSONObject(nm); if (o == null) o = new org.json.JSONObject();
            double m = ms / 60000.0; String pk = "p" + part();
            o.put("m", Math.round((o.optDouble("m", 0) + m) * 10) / 10.0).put(pk, Math.round((o.optDouble(pk, 0) + m) * 10) / 10.0).put("t", System.currentTimeMillis());
            all.put(nm, o); p.edit().putString("s", all.toString()).apply();
        } catch (Throwable ignored) { }
    }
    static String stats(android.content.Context c) { return c.getSharedPreferences("watch", MODE_PRIVATE).getString("s", "{}"); }
    /** the channels watched most at this time of day (names), best first */
    private java.util.List<String> usual() {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            org.json.JSONObject all = new org.json.JSONObject(stats(this)); final String pk = "p" + part();
            java.util.List<String> ks = new java.util.ArrayList<>(); java.util.Iterator<String> it = all.keys(); while (it.hasNext()) ks.add(it.next());
            final java.util.Map<String, Double> sc = new HashMap<>();
            for (String k : ks) { org.json.JSONObject o = all.getJSONObject(k); if (o.optDouble("m", 0) >= 5) sc.put(k, o.optDouble("m", 0) + 3 * o.optDouble(pk, 0)); }
            out.addAll(sc.keySet()); java.util.Collections.sort(out, (a, b) -> Double.compare(sc.get(b), sc.get(a)));
            if (out.size() > 20) out = new java.util.ArrayList<>(out.subList(0, 20));
        } catch (Throwable ignored) { }
        return out;
    }
    // ---- 📌 pinned to the top of the Channels tab (the launcher's own list, settings «pins»): a long OK in the side list
    private java.util.Set<String> pinned() {
        java.util.Set<String> out = new java.util.HashSet<>();
        try { org.json.JSONArray a = new org.json.JSONArray(Access.set(this).getString("pins", "[]")); for (int k = 0; k < a.length(); k++) out.add(a.getJSONObject(k).optString("name").trim().toLowerCase(Locale.ROOT)); } catch (Throwable ignored) { }
        return out;
    }
    private boolean pinToggle(int ch) {
        try {
            String nm = names != null && ch < names.length && names[ch] != null ? names[ch] : ""; if (nm.isEmpty()) return false;
            String key = nm.trim().toLowerCase(Locale.ROOT);
            org.json.JSONArray a = new org.json.JSONArray(Access.set(this).getString("pins", "[]")), b = new org.json.JSONArray(); boolean had = false;
            for (int k = 0; k < a.length(); k++) { org.json.JSONObject o = a.getJSONObject(k); if (o.optString("name").trim().toLowerCase(Locale.ROOT).equals(key)) had = true; else b.put(o); }
            if (!had) b.put(new org.json.JSONObject().put("name", nm).put("url", key0(ch)).put("logo", logos != null && ch < logos.length && logos[ch] != null ? logos[ch] : "").put("group", gOf(ch)));
            Access.set(this).edit().putString("pins", b.toString()).apply();
            return !had;
        } catch (Throwable t) { return false; }
    }
    private java.util.Set<String> favSet() {
        java.util.Set<String> out = new java.util.HashSet<>();
        try { org.json.JSONArray a = new org.json.JSONArray(Access.set(this).getString("favs", "[]")); for (int k = 0; k < a.length(); k++) out.add(a.getJSONObject(k).optString("name").trim().toLowerCase(Locale.ROOT)); } catch (Throwable ignored) { }
        return out;
    }
    /** ⭐ on / off: shown here at once; the home page saves it with DriveCast (its cloud list), as a star there does */
    /** the pinned matches — a set; the page may have saved «mpins» as text (it threw on every key: the remote looked dead) */
    private java.util.Set<String> mpins() {
        try { return Access.set(this).getStringSet("mpins", new java.util.HashSet<>()); }
        catch (ClassCastException e) { java.util.Set<String> o = new java.util.HashSet<>(); String t = Access.set(this).getString("mpins", ""); for (String x : t.replaceAll("[\\[\\]\"]", "").split(",")) if (!x.trim().isEmpty()) o.add(x.trim()); Access.set(this).edit().remove("mpins").putStringSet("mpins", o).apply(); return o; }
    }
    private boolean mpinHas(String key) { return mpins().contains(key); }
    boolean favToggle(int ch) {
        try {
            String nm = names != null && ch < names.length && names[ch] != null ? names[ch] : ""; if (nm.isEmpty()) return false;
            String key = nm.trim().toLowerCase(Locale.ROOT);
            org.json.JSONObject c = new org.json.JSONObject().put("name", nm).put("url", key0(ch)).put("logo", logos != null && ch < logos.length && logos[ch] != null ? logos[ch] : "").put("group", gOf(ch));
            org.json.JSONArray a = new org.json.JSONArray(Access.set(this).getString("favs", "[]")), b = new org.json.JSONArray(); boolean had = false;
            for (int k = 0; k < a.length(); k++) { org.json.JSONObject o = a.getJSONObject(k); if (o.optString("name").trim().toLowerCase(Locale.ROOT).equals(key)) had = true; else b.put(o); }
            org.json.JSONArray out = new org.json.JSONArray(); if (!had) out.put(c); for (int k = 0; k < b.length(); k++) out.put(b.get(k));
            HomeActivity hm = HomeActivity.alive;
            if (hm != null) hm.run("window.toggleFav && toggleFav(" + c + ")");
            else Access.set(this).edit().putString("favs", out.toString()).apply();
            favs = new java.util.HashSet<>(); for (int k = 0; k < out.length(); k++) favs.add(out.getJSONObject(k).optString("name").trim().toLowerCase(Locale.ROOT));
            return !had;
        } catch (Throwable t) { return false; }
    }
    /** 📅 the guide: a channel's first address → its coming programmes [[start s, stop s, title], …] */
    static Map<String, org.json.JSONArray> EPG = new HashMap<>();
    /** 📦 the channel list is handed to the player in memory, not in the Intent: with every playlist's channels it reached ~800 KB,
     *  over Binder's 1 MB transaction limit — «Transaction too large», the player never opened and the app fell over */
    private static android.os.Bundle PEND;
    static Intent big(android.content.Context c, Intent extras) {
        PEND = extras.getExtras();
        Intent i = new Intent(c, PlayerActivity.class).putExtra("big", true);
        if (PEND != null) { i.putExtra("i", PEND.getInt("i")); i.putExtra("auto", PEND.getBoolean("auto")); }
        return i;
    }
    private TextView prog;
    private LinearLayout nowRow; private ImageView plogo; private View pdone, pleft; private String plogoUrl = "";
    /** channel k's programme on now: [start, stop, title, picture?, logo?] or null */
    private org.json.JSONArray nowRowOf(int k) {
        try {
            org.json.JSONArray a = EPG.get(key0(k)); if (a == null) return null;
            long now = System.currentTimeMillis() / 1000;
            for (int q = 0; q < a.length(); q++) { org.json.JSONArray r = a.getJSONArray(q); if (r.getLong(0) <= now && r.getLong(1) > now) return r; }
        } catch (Throwable ignored) { }
        return null;
    }
    private void progLogo(String u) {
        if (u == null) u = "";
        if (u.equals(plogoUrl)) return; plogoUrl = u;
        if (u.isEmpty()) { plogo.setImageDrawable(null); plogo.setVisibility(View.GONE); return; }
        Bitmap c = LOGOS.get(u); if (c != null) { plogo.setImageBitmap(c); plogo.setVisibility(View.VISIBLE); return; }
        plogo.setVisibility(View.GONE);
        final String want = u;
        new Thread(() -> {
            try {
                java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(want).openConnection();
                con.setConnectTimeout(6000); con.setReadTimeout(8000);
                Bitmap bm = small(con.getInputStream(), 256);
                if (bm != null) { LOGOS.put(want, bm); runOnUiThread(() -> { if (want.equals(plogoUrl)) { plogo.setImageBitmap(bm); plogo.setVisibility(View.VISIBLE); } }); }
            } catch (Exception ignored) { }
        }, "plogo").start();
    }
    private String key0(int k) { return first.containsKey(k) ? first.get(k) : urls[k]; }
    static String clock(long s) { java.util.Calendar c = java.util.Calendar.getInstance(); c.setTimeInMillis(s * 1000); int h = c.get(java.util.Calendar.HOUR); return (h == 0 ? 12 : h) + ":" + String.format(Locale.US, "%02d", c.get(java.util.Calendar.MINUTE)); }
    /** {now, next} of channel k ("" where unknown) */
    private String[] nowNext(int k) {
        String[] out = { "", "" };
        try {
            org.json.JSONArray a = EPG.get(key0(k)); if (a == null) return out;
            long now = System.currentTimeMillis() / 1000;
            for (int q = 0; q < a.length(); q++) {
                org.json.JSONArray r = a.getJSONArray(q); long st = r.getLong(0), en = r.getLong(1);
                if (en <= now) continue;
                if (st <= now) { out[0] = r.getString(2); int left = (int) ((en - now) / 60); if (left > 0) out[0] += "  (باقي " + left + " د)"; }
                else { out[1] = clock(st) + "  " + r.getString(2); break; }
            }
        } catch (Throwable ignored) { }
        return out;
    }
    private void progFill() {
        if (prog == null) return;
        boolean yv = ytVod() && ytDur > 0;
        if (yv || (vod() && player != null && player.getDuration() != C.TIME_UNSET && player.getDuration() > 0)) {
            long d = yv ? ytDur : player.getDuration(), p = Math.min(d, yv ? ytPos : player.getCurrentPosition());
            prog.setText("▶ " + mmss(p) + " / " + mmss(d) + "   ·   باقي " + mmss(d - p)); prog.setVisibility(View.VISIBLE);
            if (nowRow != null) {
                float f = Math.max(0.01f, Math.min(1f, p / (float) d));
                ((LinearLayout.LayoutParams) pdone.getLayoutParams()).weight = f; ((LinearLayout.LayoutParams) pleft.getLayoutParams()).weight = 1f - f;
                pdone.requestLayout(); nowRow.setVisibility(View.VISIBLE); progLogo("");
            }
            return;
        }
        String[] nn = nowNext(i);
        String t = (nn[0].isEmpty() ? "" : "▸ الآن: " + nn[0]) + (nn[1].isEmpty() ? "" : (nn[0].isEmpty() ? "" : "   ·   ") + "بعده " + nn[1]);
        prog.setText(t); prog.setVisibility(t.isEmpty() ? View.GONE : View.VISIBLE);
        if (nowRow == null) return;
        org.json.JSONArray r = nowRowOf(i);
        if (r == null) { nowRow.setVisibility(View.GONE); progLogo(""); return; }
        try {
            long now = System.currentTimeMillis() / 1000, st = r.getLong(0), en = r.getLong(1);
            float f = Math.max(0.02f, Math.min(1f, (now - st) / (float) Math.max(1, en - st)));
            ((LinearLayout.LayoutParams) pdone.getLayoutParams()).weight = f; ((LinearLayout.LayoutParams) pleft.getLayoutParams()).weight = 1f - f;
            pdone.requestLayout(); nowRow.setVisibility(View.VISIBLE);
            progLogo(r.length() > 4 ? r.optString(4, "") : "");
        } catch (Throwable ignored) { nowRow.setVisibility(View.GONE); }
    }
    /** a channel is playing here now (also in the corner) */
    /** 🪑 one connection: the player on screen (or in the corner) lets its channel go at once — before anything else opens */
    static void give() { siteClose(); giveOwn(); }
    static void giveOwn() {
        PlayerActivity p = live; if (p == null) return;
        try { p.net.removeCallbacksAndMessages(null); p.h.removeCallbacksAndMessages(null); if (p.player != null) p.player.stop(); seatFree(); } catch (Throwable ignored) { }
        p.finish();
    }
    // the account's place: taken while one of its channels is open; after it is let go the server gets a moment to see it, so the next channel is not counted as a second viewer
    private static volatile boolean seatOn; private static volatile long seatEnd; static final long SEAT_REST = 600;
    /** what is left of that moment (0: the place is free) */
    static long rest() { return Math.max(0, SEAT_REST - (System.currentTimeMillis() - seatEnd)); }
    static void seatFree() { if (seatOn) { seatOn = false; seatEnd = System.currentTimeMillis(); } }
    static boolean playing() { PlayerActivity p = live; if (p == null && siteOn()) return true; try { return p != null && p.player != null && p.player.getPlayWhenReady(); } catch (Throwable t) { return false; } }
    /** 🕌 the adhan / iqamah sounds: the channel's own sound off until it ends (the picture goes on, nothing written over it) */
    private boolean hushed;
    static void hush(boolean on, String why) {
        PlayerActivity p = live; if (p == null) siteTell(new Intent().putExtra("hush", on ? 1 : 0)); if (p == null || p.player == null) return;
        try {
            if (on == p.hushed) return; p.hushed = on;
            p.player.setVolume(on ? 0f : 1f);
        } catch (Throwable ignored) { }
    }
    // ---- ⏳ under the clock, in the last 10 minutes only: the countdown to the adhan, then to the iqamah
    TextView count;
    private final Handler cd = new Handler(Looper.getMainLooper());
    private static long[] parse(String v) { try { String[] a = v.split("@"); return new long[] { Long.parseLong(a[0]), Long.parseLong(a[1]) }; } catch (Exception e) { return null; } }
    private final Runnable countTick = new Runnable() { @Override public void run() {
        cd.removeCallbacks(this);
        if (count == null) return;
        String out = null; long now = System.currentTimeMillis();
        try {
            android.content.SharedPreferences ps = getSharedPreferences("pset", MODE_PRIVATE), st = Access.set(PlayerActivity.this);
            long[] iq = parse(ps.getString("iqnext", "")), ad = parse(ps.getString("next", ""));
            if (iq != null && !"off".equals(st.getString("iqama", "sound")) && iq[1] > now && iq[1] - now <= 600_000L) out = "إقامة " + Adhan.NAMES[(int) iq[0]] + " بعد " + mmss(iq[1] - now);
            else if (ad != null && !"off".equals(st.getString("adhan", "sound")) && ad[1] > now && ad[1] - now <= 600_000L) out = "أذان " + Adhan.NAMES[(int) ad[0]] + " بعد " + mmss(ad[1] - now);
        } catch (Throwable ignored) { }
        boolean pip = android.os.Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode();
        if (out == null || pip) count.setVisibility(View.GONE); else { count.setText("🕌 " + out); count.setVisibility(View.VISIBLE); }
        cd.postDelayed(this, out != null ? 1000 : 15000);
    } };

    /** other addresses of a channel (first address → the rest), tried in turn when it does not play */
    static Map<String, String[]> ALTS = new HashMap<>();
    private final Map<Integer, Integer> altAt = new HashMap<>();   // channel → how many of its other sources were tried
    private final Map<Integer, String> first = new HashMap<>();
    private final java.util.Set<Integer> asked = new java.util.HashSet<>();
    private final Map<Integer, Integer> rounds = new HashMap<>();
    private boolean playedOnce;   // this source reached a picture since it was opened
    /** 🔎 the home page is asked for this channel's other sources (the same name in the other m3u lists, then the nearest by name and number):
     *  when the list sent none, and again once the ones it sent have all failed — the new ones are added after those already tried */
    private boolean askAlts(String key) {
        HomeActivity ha = HomeActivity.alive; if (ha == null || ha.web == null || key == null || !key.startsWith("http")) return false;
        asked.add(i); final int at = i; final String nm = names != null && i < names.length && names[i] != null ? names[i] : "";
        setNote("أدوّر على مصدر ثاني لنفس القناة…"); showBar(0);
        try {
            ha.web.evaluateJavascript("window.altsFor?JSON.stringify(altsFor(" + org.json.JSONObject.quote(nm) + "," + org.json.JSONObject.quote(key) + ")):'[]'", v -> {
                java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>(); String[] had = ALTS.get(key); if (had != null) java.util.Collections.addAll(all, had);
                int before = all.size();
                try { Object o = new org.json.JSONTokener(v).nextValue(); if (o instanceof String) { org.json.JSONArray ar = new org.json.JSONArray((String) o); for (int q = 0; q < ar.length(); q++) { String u = ar.optString(q); if (u.startsWith("http") && !u.equals(key)) all.add(u); } } } catch (Exception ignored) { }
                if (isFinishing() || i != at) return;
                if (all.size() > before) { ALTS.put(key, all.toArray(new String[0])); if (nextSource()) return; }
                errors = Math.max(0, errors - 1); retry();   // nothing new: the usual way on
            });
        } catch (Throwable e) { return false; }
        return true;
    }
    /** 🔄 (asked 22 Dec) a source picked by hand: the m3u lists searched by the channel's name, or by words typed; the one chosen plays and, once it plays, is kept for the channel.
     *  (27 Dec) always there, also when Android has closed the home page behind the player: the lists kept on the device are searched here, then the world's open channels */
    private void srcPick(String q) {
        final HomeActivity ha = HomeActivity.alive; final int at = i; final boolean[] got = { false };
        setNote("🔎 أدوّر على مصادر «" + q + "»…"); showBar(3000);
        if (ha == null || ha.web == null) { srcShow(q, at, "[]"); return; }
        final Runnable late = () -> { if (!got[0]) { got[0] = true; srcShow(q, at, "[]"); } }; h.postDelayed(late, 2500);   // a busy page is not waited for
        ha.web.evaluateJavascript("window.srcFind?JSON.stringify(srcFind(" + org.json.JSONObject.quote(nOf(i)) + "," + org.json.JSONObject.quote(q) + ")):'[]'", v -> { if (got[0]) return; got[0] = true; h.removeCallbacks(late); srcShow(q, at, v); });
    }
    private static final java.util.regex.Pattern Q4K = java.util.regex.Pattern.compile("(?i)(^|[^a-z0-9])(4k|uhd|8k)(?![a-z0-9])");
    /** the words of a name, all of them, in any order («1» is not in «11»; sport = sports) */
    private static String srcRe(String q) {
        StringBuilder b = new StringBuilder();
        for (String w : q.toLowerCase(Locale.ROOT).replaceAll("(?<![a-z0-9])(fhd|uhd|hd|sd|4k|hevc|1080[pi]?|720p?)(?![a-z0-9])", " ").split("[\\s_\\-.|()\\[\\]:]+")) {
            if (w.isEmpty()) continue; if (w.equals("sports")) w = "sport"; String e = java.util.regex.Pattern.quote(w);
            b.append("(?=.*").append(w.matches("\\d+") ? "(?<!\\d)" + e + "(?!\\d)" : e).append(")");
        }
        return b.length() == 0 ? java.util.regex.Pattern.quote(q) : "^" + b;
    }
    private void srcShow(String q, int at, String v) {
        final java.io.File cache = getCacheDir(); final boolean k4 = Q4K.matcher(q).find();
        new Thread(() -> {
            java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<>(), last = new java.util.LinkedHashMap<>();
            try { Object o = new org.json.JSONTokener(v).nextValue(); org.json.JSONArray ar = new org.json.JSONArray(o instanceof String ? (String) o : "[]");
                for (int x = 0; x < ar.length(); x++) { org.json.JSONArray e = ar.getJSONArray(x); (!k4 && Q4K.matcher(e.getString(0)).find() ? last : m).put(e.getString(1), e.getString(0)); } } catch (Exception ignored) { }
            String re = srcRe(q); java.util.List<String[]> l = M3uStore.search(cache, re, 40);
            java.io.File od = M3uStore.dir(cache, M3uStore.OPEN);
            if (m.isEmpty() && l.isEmpty() && M3uStore.at(od) == 0) { runOnUiThread(() -> { if (!isFinishing()) { setNote("🌍 مو في قوائمك — أدوّر في كل القنوات المفتوحة…"); showBar(0); } }); HomeActivity.m3uPull(od, M3uStore.OPEN); l = M3uStore.search(cache, re, 40); }
            for (String[] e : l) if (!m.containsKey(e[1]) && !last.containsKey(e[1])) (!k4 && Q4K.matcher(e[0]).find() ? last : m).put(e[1], e[0]);
            m.putAll(last);   // the 4K feeds after the channel itself
            runOnUiThread(() -> {
                if (isFinishing() || i != at) return; setNote(null); showBar(1500);
                java.util.List<String> lbl = new java.util.ArrayList<>(), us = new java.util.ArrayList<>(); lbl.add("🔎  ابحث باسم آخر…");
                for (java.util.Map.Entry<String, String> e : m.entrySet()) { if (us.size() >= 60) break; String u = e.getKey(), host = android.net.Uri.parse(u).getHost(); lbl.add((u.equals(urls[i]) ? "▶  " : "") + e.getValue() + "   ·  " + (host == null ? "" : host)); us.add(u); }
                if (us.isEmpty()) lbl.add("ما لقيت مصدر بهالاسم — جرّب كلمة ثانية");
                new android.app.AlertDialog.Builder(this).setTitle("مصادر «" + q + "»").setItems(lbl.toArray(new String[0]), (d, w) -> {
                    if (w == 0) { srcAsk(q); return; } if (w - 1 >= us.size()) return;
                    String key = first.containsKey(i) ? first.get(i) : urls[i]; first.put(i, key); urls[i] = us.get(w - 1); errors = 0; kept = null; hand = urls[i];
                    setNote("المصدر اللي اخترته…"); showBar(3000); open();
                }).show();
            });
        }, "src-find").start();
    }
    private void srcAsk(String q) {
        android.widget.EditText et = new android.widget.EditText(this); et.setSingleLine(true); et.setText(q); et.setSelectAllOnFocus(true);
        new android.app.AlertDialog.Builder(this).setTitle("ابحث في قوائم m3u").setView(et).setPositiveButton("ابحث", (d, w) -> srcPick(et.getText().toString().trim())).setNegativeButton("إلغاء", null).show();
    }
    private String kept, hand;   // hand: the source picked by hand
    /** what the home page is told once it is back (it was closed while the player was on) */
    static final java.util.concurrent.ConcurrentLinkedQueue<String> OWED = new java.util.concurrent.ConcurrentLinkedQueue<>();
    /** 💾 a source reached after a switch played: the home keeps it for this channel (its groups, the favourites, the next time) */
    private void srcKeep() {
        if (!first.containsKey(i) || urls[i] == null || urls[i].equals(kept)) return; kept = urls[i];
        String js = "window.srcWorked && srcWorked(" + org.json.JSONObject.quote(nOf(i)) + "," + org.json.JSONObject.quote(urls[i]) + "," + urls[i].equals(hand) + ")";
        HomeActivity hm = HomeActivity.alive; if (hm != null && hm.web != null) hm.run(js); else OWED.add(js);
    }
    private int httpCode, cools; private static final java.util.Map<String, long[]> HFAIL = new java.util.HashMap<>();
    /** the next source that is not on that server */
    private boolean nextSource(String bad) {
        String key = first.containsKey(i) ? first.get(i) : urls[i]; String[] a = ALTS.get(key); if (a == null) return false;
        for (int k = altAt.containsKey(i) ? altAt.get(i) : 0; k < a.length; k++) if (!hostOf(a[k]).equals(bad)) { altAt.put(i, k); return nextSource(); }
        return false;
    }
    private boolean nextSource() {
        String key = first.containsKey(i) ? first.get(i) : urls[i]; String[] a = ALTS.get(key);
        int k = altAt.containsKey(i) ? altAt.get(i) : 0;
        if ((a == null || k >= a.length) && !asked.contains(i) && askAlts(key)) return true;   // none sent, or all sent have failed: ask for more
        if (a == null || k >= a.length) {
            // every source failed: back to the first one, so the next round (or a later visit to this channel) goes through them again
            // (two full rounds at most, then the usual reconnects and «another player»)
            int r = rounds.containsKey(i) ? rounds.get(i) : 0;
            if (first.containsKey(i)) { urls[i] = first.get(i); first.remove(i); }
            if (r < 1) { rounds.put(i, r + 1); altAt.remove(i); errors = 0; asked.remove(i); }   // the next round asks the home again (its backup lists may be ready by then) else if (a != null) altAt.put(i, a.length);
            return false;
        }
        first.put(i, key); altAt.put(i, k + 1); urls[i] = a[k]; errors = 0;
        retryNote = true; setNote("المصدر ما اشتغل — أجرّب مصدر آخر تلقائياً (" + (k + 2) + " من " + (a.length + 1) + ")"); showBar(0);
        net.postDelayed(this::open, hostOf(a[k]).equals(hostOf(k > 0 ? a[k - 1] : key)) ? 1500 : 400);   // the same server: the connection before is let go first
        return true;
    }
    // ---- 📺 picture in picture: HOME while a channel plays → it goes on in a corner over the home screen
    // the colour keys: red the matches on now, green the guide, yellow the channel before, blue search & play
    void colorKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_PROG_RED: if (listOn) listShow(false); if (guideOn) guideShow(false); menuShow(true); menuLv = 1; menuSel = 0; menuFill(); break;
            case KeyEvent.KEYCODE_PROG_GREEN: if (menuOn) menuShow(false); if (listOn) listShow(false); guideCh = cur >= 0 ? cur : i; guideAt = 0; guideShow(true); break;
            case KeyEvent.KEYCODE_PROG_YELLOW: recall(); break;
            case KeyEvent.KEYCODE_PROG_BLUE: searchShow(true); break;
        }
    }
    /** T6's firmware turns green / yellow / blue into HOME before any app sees the key: the player drops to the corner, then the
     *  key reaches the home screen. Called from there: when the player left less than 2 s ago, it comes back to full screen and
     *  does the key's action. true = handled */
    static volatile long leftAt;
    static boolean colorBack(android.content.Context c, int code) {
        PlayerActivity p = live;
        if (p == null || p.isFinishing() || android.os.SystemClock.elapsedRealtime() - leftAt > 2000) return false;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(ACTIVITY_SERVICE);
            am.moveTaskToFront(p.getTaskId(), 0);
        } catch (Throwable t) { Crash.note(c, "colorBack: " + t); return false; }
        p.h.postDelayed(() -> { if (!p.isFinishing()) p.colorKey(code); }, 450);
        return true;
    }
    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (PlayTest.on || out || hold) return;   // the test opens the next channel itself: no small window (nor when a page of the ring takes its place)
        leftAt = android.os.SystemClock.elapsedRealtime();
        try {
            if (!"on".equals(Access.set(this).getString("pip", "on")) || player == null || !player.getPlayWhenReady()) return;
            if (!getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return;
            int w = vw > 0 ? Math.round(vw) : 16, hh = vh > 0 ? Math.round(vh) : 9;
            float r = (float) w / hh; if (r < 1f || r > 2.3f) { w = 16; hh = 9; }
            enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(w, hh)).build());
        } catch (Throwable t) { Crash.note(this, "pip: " + t); }
    }
    @Override
    public void onPictureInPictureModeChanged(boolean pip, android.content.res.Configuration c) {
        super.onPictureInPictureModeChanged(pip, c);
        int v = pip ? View.GONE : View.VISIBLE;
        if (bar != null) bar.setVisibility(v); if (pip && mcov != null) mcov.setVisibility(View.GONE);
        if (hang != null && !"off".equals(Access.set(this).getString("pclock", "on"))) hang.setVisibility(v);
        if (pip && listOn) listShow(false); if (pip && brw != null && brw.on()) brw.close();
        if (!pip) showBar(3000);
    }
    private final Handler zz = new Handler(Looper.getMainLooper());     // ⏲ the sleep timer
    private boolean zzWarned = false;
    /** ⏲ the sleep timer (Settings → «مؤقت النوم»): no key for N minutes → a minute's warning on the screen, then the channel stops */
    private void sleepArm() {
        zz.removeCallbacksAndMessages(null);
        if (zzWarned) { zzWarned = false; setNote(null); }
        int m = 0; try { m = Integer.parseInt(Access.set(this).getString("sleep", "0")); } catch (Exception ignored) { }
        if (m <= 0) return;
        zz.postDelayed(() -> { zzWarned = true; setNote("⏲ مؤقت النوم: تتوقف القناة بعد دقيقة — اضغط أي زر للاستمرار"); showBar(60000); zz.postDelayed(this::finish, 60000); }, (m - 1) * 60000L);
    }
    private int TRIES = 6, errors;
    private boolean offered;
    private String decoder = "", digits = "";

    private LinearLayout bar;
    TextView num, name, group, note, clock, hint, hang;
    private final Runnable topTick = new Runnable() { @Override public void run() {
        if (hang == null) return;
        java.util.Calendar c = java.util.Calendar.getInstance(); int hh = c.get(java.util.Calendar.HOUR); if (hh == 0) hh = 12;
        hang.setText(String.format(Locale.US, "%d:%02d", hh, c.get(java.util.Calendar.MINUTE)) + (c.get(java.util.Calendar.AM_PM) == 0 ? " ص" : " م"));
        h.removeCallbacks(this); h.postDelayed(this, (60 - c.get(java.util.Calendar.SECOND)) * 1000L + 200);
    } };
    int cur = -1, prevI = -1, audioPick = -1;   // the channel playing, the one before it (◀ / LAST), the sound track chosen
    private ImageView logo;
    private LinearLayout chips, chips2;
    private View[] signal = new View[5];
    // ⚡ the logos are kept small (256 px at most) and the cache has a ceiling (8 MB), the oldest leaving first
    static final android.util.LruCache<String, Bitmap> LOGOS = new android.util.LruCache<String, Bitmap>(8 << 20) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };
    static Bitmap small(java.io.InputStream in, int max) throws java.io.IOException {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(); byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n); in.close(); byte[] b = bo.toByteArray();
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(b, 0, b.length, o);
        int ss = 1; while (Math.max(o.outWidth, o.outHeight) / (ss * 2) >= max) ss *= 2;
        o = new BitmapFactory.Options(); o.inSampleSize = ss; Bitmap bm = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        if (bm == null) return null; int w = bm.getWidth(), h = bm.getHeight(), m = Math.max(w, h);
        if (m > max) { Bitmap s2 = Bitmap.createScaledBitmap(bm, Math.max(1, w * max / m), Math.max(1, h * max / m), true); if (s2 != bm) bm.recycle(); bm = s2; }
        return bm;
    }
    /** a programme's picture into v (tag = the address wanted, so a late one never lands on another programme) */
    private void artInto(ImageView v, String u) {
        if (u == null) u = ""; v.setTag(u);
        if (u.isEmpty()) { v.setImageDrawable(null); v.setVisibility(View.GONE); return; }
        Bitmap c = LOGOS.get(u); if (c != null) { v.setImageBitmap(c); v.setVisibility(View.VISIBLE); return; }
        v.setVisibility(View.GONE); final String want = u;
        new Thread(() -> {
            try {
                java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(want).openConnection();
                con.setConnectTimeout(6000); con.setReadTimeout(8000);
                Bitmap bm = small(con.getInputStream(), 256);
                if (bm != null) { LOGOS.put(want, bm); runOnUiThread(() -> { if (want.equals(v.getTag())) { v.setImageBitmap(bm); v.setVisibility(View.VISIBLE); } }); }
            } catch (Exception ignored) { }
        }, "art").start();
    }

    private float dp(float v) { return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        final String back = getIntent().getStringExtra("resume"); if (back != null) overridePendingTransition(0, 0); else siteClose();   // (from a broadcaster's page that was one of the channels: below, resumed)
        if (live != null && live != this) give();   // one player at a time (the one in the corner gives way)
        live = this;
        HomeActivity.playing(true);   // 🎞️ the page holds its heavy work while this plays
        try { TRIES = Integer.parseInt(Access.set(this).getString("tries", "6")); } catch (Exception ignored) { }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Intent in = getIntent();
        if (back != null) { if (KEEP == null) { startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); return; } in.putExtras(KEEP); in.putExtra("i", in.getIntExtra("at", 0)); }
        if (in.getBooleanExtra("big", false) && PEND != null) { in.putExtras(PEND); PEND = null; }   // the list handed over in memory
        urls = in.getStringArrayExtra("urls"); names = in.getStringArrayExtra("names");
        logos = in.getStringArrayExtra("logos"); groups = in.getStringArrayExtra("groups"); ccs = in.getStringArrayExtra("ccs"); pls = in.getStringArrayExtra("pls"); tms = in.getStringArrayExtra("tms"); groupsLoad();
        ring = in.getIntExtra("ring", 0); mts_ = in.getStringArrayExtra("mt"); mks = in.getStringArrayExtra("mk"); cms = in.getStringArrayExtra("cm"); mxs = in.getStringArrayExtra("mx");
        i = in.getIntExtra("i", 0); starts = in.getLongArrayExtra("starts"); vods = in.getIntArrayExtra("vods");
        if (urls == null || urls.length == 0) { finish(); return; }

        FrameLayout root = new FrameLayout(this); rootF = root; auto = in.getBooleanExtra("auto", false);
        root.setBackgroundColor(Color.BLACK);
        view = new PlayerView(this);
        view.setUseController(false);
        view.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        view.setShutterBackgroundColor(Color.BLACK);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        buildCover(root); buildBar(root); buildList(root); buildGuide(root); buildMenu(root); buildSearch(root); buildDig(root); brw = new Browse(this); root.addView(brw, new FrameLayout.LayoutParams(-1, -1)); HomeActivity.quiet(root);
        ticker = text(17, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF);
        ticker.setSingleLine(true); ticker.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE); ticker.setMarqueeRepeatLimit(-1); ticker.setHorizontallyScrolling(true);
        GradientDrawable tb = new GradientDrawable(); tb.setColor(0xE6101216); tb.setCornerRadius(dp(18)); ticker.setBackground(tb);
        ticker.setPadding((int) dp(18), (int) dp(8), (int) dp(18), (int) dp(8));
        FrameLayout.LayoutParams tkp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP); tkp.setMargins((int) dp(60), (int) dp(22), (int) dp(220), 0);
        root.addView(ticker, tkp); ticker.setVisibility(View.GONE); Scan.paused = true;   // the daily scan waits while a channel plays
        setContentView(root);
        root.post(() -> HomeActivity.quiet(getWindow().getDecorView()));   // 🔇 the side list's moves without clicks

        // 🎞️ smooth and sharp: the first guess of the line is fast (so a channel starts at its top quality), the buffer is deep
        // (60 s ahead, 1 s to start, 3 s after a stall: 3 and 6 until 1 Jan, and a server that sends a channel at its own pace took as long to fill them), the quality goes up after 3 s of room and down only after 25 s of a weak line.
        // Setting «pq» = max: the top quality always (never lower).
        boolean pqMax = "max".equals(Access.set(this).getString("pq", "smart"));
        meter = new DefaultBandwidthMeter.Builder(this).setInitialBitrateEstimate(25_000_000L).build();
        androidx.media3.exoplayer.trackselection.DefaultTrackSelector trackSel = new androidx.media3.exoplayer.trackselection.DefaultTrackSelector(this,
                new androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection.Factory(3_000, 25_000, 25_000, 0.8f));
        trackSel.setParameters(trackSel.buildUponParameters().setForceHighestSupportedBitrate(pqMax).setExceedVideoConstraintsIfNecessary(true).setExceedRendererCapabilitiesIfNecessary(false));
        androidx.media3.exoplayer.DefaultLoadControl loadCtl = new androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(30_000, 60_000, 1_000, 3_000).setPrioritizeTimeOverSizeThresholds(true).setBackBuffer(10_000, true).build();
        http = new Net.Http(Iptv.ua(), 12000, 15000);
        // ⚙️ the decoder fed on its own thread (asynchronous queueing): Media3 does it by itself from Android 12; on older boxes it is
        // asked here — and if the decoder fails with it, it is switched off on this box for good (setting «asyncq»)
        androidx.media3.exoplayer.DefaultRenderersFactory rf = new androidx.media3.exoplayer.DefaultRenderersFactory(this).setEnableDecoderFallback(true);
        asyncQ = android.os.Build.VERSION.SDK_INT < 31 && !"off".equals(Access.set(this).getString("asyncq", "on"));
        if (asyncQ) rf.forceEnableMediaCodecAsynchronousQueueing();
        player = new ExoPlayer.Builder(this, rf).setBandwidthMeter(meter).setTrackSelector(trackSel).setLoadControl(loadCtl)
                .setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(new androidx.media3.datasource.DefaultDataSource.Factory(this, http))).build();
        view.setPlayer(player);
        h.removeCallbacks(capWatch); h.postDelayed(capWatch, 1500);
        up4k = "on".equals(Access.set(this).getString("up4k", "off"));
        if (up4k) try { player.setVideoEffects(Up4K.effects(this)); } catch (Throwable t) { up4k = false; }   // 🔷 sharpened at its own size; scaled only on a 4K output
        pmode = Access.set(this).getString("pmode", "fb"); if (!"off".equals(pmode)) pSend(this, pcur(), null);   // quiet: a box with no engine is not told so on every channel
        player.addListener(new Player.Listener() {
            @Override public void onRenderedFirstFrame() { coverHide(); if (ENGINE && !"off".equals(pmode)) { sent = null; pSend(PlayerActivity.this, pcur(), null); } }   // the engine may fall back with a new stream: the mode written again after its first picture
            @Override public void onPlaybackStateChanged(int s) {
                if (s == Player.STATE_READY && replayAt != 0) h.postDelayed(PlayerActivity.this::replayTry, 1500);
                if (s == Player.STATE_READY && listNext) { listNext = false; h.postDelayed(() -> { if (listOn || menuOn) return; listShow(true);
                    if (PAGED && plNext == null) { zapList(); int gi = zg == null ? -1 : lists.indexOf(zg); if (gi > 0) { li = gi; listView(); sel = Math.max(0, posOf(cur)); listFill(); listMark(); } }   // a group's card: the panel on that group
                    String pn = plNext; plNext = null; int at = pn == null ? -1 : plists.indexOf(pn); if (at > 0) { pi = at; li = 0; listsBuild(); level = 1; lsel = Math.min(1, lists.size() - 1); listFill(); listMark(); } }, 400); }   // 📂 a group card   // ⏪ «شاهد الهدف»
                if (s == Player.STATE_READY && !playedOnce) timed("ready");
                if (s == Player.STATE_READY) { ringBad = 0; cools = 0; HFAIL.remove(hostOf(urls[i])); srcKeep(); playedOnce = true; net.removeCallbacks(stall); net.postDelayed(() -> errors = 0, 20000); if (errors > 0 || retryNote) { retryNote = false; setNote(null); if (bar.getAlpha() > 0.01f && player.getPlayWhenReady()) showBar(2500); } fill(); h.removeCallbacks(warmNext); h.postDelayed(warmNext, 3000); }
                if (s == Player.STATE_BUFFERING) { net.removeCallbacks(stall); stallGot = -1; net.postDelayed(stall, playedOnce ? 12000 : 6000); }   // a source that never played: 6 s, then the next
                if (s == Player.STATE_ENDED && vod()) { vodEnd(); return; }
                if (s == Player.STATE_ENDED) retry();   // a live stream that "ends" has dropped
            }
            @Override public void onPlayerError(PlaybackException e) {
                // ⚙️ the decoder refused the asynchronous feed: off on this box (the next channel opens the usual way)
                if (asyncQ && e.errorCode >= PlaybackException.ERROR_CODE_DECODER_INIT_FAILED && e.errorCode <= PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED) { asyncQ = false; Access.set(PlayerActivity.this).edit().putString("asyncq", "off").apply(); }
                // 🌐 a network failure while Cronet carried it: plain HTTP from the next try (this session)
                if (e.errorCode >= PlaybackException.ERROR_CODE_IO_UNSPECIFIED && e.errorCode < PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED && errors >= 1) Net.fallBack();
                // the 4K picture asks the GPU more than some boxes give: an error in the picture's processing → plain picture
                if (up4k && (e.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED || e.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED)) {
                    up4kOff("تحسين الصورة ما يشتغل على هالجهاز — رجعت الصورة العادية", false);
                }
                httpCode = 0; for (Throwable q = e; q != null; q = q.getCause()) if (q instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) { httpCode = ((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) q).responseCode; break; }
                if (!playedOnce) timed("error " + e.getErrorCodeName());
                retry();
            }
            @Override public void onVideoSizeChanged(androidx.media3.common.VideoSize vs) { vw = vs.width * (vs.pixelWidthHeightRatio > 0 ? vs.pixelWidthHeightRatio : 1f); vh = vs.height; fit(); }
        });
        root.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> fit());
        player.addAnalyticsListener(new AnalyticsListener() {
            @Override public void onVideoDecoderInitialized(EventTime t, String d, long a, long b) { decoder = d; fill(); }
            @Override public void onVideoInputFormatChanged(EventTime t, Format f, DecoderReuseEvaluation r) { fill(); }
            @Override public void onBandwidthEstimate(EventTime t, int ms, long bytes, long bps) { if (!segRate && ms > 300 && bytes > 0 && System.currentTimeMillis() - since > 8000) { long r = bytes * 8000L / ms; rateBps = rateBps <= 0 ? r : (rateBps * 3 + r) / 4; } fill(); }
            @Override public void onLoadCompleted(EventTime t, androidx.media3.exoplayer.source.LoadEventInfo in, androidx.media3.exoplayer.source.MediaLoadData d) {
                if (d.dataType == C.DATA_TYPE_MEDIA || loads < 2) loads++; if (firstAt == 0) firstAt = System.currentTimeMillis();
                long dur = d.mediaEndTimeMs - d.mediaStartTimeMs;
                if (d.dataType != C.DATA_TYPE_MEDIA || d.trackType == C.TRACK_TYPE_AUDIO || dur < 500 || in.bytesLoaded <= 0) return;
                long r = in.bytesLoaded * 8000L / dur; if (!segRate) rateBps = 0; segRate = true; rateBps = rateBps <= 0 ? r : (rateBps * 2 + r) / 3;
            }
            // 🔷 the box can't keep up with the picture's processing (≥ 30 frames dropped in under 20 s, past the channel's start):
            // the plain picture, smooth again — and the setting off, so it isn't asked of this box again
            @Override public void onDroppedVideoFrames(EventTime t, int n, long ms) {
                if (up4k && n >= 30 && ms > 0 && ms < 20000 && System.currentTimeMillis() - since > 6000) up4kOff("🔷 الجهاز ما لحق على تحسين الصورة — أطفأته لتبقى القنوات سلسة", true);
            }
        });
        if (back != null) resumed(back, in); else play();
        tick.run();
        sleepArm();
    }

    // ---- the picture's width: 0 smart, 1 as it is (black sides stay), 2 fill the screen (crops)
    PlayerView view;

    /**
     * 📺 another TV is looking at this screen (Cast): the video's own surface is a hardware layer the screen capture does not see
     * (the viewer got a black picture with sound — Mi boxes), so while someone watches the video goes to a TextureView, which it does;
     * the surface comes back when no one asks any more.
     */
    private android.view.TextureView capTex; private boolean capOn;
    // only the boxes whose capture misses the video surface (Mi); TX shows the player as it is — no TextureView (GPU composition) there
    private static final boolean CAP_TEX = "xiaomi".equalsIgnoreCase(android.os.Build.MANUFACTURER) || "xiaomi".equalsIgnoreCase(android.os.Build.BRAND);
    private final Runnable capWatch = new Runnable() { @Override public void run() {
        if (isFinishing() || player == null) return;
        try {
            boolean want = CAP_TEX && Cast.on != null && System.currentTimeMillis() - Cast.askedAt < 20000;
            if (want != capOn) {
                capOn = want;
                if (want) {
                    if (capTex == null) {
                        capTex = new android.view.TextureView(PlayerActivity.this);
                        View f = view.findViewById(androidx.media3.ui.R.id.exo_content_frame);
                        if (f instanceof android.view.ViewGroup) ((android.view.ViewGroup) f).addView(capTex, Math.min(1, ((android.view.ViewGroup) f).getChildCount()), new FrameLayout.LayoutParams(-1, -1));
                        else rootF.addView(capTex, 1, new FrameLayout.LayoutParams(-1, -1));
                    }
                    capTex.setVisibility(View.VISIBLE); player.setVideoTextureView(capTex);
                } else {
                    View sv = view.getVideoSurfaceView();
                    if (sv instanceof android.view.SurfaceView) player.setVideoSurfaceView((android.view.SurfaceView) sv);
                    if (capTex != null) capTex.setVisibility(View.GONE);
                }
            }
        } catch (Throwable t) { Crash.note(PlayerActivity.this, "cast surface: " + t); }
        h.postDelayed(this, 1500);
    } };
    private boolean up4k;
    private volatile long rateBps; private volatile boolean segRate;   // the stream's own bitrate, measured
    // ⚽ «وضع الصورة» like a TV's football mode: set in the box's own display engine (Allwinner's «enhance», the picture's last
    // stop before the HDMI), so the decoder and the GPU do nothing more and the stream can't stutter from it. Through the TV's
    // own adb (SelfAdb): only the display service's setEnhanceComponent (25) with this app's fixed numbers.
    private String pmode = "fb";
    private static final int[] POPT = {1, 2, 6, 5, 4, 3, -1};   // the engine's items: bright, contrast, saturation, edge, detail, denoise · -1: colour temperature (its own call, 31)
    private static final int[][] PSTEP = { {3, 4, 5, 6, 7}, {0, 2, 4, 6, 8, 10}, {2, 4, 5, 6, 7, 8, 10}, {0, 2, 4, 6, 8, 10}, {0, 2, 4, 6, 8, 10}, {0, 1, 2, 3, 4, 5, 6, 8, 10}, {10, 15, 20, 25, 30, 35, 40} };   // shortcut: the temperature's range and which way is cool are untested (T6 read 25), check on T6 then fix the steps
    private static final String[] PNAME = {"☀  السطوع", "◑  التباين", "🎨  الألوان (العشب)", "🔪  الحدّة", "🔍  التفاصيل", "🧹  إزالة التشويش", "🌡  حرارة اللون"};
    private static final int[] PNORM = {5, 0, 4, 0, 2, 5, 25}, PFB = {5, 8, 8, 10, 10, 5, 25}, PDK = {4, 10, 6, 10, 8, 5, 25};   // dk: the deep-green, cinema-graded look (darker mids, less saturation)   // tuned on T6 by eye (2026-12-15)   // brightness is 0–10 on T6 (50 read back as 10: the whole picture washed out)   // T6's own values · football: contrast, colour, edges up
    private int[] pmy() { return pmyOf(this); }
    private int[] pcur() { return pvals(this, pmode); }
    static int[] pvals(android.content.Context c, String m) { return "fb".equals(m) ? PFB : "dk".equals(m) ? PDK : "my".equals(m) ? pmyOf(c) : PNORM; }
    static int[] pmyOf(android.content.Context c) {
        int[] v = PFB.clone(); String[] p = Access.set(c).getString("pgrade", "").split(",");
        // builds before 396 saved five values: the others keep their defaults
        for (int k = 0; k < v.length && k < p.length && p.length >= 5; k++) try { v[k] = Integer.parseInt(p[k].trim()); } catch (Exception ignored) { }
        if (v[0] > 10) v[0] = 5;   // saved by builds that took brightness for 0–100
        return v;
    }
    private void pApply() { pSend(getApplicationContext(), pcur(), () -> runOnUiThread(() -> flash("⚽ وضع الصورة: هالجهاز ما فيه محرّك الصورة (Allwinner) أو تصحيح الشبكة مطفأ"))); }
    /** the numbers into the display engine, through the TV's own adb (no player needed); «fail» when the engine does not answer */
    private static final boolean ENGINE = android.os.Build.HARDWARE.startsWith("sun");   // Allwinner (T6: sun50iw9p1) — the only display engine wired up
    private static volatile int[] sent;   // what the engine holds since this app started
    static void pSend(android.content.Context c, int[] v, Runnable fail) {
        if (!ENGINE) { if (fail != null) fail.run(); return; }   // no self-adb call on boxes without it (MI, TX): it blinked the picture
        StringBuilder sb = new StringBuilder(); final int[] was = sent;
        for (int k = 0; k < v.length; k++) if ((was == null ? !(POPT[k] < 0 && v[k] == 25) : was[k] != v[k])) sb.append(POPT[k] < 0 ? "service call vendor.display.output.IDisplayOutputManager/default 31 i32 0 i32 " + v[k] + ";"
            : "service call vendor.display.output.IDisplayOutputManager/default 25 i32 0 i32 " + POPT[k] + " i32 " + v[k] + ";");
        if (sb.length() == 0) return;   // each write makes the panel blink: only what changed, nothing when a channel opens with the same mode
        android.content.Context app = c.getApplicationContext(); String cmd = sb.toString(); final int[] now = v.clone();
        new Thread(() -> { String r = ""; try { r = SelfAdb.shell(app, cmd, 0, 8000); } catch (Exception ignored) { }
            if (r.contains("Parcel(00000000")) sent = now; else if (fail != null) fail.run();
        }, "pq").start();
    }
    /** 📱 the phone remote reads: «mode;bright,contrast,colour,edge,detail» (mode: off / fb / dk / my) */
    static String pictureGet(android.content.Context c) {
        int[] v = pmyOf(c); StringBuilder sb = new StringBuilder(Access.set(c).getString("pmode", "fb")).append(';');
        for (int k = 0; k < v.length; k++) sb.append(k > 0 ? "," : "").append(v[k]);
        return sb.toString();
    }
    /** 📱 the phone remote sets: «off», «fb», «my» or «my:50,6,7,4,5» — saved, applied, and shown in an open player's menu */
    static void pictureSet(android.content.Context c, String body) {
        String m = body == null ? "" : body.trim(); String vals = null;
        if (m.startsWith("my:")) { vals = m.substring(3); m = "my"; }
        if (!m.equals("off") && !m.equals("fb") && !m.equals("dk") && !m.equals("my")) return;
        if (vals != null) { String[] p = vals.split(","); if (p.length != POPT.length) return; StringBuilder ok = new StringBuilder();
            for (int k = 0; k < p.length; k++) try { int x = Integer.parseInt(p[k].trim()); if (x < 0 || x > 100) return; ok.append(k > 0 ? "," : "").append(x); } catch (Exception e) { return; }
            Access.set(c).edit().putString("pgrade", ok.toString()).apply(); }
        Access.set(c).edit().putString("pmode", m).apply();
        PlayerActivity p = live; if (p != null) { p.pmode = m; p.h.post(() -> { if (p.menuOn && p.menuLv == 0) p.menuFill(); }); }   // an open menu shows the new values
        pSend(c, pvals(c, m), () -> { PlayerActivity q = live; if (q != null) q.flash("⚽ وضع الصورة: هالجهاز ما فيه محرّك الصورة (Allwinner) أو تصحيح الشبكة مطفأ"); });
    }
    private void up4kOff(String why, boolean reopen) {
        if (!up4k) return; up4k = false;
        try { Access.set(this).edit().putString("up4k", "off").apply(); } catch (Throwable ignored) { }
        HomeActivity hm = HomeActivity.alive; if (hm != null) hm.run("try{SET.up4k='off'}catch(e){}");
        try { player.setVideoEffects(new java.util.ArrayList<>()); } catch (Throwable ignored) { }
        android.widget.Toast.makeText(this, why, android.widget.Toast.LENGTH_LONG).show();
        if (reopen) { player.stop(); open(); }
    }
    private float vw, vh;
    private int fitMode = 0;
    private static final String[] FIT_NAMES = {"عرض ذكي", "الأصلي", "ملء الشاشة"};

    /** smart: a picture narrower than the screen (4:3, or a 16:9 one inside black bars) is enlarged until the side bars shrink,
     *  cropping at most ~16% of its top and bottom (never more, so faces and scores stay); a wide one just fills. */
    void fit() {
        if (view == null || vw <= 0 || vh <= 0) return; if (brw != null && brw.on()) { view.setScaleX(1f); view.setScaleY(1f); return; }
        View p = (View) view.getParent();
        if (p == null || p.getWidth() == 0 || p.getHeight() == 0) return;
        float screen = p.getWidth() / (float) p.getHeight(), ar = vw / vh, z = 1f;
        if (fitMode == 2) z = Math.max(screen / ar, 1f);
        else if (fitMode == 0) z = ar >= screen ? 1f : Math.min(screen / ar, 1.16f);
        view.setScaleX(z); view.setScaleY(z);
    }

    // ---- ⚽ (31 Dec) while a match's carrier connects: its two sides and the score, not black. The same picture whoever carries it (the site player's Face.coverMatch has the same measures)
    private FrameLayout mcov; private ImageView mcA, mcB; private TextView mcS;
    private void buildCover(FrameLayout root) {
        mcov = new FrameLayout(this); LinearLayout mid = new LinearLayout(this); mid.setGravity(Gravity.CENTER); mid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); mcA = new ImageView(this); mcB = new ImageView(this); mcS = text(50, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF); mcS.setGravity(Gravity.CENTER); mcS.setPadding((int) dp(34), 0, (int) dp(34), 0);
        int L = (int) dp(132); mid.addView(mcB, new LinearLayout.LayoutParams(L, L)); mid.addView(mcS); mid.addView(mcA, new LinearLayout.LayoutParams(L, L));   // (the home side on the right, its number beside it)
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER); p.bottomMargin = (int) dp(46); mcov.addView(mid, p); root.addView(mcov, new FrameLayout.LayoutParams(-1, -1)); mcov.setVisibility(View.GONE);
    }
    private void coverShow() {
        mcov.animate().cancel(); org.json.JSONObject x = null; try { if (inRing() && mxs != null && i < mxs.length && mxs[i] != null && mxs[i].startsWith("{") && (brw == null || !brw.on())) x = new org.json.JSONObject(mxs[i]); } catch (Throwable ignored) { }
        if (x == null) { mcov.setVisibility(View.GONE); return; } org.json.JSONObject m = matchOf(mkOf(i)); String sc = m == null || m.optString("sc").isEmpty() ? x.optString("sc") : m.optString("sc"); mcov.setBackgroundColor(still != null ? 0 : Color.BLACK); mcS.setText("\u200F" + sc); mcS.setVisibility(sc.isEmpty() ? View.GONE : View.VISIBLE); crest(mcA, x.optString("a")); crest(mcB, x.optString("b")); mcov.setAlpha(1f); mcov.setVisibility(View.VISIBLE);
    }
    private void coverHide() { if (mcov != null && mcov.getVisibility() == View.VISIBLE) mcov.animate().alpha(0f).setDuration(220).withEndAction(() -> mcov.setVisibility(View.GONE)); }
    private void crest(ImageView v, String u) {
        v.setTag(u); v.setVisibility(u.isEmpty() ? View.GONE : View.VISIBLE); String k = u + "#264"; Bitmap c = LOGOS.get(k); v.setImageBitmap(c); if (c != null || u.isEmpty()) return;
        new Thread(() -> { try { java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(u).openConnection(); con.setConnectTimeout(6000); con.setReadTimeout(8000); Bitmap bm = small(con.getInputStream(), 264); if (bm != null) { LOGOS.put(k, bm); runOnUiThread(() -> { if (u.equals(v.getTag())) v.setImageBitmap(bm); }); } } catch (Exception ignored) { } }, "crest").start();
    }

    // ---- the bar: a tvOS glass sheet at the bottom
    private void buildBar(FrameLayout root) {
        Typeface bold = Typeface.create("sans-serif", Typeface.BOLD), med = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setPadding((int) dp(22), (int) dp(14), (int) dp(22), (int) dp(14));
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xB81E252C, 0xD0121820, 0xE00A0E12});
        glass.setCornerRadius(dp(24));
        glass.setStroke((int) dp(1), 0x40FFFFFF);
        bar.setBackground(glass);
        bar.setElevation(dp(16));
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        num = text(22, bold, Color.WHITE);
        num.setMinWidth((int) dp(46)); num.setGravity(Gravity.CENTER);
        GradientDrawable nb = new GradientDrawable(); nb.setColor(0x26FFFFFF); nb.setCornerRadius(dp(12));
        num.setBackground(nb); num.setPadding((int) dp(10), (int) dp(3), (int) dp(10), (int) dp(3));
        // the channel's picture big and alone in its own column on the left, the name above it; the rest of the info on the right
        logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout logoCol = new LinearLayout(this); logoCol.setOrientation(LinearLayout.VERTICAL); logoCol.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lcp = new LinearLayout.LayoutParams(-2, -2);
        LinearLayout names_ = new LinearLayout(this); names_.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1); nl.setMarginStart((int) dp(12));   // the info takes the room left; the number keeps its place on the right
        name = text(21, bold, Color.WHITE); name.setMaxLines(2); name.setMaxWidth((int) dp(620)); name.setGravity(Gravity.LEFT);   // the whole name (two lines at most)
        group = text(12, med, 0xCCE9EEF2); group.setSingleLine(true); group.setGravity(Gravity.LEFT);
        prog = text(13, med, 0xFF9FE3B4); prog.setSingleLine(true); prog.setGravity(Gravity.LEFT); prog.setEllipsize(android.text.TextUtils.TruncateAt.END); prog.setVisibility(View.GONE);
        names_.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); names_.setGravity(Gravity.LEFT); names_.addView(name); names_.addView(group); names_.addView(prog);
        logoCol.addView(logo, new LinearLayout.LayoutParams((int) dp(132), (int) dp(132)));   // the channel's picture big, at the far left
        // the programme on now: its logo (white on transparent) and a thin line of how far it has gone, as a receiver shows
        nowRow = new LinearLayout(this); nowRow.setGravity(Gravity.CENTER_VERTICAL); nowRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        plogo = new ImageView(this); plogo.setAdjustViewBounds(true); plogo.setScaleType(ImageView.ScaleType.FIT_CENTER); plogo.setMaxWidth((int) dp(110)); plogo.setVisibility(View.GONE);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, (int) dp(28)); plp.setMarginEnd((int) dp(10));
        nowRow.addView(plogo, plp);
        LinearLayout track = new LinearLayout(this); track.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable tb = new GradientDrawable(); tb.setColor(0x33FFFFFF); tb.setCornerRadius(dp(2)); track.setBackground(tb);
        pdone = new View(this); GradientDrawable pd = new GradientDrawable(); pd.setColor(0xFF3DDC97); pd.setCornerRadius(dp(2)); pdone.setBackground(pd);
        pleft = new View(this);
        track.addView(pdone, new LinearLayout.LayoutParams(0, -1, 0f)); track.addView(pleft, new LinearLayout.LayoutParams(0, -1, 1f));
        nowRow.addView(track, new LinearLayout.LayoutParams(0, (int) dp(4), 1f));
        LinearLayout.LayoutParams nrp = new LinearLayout.LayoutParams(-1, -2); nrp.topMargin = (int) dp(6);
        names_.addView(nowRow, nrp); nowRow.setVisibility(View.GONE);
        // the signal meter (from the connection's speed against what the stream needs) and the clock
        LinearLayout sig = new LinearLayout(this); sig.setGravity(Gravity.BOTTOM);
        for (int k = 0; k < 5; k++) {
            View v = new View(this); GradientDrawable d = new GradientDrawable(); d.setCornerRadius(dp(2)); d.setColor(0x40FFFFFF); v.setBackground(d);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams((int) dp(4), (int) dp(6 + k * 3)); p.setMarginStart((int) dp(2));
            sig.addView(v, p); signal[k] = v;
        }
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, (int) dp(20)); sp.setMarginStart((int) dp(12));
        top.addView(sig, sp);
        clock = text(15, med, 0xE6FFFFFF);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2); cp.setMarginStart((int) dp(12));
        top.addView(clock, cp);
        LinearLayout.LayoutParams nup = new LinearLayout.LayoutParams(-2, -2); nup.leftMargin = (int) dp(14); top.addView(num, nup);
        top.addView(logoCol, 0, lcp); top.addView(names_, 1, nl);   // [logo | name · tags · bitrate ....... signal · clock · number]
        bar.addView(top);

        chips = new LinearLayout(this);
        chips.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(-1, -2); chp.topMargin = (int) dp(10);
        names_.addView(chips, chp);
        // the second row: sound and decoder (one long row would squeeze the last chip into a column of letters)
        chips2 = new LinearLayout(this);
        chips2.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams chp2 = new LinearLayout.LayoutParams(-1, -2); chp2.topMargin = (int) dp(6);
        names_.addView(chips2, chp2);
        // what the remote does here (changes with the stream: a recording can be wound, a live channel cannot)
        hint = text(11, med, 0x99FFFFFF);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-2, -2); hp.topMargin = (int) dp(8);
        bar.addView(hint, hp); hint.setVisibility(View.GONE);   // the bar is kept simple: the keys are in ☰
        note = text(13, med, 0xFFFFD27A); note.setVisibility(View.GONE);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2); np.topMargin = (int) dp(8);
        bar.addView(note, np);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins((int) dp(40), 0, (int) dp(40), (int) dp(26));
        root.addView(bar, lp);
        // 🕒 the clock hung at the top centre, half see-through (50%), all the time; setting «pclock» = off hides it
        hang = text(26, Typeface.create("sans-serif-medium", Typeface.NORMAL), 0xFFFFFFFF);
        hang.setShadowLayer(dp(6), 0, dp(1), 0x99000000);
        hang.setAlpha(0.38f);   // a bit more see-through (asked 20 Nov)
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        tp.setMargins(0, (int) dp(22), 0, 0);
        root.addView(hang, tp);
        if ("off".equals(Access.set(this).getString("pclock", "on"))) hang.setVisibility(View.GONE);
        topTick.run();
        count = text(17, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF);
        count.setShadowLayer(dp(5), 0, dp(1), 0xCC000000);
        GradientDrawable cb = new GradientDrawable(); cb.setColor(0xB3101216); cb.setCornerRadius(dp(16)); count.setBackground(cb);
        count.setPadding((int) dp(14), (int) dp(6), (int) dp(14), (int) dp(6));
        FrameLayout.LayoutParams cdp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cdp.setMargins(0, (int) dp(66), 0, 0);
        root.addView(count, cdp); count.setVisibility(View.GONE);
        countTick.run();
        // ⏭ «التالي» in the bottom-right corner while the channel plays: the next programme's logo (or its name), like a
        // broadcaster's own corner; hidden while the bar, the list or the menu is up
        // the programme's logo at the right; to its left «الآن / التالي · 9:30» and the programme's name under it; a little see-through
        nextBox = new LinearLayout(this); nextBox.setOrientation(LinearLayout.HORIZONTAL); nextBox.setGravity(Gravity.CENTER_VERTICAL);
        nextBox.setBackground(null);   // transparent: the text's shadow keeps it readable
        nextBox.setPadding((int) dp(12), (int) dp(8), (int) dp(12), (int) dp(8));
        nextTxt = text(16, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF); nextTxt.setShadowLayer(dp(6), 0, dp(1), 0xF0000000);
        nextImg = new ImageView(this); nextImg.setAdjustViewBounds(true); nextImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        nextImg.setMaxWidth((int) dp(120)); nextImg.setMaxHeight((int) dp(56));
        LinearLayout.LayoutParams nip = new LinearLayout.LayoutParams(-2, -2); nip.leftMargin = (int) dp(12);
        nextName = text(15, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF); nextName.setShadowLayer(dp(6), 0, dp(1), 0xF0000000);
        nextName.setGravity(Gravity.CENTER); nextName.setMaxWidth((int) dp(260)); nextName.setMaxLines(3); nextName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nextTxt.setGravity(Gravity.RIGHT); nextName.setGravity(Gravity.RIGHT);
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams nnp = new LinearLayout.LayoutParams(-2, -2); nnp.topMargin = (int) dp(2);
        col.addView(nextTxt); col.addView(nextName, nnp);
        nextBox.addView(col); nextBox.addView(nextImg, nip); nextBox.setAlpha(0.7f);
        FrameLayout.LayoutParams nxp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT);
        nxp.setMargins(0, 0, (int) dp(36), (int) dp(30));
        root.addView(nextBox, nxp); nextBox.setVisibility(View.GONE);
        cd.postDelayed(nextTick, 4000);
        goalBuild(root);
    }
    // -1: by itself — «الآن» until 15 min before it ends, then «التالي»; ◀ ▶ choose one for 8 s
    private int nextAt = -1, nextShown = 0;
    private final Runnable nextBack = () -> { nextAt = -1; try { nextFill(); } catch (Throwable ignored) { } };
    LinearLayout nextBox; private TextView nextTxt, nextName; private ImageView nextImg; private String nextUrl = "";
    // ⏱ when the channel settles (its bar gone): «الآن» for 10 s, then «التالي»
    private void nextNowFirst() { nextAt = -1; nextUrl = "\u0000"; try { nextFill(); } catch (Throwable ignored) { } }
    private final Runnable nextTick = new Runnable() { @Override public void run() {
        cd.removeCallbacks(this); cd.postDelayed(this, 20000);
        try { nextFill(); } catch (Throwable t) { if (nextBox != null) nextBox.setVisibility(View.GONE); }
    } };
    /** the guide's episode words made short: «… · الموسم 3 الحلقة 352» / «… - الحلقة 20» → «… ح352» */
    static String shortEp(String t) {
        String s = (t == null ? "" : t).trim();
        s = s.replaceAll("\\s*[·\\-–|،,]?\\s*(?:الموسم|موسم)\\s*\\d+\\s*[·\\-–|،,]?\\s*(?:الحلقة|الحلقه|حلقة)\\s*(\\d+)", " ح$1");
        s = s.replaceAll("\\s*[·\\-–|،,]?\\s*(?:الحلقة|الحلقه|حلقة)\\s*(\\d+)", " ح$1");
        s = s.replaceAll("\\s*[·\\-–|،,]?\\s*(?:الموسم|موسم)\\s*\\d+\\s*$", "").trim();
        return s.length() > 50 ? s.substring(0, 49) + "…" : s;
    }
    private void nextFill() {
        if (nextBox == null) return;
        boolean busy = (bar != null && bar.getAlpha() > 0.01f) || (listPanel != null && listPanel.getVisibility() == View.VISIBLE)
            || (menuPanel != null && menuPanel.getVisibility() == View.VISIBLE) || "off".equals(Access.set(this).getString("pnext", "on"));
        org.json.JSONArray nx = null;
        java.util.List<org.json.JSONArray> ps = progs(i);   // [0] on now, [1] next…
        int at = nextAt;
        // the guide's first programme still to end may not have begun (a gap in the guide: the one on air is missing) — then it is
        // «التالي» with its start, never «الآن» with a time that is really the end of what plays
        long nowS = System.currentTimeMillis() / 1000;
        boolean onAir = false; try { onAir = !ps.isEmpty() && ps.get(0).getLong(0) <= nowS; } catch (Throwable ignored) { }
        // by itself: the programme on air («الآن · حتى …»), and 15 min before it ends the next one («التالي · …»); ◀ ▶ choose for 8 s
        if (at < 0) { at = 0; try { if (onAir && ps.size() > 1 && ps.get(0).getLong(1) - nowS <= 15 * 60) at = 1; } catch (Throwable ignored) { } }
        if (at >= ps.size()) at = Math.max(0, ps.size() - 1);
        nextShown = at;
        if (!ps.isEmpty()) nx = ps.get(at);
        if (busy || nx == null) { nextBox.setVisibility(View.GONE); return; }
        String logo = nx.length() > 4 ? nx.optString(4, "") : "", pic = nx.length() > 3 ? nx.optString(3, "") : "", u = !logo.isEmpty() ? logo : pic;
        String title = shortEp(nx.optString(2, ""));   // «المدينة البعيدة · الموسم 3 الحلقة 352» → «المدينة البعيدة ح352»
        int step = onAir ? at : at + 1;   // 0 on air, 1 next, 2+ after it
        String tag = step == 0 ? "الآن" : step == 1 ? "التالي" : "بعده";
        // «الآن · حتى 9:00» — the time it ends (not its start); a later one: its start
        nextTxt.setText(step == 0 ? tag + " · حتى " + clock(nx.optLong(1)) : tag + " · " + clock(nx.optLong(0)));
        nextName.setText(title);
        nextName.setVisibility(title.isEmpty() ? View.GONE : View.VISIBLE);   // the programme's name under its logo
        nextBox.setVisibility(View.VISIBLE);
        if (u.equals(nextUrl)) return; nextUrl = u;
        if (u.isEmpty()) { nextImg.setImageDrawable(null); nextImg.setVisibility(View.GONE); return; }
        Bitmap c = LOGOS.get(u); if (c != null) { nextImg.setImageBitmap(c); nextImg.setVisibility(View.VISIBLE); return; }
        nextImg.setVisibility(View.GONE);
        final String want = u;
        new Thread(() -> {
            try {
                java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(want).openConnection();
                con.setConnectTimeout(6000); con.setReadTimeout(8000);
                Bitmap bm = small(con.getInputStream(), 256);
                if (bm != null) { LOGOS.put(want, bm); runOnUiThread(() -> { if (want.equals(nextUrl)) { nextImg.setImageBitmap(bm); nextImg.setVisibility(View.VISIBLE); } }); }
            } catch (Exception ignored) { }
        }, "nextlogo").start();
    }

    // ---- OK: the channel list at the side, like TiviMate's. Three levels: the channels ▶ their groups ▶ the playlists (◀ or
    // OK goes back in); next to the list, the chosen channel's guide by the hour, the whole column. ↑↓ choose, OK plays it
    // (OK again on the playing one closes it), BACK closes (from a group or playlist level: back to the channels); it hides by
    // itself after 10 s untouched
    private FrameLayout listPanel; private android.widget.ListView listLv; private android.widget.BaseAdapter listAd;
    private TextView listHead; int sel; private boolean listOn;
    int level, lsel;                                   // 0 channels · 1 groups · 2 playlists, and the cursor there
    private final java.util.List<String> plists = new java.util.ArrayList<>(); int pi = 0;   // 0 = every playlist
    private final java.util.Map<String, Integer> gCount = new java.util.HashMap<>(), pCount = new java.util.HashMap<>();
    private FrameLayout epgCol; private LinearLayout epgRows; private TextView epgHead;
    private String plOf(int k) { return pls != null && k < pls.length && pls[k] != null ? pls[k] : ""; }
    private final java.util.Set<String> gone = new java.util.HashSet<>();   // deleted here (the home drops them from its lists too)
    private boolean inPl(int k) { return !gone.contains(nOf(k).trim().toLowerCase(Locale.ROOT)) && (pi == 0 || plists.size() <= pi || plists.get(pi).equals(plOf(k))); }
    private final Runnable listHide = () -> listShow(false);
    private void buildList(FrameLayout root) {
        listPanel = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, new int[] { 0xF0101216, 0xD8101216, 0x00101216 });
        listPanel.setBackground(g);
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int) dp(18), (int) dp(26), (int) dp(30), (int) dp(20));
        listHead = text(15, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF);
        listHead.setGravity(Gravity.END); listHead.setPadding(0, 0, (int) dp(10), (int) dp(12));
        box.addView(listHead);
        listLv = new android.widget.ListView(this);
        listLv.setDivider(null); listLv.setDividerHeight(0); listLv.setSelector(new android.graphics.drawable.ColorDrawable(0));
        listLv.setVerticalScrollBarEnabled(false); listLv.setFocusable(false); listLv.setItemsCanFocus(false); listLv.setCacheColorHint(0);
        listAd = new android.widget.BaseAdapter() {
            @Override public int getCount() { return level == 0 ? lview.length : level == 1 ? lists.size() : plists.size(); }
            @Override public Object getItem(int q) { return q < lview.length ? lview[q] : -1; }
            @Override public long getItemId(int q) { return q; }
            @Override public View getView(int q, View cv, android.view.ViewGroup parent) {
                LinearLayout r = cv instanceof LinearLayout ? (LinearLayout) cv : listRow();
                listBind(r, q); return r;
            }
        };
        listLv.setAdapter(listAd);
        box.addView(listLv, new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView tip = text(10.5f, Typeface.DEFAULT, 0x99FFFFFF); tip.setGravity(Gravity.END);
        tip.setText("↑↓ اختر · ▶ المجموعات ثم القوائم · ◀ ارجع · ◀ مطوّلاً بالحرف · OK شغّل · OK مطوّلاً ⭐"); tip.setPadding(0, (int) dp(10), (int) dp(10), 0);
        box.addView(tip);
        listPanel.addView(box, new FrameLayout.LayoutParams(-1, -1));
        listLv.setOnItemClickListener((pa, v, pos, id) -> {
            if (level > 0) { lsel = pos; tapKey(KeyEvent.KEYCODE_DPAD_CENTER); return; }
            if (pos >= lview.length) return;
            if (lview[pos] == cur) { listShow(false); return; }
            sel = pos; zapPick(lview[pos]); i = lview[pos]; listShow(false); play(); fill(); showBar(6000);
        });
        root.addView(listPanel, new FrameLayout.LayoutParams((int) dp(400), -1, Gravity.RIGHT));
        listPanel.setVisibility(View.GONE);
        // 📅 the chosen channel's guide, hour by hour, in the free space next to the list
        epgCol = new FrameLayout(this);
        epgCol.setBackground(new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, new int[] { 0xE6101216, 0xC0101216, 0x00101216 }));
        LinearLayout eb = new LinearLayout(this); eb.setOrientation(LinearLayout.VERTICAL); eb.setPadding((int) dp(40), (int) dp(26), (int) dp(14), (int) dp(20));
        epgHead = text(14, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xB3FFFFFF); epgHead.setGravity(Gravity.END); epgHead.setPadding(0, 0, (int) dp(8), (int) dp(12));
        epgHead.setSingleLine(true); epgHead.setEllipsize(android.text.TextUtils.TruncateAt.END);
        eb.addView(epgHead);
        epgRows = new LinearLayout(this); epgRows.setOrientation(LinearLayout.VERTICAL);
        eb.addView(epgRows, new LinearLayout.LayoutParams(-1, 0, 1f));
        epgCol.addView(eb, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams ep = new FrameLayout.LayoutParams((int) dp(420), -1, Gravity.RIGHT); ep.rightMargin = (int) dp(400);
        root.addView(epgCol, ep); epgCol.setVisibility(View.GONE);
    }
    private final Runnable epgFill = this::epgFillNow;
    private void epgFillNow() {
        if (!listOn || level != 0 || sel >= lview.length) { epgCol.setVisibility(View.GONE); return; }
        int k = lview[sel]; java.util.List<org.json.JSONArray> ps = progs(k);
        epgHead.setText("📅  " + label(k));
        epgRows.removeAllViews();
        long now = System.currentTimeMillis() / 1000;
        if (ps.isEmpty()) {
            TextView t = text(15, Typeface.DEFAULT, 0x99FFFFFF); t.setGravity(Gravity.END); t.setText("لا يوجد دليل برامج لهذه القناة"); t.setPadding(0, (int) dp(8), (int) dp(8), 0); epgRows.addView(t);
        } else for (int q = 0; q < ps.size() && q < 14; q++) try {
            org.json.JSONArray r = ps.get(q); long st = r.getLong(0), en = r.getLong(1); boolean on = st <= now;
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding((int) dp(10), (int) dp(8), (int) dp(10), (int) dp(8));
            TextView tm = text(13, Typeface.create("sans-serif-medium", Typeface.BOLD), on ? 0xFF34C759 : 0x99FFFFFF); tm.setMinWidth((int) dp(64)); tm.setText(clock(st));
            TextView ti = text(on ? 16 : 15, on ? Typeface.create("sans-serif-medium", Typeface.BOLD) : Typeface.DEFAULT, on ? 0xFFFFFFFF : 0xD9FFFFFF);
            ti.setSingleLine(true); ti.setEllipsize(android.text.TextUtils.TruncateAt.END); ti.setPadding((int) dp(10), 0, 0, 0);
            ti.setText(r.getString(2) + (on ? "  ·  باقي " + inTime(en - now) : ""));
            row.addView(tm); row.addView(ti, new LinearLayout.LayoutParams(0, -2, 1f));
            if (on) { GradientDrawable d = new GradientDrawable(); d.setColor(0x2634C759); d.setCornerRadius(dp(12)); row.setBackground(d); }
            epgRows.addView(row);
        } catch (Throwable ignored) { }
        if (epgCol.getVisibility() != View.VISIBLE) { epgCol.setAlpha(0f); epgCol.setVisibility(View.VISIBLE); epgCol.animate().alpha(1f).setDuration(140); }
    }
    // the list's lists: «الكل», then each group (country / list) in the order met — ▶ moves to the next one
    private static final String USUAL = "🔥 المعتادة";
    static final String FAVL = "⭐ المفضّلة";
    private static final String HIGH = "⚡ بيت ريت عالي";   // channels measured at 8 Mbps or more
    // 📶 each channel's bitrate, measured once (the first time it plays long enough) and kept on the device
    private static org.json.JSONObject RATES;
    private org.json.JSONObject rates() { if (RATES == null) try { RATES = new org.json.JSONObject(Access.set(this).getString("rates", "{}")); } catch (Throwable t) { RATES = new org.json.JSONObject(); } return RATES; }
    private long rateOf(int k) { return rates().optLong(nOf(k).trim().toLowerCase(Locale.ROOT), 0); }
    private void rateKeep(int k, long bps) {
        String key = nOf(k).trim().toLowerCase(Locale.ROOT); if (bps <= 0 || rates().has(key)) return;
        try { rates().put(key, bps); if (RATES.length() > 3000) RATES.remove(RATES.keys().next()); Access.set(this).edit().putString("rates", RATES.toString()).apply(); } catch (Throwable ignored) { }
    }
    private java.util.List<String> usualNow = new java.util.ArrayList<>(); private java.util.Set<String> pins = new java.util.HashSet<>(), favs = new java.util.HashSet<>();
    private int lrCode; private boolean lrHeld;   // ◀ / ▶ pressed: a short press acts on release, a held one at once
    private boolean okDown;
    final java.util.List<String> lists = new java.util.ArrayList<>();
    int li = 0;                                   // the list shown
    private static final boolean PAGED = BuildConfig.LITE;   // (Lite: ▲▼ stay inside the list chosen — zapList; the lists themselves are whole, asked 27 Dec)
    // 📚 every group of every list (name → channels), from the home; the ones not sent with the channel are listed too and filled when opened
    static volatile Map<String, Integer> GX = new java.util.LinkedHashMap<>();
    static volatile Map<String, Map<String, Integer>> GXP = new java.util.LinkedHashMap<>();   // the same, list by list («القوائم»)
    static volatile String plNext;   // the list whose groups the panel opens on (its card on the home)
    private final java.util.Set<String> gxAsked = new java.util.HashSet<>();
    private void gxAsk(String g) { gxAsk(g, null); }
    private void gxAsk(String g, Runnable then) {
        Integer full = GX.get(g); if (full == null || gxAsked.contains(g)) { if (then != null) h.post(then); return; }
        int have = 0; for (int k = 0; k < urls.length; k++) if (g.equals(gOf(k))) have++;
        if (have >= full) { if (then != null) h.post(then); return; }
        gxAsked.add(g); final int run = gxRun; final boolean[] got = { false };
        // (28 Dec) the home page is asked first (its guide, the channels you deleted); when Android has closed it, or it does not answer in time, the kept lists are read here:
        // a group used to stay with the one channel the player was opened with
        final Runnable own = () -> { if (got[0]) return; got[0] = true; new Thread(() -> { final java.util.List<String[]> l = gxOwn(g); h.post(() -> gxGot(g, null, l.toArray(new String[0][]), then, run)); }, "group-own").start(); };
        HomeActivity ha = HomeActivity.alive; if (gxDeaf || ha == null || ha.web == null) { own.run(); return; }
        final Runnable late = () -> { if (!got[0]) { gxDeaf = true; own.run(); } }; h.postDelayed(late, 2000);
        // read off the screen's thread: a group may hold thousands, and the picture and the arrows must not wait for it
        ha.web.evaluateJavascript("window.grpGive?grpGive(" + org.json.JSONObject.quote(g) + "):'[]'", v -> { if (got[0]) return; h.removeCallbacks(late); new Thread(() -> {
            org.json.JSONArray a = null; String[][] c5 = null;
            try { a = new org.json.JSONArray(String.valueOf(new org.json.JSONTokener(v).nextValue()));
                c5 = new String[a.length()][]; for (int q = 0; q < c5.length; q++) { org.json.JSONObject c = a.getJSONObject(q); c5[q] = new String[]{ c.optString("url"), c.optString("name"), c.optString("logo"), c.optString("cc"), c.optString("pl"), c.optString("ua"), c.optString("ref"), c.optString("org") }; }
            } catch (Throwable t) { Crash.note(this, "group: " + t); }
            final org.json.JSONArray A = a; final String[][] C = c5;
            h.post(() -> { if (got[0]) return; if (C == null || C.length == 0) { own.run(); return; } got[0] = true; gxGot(g, A, C, then, run); });
        }, "group").start(); });
    }
    private boolean gxDeaf; private int gxRun;   // deaf: the page did not answer once; run: which opening of the player this is (its channels start again at each)
    private void gxGot(String g, org.json.JSONArray a, String[][] c, Runnable then, int run) {
        if (isFinishing() || run != gxRun) return;
        try { if (c.length == 0) { if (then == null) gxAsked.remove(g); } else gxAdd(g, a, c, then != null); } catch (Throwable t) { Crash.note(this, "group: " + t); }
        if (then != null) then.run();
    }
    static final String ARS = "⚽ رياضة عربية", HOMEG = "🏠 الرئيسية";
    static volatile Map<String, String> GXU = new java.util.LinkedHashMap<>();   // a list's name → its address
    private static final java.util.regex.Pattern ARSW = java.util.regex.Pattern.compile("(?i)(^|[^a-z])(on.?sports?(?![a-z])|stc|jordan|iraq|oman|kuwait|bahrain|qatar|saudi|ksa|uae|emirat|dubai|abu.?dhabi|ad.sport|sharjah|libya|sudan|tunis|maroc|morocc|arr?iyad|alger|egypt|nile|palestin|leban|syria|yemen|al.?kass|alwan|thm?a?n[ae]?y|on.?time|shahid|ssc|be.?in)|[\u0621-\u064a]");
    /** a group read from the kept lists themselves */
    private java.util.List<String[]> gxOwn(String g) {
        java.util.List<String[]> o = new java.util.ArrayList<>(); java.util.Set<String> had = new java.util.HashSet<>(); boolean ars = ARS.equals(g);
        for (Map.Entry<String, String> e : GXU.entrySet()) { if (!ars) { Map<String, Integer> p = GXP.get(e.getKey()); if (p == null || !p.containsKey(g)) continue; }
            for (String[] c : M3uStore.channels(M3uStore.dir(getCacheDir(), e.getValue()), ars ? M3uStore.SPORT : g, e.getKey())) if ((!ars || ARSW.matcher(c[1]).find()) && had.add(c[0]) && o.size() < 20000) o.add(c); }
        return o;
    }
    /** the groups' names, from the home (or, before it has read its lists again, as they were kept the last time) */
    static void gxSet(android.content.Context c, String json) {
        Map<String, Integer> m = new java.util.LinkedHashMap<>(); Map<String, Map<String, Integer>> p = new java.util.LinkedHashMap<>(); Map<String, String> us = new java.util.LinkedHashMap<>(); java.io.File f = new java.io.File(c.getFilesDir(), "groups.json");
        try { boolean kept = json == null; if (kept) { if (!f.isFile()) return; byte[] b = new byte[(int) f.length()]; try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(f))) { in.readFully(b); } json = new String(b, "UTF-8"); }
            org.json.JSONArray a = new org.json.JSONArray(json); for (int k = 0; k < a.length(); k++) { org.json.JSONArray g = a.getJSONArray(k); m.put(g.getString(0), g.getInt(1));
                org.json.JSONArray l = g.optJSONArray(2); for (int q = 0; l != null && q < l.length(); q++) { org.json.JSONArray x = l.getJSONArray(q); String pl = x.getString(0); if (!p.containsKey(pl)) p.put(pl, new java.util.LinkedHashMap<>()); p.get(pl).merge(g.getString(0), x.getInt(1), Integer::sum); if (x.length() > 2) us.put(pl, x.getString(2)); } }
            if (!kept && m.size() > 0) try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(json.getBytes("UTF-8")); }
        } catch (Exception ignored) { }
        GXP = p; GXU = us; GX = m;
    }
    // 🏷️ the group a channel really belongs to: a match's carriers wear the match's name, a favourite the name its group had once (maybe in another list) — neither
    // is a group that can be filled, so the player showed that one channel alone
    private volatile Map<String, String> real = new java.util.HashMap<>();
    static String gk(String g) { return g == null ? "" : g.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{Nd}]+", ""); }
    private static boolean own(String g) { return g.isEmpty() || g.startsWith("⚽ ") || g.startsWith("🏠") || g.startsWith("🌍") || g.equals("🔢"); }
    String realOf(int k) { String g = gOf(k); if (GX.containsKey(g) && !ARS.equals(g)) return g; Map<String, String> r = real; String x = r.get("u" + key0(k)); if (x == null) x = r.get("n" + nOf(k).trim().toLowerCase(Locale.ROOT)); return x != null && GX.containsKey(x) ? x : GX.containsKey(g) ? g : null; }
    private void groupsLoad() {
        gxRun++; gxAsked.clear(); allOn = false; gxDeaf = false; real = new java.util.HashMap<>(); final int run = gxRun;   // (the player is kept between channels: what the last one had read is not in this one's lists)
        if (GX.isEmpty()) gxSet(this, null); if (GX.isEmpty() || groups == null) return;
        Map<String, String> by = new java.util.HashMap<>(); for (String g : GX.keySet()) by.putIfAbsent(gk(g), g);
        for (int k = 0; k < groups.length; k++) { String g = groups[k]; if (g == null || GX.containsKey(g) || own(g)) continue; String x = by.get(gk(g)); if (x != null) groups[k] = x; }
        final java.util.Set<String> us = new java.util.HashSet<>(), ns = new java.util.HashSet<>(); for (int k = 0; k < Math.min(urls.length, 1200); k++) if (!GX.containsKey(gOf(k)) || ARS.equals(gOf(k))) { us.add(urls[k]); ns.add(nOf(k).trim().toLowerCase(Locale.ROOT)); }
        if (us.isEmpty()) return; final java.util.List<String> ls = new java.util.ArrayList<>(GXU.values());
        new Thread(() -> { final Map<String, String> m = new java.util.HashMap<>(); for (String u : ls) M3uStore.groupsOf(M3uStore.dir(getCacheDir(), u), us, ns, m);
            h.post(() -> { if (run != gxRun || isFinishing()) return; real = m; for (int k = 0; groups != null && k < groups.length; k++) if (!own(gOf(k)) && !GX.containsKey(gOf(k))) { String x = realOf(k); if (x != null) groups[k] = x; } });
        }, "groups").start();
    }
    private void gxAdd(String g, org.json.JSONArray a, String[][] c5, boolean quiet) {
        java.util.Set<String> had = new java.util.HashSet<>(); for (int k = 0; k < urls.length; k++) if (g.equals(gOf(k))) had.add(key0(k));
        java.util.List<String[]> add = new java.util.ArrayList<>();
        for (int q = 0; q < c5.length; q++) { if (!had.add(c5[q][0])) continue; add.add(c5[q]); org.json.JSONObject o = a == null ? null : a.optJSONObject(q); org.json.JSONArray e = o == null ? null : o.optJSONArray("epg"); if (e != null && e.length() > 0 && !EPG.containsKey(c5[q][0])) EPG.put(c5[q][0], e); }
        int n = urls.length, m = n + add.size(); String[] us = java.util.Arrays.copyOf(urls, m), ns = grow(names, n, m), ls = grow(logos, n, m), gs = grow(groups, n, m), cs = grow(ccs, n, m), ps = grow(pls, n, m);
        for (int q = 0; q < add.size(); q++) { String[] c = add.get(q); int k = n + q; us[k] = c[0]; ns[k] = c[1]; ls[k] = c[2]; gs[k] = g; cs[k] = c[3]; ps[k] = c[4];
            if (!c[5].isEmpty() || !c[6].isEmpty() || !c[7].isEmpty()) Iptv.HDR.put(us[k], new String[]{c[5], c[6], c[7]}); }
        names = ns; logos = ls; groups = gs; ccs = cs; pls = ps; urls = us;
        if (brw != null) brw.grown(g, quiet);
        if (listOn && level == 0 && li < lists.size() && (g.equals(lists.get(li)) || (li == 0 && !quiet))) listGrown();
    }
    /** the list shown got more channels: the same row stays chosen */
    private void listGrown() { int ch = sel < lview.length ? lview[sel] : -1, keep = sel; listView(); int at = ch < 0 ? -1 : posOf(ch); sel = at >= 0 ? at : Math.max(0, Math.min(keep, lview.length - 1)); listMark(); }
    // 📚 «الكل» goes to the last channel of the last list (asked 27 Dec): once the panel is opened, the groups come from the store one after another
    private boolean allOn;
    void gxAll() {
        if (allOn || GX.isEmpty()) return; allOn = true; final java.util.Iterator<String> it = new java.util.ArrayList<>(GX.keySet()).iterator(); final int[] n = { 0 };
        final Runnable[] go = new Runnable[1];
        go[0] = () -> { if (isFinishing()) return; if (!it.hasNext() || urls.length > 30000) { if (listOn && level == 0 && li == 0) listGrown(); return; }
            if (++n[0] % 8 == 0 && listOn && level == 0 && li == 0) listGrown();
            gxAsk(it.next(), () -> h.postDelayed(go[0], 30)); };
        h.postDelayed(go[0], 200);
    }
    private static String[] grow(String[] a, int n, int m) { String[] r = new String[m]; for (int k = 0; k < m; k++) r[k] = k < n && a != null && k < a.length && a[k] != null ? a[k] : ""; return r; }
    int[] lview = new int[0];                      // its channels (indexes into urls)
    private boolean letterOn; private int letterAt; private java.util.List<String> letters = new java.util.ArrayList<>();
    String gOf(int k) { return groups != null && k < groups.length && groups[k] != null ? groups[k] : ""; }
    String nOf(int k) { return names != null && k < names.length && names[k] != null ? names[k] : "قناة " + (k + 1); }
    /** a country's flag from its two letters (OM → 🇴🇲) */
    static String flag(String cc) {
        if (cc == null || cc.length() != 2 || !cc.matches("[A-Za-z]{2}")) return "";
        String u = cc.toUpperCase(Locale.US);
        return new String(Character.toChars(0x1F1E6 + u.charAt(0) - 'A')) + new String(Character.toChars(0x1F1E6 + u.charAt(1) - 'A'));
    }
    private String fOf(int k) { return ccs != null && k < ccs.length ? flag(ccs[k]) : ""; }
    void listsBuild() {
        plists.clear(); plists.add("كل القوائم"); pCount.clear();
        for (int k = 0; k < urls.length; k++) { String p = plOf(k); if (p.isEmpty()) continue; if (!plists.contains(p)) plists.add(p); pCount.merge(p, 1, Integer::sum); }
        int gxAll = 0; for (Map.Entry<String, Map<String, Integer>> e : GXP.entrySet()) { int c = 0; for (int x : e.getValue().values()) c += x; gxAll += c; if (!plists.contains(e.getKey())) plists.add(e.getKey()); pCount.merge(e.getKey(), c, Math::max); }
        pCount.put("كل القوائم", Math.max(urls.length, gxAll));
        if (pi >= plists.size()) pi = 0;
        lists.clear(); lists.add("الكل"); gCount.clear(); int all = 0;
        for (int k = 0; k < urls.length; k++) { if (!inPl(k)) continue; all++; String g = gOf(k); if (g.isEmpty()) continue; if (!lists.contains(g)) lists.add(g); gCount.merge(g, 1, Integer::sum); }
        gCount.put("الكل", all);
        Map<String, Integer> gx = pi == 0 ? GX : GXP.get(plists.get(pi));
        if (gx != null) for (Map.Entry<String, Integer> e : gx.entrySet()) { if (!gCount.containsKey(e.getKey())) lists.add(e.getKey()); gCount.merge(e.getKey(), e.getValue(), Math::max); }
        if (lists.size() == 2) lists.remove(1);   // one group only: «الكل» is it
        usualNow = usual(); pins = pinned(); favs = favSet();
        // (asked 28 Dec) «الكل», the favourites, the home, the Arab sports, then the m3u lists' groups in their order of preference; the rest (a match's own, open channels…) after them
        java.util.List<String> o = new java.util.ArrayList<>(); java.util.Set<String> left = new java.util.LinkedHashSet<>(lists); o.add("الكل"); left.remove("الكل");
        boolean fv = false; for (int k = 0; k < urls.length && !fv; k++) fv = favs.contains(nOf(k).trim().toLowerCase(Locale.ROOT));
        if (fv && urls.length > 1) o.add(FAVL);
        for (String g : new String[] { HOMEG, ARS }) if (left.remove(g)) o.add(g);
        if (gx != null) for (String g : gx.keySet()) if (left.remove(g)) o.add(g);
        java.util.Set<String> mine = new java.util.HashSet<>(); Map<String, Boolean> ow = new java.util.HashMap<>(); for (int k = 0; k < urls.length; k++) { String g = gOf(k), pl = plOf(k); if (mine.contains(g) || own(g)) continue; Boolean w = ow.get(pl); if (w == null) ow.put(pl, w = !pl.matches("iptv-org|Free-TV|يوتيوب|البث المتجدد|🌍.*")); if (w) mine.add(g); }
        for (java.util.Iterator<String> it = left.iterator(); it.hasNext(); ) { String g = it.next(); if (mine.contains(g)) { o.add(g); it.remove(); } }
        o.addAll(left); lists.clear(); lists.addAll(o);
        boolean any = false; for (int k = 0; k < urls.length && !any; k++) any = usualNow.contains(nOf(k));
        if (any && urls.length > 8) lists.add(USUAL);
        boolean hi = false; for (int k = 0; k < urls.length && !hi; k++) hi = rateOf(k) >= 8_000_000L;
        if (hi) lists.add(HIGH);
    }
    // 🔁 (Lite, asked 25 Dec) ▲▼ stay inside the list chosen: the group picked in the panel, else the one the channel was opened from
    // (the home's row, a group's card); null = every channel. «الكل» chosen: every channel again, unless the pick is of the same group
    private String zg, zp; private boolean zgSet;
    private java.util.List<Integer> zapList() {
        if (!PAGED) return null;
        if (!zgSet) { zgSet = true; String g = gOf(i); zg = g.isEmpty() || g.contains(" × ") || g.contains("مثبّتة") ? null : g; zp = null; }   // (a match: its carriers, then the other matches', as before)
        if (zg == null) return null;
        int keep = pi, at = zp == null ? 0 : plists.indexOf(zp); pi = Math.max(0, at);
        try { java.util.List<Integer> v = viewOf(zg, false); return v.size() > 1 && v.contains(i) ? v : null; } finally { pi = keep; }
    }
    // ⚽ (asked 29 Dec) opened from a match: the first `ring` channels are the matches on now, each with the channels that carry it side by side. ▲▼ go from a match to the next,
    //    ◀ ▶ through the channels of the one playing; a channel picked in the lists leaves them
    private int ring; private String[] mts_, mks, cms, mxs;
    private int ringBad; private final java.util.HashMap<String, Integer> ringAt = new java.util.HashMap<>();
    private String mkOf(int k) { return mks != null && k >= 0 && k < mks.length && mks[k] != null ? mks[k] : ""; }
    /** the playing match's channels: [first, how many] */
    private int[] block(int k) { int a = k, b = k; String m = mkOf(k); while (a > 0 && mkOf(a - 1).equals(m)) a--; while (b + 1 < ring && mkOf(b + 1).equals(m)) b++; return new int[] { a, b - a + 1 }; }
    /** how many matches, and the place of the playing one: [place, how many] */
    private int[] matchNo() { int n = 0, at = 0; for (int k = 0; k < ring; k += block(k)[1]) { if (i >= k && i < k + block(k)[1]) at = n; n++; } return new int[] { at, n }; }
    private void ringNote(String s) { setNote(s); showBar(2500); h.removeCallbacks(clearNote); h.postDelayed(clearNote, 2500); }
    private void zap(int d) {
        ringBad = 0;
        if (inRing()) { int n = matchNo()[1], c = block(i)[1]; if (n < 2) { if (c < 2) { ringNote("⚽ ما فيه مباراة مباشرة ثانية في قوائمك · OK لبقية القنوات"); return; } carrier(d); return; } }   // one match only: ▲▼ go through its channels too
        i = nextOf(d); play();
    }
    /** ◀ ▶ : the next channel that carries this match */
    private void carrier(int d) {
        ringBad = 0; int[] b = block(i); if (b[1] < 2) { ringNote("⚽ هذا الناقل الوحيد لهالمباراة في قوائمك · ▲▼ لمباراة ثانية"); return; }
        i = b[0] + ((i - b[0] + d) % b[1] + b[1]) % b[1]; ringAt.put(mkOf(i), i); play();
    }
    /** a match's channel is dead: its next carrier, each of them once; never a channel of something else */
    private boolean nextCarrier(String note) {
        if (!auto || urls.length < 2 || ring < 1 || !inRing()) return false;   // (1 Jan: with no ring it went on to whatever came next in the list)
        int[] b = block(i); if (b[1] < 2 || ++ringBad >= b[1]) return false; int to = b[0] + (i - b[0] + 1) % b[1]; ringAt.put(mkOf(to), to);
        setNote(note); showBar(3000); i = to; play(); return true;
    }
    private String mNof; private final Map<String, String> mN = new HashMap<>();
    /** the match a carrier shows, with its score as the page last said it ("" for any other channel) */
    String matchName(int k) {
        if (mts_ == null || k < 0 || k >= mts_.length || mts_[k] == null || mts_[k].isEmpty()) return ""; String j = MATCHES;
        if (j != mNof) { mNof = j; mN.clear(); try { org.json.JSONArray a = new org.json.JSONArray(j == null ? "[]" : j); for (int q = 0; q < a.length(); q++) { org.json.JSONObject m = a.optJSONObject(q); if (m != null) mN.put(m.optString("k"), m.optString("t")); } } catch (Throwable ignored) { } }
        String t = mN.get(mkOf(k)); return t == null || t.isEmpty() ? mts_[k] : t;
    }
    private boolean inRing() { return ring > 0 && i < ring && mts_ != null && i < mts_.length && mts_[i] != null && !mts_[i].isEmpty(); }
    /** the match playing, with its score as the page last said it */
    private String ringTitle() {
        String k = mks != null && i < mks.length ? mks[i] : "";
        try { org.json.JSONArray a = new org.json.JSONArray(MATCHES == null ? "[]" : MATCHES); for (int q = 0; q < a.length(); q++) { org.json.JSONObject m = a.optJSONObject(q); if (m != null && k.equals(m.optString("k"))) return m.optString("t"); } } catch (Throwable ignored) { }
        return mts_[i];
    }
    private void ringBar() {
        if (!inRing()) return; name.setText("⚽  " + ringTitle());
        String who = cms != null && i < cms.length && cms[i] != null ? cms[i] : "";
        int[] b = block(i), n = matchNo(); group.setText(neat(nOf(i)) + (who.isEmpty() ? "" : "  ·  🎙 " + who) + (b[1] > 1 ? "  ·  \u2067◀▶ ناقل " + (i - b[0] + 1) + " من " + b[1] + "\u200F\u2069" : "") + (n[1] > 1 ? "  ·  \u2067▲▼ مباراة " + (n[0] + 1) + " من " + n[1] + "\u200F\u2069" : ""));
    }
    private int nextOf(int d) {
        if (inRing()) {   // the next match, on the channel it was left on
            int[] b = block(i); int k = d > 0 ? b[0] + b[1] : b[0] - 1; if (k >= ring) k = 0; if (k < 0) k = ring - 1; k = block(k)[0]; Integer at = ringAt.get(mkOf(k)); return at != null && at < ring && mkOf(at).equals(mkOf(k)) ? at : k;
        }
        java.util.List<Integer> v = zapList(); int n = urls.length;
        if (v == null) return ((i + d) % n + n) % n;
        int m = v.size(); return v.get(((v.indexOf(i) + d) % m + m) % m);
    }
    void zapPick(int k) {   // a channel chosen in the panel: its list is the one ▲▼ go through
        String g = li < lists.size() ? lists.get(li) : "الكل";
        if (li > 0) { zg = g; zp = pi > 0 && pi < plists.size() ? plists.get(pi) : null; }
        else if (zapList() == null || !gOf(k).equals(zg)) { zg = null; zp = null; }
        zgSet = true;
    }
    private java.util.List<Integer> viewOf(String g, boolean everything) {
        java.util.List<Integer> v = new java.util.ArrayList<>();
        if (USUAL.equals(g)) { for (String nm : usualNow) for (int k = 0; k < urls.length; k++) if (nm.equals(nOf(k)) && inPl(k)) { v.add(k); break; } }
        else if (FAVL.equals(g)) { for (int k = 0; k < urls.length; k++) if (inPl(k) && favs.contains(nOf(k).trim().toLowerCase(Locale.ROOT))) v.add(k); }
        else if (HIGH.equals(g)) { for (int k = 0; k < urls.length; k++) if (inPl(k) && rateOf(k) >= 8_000_000L) v.add(k); v.sort((a, b) -> Long.compare(rateOf(b), rateOf(a))); }
        else {
            for (int k = 0; k < urls.length; k++) if (inPl(k) && (everything || g.equals(gOf(k)))) v.add(k);
            // 📅 in each group the channels with a guide come first (their own order kept on both sides)
            if (!everything && !"🏠 الرئيسية".equals(g)) {   // a group (not «الكل», not the home's own order)
                java.util.List<Integer> on = new java.util.ArrayList<>(), off = new java.util.ArrayList<>();
                long now = System.currentTimeMillis() / 1000;
                for (int k : v) { org.json.JSONArray a = EPG.get(key0(k)); boolean has = false;
                    try { has = a != null && a.length() > 0 && a.getJSONArray(a.length() - 1).getLong(1) > now; } catch (Throwable ignored) { }
                    (has ? on : off).add(k); }
                v.clear(); v.addAll(on); v.addAll(off);
            }
        }
        if (everything || FAVL.equals(g)) {   // the same address is in the home's row, a group, a match: once (the one playing, when it is that)
            java.util.Set<String> u = new java.util.HashSet<>(v.size() * 2); String now = cur >= 0 && cur < urls.length ? urls[cur] : ""; boolean in = v.contains(cur); java.util.List<Integer> w = new java.util.ArrayList<>(v.size());
            for (int k : v) if (in && urls[k].equals(now) ? k == cur : u.add(urls[k])) w.add(k); v = w;
        }
        return v;
    }
    /** the row of that channel in the list shown, by its address when it is there under another group */
    int posLike(int ch) { int at = posOf(ch); for (int k = 0; at < 0 && ch >= 0 && ch < urls.length && k < lview.length; k++) if (same(lview[k], ch)) at = k; return at; }
    boolean same(int a, int b) { return a == b || (a >= 0 && b >= 0 && a < urls.length && b < urls.length && urls[a].equals(urls[b])); }
    void listView() {
        if (li >= lists.size()) li = 0;
        String g = lists.get(li); java.util.List<Integer> v = viewOf(g, li == 0);
        if (li > 0) gxAsk(g);
        lview = new int[v.size()]; for (int k = 0; k < lview.length; k++) lview[k] = v.get(k);
    }
    int posOf(int ch) { for (int k = 0; k < lview.length; k++) if (lview[k] == ch) return k; return -1; }
    private LinearLayout listRow() {
        LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
        r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); r.setSoundEffectsEnabled(false);
        r.setPadding((int) dp(12), (int) dp(9), (int) dp(12), (int) dp(9));
        TextView n = text(13, Typeface.create("sans-serif-medium", Typeface.BOLD), 0x99FFFFFF); n.setMinWidth((int) dp(40));
        TextView t = text(13.8f, Typeface.DEFAULT, 0xFFFFFFFF); t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.END);   // 8% smaller: the kick-off time fits after the match name
        t.setPadding((int) dp(8), 0, 0, 0);
        r.addView(n); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        r.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, -2));
        return r;
    }
    private GradientDrawable selBg, curBg;
    private void listBind(LinearLayout r, int q) {
        if (level > 0) {
            java.util.List<String> src = level == 1 ? lists : plists; if (q >= src.size()) return;
            String nm = src.get(q); boolean open = level == 1 ? q == li : q == pi;
            Integer c = (level == 1 ? gCount : pCount).get(nm);
            if (USUAL.equals(nm)) c = usualNow.size(); else if (FAVL.equals(nm)) c = favs.size(); else if (HIGH.equals(nm)) { int h2 = 0; for (int k = 0; k < urls.length; k++) if (inPl(k) && rateOf(k) >= 8_000_000L) h2++; c = h2; }
            TextView n = (TextView) r.getChildAt(0), t = (TextView) r.getChildAt(1);
            n.setText(c == null ? "" : String.valueOf(c));
            t.setText((open ? "▶  " : "") + (level == 2 ? "📂  " : "") + nm);
            if (selBg == null) { selBg = new GradientDrawable(); selBg.setColor(0xF2FFFFFF); selBg.setCornerRadius(dp(14)); curBg = new GradientDrawable(); curBg.setColor(0x3334C759); curBg.setCornerRadius(dp(14)); }
            r.setBackground(q == lsel ? selBg.getConstantState().newDrawable() : open ? curBg.getConstantState().newDrawable() : null);
            t.setTextColor(q == lsel ? 0xFF111111 : 0xFFFFFFFF); n.setTextColor(q == lsel ? 0xFF555555 : 0x99FFFFFF);
            return;
        }
        if (q >= lview.length) return;
        int k = lview[q]; String key = nOf(k).trim().toLowerCase(Locale.ROOT), fl = fOf(k);
        String on = nowNext(k)[0].replaceFirst("  \\(باقي.*$", "");
        TextView n = (TextView) r.getChildAt(0), t = (TextView) r.getChildAt(1);
        n.setText(String.valueOf(k + 1));
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder((k == cur ? "▶  " : "") + (favs.contains(key) ? "⭐ " : "") + (pins.contains(key) ? "📌 " : "") + (fl.isEmpty() ? "" : fl + "  ") + neat(nOf(k)));
        String tm = tms != null && k < tms.length && tms[k] != null ? tms[k] : "";
        if (!tm.isEmpty()) { int a0 = sb.length(); sb.append("  ").append(tm); sb.setSpan(new android.text.style.ForegroundColorSpan(q == sel ? 0xFF0A8F4E : 0xFF39FF88), a0, sb.length(), 0); sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), a0, sb.length(), 0); }   // ⚽ the kick-off, Muscat time, phosphor green
        sb.append((rateOf(k) > 0 ? String.format(Locale.US, "  ·  📶 %.1f", rateOf(k) / 1e6) : "") + (on.isEmpty() ? "" : "  ·  " + on));
        t.setText(sb);
        if (selBg == null) { selBg = new GradientDrawable(); selBg.setColor(0xF2FFFFFF); selBg.setCornerRadius(dp(14)); curBg = new GradientDrawable(); curBg.setColor(0x3334C759); curBg.setCornerRadius(dp(14)); }
        r.setBackground(q == sel ? selBg.getConstantState().newDrawable() : k == cur ? curBg.getConstantState().newDrawable() : null);
        t.setTextColor(q == sel ? 0xFF111111 : 0xFFFFFFFF);
        n.setTextColor(q == sel ? 0xFF555555 : 0x99FFFFFF);
    }
    private void listFill() { listAd.notifyDataSetChanged(); }
    private void listMark() {
        listAd.notifyDataSetChanged();
        String pl = pi > 0 && pi < plists.size() ? "📂 " + plists.get(pi) + "  ›  " : "";
        String head = level == 2 ? "📂 القوائم  ·  ◀ رجوع"
                : level == 1 ? pl + "المجموعات  ·  ▶ القوائم"
                : pl + (lists.size() > 1 ? lists.get(li) : "📺 القنوات") + "  ·  " + (lview.length == 0 ? 0 : Math.min(sel, lview.length - 1) + 1) + " من " + lview.length;
        if (letterOn && !letters.isEmpty()) head = "🔤 الحرف:  " + letters.get(letterAt) + "   ·  ↑↓ غيّر · OK اختر";
        listHead.setText(head);
        h.removeCallbacks(epgFill); if (level == 0) h.postDelayed(epgFill, 90); else epgCol.setVisibility(View.GONE);
        // the chosen row in the middle, at once (no smooth scroll: the remote never waits)
        final int at = level == 0 ? sel : lsel;
        Runnable mid = () -> listLv.setSelectionFromTop(at, Math.max(0, listLv.getHeight() / 2 - (int) dp(20)));
        if (listLv.getHeight() > 0) mid.run(); else listLv.post(mid);
        h.removeCallbacks(listHide); h.postDelayed(listHide, letterOn ? 20000 : 10000);
    }
    private void listShow(boolean on) {
        listOn = on; letterOn = false; okDown = false; lrCode = 0; level = 0;
        if (!on) { h.removeCallbacks(epgFill); epgCol.animate().cancel(); epgCol.setVisibility(View.GONE); }
        if (on) {
            li = 0; pi = 0;   // OK: every channel of every list (asked 21 Dec) — ▶ the groups, ▶ again the lists
            listsBuild(); if (li >= lists.size()) li = 0;
            listView(); if (posOf(Math.max(0, cur)) < 0) { li = 0; listView(); }
            sel = Math.max(0, posOf(Math.max(0, cur)));
            listFill(); HomeActivity.quiet(listPanel); listPanel.setVisibility(View.VISIBLE); listPanel.setAlpha(0f); listPanel.setTranslationX(dp(40)); listPanel.animate().alpha(1f).translationX(0).setDuration(140); listMark(); gxAll();
        }
        else { h.removeCallbacks(listHide); listPanel.animate().alpha(0f).translationX(dp(60)).setDuration(200).withEndAction(() -> { if (!listOn) listPanel.setVisibility(View.GONE); }); }
    }
    // ---- 📅 the guide on the picture: ◀ ▶ walk a channel's programmes (earlier / later), ↑↓ another channel's guide (what
    // plays goes on playing), OK watches the channel shown, BACK closes; it hides by itself after 10 s untouched
    private LinearLayout guideBox; private ImageView guideArt; private TextView guideHead, guideTitle, guideSub;
    private boolean guideOn; private int guideCh, guideAt;   // the channel shown, its programme (0 = the one on now)
    private final Runnable guideHide = () -> guideShow(false);
    private void buildGuide(FrameLayout root) {
        guideBox = new LinearLayout(this); guideBox.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable(); d.setColor(0xEB101216); d.setCornerRadius(dp(22)); d.setStroke((int) dp(1), 0x26FFFFFF);
        guideBox.setBackground(d); guideBox.setPadding((int) dp(28), (int) dp(16), (int) dp(28), (int) dp(16));
        guideHead = text(14, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xB3FFFFFF);
        guideTitle = text(24, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF);
        guideTitle.setMaxLines(2); guideTitle.setEllipsize(android.text.TextUtils.TruncateAt.END); guideTitle.setPadding(0, (int) dp(8), 0, (int) dp(8));
        guideSub = text(13, Typeface.DEFAULT, 0xA6FFFFFF); guideSub.setLineSpacing(dp(4), 1f);
        // the programme's / series' logo above its name, as it changes with ◀ ▶ and ↑↓
        guideArt = new ImageView(this); guideArt.setAdjustViewBounds(true); guideArt.setScaleType(ImageView.ScaleType.FIT_CENTER); guideArt.setVisibility(View.GONE);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, (int) dp(64)); gap.gravity = Gravity.CENTER_HORIZONTAL; gap.topMargin = (int) dp(4); gap.bottomMargin = (int) dp(4);
        guideHead.setGravity(Gravity.CENTER); guideBox.addView(guideHead, new LinearLayout.LayoutParams(-1, -2)); guideBox.addView(guideArt, gap);
        for (TextView t : new TextView[] { guideTitle, guideSub }) { t.setGravity(Gravity.CENTER); guideBox.addView(t, new LinearLayout.LayoutParams(-1, -2)); }
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams((int) dp(720), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = (int) dp(40);
        root.addView(guideBox, p); guideBox.setVisibility(View.GONE);
    }
    /** channel k's programmes from the one on now: [[start s, stop s, title], …] */
    java.util.List<org.json.JSONArray> progs(int k) {
        java.util.List<org.json.JSONArray> out = new java.util.ArrayList<>();
        try {
            org.json.JSONArray a = EPG.get(key0(k)); if (a == null) return out;
            long now = System.currentTimeMillis() / 1000;
            for (int q = 0; q < a.length(); q++) { org.json.JSONArray r = a.getJSONArray(q); if (r.getLong(1) > now) out.add(r); }
        } catch (Throwable ignored) { }
        return out;
    }
    private static String inTime(long sec) { long m = Math.max(1, sec / 60); return m < 60 ? m + " د" : (m / 60) + " س" + (m % 60 > 0 ? " و" + (m % 60) + " د" : ""); }
    private void guideFill() {
        java.util.List<org.json.JSONArray> ps = progs(guideCh);
        if (guideAt >= ps.size()) guideAt = Math.max(0, ps.size() - 1);
        String fl = fOf(guideCh);
        guideHead.setText("📅  " + (guideCh == cur ? "▶ " : "") + (fl.isEmpty() ? "" : fl + "  ") + label(guideCh) + "  ·  " + (guideCh + 1));
        String keys = "◀ ▶ البرامج  ·  ↑↓ القنوات  ·  OK " + (guideCh == cur ? "إغلاق" : "شاهد");
        if (ps.isEmpty()) { artInto(guideArt, ""); guideTitle.setText("لا يوجد دليل برامج لهذه القناة"); guideSub.setText(keys); }
        else try {
            org.json.JSONArray r = ps.get(guideAt); long st = r.getLong(0), en = r.getLong(1), now = System.currentTimeMillis() / 1000;
            String when = st <= now ? "🔴 الآن · باقي " + inTime(en - now) : guideAt == 1 ? "⏭ التالي · بعد " + inTime(st - now) : "بعد " + inTime(st - now);
            String art = r.optString(4, ""); if (art.isEmpty() || "null".equals(art)) art = r.optString(3, ""); if ("null".equals(art)) art = "";
            artInto(guideArt, art);
            guideTitle.setText(r.getString(2));
            guideSub.setText(when + "   ·   " + clock(st) + " – " + clock(en) + "   ·   " + (guideAt + 1) + " من " + ps.size() + "\n" + keys);
        } catch (Throwable t) { artInto(guideArt, ""); guideTitle.setText("—"); guideSub.setText(keys); }
        h.removeCallbacks(guideHide); h.postDelayed(guideHide, 10000);
    }
    private void guideShow(boolean on) {
        guideOn = on;
        if (on) { h.removeCallbacks(hide); hide.run(); guideBox.setVisibility(View.VISIBLE); guideFill(); }
        else { h.removeCallbacks(guideHide); guideBox.setVisibility(View.GONE); }
    }
    private boolean guideKey(int code, KeyEvent e) {
        int n = urls.length;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_RIGHT: guideAt++; guideFill(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (guideAt > 0) guideAt--; guideFill(); return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_CHANNEL_UP: guideCh = (guideCh + 1) % n; guideAt = 0; guideFill(); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_CHANNEL_DOWN: guideCh = (guideCh - 1 + n) % n; guideAt = 0; guideFill(); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() > 0) return true;
                guideShow(false); if (guideCh != cur) { i = guideCh; play(); } return true;
            case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE: case KeyEvent.KEYCODE_GUIDE: guideShow(false); return true;
        }
        guideShow(false); return false;   // any other key: the guide goes and the key does its usual work
    }
    // ---- ☰ the options (OK held on the picture): ⭐ favourite · 🏠 home · ↔ order the home's channels · ⚽ the matches on now
    // and their channels · 📅 guide · 📺 list · 🔊 sound · 📐 size · ⏮ before · 🔷 picture · 🕐 clock · another player.
    // ↑↓ choose, OK does it, ◀ / BACK one level back; it hides by itself after 15 s untouched
    private FrameLayout menuPanel; private android.widget.ScrollView menuScroll; private LinearLayout menuCol; private TextView menuHead;
    private boolean menuOn, pOk; private int menuLv, menuSel, menuM;
    private final java.util.List<String[]> menuRows = new java.util.ArrayList<>();
    private org.json.JSONArray mts = new org.json.JSONArray();
    private final Runnable menuHide = () -> menuShow(false);
    private void buildMenu(FrameLayout root) {
        menuPanel = new FrameLayout(this);
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable(); d.setColor(0xF2101216); d.setCornerRadius(dp(24)); d.setStroke((int) dp(1), 0x26FFFFFF);
        box.setBackground(d); box.setPadding((int) dp(18), (int) dp(18), (int) dp(18), (int) dp(14));
        menuHead = text(16, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF);
        menuHead.setGravity(Gravity.CENTER); menuHead.setPadding(0, 0, 0, (int) dp(12)); menuHead.setSingleLine(true); menuHead.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(menuHead);
        menuScroll = new android.widget.ScrollView(this); menuScroll.setVerticalScrollBarEnabled(false); menuScroll.setFocusable(false);
        menuCol = new LinearLayout(this); menuCol.setOrientation(LinearLayout.VERTICAL); menuScroll.addView(menuCol);
        box.addView(menuScroll, new LinearLayout.LayoutParams(-1, -2));
        TextView tip = text(11, Typeface.DEFAULT, 0x99FFFFFF); tip.setGravity(Gravity.CENTER); tip.setPadding(0, (int) dp(10), 0, 0);
        tip.setText("↑↓ اختر  ·  OK أو ◀ ادخل  ·  ▶ أو رجوع للخلف"); box.addView(tip);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams((int) dp(520), -2, Gravity.CENTER);
        menuPanel.addView(box, bp);
        root.addView(menuPanel, new FrameLayout.LayoutParams(-1, -1));
        menuPanel.setVisibility(View.GONE);
    }
    private void menuShow(boolean on) {
        menuOn = on;
        if (on) {
            if (listOn) listShow(false); if (guideOn) guideShow(false);
            h.removeCallbacks(hide); hide.run();
            try { mts = new org.json.JSONArray(MATCHES == null ? "[]" : MATCHES); } catch (Throwable t) { mts = new org.json.JSONArray(); }
            menuLv = 0; menuSel = 0; menuFill(); HomeActivity.quiet(menuPanel); menuPanel.setVisibility(View.VISIBLE);
        } else { h.removeCallbacks(menuHide); menuPanel.setVisibility(View.GONE); }
    }
    private void menuRow(String k, String label) { int n = menuRows.size() + 1; menuRows.add(new String[] { k, (n <= 9 ? "[" + n + "]  " : "      ") + label }); }   // [1]…[9]: the number key goes straight to the row
    private void menuFill() {
        menuRows.clear();
        int ch = cur >= 0 ? cur : i; String key = nOf(ch).trim().toLowerCase(Locale.ROOT);
        if (menuLv == 0) {
            menuHead.setText("☰  " + label(ch));
            favs = favSet(); pins = pinned();
            menuRow("fav", favs.contains(key) ? "☆  إزالة من المفضّلة" : "⭐  أضف إلى المفضّلة");
            menuRow("home", onHome(key) ? "🗑  إزالة من الرئيسية" : "🏠  أضف إلى الرئيسية");
            menuRow("mpin", mpinHas(key) ? "⚽  إلغاء تثبيتها للمباريات" : "⚽  ثبّت للمباريات");
            menuRow("src", "🔄  بدّل مصدر القناة (بحث في كل القوائم)");   // always, and in the first rows (27 Dec: it was gone when the home page had been closed behind a match)
            if (HomeActivity.alive != null) menuRow("reorder", "↔  رتّب قنوات الرئيسية");
            if (mts.length() > 0) menuRow("matches", "⚽  المباريات الآن  (" + mts.length() + ")");
            menuRow("guide", "📅  دليل البرامج");
            if (urls.length > 1) menuRow("list", "📺  قائمة القنوات");
            if (HomeActivity.alive != null) menuRow("cdel", "🗑  احذف هذي القناة من القوائم");
            if (audioGroups().size() > 1) menuRow("audio", "🔊  صوت آخر  (" + audioGroups().size() + ")");
            menuRow("fit", "📐  حجم الصورة: " + FIT_NAMES[fitMode]);
            if (prevI >= 0 && prevI < urls.length && prevI != i) menuRow("recall", "⏮  القناة السابقة: " + label(prevI));
            menuRow("up4k", "🔷  تحسين الصورة: " + (up4k ? "يعمل" : "مطفأ"));
            if (ENGINE) menuRow("pmode", "⚽  وضع الصورة: " + ("fb".equals(pmode) ? "كرة قدم HDR" : "dk".equals(pmode) ? "كرة قدم غامق" : "my".equals(pmode) ? "مخصّص" : "عادي"));
            if (ENGINE) { int[] v = pcur(); for (int x = 0; x < v.length; x++) menuRow("pg" + x, PNAME[x] + ": " + v[x]); }   // always shown, so switching the mode does not make rows come and go
            menuRow("clock", "🕐  الساعة: " + (hang != null && hang.getVisibility() == View.VISIBLE ? "ظاهرة" : "مخفية"));
            String myNum = chNumOf(ch);
            menuRow("num", myNum.isEmpty() ? "🔢  اختصار لهذه القناة  ·  رقم من خانة إلى ٣ خانات" : "🔢  اختصار هذه القناة: " + myNum + "  ·  غيّره");
            if (!myNum.isEmpty()) menuRow("numdel", "🗑  احذف الاختصار " + myNum);
            if (!"[]".equals(SCORES)) menuRow("sc", scoresOff ? "⚽  النتائج في الزاوية: أظهرها" : "⚽  النتائج في الزاوية: أخفها");
            menuRow("ext", "📺  افتح في مشغّل آخر");
        } else if (menuLv == 1) {
            menuHead.setText("⚽  المباريات الآن");
            for (int k = 0; k < mts.length(); k++) { org.json.JSONObject m = mts.optJSONObject(k); if (m == null) continue;
                org.json.JSONArray c = m.optJSONArray("ch"); int n = c == null ? 0 : c.length();
                menuRow("m" + k, m.optString("t") + (m.optString("lg").isEmpty() ? "" : "\n" + m.optString("lg")) + "  ·  " + (n == 0 ? "ما فيه ناقل في قنواتك" : n + (n == 1 ? " قناة" : " قنوات") + "  ◀")); }
        } else {
            org.json.JSONObject m = mts.optJSONObject(menuM); org.json.JSONArray c = m == null ? null : m.optJSONArray("ch");
            menuHead.setText(m == null ? "⚽" : m.optString("t"));
            if (c != null) for (int k = 0; k < c.length(); k++) { org.json.JSONObject x = c.optJSONObject(k); if (x == null) continue;
                String nm = x.optString("name"), w = x.optString("n");
                menuRow("c" + k, "▶  " + nm + (w.isEmpty() || w.equalsIgnoreCase(nm) ? "" : "   ·  " + w)); }
            if (m != null) menuRow("bell", m.optInt("b") == 1 ? "🔔  الجرس شغّال  ·  OK يلغيه" : "🔕  شغّل الجرس: أنبّهك عند البداية ومع كل هدف");
        }
        if (menuSel >= menuRows.size()) menuSel = Math.max(0, menuRows.size() - 1);
        menuCol.removeAllViews();
        for (String[] r : menuRows) {
            TextView t = text(16, Typeface.DEFAULT, 0xFFFFFFFF); t.setText(r[1]); t.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL); t.setTextDirection(View.TEXT_DIRECTION_RTL);   // Arabic: from the right
            t.setPadding((int) dp(16), (int) dp(11), (int) dp(16), (int) dp(11)); t.setMaxLines(2); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setSoundEffectsEnabled(false);
            menuCol.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        // a long list: no taller than most of the screen
        menuScroll.getLayoutParams().height = menuRows.size() > 9 ? (int) (getResources().getDisplayMetrics().heightPixels * 0.62f) : -2;
        menuScroll.requestLayout();
        menuMark();
    }
    private void menuMark() {
        for (int q = 0; q < menuCol.getChildCount(); q++) {
            TextView t = (TextView) menuCol.getChildAt(q);
            if (q == menuSel) { GradientDrawable d = new GradientDrawable(); d.setColor(0xF2FFFFFF); d.setCornerRadius(dp(14)); t.setBackground(d); t.setTextColor(0xFF111111); }
            else { t.setBackground(null); t.setTextColor(0xFFFFFFFF); }
        }
        View r = menuSel < menuCol.getChildCount() ? menuCol.getChildAt(menuSel) : null;
        if (r != null) menuScroll.post(() -> menuScroll.scrollTo(0, Math.max(0, r.getTop() - menuScroll.getHeight() / 2 + r.getHeight() / 2)));
        h.removeCallbacks(menuHide); h.postDelayed(menuHide, 15000);
    }
    private boolean menuKey(int code, KeyEvent e) {
        int n = menuRows.size();
        if (code >= KeyEvent.KEYCODE_1 && code <= KeyEvent.KEYCODE_9) { int r = code - KeyEvent.KEYCODE_1; if (r < n && e.getRepeatCount() == 0) { menuSel = r; menuMark(); menuAct(menuRows.get(r)[0]); } return true; }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: if (n > 0) { menuSel = (menuSel - 1 + n) % n; menuMark(); } return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (n > 0) { menuSel = (menuSel + 1) % n; menuMark(); } return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() > 0) return true;   // the long press's own OK, still held
                if (menuSel < n) menuAct(menuRows.get(menuSel)[0]); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:   // ◀ in (Arabic reads that way): the matches, a match's channels
                if (e.getRepeatCount() > 0) return true;
                if (menuSel < n && ((menuLv == 0 && "matches".equals(menuRows.get(menuSel)[0])) || menuLv == 1)) menuAct(menuRows.get(menuSel)[0]);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:   // ▶ back out
                if (e.getRepeatCount() > 0) return true;
                if (menuLv == 2) { menuLv = 1; menuSel = menuM; menuFill(); } else if (menuLv == 1) { menuLv = 0; menuSel = 0; menuFill(); }
                return true;
            case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE:
                if (menuLv == 2) { menuLv = 1; menuSel = menuM; menuFill(); } else if (menuLv == 1) { menuLv = 0; menuSel = 0; menuFill(); } else menuShow(false);
                return true;
            case KeyEvent.KEYCODE_MENU: menuShow(false); return true;
        }
        return true;
    }
    /** is this channel on the home row now (the home page keeps the list in «homekeys»)? */
    private boolean onHome(String key) {
        try { org.json.JSONArray a = new org.json.JSONArray(Access.set(this).getString("homekeys", "[]")); for (int k = 0; k < a.length(); k++) if (key.equals(a.optString(k))) return true; } catch (Throwable ignored) { }
        return pinned().contains(key);
    }
    private String chJson(int ch) {
        try { return new org.json.JSONObject().put("name", nOf(ch)).put("url", key0(ch)).put("logo", logos != null && ch < logos.length && logos[ch] != null ? logos[ch] : "").put("group", gOf(ch)).toString(); }
        catch (Throwable t) { return "{}"; }
    }
    private void menuAct(String k) {
        int ch = cur >= 0 ? cur : i; HomeActivity hm = HomeActivity.alive;
        if (k.startsWith("m") && menuLv == 1) { menuM = Integer.parseInt(k.substring(1)); menuLv = 2; menuSel = 0; menuFill(); return; }
        if (k.equals("bell") && menuLv == 2) {   // 🔔 the match's bell, kept by the home page (as its own bell button)
            org.json.JSONObject m = mts.optJSONObject(menuM); if (m == null || hm == null) { flash("الجرس من تاب المباريات"); return; }
            boolean on = m.optInt("b") != 1; try { m.put("b", on ? 1 : 0); } catch (Throwable ignored) { }
            hm.run("window.mBellKey && mBellKey(" + org.json.JSONObject.quote(m.optString("k")) + ")");
            flash(on ? "🔔 جرس شغّال: أنبّهك عند البداية ومع كل هدف" : "🔕 انلغى الجرس"); menuFill(); return;
        }
        if (k.startsWith("c") && menuLv == 2) {
            org.json.JSONObject m = mts.optJSONObject(menuM); if (m == null) return;
            // the match's channels the player can open itself (their links came with the list): opened here, the others after them for ▲▼
            try {
                org.json.JSONArray mch = m.optJSONArray("ch"), list = new org.json.JSONArray(); int kk = Integer.parseInt(k.substring(1)), at = -1;
                for (int q = 0; mch != null && q < mch.length(); q++) { org.json.JSONObject x = mch.optJSONObject(q), p = x == null ? null : x.optJSONObject("p"); if (p == null) continue; if (q == kk) at = list.length(); list.put(p); }
                if (at >= 0) { menuShow(false); startActivity(HomeActivity.playerIntent(this, list, at)); return; }
            } catch (Throwable t) { Crash.note(this, "match channel: " + t); }
            if (hm == null) { flash("افتح هالقناة من تاب المباريات"); return; }   // only the home page can open it (its link is found there)
            menuShow(false); flash("⚽ أفتح القناة…");
            hm.run("window.playMatchCh && playMatchCh(" + org.json.JSONObject.quote(m.optString("k")) + "," + k.substring(1) + ")");
            h.postDelayed(this::finish, 1500);   // the new player takes this one's place; if a channel needs the home page's slower work, it shows once this one is gone
            return;
        }
        switch (k) {
            case "back": menuLv = 1; menuSel = menuM; menuFill(); return;
            case "matches": menuLv = 1; menuSel = 0; menuFill(); return;
            case "mpin": {   // ⚽ this channel joins every match's carriers (right after the match's own), and plays when none is found
                String mk = nOf(ch).trim().toLowerCase(Locale.ROOT); boolean on = !mpinHas(mk);
                java.util.Set<String> s2 = new java.util.HashSet<>(mpins());
                if (on) s2.add(mk); else s2.remove(mk); Access.set(this).edit().putStringSet("mpins", s2).apply();
                HomeActivity hm2 = HomeActivity.alive; if (hm2 != null) hm2.run("window.mpinFromPlayer && mpinFromPlayer(" + chJson(ch) + "," + on + ")");
                menuShow(false); flash(on ? "⚽ ثُبّتت للمباريات — تطلع مع ناقلي كل مباراة" : "أُلغي تثبيتها للمباريات"); return;
            }
            case "fav": { boolean on = favToggle(ch); menuShow(false); flash(on ? "⭐ أُضيفت إلى المفضّلة" : "أُزيلت من المفضّلة"); return; }
            case "home": {
                boolean was = onHome(nOf(ch).trim().toLowerCase(Locale.ROOT));
                if (hm != null) hm.run("window.homeFromPlayer && homeFromPlayer(" + chJson(ch) + ")"); else pinToggle(ch);
                menuShow(false); flash(was ? "أُزيلت من الرئيسية" : "🏠 أُضيفت إلى الرئيسية"); return;
            }
            case "reorder": if (hm != null) { hm.run("window.reorderFromPlayer && reorderFromPlayer(" + chJson(ch) + ")"); finish(); } return;
            case "guide": menuShow(false); guideCh = ch; guideAt = 0; guideShow(true); return;
            case "list": menuShow(false); listShow(true); return;
            case "audio": menuShow(false); nextAudio(); return;
            case "fit": fitMode = (fitMode + 1) % 3; fit(); menuFill(); return;
            case "recall": menuShow(false); recall(); return;
            case "up4k":
                if (up4k) up4kOff("🔷 تحسين الصورة: مطفأ", true);
                else {
                    try { player.setVideoEffects(Up4K.effects(this)); up4k = true; Access.set(this).edit().putString("up4k", "on").apply();
                        if (hm != null) hm.run("try{SET.up4k='on'}catch(e){}"); player.stop(); open(); }
                    catch (Throwable t) { up4k = false; }
                }
                menuFill(); return;
            case "pmode":
                pmode = "off".equals(pmode) ? "fb" : "fb".equals(pmode) ? "dk" : "dk".equals(pmode) ? "my" : "off";
                Access.set(this).edit().putString("pmode", pmode).apply(); pApply(); menuFill(); return;
            case "pg0": case "pg1": case "pg2": case "pg3": case "pg4": case "pg5": case "pg6": {   // OK steps the value on (and round); the screen shows it at once
                int x = k.charAt(2) - '0'; int[] v = pcur().clone(); int[] st = PSTEP[x]; int j = 0; pmode = "my"; Access.set(this).edit().putString("pmode", pmode).apply();
                while (j < st.length && st[j] <= v[x]) j++;
                v[x] = st[j % st.length];
                StringBuilder sb = new StringBuilder(); for (int y = 0; y < v.length; y++) sb.append(y == 0 ? "" : ",").append(v[y]);
                Access.set(this).edit().putString("pgrade", sb.toString()).apply(); pApply(); menuFill(); return;
            }
            case "clock": {
                if (hang == null) return; boolean show = hang.getVisibility() != View.VISIBLE;
                hang.setVisibility(show ? View.VISIBLE : View.GONE); Access.set(this).edit().putString("pclock", show ? "on" : "off").apply();
                if (hm != null) hm.run("try{SET.pclock='" + (show ? "on" : "off") + "'}catch(e){}");
                menuFill(); return;
            }
            case "ext": menuShow(false); openOtherPlayer(); return;
            case "num": menuShow(false); numOpen(ch); return;
            case "bellall": {   // 🔔 every bell match of the day in the bottom-left corner (live, to come by time, finished) ⇄ only those on now
                boolean all = !"all".equals(Access.set(this).getString("bellall", "live")); String v = all ? "all" : "live";
                Access.set(this).edit().putString("bellall", v).apply(); scoresOff = false;
                if (hm != null) hm.run("try{setPref('bellall','" + v + "');remindLoop(true)}catch(e){}");
                flash(all ? "🔔 كل مباريات اليوم المجرّسة يسار أسفل" : "🔔 المباريات الجارية فقط يسار أسفل"); menuFill(); return;
            }
            case "sc": scoresOff = !scoresOff; menuShow(false); scoresFill(); return;
            case "src": menuShow(false); srcPick(nOf(i)); return;
            case "cdel": {   // 🗑 out of every list (kept by the home page, by name); here it leaves the list, the next channel plays
                if (hm == null) { menuShow(false); return; }
                String nm = nOf(ch); gone.add(nm.trim().toLowerCase(Locale.ROOT));
                hm.run("window.chDel && chDel(" + org.json.JSONObject.quote(nm) + ")");
                menuShow(false); flash("🗑 «" + nm + "» انحذفت من القوائم · ♻ ترجّعها من تاب القنوات (OK مطوّل)");
                listsBuild(); if (li >= lists.size()) li = 0; listView();
                if (lview.length > 0) { int nx = 0; for (int q = 0; q < lview.length; q++) if (lview[q] > ch) { nx = q; break; } i = lview[nx]; play(); fill(); showBar(4000); }
                return;
            }
            case "numdel": { String c0 = chNumOf(ch); if (!c0.isEmpty()) { chNumDel(this, c0); flash("🗑 انحذف الاختصار " + c0); } menuShow(false); return; }
        }
    }
    /** a name's first letter, for ◀ (the «ال» of Arabic names and «Al »/«The » skipped) */
    private static String first(String n) {
        String t = n.trim().replaceFirst("^(ال|Al[ -]|El[ -]|The )", "").trim();
        return t.isEmpty() ? "#" : t.substring(0, 1).toUpperCase(Locale.ROOT);
    }
    private void letterJump() {
        String L = letters.get(letterAt);
        for (int q = 0; q < lview.length; q++) if (first(nOf(lview[q])).equals(L)) { sel = q; break; }
        listMark();
    }
    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        try {
            if (brw != null && brw.on() && brw.up(code)) return true;
            if (listOn && level == 0 && okDown && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)) {
                okDown = false;
                if (sel < lview.length) { zapPick(lview[sel]); if (lview[sel] == cur) listShow(false); else { i = lview[sel]; listShow(false); play(); fill(); showBar(6000); } }   // chosen: the list goes, the bar shows the channel
                return true;
            }
            if (pOk && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)) { pOk = false; if (!listOn && !menuOn && !guideOn) keyRest(code, e, true); return true; }
            if (lrCode != 0 && code == lrCode) {
                boolean held = lrHeld, right = code == KeyEvent.KEYCODE_DPAD_RIGHT; lrCode = 0; lrHeld = false;
                if (held) return true;
                if (!listOn && !guideOn && !menuOn && inRing()) { carrier(right ? 1 : -1); return true; }   // ⚽ a match: ◀ ▶ are its channels
                if (listOn) { if (level == 0 && !right && lists.size() > 1) { li = (li - 1 + lists.size()) % lists.size(); listView(); sel = Math.max(0, posOf(cur)); listFill(); listMark(); } }
                else if (!guideOn && nextBox != null && nextBox.getVisibility() == View.VISIBLE) {
                    nextAt = Math.max(0, nextShown + (right ? 1 : -1)); nextUrl = "\u0000"; nextFill(); cd.removeCallbacks(nextBack); cd.postDelayed(nextBack, 8000);
                }
                return true;
            }
        } catch (Throwable t) { Crash.note(this, "player list: " + t); }
        return super.onKeyUp(code, e);
    }
    private boolean listKey(int code, KeyEvent e) {
        int n = lview.length;
        if (letterOn) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_UP: letterAt = (letterAt - 1 + letters.size()) % letters.size(); letterJump(); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (lrHeld && code == KeyEvent.KEYCODE_DPAD_LEFT && e.getRepeatCount() > 0) return true;   // still the hold that opened it
                    letterAt = (letterAt + 1) % letters.size(); letterJump(); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE:
                    letterOn = false; listMark(); return true;
            }
            return true;
        }
        if (level > 0) {
            int m = level == 1 ? lists.size() : plists.size();
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_CHANNEL_UP: if (m > 0) lsel = (lsel - 1 + m) % m; listMark(); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_CHANNEL_DOWN: if (m > 0) lsel = (lsel + 1) % m; listMark(); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:   // ▶ from the groups to the playlists
                    if (e.getRepeatCount() > 0 || level == 2) return true;
                    level = 2; lsel = pi; listFill(); listMark(); return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                    if (e.getRepeatCount() > 0) return true;
                    if (level == 2) { pi = lsel; li = 0; listsBuild(); level = 1; lsel = 0; listFill(); listMark(); return true; }   // a playlist: its groups
                    li = Math.min(lsel, lists.size() - 1); level = 0; listView();                                        // a group: its channels
                    sel = Math.max(0, posOf(cur)); listFill(); listMark(); return true;
                case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE:
                    level = level == 2 ? 1 : 0; lsel = level == 1 ? li : 0; listFill(); listMark(); return true;
            }
            return true;
        }
        if (n == 0 && code != KeyEvent.KEYCODE_DPAD_RIGHT && code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_BACK) return true;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_CHANNEL_UP: sel = (sel - 1 + n) % n; listMark(); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_CHANNEL_DOWN: sel = (sel + 1) % n; listMark(); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:   // ▶ up to the groups (◀, on release, the group before)
                if (e.getRepeatCount() > 0) return true;
                level = 1; lsel = li; listFill(); listMark(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: {  // ◀ held: by letter
                if (e.getRepeatCount() == 0) { lrCode = code; lrHeld = false; return true; }
                if (!(e.getRepeatCount() == 4 || e.isLongPress()) || lrCode != code || lrHeld || n == 0) return true;   // held: by the repeats, or Android's own long press
                lrHeld = true;
                java.util.TreeSet<String> ls = new java.util.TreeSet<>();
                for (int k : lview) ls.add(first(nOf(k)));
                letters = new java.util.ArrayList<>(ls); if (letters.isEmpty()) return true;
                String now = sel < lview.length ? first(nOf(lview[sel])) : letters.get(0);
                letterAt = Math.max(0, letters.indexOf(now)); letterOn = true; listMark(); return true;
            }
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                // a short OK plays (on release); held: ⭐ in the favourites (or out of them) — one list with the home page and DriveCast
                if (e.getRepeatCount() == 0) { okDown = true; return true; }
                if (okDown && (e.getRepeatCount() >= 6 || e.isLongPress())) {
                    okDown = false; if (sel >= lview.length) return true; boolean on = favToggle(lview[sel]); int keep = sel; listFill(); sel = keep; listMark();
                    listHead.setText(on ? "⭐ أُضيفت إلى المفضّلة" : "أُزيلت من المفضّلة");
                }
                return true;
            case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE: listShow(false); return true;
        }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) { listShow(false); return false; }
        return false;
    }

    private TextView text(float sp, Typeface tf, int color) {
        TextView t = new TextView(this); t.setTextSize(sp); t.setTypeface(tf); t.setTextColor(color); t.setIncludeFontPadding(false); return t;
    }

    private LinearLayout row;
    private void chip(String s, int bg, int fg) { chip(s, bg, fg, 12); }
    private void chip(String s, int bg, int fg, float sp) {
        TextView t = text(sp, Typeface.create("sans-serif-medium", Typeface.BOLD), fg);
        t.setText(s); t.setPadding((int) dp(sp > 12 ? 12 : 10), (int) dp(sp > 12 ? 5 : 4), (int) dp(sp > 12 ? 12 : 10), (int) dp(sp > 12 ? 5 : 4));
        t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        GradientDrawable d = new GradientDrawable(); d.setColor(bg); d.setCornerRadius(dp(10)); t.setBackground(d);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMarginEnd((int) dp(6));
        row.addView(t, p);
    }

    /** what is really coming in, as chips */
    private Net.Http http;
    private boolean asyncQ;
    // ---- ▶ YouTube inside the player: YouTube's own embedded player (its IFrame API) over the video, the remote's keys stay the
    // player's (▲▼ channels, OK the list); an embed refused (its owner's choice, errors 101 / 150) or silent for 20 s → the next
    // carrier of a match, else the YouTube app
    private FrameLayout rootF; android.webkit.WebView yt; private boolean auto; private String ytNow;
    private static String ytIdOf(String u) {
        if (u == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|live/|embed/|shorts/)|youtu\\.be/)([A-Za-z0-9_-]{11})").matcher(u);
        return m.find() ? m.group(1) : null;
    }
    // ▶️ (asked 29 Dec) an episode that is on YouTube plays here like the others: OK pauses, ◀ ▶ wind, ▲▼ the episodes, it starts where it stopped, and the next one follows
    private volatile long ytPos, ytDur; private volatile boolean ytPaused; private int ytTick;
    private boolean ytVod() { return (ytNow != null || siteNow != null) && vod(); }   // (siteNow: a free episode in Shahid's own page)
    private void ytJs(String js) { try { if (yt != null) yt.evaluateJavascript("try{" + js + "}catch(e){}", null); } catch (Throwable ignored) { } }
    private static void ytSay(String f, String id, String why) { try { HomeActivity a = HomeActivity.alive; if (a != null && id != null) a.run("window." + f + "&&" + f + "(" + org.json.JSONObject.quote(id) + "," + org.json.JSONObject.quote(String.valueOf(why)) + ")"); } catch (Throwable ignored) { } }
    private void ytSeek(long to) { long t = Math.max(0, ytDur > 0 ? Math.min(ytDur - 2000, to) : to); ytPos = t; ytJs(siteNow != null ? "[].forEach.call(document.querySelectorAll('video.__dcv'),function(v){if(v.duration>300)v.currentTime=" + (t / 1000) + "})" : "P.seekTo(" + (t / 1000) + ",true)"); flash("⏩ " + mmss(t) + (ytDur > 0 ? " / " + mmss(ytDur) : "")); }
    /** the episode is over: the next one, or the end said */
    private void vodEnd() {
        vodReport(); if (i + 1 < urls.length && vods != null && i + 1 < vods.length && vods[i + 1] == 1) { i++; play(); return; }
        setNote("✅ خلصت آخر حلقة موجودة"); showBar(0);
    }
    private final Runnable ytSilent = () -> ytFail("silent");
    @android.annotation.SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    private void webView() {
        if (yt == null) {
            yt = new android.webkit.WebView(this);
            yt.setBackgroundColor(0xFF000000); yt.setFocusable(false); yt.setFocusableInTouchMode(false); yt.setSoundEffectsEnabled(false);
            android.webkit.WebSettings ws = yt.getSettings();
            ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true); ws.setMediaPlaybackRequiresUserGesture(false);
            yt.addJavascriptInterface(new Object() {
                @android.webkit.JavascriptInterface public void ok() { runOnUiThread(() -> { h.removeCallbacks(ytSilent); errors = 0; ytPaused = false; setNote(null); if (vod()) ytSay("ytGood", ytNow, ""); }); }
                @android.webkit.JavascriptInterface public void at(double p, double d, int st) { if (d > 0) { ytPos = (long) (p * 1000); ytDur = (long) (d * 1000); } if (++ytTick % 15 == 0) runOnUiThread(() -> { if (ytVod()) vodReport(); }); }
                @android.webkit.JavascriptInterface public void end(String id) { runOnUiThread(() -> { if (siteNow != null && vod() && id.equals("site")) { ytPos = ytDur; vodReport(); ytHide(); vodEnd(); } else if (id.equals(ytNow) && vod()) { ytPos = ytDur; vodEnd(); } }); }
                @android.webkit.JavascriptInterface public void err(String c) { runOnUiThread(() -> ytFail(c)); }
                @android.webkit.JavascriptInterface public void site(int what) { runOnUiThread(() -> siteUp(what)); }
            }, "DC");
            siteUa = String.valueOf(ws.getUserAgentString());
            ws.setUseWideViewPort(true); ws.setLoadWithOverviewMode(true);
            ws.setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
            try { android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(yt, true); } catch (Throwable ignored) { }
            yt.setWebViewClient(new android.webkit.WebViewClient() {
                @Override public void onReceivedHttpError(android.webkit.WebView v, android.webkit.WebResourceRequest q, android.webkit.WebResourceResponse r) { if (siteNow != null) siteLog("http " + r.getStatusCode() + " " + q.getUrl().getHost() + q.getUrl().getPath()); }
                @Override public void onReceivedError(android.webkit.WebView v, android.webkit.WebResourceRequest q, android.webkit.WebResourceError r) { if (siteNow != null) siteLog("net " + r.getDescription() + " " + q.getUrl().getHost() + q.getUrl().getPath()); }
                @Override public void onPageStarted(android.webkit.WebView v, String u, android.graphics.Bitmap b) { if (!newer) v.evaluateJavascript(NEWER, null); }
                @Override public void onPageFinished(android.webkit.WebView v, String u) { if (siteNow != null) v.evaluateJavascript(SITE_JS.replace("@PATH@", org.json.JSONObject.quote(sitePath())).replace("@PICK@", org.json.JSONObject.quote(sitePick)).replace("@VOD@", vod() ? "1" : "0").replace("@FROM@", String.valueOf(siteFrom)), null); }
                @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v, android.webkit.WebResourceRequest r) { String c = r.getUrl() == null ? "" : String.valueOf(r.getUrl().getScheme()); return !(c.equals("http") || c.equals("https") || c.equals("about")); }   // (a page never opens another app)
            });
            try { if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) { androidx.webkit.WebViewCompat.addDocumentStartJavaScript(yt, NEWER, java.util.Collections.singleton("*")); newer = true; } } catch (Throwable ignored) { }
            yt.setWebChromeClient(new android.webkit.WebChromeClient() {
                @Override public boolean onConsoleMessage(android.webkit.ConsoleMessage m) { if (siteNow != null && !m.message().startsWith("[Report Only]") && m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) siteLog("page: " + m.message() + " @" + m.sourceId().replaceAll("^.*/", "") + ":" + m.lineNumber()); return true; }
                @Override public void onPermissionRequest(android.webkit.PermissionRequest r) {   // the site's own player, as in any browser; nothing else is given (no camera, no microphone)
                    for (String x : r.getResources()) if (android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(x)) { r.grant(new String[] { x }); return; } r.deny();
                }
                @Override public void onShowCustomView(View v, CustomViewCallback cb) { siteFull = v; siteFullCb = cb; rootF.addView(v, rootF.indexOfChild(yt) + 1, new FrameLayout.LayoutParams(-1, -1)); siteUp(1); }
                @Override public void onHideCustomView() { siteFullOff(); }
            });
            rootF.addView(yt, 1, new FrameLayout.LayoutParams(-1, -1)); if (brw != null && brw.on()) brw.frame();
        }
    }
    // 🌐 (asked 29 Dec: the free channels «by every way») a channel whose links do not answer here: its broadcaster's own page inside the player — the page's own player, played and
    // made as big as the screen. The address is the page's with «#dcsite» («#dcsite=Live>Dubai Sports 1»: what to press on it, in turn; «~» between two writings). A page that asks for a sign-in is not for here: left at once
    private String siteNow, sitePick = "", siteUa = ""; private boolean sitePaused; private View siteFull; private android.webkit.WebChromeClient.CustomViewCallback siteFullCb;
    static boolean isSite(String u) { return u != null && u.startsWith("http") && u.contains("#dcsite"); }
    /** (30 Dec, read from the T6 itself) what the browser of an older TV does not know yet and the broadcasters' pages ask for: Sharjah's page stood empty for the first of them alone. Given before the page's own code runs */
    private static final String NEWER = "(function(){try{var d=function(o,k,f){if(o&&!o[k])Object.defineProperty(o,k,{value:f,writable:true,configurable:true})};"
        + "if(window.AbortSignal){d(AbortSignal,'timeout',function(ms){var c=new AbortController();setTimeout(function(){c.abort()},ms);return c.signal});d(AbortSignal,'any',function(l){var c=new AbortController();[].forEach.call(l,function(s){if(s.aborted)c.abort();else s.addEventListener('abort',function(){c.abort()})});return c.signal})}"
        + "var at=function(n){n=Math.trunc(n)||0;if(n<0)n+=this.length;return this[n]};d(Array.prototype,'at',at);d(String.prototype,'at',at);d(Object,'hasOwn',function(o,k){return Object.prototype.hasOwnProperty.call(o,k)});"
        + "d(Array.prototype,'findLast',function(f,t){for(var i=this.length-1;i>=0;i--)if(f.call(t,this[i],i,this))return this[i]});d(Array.prototype,'findLastIndex',function(f,t){for(var i=this.length-1;i>=0;i--)if(f.call(t,this[i],i,this))return i;return -1});"
        + "d(Array.prototype,'toSorted',function(f){return this.slice().sort(f)});d(Array.prototype,'toReversed',function(){return this.slice().reverse()});d(String.prototype,'replaceAll',function(a,b){return a instanceof RegExp?this.replace(a,b):this.split(a).join(b)});"
        + "d(Promise,'withResolvers',function(){var r={};r.promise=new Promise(function(a,b){r.resolve=a;r.reject=b});return r});d(Object,'groupBy',function(l,f){var o={},i=0,x;for(x of l){var k=f(x,i++);(o[k]=o[k]||[]).push(x)}return o});"
        + "d(window,'structuredClone',function(x){return x===undefined?x:JSON.parse(JSON.stringify(x))});if(window.crypto)d(crypto,'randomUUID',function(){var b=crypto.getRandomValues(new Uint8Array(16));b[6]=b[6]&15|64;b[8]=b[8]&63|128;return[].map.call(b,function(v,i){return(i==4||i==6||i==8||i==10?'-':'')+(v+256).toString(16).slice(1)}).join('')})}catch(e){}})()";
    private boolean newer;
    /** 📝 what a channel's page said and did here, for /sitelog (the last pages only) */
    private static final java.util.ArrayDeque<String> SLOG = new java.util.ArrayDeque<>();
    static void siteLog(String t) { boolean page = t.contains(" page: ") || t.contains(" guide: ") || t.contains("one of them: ") || t.contains("its words: "); int max = page ? 1500 : 400; synchronized (SLOG) { String y = t.length() > max ? t.substring(0, max) : t; if (y.startsWith("· ")) { for (String q : SLOG) if (q.endsWith(y)) return; }   // (the site player tells its last lines each time: each of them once)
        SLOG.add(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date()) + " " + y); while (SLOG.size() > 90) SLOG.poll(); } }
    static void siteLines(String l) { if (l != null) for (String x : l.split("\n")) if (!x.isEmpty()) siteLog("· " + x); }
    static String siteLogs() { synchronized (SLOG) { return String.join("\n", SLOG); } }
    private static final String SITE_ASK = "(function(){try{var v=[].slice.call(document.querySelectorAll('video')).map(function(x){return[Math.round(x.currentTime*10)/10,String(x.duration),x.readyState,x.networkState,x.paused?'paused':'on',x.videoWidth,x.error?x.error.code+' '+x.error.message:'',(x.currentSrc||'').slice(0,60)].join('/')});var t=function(c){try{return window.MediaSource&&MediaSource.isTypeSupported(c)?1:0}catch(e){return'x'}};"
        + "return location.pathname+' | '+document.readyState+' | video '+v.join(' ; ')+' | h264 '+t('video/mp4; codecs=\"avc1.4d401f\"')+' aac '+t('audio/mp4; codecs=\"mp4a.40.2\"')+' | frames '+document.querySelectorAll('iframe').length+' | '+performance.getEntriesByType('resource').filter(function(r){return/m3u8|\\.ts|\\.m4s|\\.mp4/.test(r.name)}).slice(-4).map(function(r){return r.name.split('?')[0].slice(0,90)+' '+Math.round(r.duration)}).join(' , ')+' | '+document.body.innerText.replace(/\\s+/g,' ').slice(0,140)}catch(e){return'ask: '+e}})()";
    private final Runnable siteWatch = new Runnable() { @Override public void run() { if (siteNow == null || siteOk) return; yt.evaluateJavascript(SITE_ASK, r -> siteLog("state: " + r)); h.postDelayed(this, 8000); } };
    private static final String SITE_JS = "(function(){if(window.__dc)return;window.__dc=1;var home=@PATH@,ad=0,pick=@PICK@,vod=@VOD@,from=@FROM@,fin=0,um=0,n=0,done=0,last=0,mv=0,lg=0,st=0,steps=pick?pick.split('>'):[];"
        + "function all(q){var o=[];(function w(d){try{[].push.apply(o,[].slice.call(d.querySelectorAll(q)));[].slice.call(d.querySelectorAll('iframe')).forEach(function(f){try{if(f.contentDocument)w(f.contentDocument)}catch(e){}})}catch(e){}})(document);return o}"
        + "function area(e){try{var r=e.getBoundingClientRect();return r.width*r.height}catch(x){return 0}}"
        + "function big(e){try{var d=e.ownerDocument,p,s;if(!d.getElementById('__dcs')){s=d.createElement('style');s.id='__dcs';s.textContent='.__dcv{position:fixed!important;top:0!important;left:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;z-index:2147483647!important;background:#000!important;object-fit:contain!important}.__dca{transform:none!important;filter:none!important;perspective:none!important;contain:none!important;overflow:visible!important;clip-path:none!important;z-index:2147483646!important}';(d.head||d.documentElement).appendChild(s)}"
        + "e.classList.add('__dcv');for(p=e.parentElement;p&&p!==d.documentElement;p=p.parentElement)p.classList.add('__dca');var w=d.defaultView;if(w&&w.frameElement)big(w.frameElement)}catch(x){}}"
        + "function txt(e){return String(e.getAttribute('aria-label')||e.getAttribute('alt')||e.getAttribute('title')||(e.childElementCount?'':e.textContent)||'').replace(/\\s+/g,' ').trim().toLowerCase()}"
        + "function find(p){var w=p.toLowerCase().split('~'),l=all('a,button,[role=button],img,h1,h2,h3,h4,p,span,div').filter(function(e){return area(e)>0}),k=function(f){return l.filter(function(e){var t=txt(e);return t&&w.some(function(q){return f(t,q)})})[0]};return k(function(t,q){return t===q||t===q+' channel logo'||t==='watch '+q+' live'})||k(function(t,q){return t.length<60&&t.indexOf(q+' ')===0&&!/^\\d/.test(t.slice(q.length+1))})}"
        + "function live(x){var d=x.duration;if(d!==d||d===Infinity||d>1e6)return true;if(x.__d0===undefined)x.__d0=d;return d>x.__d0+1}"   // no end, or an end that moves on
        + "function press(e){var t=e.closest('a,button,[role=button]')||e;t.click()}"
        + "setInterval(function(){try{n++;var ck=document.querySelector('#onetrust-reject-all-handler')||all('button').filter(function(e){return/^(reject all|\\u0631\\u0641\\u0636 \\u0627\\u0644\\u0643\\u0644)$/.test(txt(e))})[0];if(ck&&area(ck)>0)ck.click();var ml=all('button,a,[role=button],span,div,p').filter(function(e){return/^(maybe later|not now|continue in browser|\\u0644\\u0627\\u062d\\u0642\\u0627\\u064b?|\\u0631\\u0628\\u0645\\u0627 \\u0644\\u0627\\u062d\\u0642\\u0627\\u064b?|\\u0644\\u064a\\u0633 \\u0627\\u0644\\u0622\\u0646)$/.test(txt(e))&&area(e)>0})[0];if(ml&&!done){press(ml);last=n;return}if(!lg&&!done&&n>2&&(all('input[type=password]').some(function(e){return area(e)>0})||all('h1,h2,h3,h4,p,div,span').some(function(e){return area(e)>0&&/^(create an account or log in|log ?in to (continue|watch)|sign in to (continue|watch))/.test(txt(e))}))){lg=1;DC.site(3);return}var v=all('video').sort(function(a,b){return area(b)-area(a)}),x=v.filter(function(k){return!k.paused&&k.readyState>2&&k.currentTime>0})[0]||v[0];"
        + "if(st<steps.length&&!done&&n<34){if(n%2==0&&n>last+1){var c=find(steps[st]);if(c){st++;last=n;press(c)}}return}"
        + "if(!vod&&!done&&!steps.length&&n>3&&home.length>1&&location.pathname.toLowerCase().indexOf(home)<0){done=1;DC.site(4);return}"   // sent to another page (the front page, with a film's promo that plays by itself): not the channel
        + "if(!done&&n>5&&!(x&&live(x))&&all('input[type=email],input[type=tel]').some(function(e){return area(e)>0})){lg=1;done=1;DC.site(3);return}"
        // 🎞️ an episode (vod): the long video is it (what is short is the page's advertisement: left to play, never wound), from where it stopped, its time told, its end said once
        + "if(vod&&x&&x.duration>300){if(!um&&!x.paused){um=1;x.muted=false;x.volume=1;all('video.__dcv').forEach(function(k){if(k!==x)k.classList.remove('__dcv')});if(from>0)x.currentTime=from}DC.at(x.currentTime,x.duration,1);if(!fin&&um&&(x.ended||x.duration-x.currentTime<3)){fin=1;x.pause();DC.end('site');return}}"
        + "if(!vod&&x&&!x.paused&&x.readyState>2&&x.currentTime>0&&!done&&!live(x)){if(++ad>11){done=1;DC.site(5)}return}"   // a clip of a fixed length: a promo, not a channel
        + "if(x&&!x.paused&&x.readyState>2&&x.currentTime>0){try{if(x.muted)x.muted=false;if(x.volume<1)x.volume=1}catch(e){}if(!done){done=1;big(x);DC.site(1)}else if(!x.classList.contains('__dcv'))big(x);return}"   // (30 Dec: the sound at every look, not once: a page puts its own «muted» back after each part)
        + "if(done)return;if(x&&x.paused&&n<40){try{var q=x.play();if(q&&q.catch)q.catch(function(){try{x.muted=true;x.play()}catch(e){}})}catch(e){}}"
        + "if(n>3&&n%3==0&&n<40){var b=all('.vjs-big-play-button,.jw-icon-display,.plyr__control--overlaid,[class*=play-button],[class*=playButton],[class*=play_btn],button[aria-label*=play i],button[title*=play i],[aria-label=\\u062a\\u0634\\u063a\\u064a\\u0644]').filter(function(e){return area(e)>300})[0];if(b)press(b)}"
        + "if(!mv&&!v.length&&n>10){var f=[].slice.call(document.querySelectorAll('iframe')).sort(function(a,b){return area(b)-area(a)})[0];if(f&&area(f)>innerWidth*innerHeight*.2){mv=1;done=1;big(f);DC.site(2)}}"
        + "}catch(e){}},1500)})()";
    private String sitePath() { try { String p = android.net.Uri.parse(siteNow).getPath(); return p == null ? "" : p.toLowerCase().replaceAll("/+$", ""); } catch (Throwable t) { return ""; } }
    private final Runnable siteSlow = () -> siteFail("ما شغّل البث", "0");
    /** (asked 30 Dec: «لا أريد أن ينتقل تركيز مؤشر الريموت») the page never gets the remote: it plays by itself or it is left at once, and the home does not offer it again */
    private void siteFail(String why, String code) {   // code: 0 nothing played · 3 a sign-in · 4 sent to another page · 5 a promo, not the channel
        String u = siteNow; if (u == null) return; boolean ep = vod(); if (!ep) ytSay("siteSaid", u, code); ytHide();
        String[] a = ALTS.get(first.containsKey(i) ? first.get(i) : urls[i]); if (a != null && (altAt.containsKey(i) ? altAt.get(i) : 0) < a.length && nextSource()) return;
        if (ep) { setNote("⛔ شاهد " + why + " لهالحلقة هنا · ▲▼ حلقة ثانية"); showBar(0); return; }
        if (nextCarrier("موقع القناة " + why + " — الناقل التالي")) return;
        setNote("⛔ موقع القناة " + why + " هنا · ▲▼ قناة ثانية"); showBar(0);
    }
    /** a press in the middle of the picture, as a finger would: the play of a player that stands in another site's frame (the remote's cursor stays the player's) */
    private void siteTap() {
        try { long t = android.os.SystemClock.uptimeMillis(); float x = yt.getWidth() / 2f, y = yt.getHeight() / 2f;
            for (int a : new int[] { android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP }) { android.view.MotionEvent m = android.view.MotionEvent.obtain(t, t + (a == 0 ? 0 : 60), a, x, y, 0); yt.dispatchTouchEvent(m); m.recycle(); } } catch (Throwable ignored) { }
    }
    /** what stands in another site's frame cannot be asked: the TV's sound says it. Sound = it plays and is left alone; silence = pressed, twice at most, then left */
    private int siteEar; private final Runnable siteHear = this::siteListen;
    private void siteListen() {
        if (siteNow == null || !siteFrame) return; boolean on = false; try { on = ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).isMusicActive(); } catch (Throwable ignored) { }
        if (on) { siteOk = true; ytSay("siteSaid", siteNow, "1"); return; }
        if (siteEar++ < 2) { siteTap(); h.postDelayed(siteHear, 6000); } else siteFail("ما شغّل البث", "0");
    }
    // ---- 🏛️ (31 Dec: «لا أريد أن أشعر أني دخلت موقع في مشغل القنوات») a broadcaster's own page («site:{…}»: TOD, Thmanyah, Alkass…) is one more channel of this list. The site player (its own
    // app, a current engine: an old TV's browser could not play them) shows it, with this player's own face and keys («face» tells it what stands round it), and when the next one is not a page,
    // or the guide / the groups / the menu are asked for, this player opens again where it was left («resume»). What it had in hand waits in KEEP; nothing of an account is in it but the page's address
    static final int SITEV = 6; private static android.os.Bundle KEEP; private boolean hold, out; ImageView still; private static byte[] stillB; private static int stillAt = -1; private static volatile boolean siteUp; private static volatile long siteSeen; static volatile boolean sitePlays; static volatile String siteName = "";
    static boolean isPage(String u) { return u != null && u.startsWith("site:"); }
    /** the site player is in front (or in the corner) and plays: it speaks every 20 s */
    static boolean siteOn() { return siteUp && System.currentTimeMillis() - siteSeen < 75_000; }
    static void siteBeat(boolean on) { siteUp = on; siteSeen = System.currentTimeMillis(); }
    /** a word to it (heard only by an app signed with our key); false: it is not there */
    static boolean siteTell(Intent n) { if (!siteOn()) return false; try { android.content.Context c = HomeActivity.alive != null ? HomeActivity.alive.getApplicationContext() : live; if (c == null) return false; c.sendBroadcast(n.setAction("app.drivecast.SITE_DO").setPackage("app.drivecast.site"), "app.drivecast.SITE"); return true; } catch (Throwable t) { return false; } }
    /** ⚽ a goal while a page plays: the same pill there; OK on it comes back here and opens its carrier */
    static boolean siteGoal(String t, String logo, String photo, String sc, String logo2, String sub, String side) { try { return siteTell(new Intent().putExtra("goal", new org.json.JSONObject().put("t", t).put("logo", logo).put("photo", photo).put("sc", sc).put("logo2", logo2).put("sub", sub).put("side", side).toString())); } catch (org.json.JSONException e) { return false; } }
    static void siteClose() { if (siteTell(new Intent().putExtra("close", 1))) siteUp = false; }
    private int siteVer() { try { android.content.pm.PackageInfo p = getPackageManager().getPackageInfo("app.drivecast.site", 0); return (int) (android.os.Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode); } catch (Throwable t) { return 0; } }
    private org.json.JSONObject pageOf(int k) {
        try { String u = urls[k]; if (isPage(u)) return new org.json.JSONObject(u.substring(5)); if (isSite(u)) return new org.json.JSONObject().put("live", 1).put("free", 1).put("site", "open").put("sname", neat(nOf(k))).put("url", u).put("name", neat(nOf(k))); } catch (Throwable ignored) { } return null;
    }
    private org.json.JSONObject entry(int k) throws org.json.JSONException {
        org.json.JSONObject o = new org.json.JSONObject().put("i", k).put("n", neat(nOf(k))).put("l", logos != null && k < logos.length && logos[k] != null ? logos[k] : "").put("cm", cms != null && k < cms.length && cms[k] != null ? cms[k] : "").put("g", gOf(k)); org.json.JSONObject it = pageOf(k); if (it != null) o.put("it", it); org.json.JSONArray e = ahead(EPG.get(key0(k)), 6); if (e != null) o.put("e", e); return o;
    }
    /** the programmes of a guide from now on, a few of them */
    private static org.json.JSONArray ahead(org.json.JSONArray a, int n) { if (a == null) return null; org.json.JSONArray o = new org.json.JSONArray(); long now = System.currentTimeMillis() / 1000; for (int q = 0; q < a.length() && o.length() < n; q++) { org.json.JSONArray r = a.optJSONArray(q); if (r != null && r.optLong(1) > now) o.put(new org.json.JSONArray().put(r.optLong(0)).put(r.optLong(1)).put(r.optString(2))); } return o.length() == 0 ? null : o; }
    /** what stands round the page: the matches on now with their carriers (else the channels before and after it), the clock, the prayers, and where the remote had been */
    private String face() throws org.json.JSONException {
        android.content.SharedPreferences st = Access.set(this), ps = getSharedPreferences("pset", MODE_PRIVATE); org.json.JSONObject f = new org.json.JSONObject().put("at", i).put("prev", prevI).put("bad", ringBad).put("total", urls.length).put("clock", "off".equals(st.getString("pclock", "on")) ? 0 : 1).put("pip", "on".equals(st.getString("pip", "on")) ? 1 : 0).put("pray", new org.json.JSONArray(java.util.Arrays.asList(Adhan.NAMES)));
        if (!"off".equals(st.getString("iqama", "sound"))) f.put("iq", ps.getString("iqnext", "")); if (!"off".equals(st.getString("adhan", "sound"))) f.put("ad", ps.getString("next", ""));
        if (inRing()) {
            org.json.JSONArray r = new org.json.JSONArray(); for (int k = 0, n = 0; k < ring && n < 16; n++) { int[] b = block(k); org.json.JSONObject x = mxs != null && k < mxs.length && mxs[k] != null && mxs[k].startsWith("{") ? new org.json.JSONObject(mxs[k]) : new org.json.JSONObject(), m = matchOf(mkOf(k)); org.json.JSONArray c = new org.json.JSONArray(); for (int q = b[0]; q < b[0] + b[1]; q++) c.put(entry(q));
                r.put(new org.json.JSONObject().put("k", mkOf(k)).put("t", m == null ? mts_[k] : m.optString("t")).put("sc", m == null || m.optString("sc").isEmpty() ? x.optString("sc") : m.optString("sc")).put("a", x.optString("a")).put("b", x.optString("b")).put("c", c)); k = b[0] + b[1]; }
            org.json.JSONObject l = new org.json.JSONObject(); for (Map.Entry<String, Integer> e : ringAt.entrySet()) l.put(e.getKey(), e.getValue()); f.put("ring", r).put("left", l);
        } else {
            java.util.List<Integer> v = zapList(); org.json.JSONArray z = new org.json.JSONArray(); int n = v == null ? urls.length : v.size(), p = v == null ? i : v.indexOf(i); for (int q = Math.max(0, p - 24); q < Math.min(n, p + 25); q++) z.put(entry(v == null ? q : v.get(q))); f.put("zap", z);
        }
        return f.toString();
    }
    private org.json.JSONObject matchOf(String k) { try { org.json.JSONArray a = new org.json.JSONArray(MATCHES == null ? "[]" : MATCHES); for (int q = 0; q < a.length(); q++) { org.json.JSONObject m = a.optJSONObject(q); if (m != null && k.equals(m.optString("k"))) return m; } } catch (Throwable ignored) { } return null; }
    /** the page takes the screen: this player stays under it until it is drawn, with the same sheet, then goes (onStop) */
    private boolean siteOut() {
        org.json.JSONObject it = pageOf(i); int v = siteVer(); if (it == null || v < (isPage(urls[i]) ? SITEV : 3)) return false;
        try {
            android.os.Bundle b = new android.os.Bundle(); b.putStringArray("urls", urls); b.putStringArray("names", names); b.putStringArray("logos", logos); b.putStringArray("groups", groups); b.putStringArray("ccs", ccs); b.putStringArray("pls", pls); b.putStringArray("tms", tms); b.putInt("ring", ring); b.putStringArray("mt", mts_); b.putStringArray("mk", mks); b.putStringArray("cm", cms); b.putStringArray("mx", mxs); b.putLongArray("starts", starts); b.putIntArray("vods", vods); b.putBoolean("auto", auto); KEEP = b;
            Intent n = new Intent().setClassName("app.drivecast.site", "app.drivecast.site.Main").putExtra("from", getPackageName()).putExtra("eps", new org.json.JSONArray().put(it).toString()).putExtra("i", 0).putExtra("face", face()).putExtra("ok", android.os.SystemClock.elapsedRealtime()).putExtra("still", stillAt == i ? stillB : null).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
            try { if (player != null) player.stop(); } catch (Throwable ignored) { } seatFree(); out = true; stillAt = -1; stillB = null; siteBeat(true); sitePlays = false; siteName = inRing() ? mts_[i] : neat(nOf(i)); startActivity(n, android.app.ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()); h.postDelayed(() -> { out = false; siteUp = false; siteNo("ما انفتح"); }, 15000); return true;
        } catch (Throwable t) { Crash.note(this, "page: " + t); out = false; return false; }
    }
    private void siteNo(String why) { String w = neat(nOf(i)); if (nextCarrier(w + " " + why + " — الناقل التالي")) return; setNote("⛔ " + w + " " + why + " · ▲▼ قناة ثانية"); showBar(0); }
    /** back from the page: a channel chosen there opens; what was asked of this player (the guide, the groups, the matches, the search) opens with the page's last picture behind it, and closed without a choice the page comes back */
    private void resumed(String w, Intent in) {
        siteUp = false; prevI = in.getIntExtra("prev", -1); cur = i; ringBad = in.getIntExtra("bad", 0); if (inRing()) ringAt.put(mkOf(i), i); int c = w.indexOf(':'); String k = c < 0 ? w : w.substring(0, c), x = c < 0 ? "" : w.substring(c + 1);
        if (k.equals("go")) { int n = i; try { n = Integer.parseInt(x); } catch (Exception ignored) { } if (n >= 0 && n < urls.length) i = n; if (inRing()) ringAt.put(mkOf(i), i); play(); return; }
        if (k.equals("zap")) { zap(x.startsWith("-") ? -1 : 1); return; }
        hold = true; num.setText(String.valueOf(i + 1)); name.setText(neat(nOf(i))); group.setText(gOf(i)); ringBar(); loadLogo(logos != null && i < logos.length ? logos[i] : null); hide.run(); bar.setAlpha(0f);
        byte[] b = in.getByteArrayExtra("still"); stillB = b; stillAt = i; Bitmap p = b == null ? null : android.graphics.BitmapFactory.decodeByteArray(b, 0, b.length); if (p != null) { still = new ImageView(this); still.setScaleType(ImageView.ScaleType.CENTER_CROP); still.setImageBitmap(p); rootF.addView(still, 1, new FrameLayout.LayoutParams(-1, -1)); }
        switch (k) {
            case "num": digits = x; h.post(jump); break;
            case "red": colorKey(KeyEvent.KEYCODE_PROG_RED); break; case "green": colorKey(KeyEvent.KEYCODE_PROG_GREEN); break; case "blue": colorKey(KeyEvent.KEYCODE_PROG_BLUE); break;
            case "offer": { offerUntil = 0; HomeActivity hm = HomeActivity.alive; if (hm != null) hm.run("window.playOffer && playOffer()"); break; }
            case "list": listShow(true); { int g = lists.indexOf(x); if (g >= 0) { li = g; listView(); sel = Math.max(0, posLike(cur)); listFill(); listMark(); } } break;
            default: rootF.post(() -> { if (hold && brw != null) brw.open(); });
        }
        h.postDelayed(holdSee, k.equals("offer") ? 6000 : 1200);
    }
    private final Runnable holdSee = new Runnable() { @Override public void run() { if (!hold || isFinishing()) return; if (!brw.on() && !listOn && !menuOn && !guideOn && !sOn && numFor < 0) { play(); return; } h.postDelayed(this, 350); } };
    private void holdOff() { if (!hold) return; hold = false; h.removeCallbacks(holdSee); }
    /** the page's last picture: dim while the page comes back, away for anything else */
    private void stillOff() { if (still == null) return; if (i == stillAt && isPage(urls[i])) { still.animate().alpha(.45f).setDuration(200); return; } rootF.removeView(still); still = null; }
    /** the whole channel list for the page's own side list, as this player shows it: sent once, packed, off the screen's thread */
    static void siteRows(android.content.Context c) {
        final android.os.Bundle b = KEEP; if (b == null) return; final android.content.Context app = c.getApplicationContext(); new Thread(() -> { try {
            String[] us = b.getStringArray("urls"), ns = b.getStringArray("names"), cc = b.getStringArray("ccs"), tm = b.getStringArray("tms"), gs = b.getStringArray("groups"); java.util.Set<String> fav = new java.util.HashSet<>(), had = new java.util.HashSet<>();
            try { org.json.JSONArray a = new org.json.JSONArray(Access.set(app).getString("favs", "[]")); for (int k = 0; k < a.length(); k++) fav.add(a.getJSONObject(k).optString("name").trim().toLowerCase(Locale.ROOT)); } catch (Throwable ignored) { }
            java.util.LinkedHashMap<String, Integer> n = new java.util.LinkedHashMap<>(); for (int k = 0; k < us.length; k++) { String g = gs == null || k >= gs.length || gs[k] == null ? "" : gs[k]; if (!g.isEmpty()) n.merge(g, 1, Integer::sum); }
            java.util.LinkedHashMap<String, Integer> o = new java.util.LinkedHashMap<>(); for (String g : new String[] { HOMEG, ARS }) if (n.containsKey(g)) o.put(g, n.get(g)); for (Map.Entry<String, Integer> e : new java.util.ArrayList<>(GX.entrySet())) o.put(e.getKey(), Math.max(e.getValue(), n.getOrDefault(e.getKey(), 0))); for (Map.Entry<String, Integer> e : n.entrySet()) o.putIfAbsent(e.getKey(), e.getValue());
            java.util.List<String> gl = new java.util.ArrayList<>(o.keySet()); Map<String, Integer> at = new HashMap<>(); for (int k = 0; k < gl.size(); k++) at.put(gl.get(k), k + 1); byte[] z = null;
            for (int guide = 8; ; guide = guide > 0 ? 0 : -1) {
                had.clear(); org.json.JSONArray rows = new org.json.JSONArray(), groups = new org.json.JSONArray().put(new org.json.JSONArray().put("الكل").put(us.length)); for (String g : gl) groups.put(new org.json.JSONArray().put(g).put(o.get(g))); int max = guide < 0 ? 1500 : 6000;
                for (int k = 0; k < us.length && rows.length() < max; k++) { if (!isPage(us[k]) && !had.add(us[k])) continue; String nm = ns == null || ns[k] == null ? "قناة " + (k + 1) : ns[k], g = gs == null || k >= gs.length || gs[k] == null ? "" : gs[k]; org.json.JSONArray w = new org.json.JSONArray().put(k).put(neat(nm)).put(cc == null || k >= cc.length || cc[k] == null ? "" : cc[k]).put(tm == null || k >= tm.length || tm[k] == null ? "" : tm[k]).put(at.containsKey(g) ? at.get(g) : 0).put(fav.contains(nm.trim().toLowerCase(Locale.ROOT)) ? 1 : 0); org.json.JSONArray e = guide > 0 ? ahead(EPG.get(us[k]), guide) : null; if (e != null) w.put(e); rows.put(w); }
                java.io.ByteArrayOutputStream q = new java.io.ByteArrayOutputStream(); try (java.util.zip.GZIPOutputStream y = new java.util.zip.GZIPOutputStream(q)) { y.write(new org.json.JSONObject().put("rows", rows).put("groups", groups).toString().getBytes("UTF-8")); } z = q.toByteArray(); if (z.length < 600_000 || guide < 0) break;
            }
            siteTell(new Intent().putExtra("list", z));
        } catch (Throwable t) { Crash.note(app, "page list: " + t); } }, "site-rows").start();
    }
    /** ✨ a channel's name as one says it: «MBC 1 (1080p)», «Oman Sports TV (1080p) [Not 24/7]», «AR:Dubai_Sport_2» without what only the list's maker needs. Shown so; it is still found and kept by its own name */
    static String neat(String n) {
        if (n == null) return ""; String c = NEATC.get(n); if (c != null) return c; String t = NEATI.matcher(n).replaceAll("").trim(); t = NEATP.matcher(t).replaceFirst(""); if (t.indexOf('_') >= 0 && t.trim().indexOf(' ') < 0) t = t.replace('_', ' '); t = t.replaceAll("\\s{2,}", " ").trim(); if (t.isEmpty()) t = n;
        for (int k = 0; k < NEATN.length; k++) { if (NEATX[k] == null) NEATX[k] = java.util.regex.Pattern.compile("(?i)^" + NEATN[k][0] + "$"); java.util.regex.Matcher m = NEATX[k].matcher(t); if (m.matches()) { String d = m.groupCount() > 0 && m.group(1) != null ? m.group(1) : ""; int w = java.util.Arrays.asList("one", "two", "three", "four", "five", "six").indexOf(d.toLowerCase(Locale.ROOT)); t = (NEATN[k][1] + " " + (w >= 0 ? String.valueOf(w + 1) : d)).trim(); break; } }
        if (NEATC.size() > 6000) NEATC.clear(); NEATC.put(n, t); return t;
    }
    private static final Map<String, String> NEATC = new java.util.concurrent.ConcurrentHashMap<>(); private static final java.util.regex.Pattern NEATI = java.util.regex.Pattern.compile("(?i)\\s*[(\\[](?:\\d{3,4}[pi]?|not 24/7|geo-?blocked|offline)[)\\]]"), NEATP = java.util.regex.Pattern.compile("(?i)^\\s*(?:MY-?HD|AR|ARB|ARAB|VIP|MENA|KSA|UAE|QA|OM|EG)\\s*[:|]+\\s*");
    private static final String[][] NEATN = { { "oman sports?(?: tv)?", "عُمان الرياضية" }, { "oman tv (?:mubashir|live)", "عُمان مباشر" }, { "oman tv", "تلفزيون عُمان" }, { "oman (?:tv )?cultur(?:e|al)(?: tv)?", "عُمان الثقافية" }, { "al ?quran al ?kareem(?: tv)?", "القرآن الكريم" }, { "dubai ?sports?(?: tv)?(?: (\\d))?", "دبي الرياضية" }, { "(?:ad|abu ?dhabi) ?sports?(?: tv)?(?: (\\d))?", "أبوظبي الرياضية" }, { "al ?kass?(?: tv)?(?: (one|two|three|four|five|six|\\d))?", "الكأس" },
        { "sharjah ?sports?(?: tv)?", "الشارقة الرياضية" }, { "(?:al )?iraqia sports?(?: tv)?", "العراقية الرياضية" }, { "al ?jazeera(?: arabic)?", "الجزيرة" }, { "al ?arabiya", "العربية" }, { "al ?hadath", "الحدث" }, { "dubai tv", "دبي" }, { "abu ?dhabi tv", "أبوظبي" }, { "sharjah tv", "الشارقة" }, { "bahrain sports?(?: tv)?(?: (\\d))?", "البحرين الرياضية" }, { "kuwait sports?(?: tv)?", "الكويت الرياضية" }, { "ktv ?(\\d)", "الكويت" }, { "jordan sports?(?: tv)?", "الأردن الرياضية" } };
    private static final java.util.regex.Pattern[] NEATX = new java.util.regex.Pattern[NEATN.length];
    private void sitePlay(String u) {
        try { if (player != null) player.stop(); } catch (Throwable ignored) { } seatFree();
        coverHide(); ytHide(); webView(); int p = u.indexOf("#dcsite"); String k = u.substring(p + 7); sitePick = k.startsWith("=") ? android.net.Uri.decode(k.substring(1)) : "";
        siteFrom = vod() && starts != null && i < starts.length ? starts[i] / 1000 : 0; if (siteFrom > 0) starts[i] = 0; ytPos = siteFrom * 1000; ytDur = 0; ytTick = 0; reportUrl = u;
        siteNow = u; siteOk = false; siteFrame = false; sitePaused = false; yt.setVisibility(View.VISIBLE); try { java.util.regex.Matcher cv = java.util.regex.Pattern.compile("Chrome/[\\d.]+").matcher(siteUa); yt.getSettings().setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " + (cv.find() ? cv.group() : "Chrome/124.0.0.0") + " Safari/537.36"); /* «the computer's page»: a big screen, not a phone that is sent to an app */ } catch (Throwable ignored) { }
        setNote(vod() ? "📺 أفتح الحلقة من شاهد…" : "🌐 أفتح الموقع الرسمي للقناة…"); showBar(0); yt.loadUrl(u.substring(0, p)); h.removeCallbacks(siteSlow); h.postDelayed(siteSlow, sitePick.isEmpty() ? 45000 : 70000); siteLog("open " + u); h.removeCallbacks(siteWatch); h.postDelayed(siteWatch, 6000);   // an older box needs longer for a page
    }
    /** 1: its picture plays, 3: it asks for a sign-in, 2: its player is another site's frame, made big (what it does inside is its own) */
    private void siteUp(int what) {
        if (siteNow == null) return; siteLog("answer " + what); if (what == 3) { siteFail("يطلب تسجيل دخول", "3"); return; } if (what == 4) { siteFail("يحوّل لصفحة ثانية", "4"); return; } if (what == 5) { siteFail("يعرض إعلان مو القناة", "5"); return; }
        h.removeCallbacks(siteSlow); errors = 0; playedOnce = true; siteFrame = what == 2; siteOk = what == 1; if (what == 1) { if (!vod()) ytSay("siteSaid", siteNow, "1"); } else { siteEar = 0; h.removeCallbacks(siteHear); h.postDelayed(siteHear, 6000); }
        setNote(what == 2 ? "🌐 من موقع القناة · OK يشغّل / يوقف" : vod() ? "📺 من شاهد" : "🌐 من موقع القناة"); fill(); showBar(4000); h.removeCallbacks(clearNote); h.postDelayed(clearNote, 4000);
    }
    private boolean siteFrame; private long siteFrom;
    private void siteFullOff() { if (siteFull != null) { rootF.removeView(siteFull); siteFull = null; } if (siteFullCb != null) { try { siteFullCb.onCustomViewHidden(); } catch (Throwable ignored) { } siteFullCb = null; } }
    private void siteOff() { h.removeCallbacks(siteSlow); h.removeCallbacks(siteWatch); h.removeCallbacks(siteHear); if (siteNow == null) return; siteFullOff(); siteNow = null; siteFrame = false; try { yt.getSettings().setUserAgentString(siteUa); } catch (Throwable ignored) { } }
    private void ytPlay(String id) {
        try { if (player != null) player.stop(); } catch (Throwable ignored) { }
        coverHide(); webView(); siteOff();

        long from = vod() && starts != null && i < starts.length ? starts[i] / 1000 : 0; if (from > 0) starts[i] = 0;
        ytNow = id; ytPos = from * 1000; ytDur = 0; ytPaused = false; ytTick = 0; reportUrl = urls[i]; yt.setVisibility(View.VISIBLE);
        String html = "<!doctype html><html><head><meta name=viewport content='width=device-width,initial-scale=1'><meta name=referrer content='strict-origin-when-cross-origin'><style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head><body><div id=p></div>"
            + "<script src='https://www.youtube.com/iframe_api'></script><script>var P;function onYouTubeIframeAPIReady(){P=new YT.Player('p',{width:'100%',height:'100%',videoId:'" + id + "',"
            + "playerVars:{autoplay:1,controls:0,rel:0,playsinline:1,modestbranding:1,iv_load_policy:3,fs:0,disablekb:1,cc_load_policy:0,origin:'https://mazendevloper.github.io',start:" + from + "},"
            + "events:{onReady:function(e){e.target.unMute();e.target.setVolume(100);e.target.playVideo();setInterval(function(){try{DC.at(P.getCurrentTime()||0,P.getDuration()||0,P.getPlayerState())}catch(x){}},1000)},onError:function(e){DC.err(String(e.data))},onStateChange:function(e){if(e.data==1)DC.ok();if(e.data===0)DC.end('" + id + "')}}})}</script></body></html>";
        yt.loadDataWithBaseURL("https://mazendevloper.github.io/drivecast-tv/", html, "text/html", "utf-8", null);
        h.removeCallbacks(ytSilent); h.postDelayed(ytSilent, 20000);
    }
    private void ytHide() {
        if (yt == null || yt.getVisibility() != View.VISIBLE) return;
        h.removeCallbacks(ytSilent); ytNow = null; siteOff();
        try { yt.loadUrl("about:blank"); } catch (Throwable ignored) { }
        yt.setVisibility(View.GONE);
    }
    private void ytFail(String why) {
        String id = ytNow; boolean ep = vod(); ytHide();
        if (ep) { ytSay("ytBad", id, why);   // never sent to another app: the same episode from another uploader, else said
            String[] a = ALTS.get(first.containsKey(i) ? first.get(i) : urls[i]); if (a != null && (altAt.containsKey(i) ? altAt.get(i) : 0) < a.length && nextSource()) return;
            boolean own = "101".equals(why) || "150".equals(why); setNote((own ? "⛔ صاحب هالحلقة ما يسمح تشغيلها هنا" : "⛔ يوتيوب ما شغّل الحلقة") + ("silent".equals(why) ? " (ما رد)" : " (رمز " + why + ")") + " · ▲▼ حلقة ثانية"); showBar(0); return;
        }
        if (nextCarrier("بث يوتيوب ما اشتغل — الناقل التالي")) return;
        if (id != null) { setNote("يوتيوب ما سمح بتشغيله هنا — أفتحه في تطبيق يوتيوب"); try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=" + id))); } catch (Throwable ignored) { } }
    }
    private void open() {
        lastSig = null; playedOnce = false; httpCode = 0; openAt = System.currentTimeMillis(); firstAt = 0; loads = 0; stallGot = -1; try { if (player == null) return;
        if (PlayTest.on && Iptv.seat(urls[i]) || Iptv.barred(urls[i])) { setNote("⛔ هذي من اشتراكك، التجربة ما تفتحها"); return; }   // 🪑
        if (isPage(urls[i])) { if (!siteOut()) siteNo("يحتاج مشغّله، ينزل مع التحديث"); return; }
        if (isSite(urls[i])) { if (!vod() && siteOut()) return; sitePlay(urls[i]); return; }
        String yid = ytIdOf(urls[i]); if (yid != null) { ytPlay(yid); return; } ytHide();
        if (Iptv.seat(urls[i])) {
            if (seatOn) { player.stop(); seatFree(); }
            long w = SEAT_REST - (System.currentTimeMillis() - seatEnd); if (w > 0) { net.postDelayed(this::open, Math.min(w, SEAT_REST)); return; }
        }
        // 📡 as an IPTV player: the channel's own headers from its list (user agent, Referer, Origin), else its site's, else
        // the IPTV player's (setting «ua»)
        java.util.Map<String, String> hd = new java.util.HashMap<>();
        String ref = Iptv.refererFor(urls[i]), org = Iptv.originFor(urls[i]);
        if (ref != null) hd.put("Referer", ref); if (org != null) hd.put("Origin", org);
        http.setUserAgent(Iptv.uaFor(urls[i])); http.setDefaultRequestProperties(hd);
        // a live channel plays ~20 s behind its edge (where the CDN allows): room in the buffer for the line's hiccups
        vodReport(); reportUrl = urls[i];
        long st0 = starts != null && i < starts.length ? starts[i] : 0; if (starts != null && i < starts.length) starts[i] = 0;
        player.setMediaItem(new MediaItem.Builder().setUri(urls[i]).setLiveConfiguration(new MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(20_000).setMinPlaybackSpeed(0.98f).setMaxPlaybackSpeed(1.02f).build()).build(), st0 > 0 ? st0 : C.TIME_UNSET); seatFree(); seatOn = Iptv.seat(urls[i]); player.prepare(); player.play(); } catch (Throwable t) { Crash.note(this, "player open: " + t); setNote("تعذّر تشغيل القناة · ↑↓ قناة ثانية"); } }
    private boolean barDirty;
    void fill() { try { if (bar != null && bar.getAlpha() < 0.01f) { barDirty = true; return; } barDirty = false; progFill();
        // the chips are rebuilt only when something they show changed (a bar refreshed every few seconds used to rebuild ~15 views each time)
        String sig = player == null ? "" : i + "|" + player.getPlaybackState() + "|" + player.getPlayWhenReady() + "|" + System.identityHashCode(player.getVideoFormat()) + "|" + System.identityHashCode(player.getAudioFormat()) + "|" + decoder + "|" + behindLive() / 5000 + "|" + canWind() + "|" + prevI + "|" + meter.getBitrateEstimate() / 500000 + "|" + rateBps / 500000 + "|" + (vod() ? player.getCurrentPosition() / 5000 : 0);
        if (sig.equals(lastSig)) return; lastSig = sig; fill0(); } catch (Throwable t) { Crash.note(this, "player bar: " + t); } }
    private void fill0() {
        if (player == null) return;
        chips.removeAllViews(); chips2.removeAllViews(); row = chips;
        boolean ready = player.getPlaybackState() == Player.STATE_READY, paused = !player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_IDLE;   // (not opened yet is «connecting», not «stopped»)
        long behind = behindLive();
        if (siteNow != null) { if (sitePaused) chip("⏸ متوقف", 0xE6F2994A, 0xFF1A0E00); else chip("🌐 الموقع الرسمي", 0x40FFFFFF, Color.WHITE); }
        else if (ytNow != null) { if (ytPaused) chip("⏸ متوقف", 0xE6F2994A, 0xFF1A0E00); }
        else if (paused) chip("⏸ متوقف", 0xE6F2994A, 0xFF1A0E00);
        else if (!ready) chip("⏳ يتصل…", 0x40FFFFFF, Color.WHITE);
        else if (behind > 15000) chip("⏪ متأخر " + mmss(behind) + "  · ⏯ للمباشر", 0xE6F2994A, 0xFF1A0E00);
        else if (player.isCurrentMediaItemLive() || player.getDuration() == C.TIME_UNSET) { }   // live is the normal case: no tag
        else chip("▶ " + mmss(player.getCurrentPosition()) + " / " + mmss(player.getDuration()), 0x40FFFFFF, Color.WHITE);
        Format v = player.getVideoFormat(), a = player.getAudioFormat();
        long need = 0;
        if (v != null && v.height > 0) {
            // the quality first, large and in its colour: 4K gold, QHD / FHD green, HD blue, SD grey
            String q = v.height >= 2100 ? "4K UHD" : v.height >= 1400 ? "QHD" : v.height >= 1000 ? "FHD" : v.height >= 700 ? "HD" : "SD";
            int qb = v.height >= 2100 ? 0xFFF5C94C : v.height >= 1000 ? 0xFF3DDC97 : v.height >= 700 ? 0xFF4DA3FF : 0xFF8A96A3;
            chip(q, qb, 0xFF07110C, 15);
            String c = codec(v);
            if (!c.isEmpty() && !c.startsWith("AVC")) chip(c.replaceAll(" ·.*$", ""), 0x55B98CFF, Color.WHITE);   // H.264 is the normal case
            int b = bits(v);
            String hdr0 = hdr(v.colorInfo);   // SDR is the normal case: no badge for it; the badges show only what is special (HDR, Dolby, 10-bit)
            if (!hdr0.equals("SDR") && b >= 10) chip(b + "-bit", 0x55B98CFF, Color.WHITE);
            if (v.frameRate >= 49) chip(String.format(Locale.US, "%.0f fps", v.frameRate), 0x553DDC97, Color.WHITE);
            String hdr = hdr(v.colorInfo);
            if (!hdr.equals("SDR")) chip(hdr, 0xE6F5C94C, 0xFF1A1405);
            long br = v.averageBitrate > 0 ? v.averageBitrate : v.bitrate > 0 ? v.bitrate : v.peakBitrate > 0 ? v.peakBitrate : rateBps;
            if (br > 0) { boolean hi = br >= 8_000_000L; row = chips2; chip(String.format(Locale.US, "📶 %.1f Mbps", br / 1e6), hi ? 0xCC3DDC97 : 0x2EFFFFFF, hi ? 0xFF07110C : Color.WHITE); need = br; row = chips; if (br != rateBps || System.currentTimeMillis() - since > 15000) rateKeep(i, br); }   // high bitrate: green, on its own line under the tags
        }
        row = chips;
        if (a != null && (a.channelCount >= 6 || (a.sampleMimeType != null && a.sampleMimeType.contains("ac3")))) {   // only surround / Dolby sound is worth a tag
            String m = a.sampleMimeType == null ? "" : a.sampleMimeType.replace("audio/", "").replace("mp4a-latm", "AAC").replace("ac3", "Dolby AC-3").replace("eac3", "Dolby E-AC-3").replace("mpeg", "MP3").toUpperCase(Locale.US);
            String ch = a.channelCount == 6 ? "5.1" : a.channelCount == 8 ? "7.1" : a.channelCount == 2 ? "Stereo" : a.channelCount == 1 ? "Mono" : "";
            String lang = a.language == null || a.language.equals("und") ? "" : " · " + a.language.toUpperCase(Locale.US);
            int nA = audioGroups().size();
            chip(("🔊 " + m + " " + ch + (a.sampleRate > 0 ? " · " + a.sampleRate / 1000 + " kHz" : "") + lang + (nA > 1 ? "  (" + nA + " أصوات)" : "")).trim(), a.channelCount >= 6 ? 0x55B98CFF : 0x2EFFFFFF, Color.WHITE);
        }
        if (false) {   // the decoder: not shown in the simple bar
            boolean sw = decoder.startsWith("OMX.google") || decoder.startsWith("c2.android") || decoder.contains(".sw.");
            chip((sw ? "⚙ فك برمجي · " : "⚡ فك عتادي · ") + decoder.replaceAll("^(c2|OMX)\\.", "").replace(".decoder", ""), sw ? 0x33F2994A : 0x2EFFFFFF, 0xCCFFFFFF);
        }
        hint.setText(vod() ? "◀ ▶ لف ١٠ ث (ضغطات متتابعة تزيد الخطوة)  ·  OK إيقاف / تشغيل  ·  ▲▼ الحلقة السابقة / التالية  ·  OK مطوّلاً ☰ الخيارات" : inRing() ? "▲▼ مباراة ثانية  ·  ◀ ▶ القنوات الناقلة لهالمباراة  ·  OK قائمة القنوات  ·  OK مطوّلاً ☰ الخيارات" : canWind() ? "▲▼ قناة  ·  ◀ ▶ لف ١٠ ث  ·  ⏪ ⏩ ٣٠ ث  ·  ⏯ إيقاف/تشغيل  ·  OK مطوّلاً ☰ الخيارات"
            : "OK قائمة القنوات  ·  ▲▼ قناة  ·  ◀ ▶ دليل البرامج  ·  ◀ مطوّلاً القناة السابقة" + (prevI >= 0 && prevI < urls.length ? " (" + label(prevI) + ")" : "") + "  ·  ▶ مطوّلاً حجم الصورة  ·  OK مطوّلاً ☰ الخيارات");
        // the colour keys' guide: a coloured dot before each one's action (the Hisense remote's red / green / yellow / blue)
        {
            android.text.SpannableStringBuilder cb = new android.text.SpannableStringBuilder("\n");
            String[][] ck = { { "المباريات الآن", "#FF4D4D" }, { "دليل البرامج", "#3DDC97" }, { "القناة السابقة", "#FFD23F" }, { "ابحث وشغّل", "#4DA3FF" } };
            for (String[] x : ck) {
                int st = cb.length(); cb.append("● ");
                cb.setSpan(new android.text.style.ForegroundColorSpan(Color.parseColor(x[1])), st, st + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                cb.append(x[0]).append("     ");
            }
            hint.append(cb);
        }
        // signal: the connection's speed (estimate) against the stream's bitrate
        long have = meter.getBitrateEstimate();
        int bars = !ready ? 1 : need <= 0 ? (have > 8e6 ? 5 : have > 4e6 ? 4 : have > 2e6 ? 3 : 2) : (int) Math.max(1, Math.min(5, Math.round(have / (double) need * 1.6)));
        for (int k = 0; k < 5; k++) ((GradientDrawable) signal[k].getBackground()).setColor(k < bars ? (bars <= 2 ? 0xFFF2994A : 0xFF3DDC97) : 0x40FFFFFF);
    }

    private static String mmss(long ms) { long sec = Math.max(0, ms / 1000); return sec >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60) : String.format(Locale.US, "%d:%02d", sec / 60, sec % 60); }
    private String label(int k) { return names != null && k < names.length && names[k] != null && !names[k].isEmpty() ? neat(names[k]) : String.valueOf(k + 1); }
    /** a recording, or a live stream with a window to wind back in (≥ 1 min) */
    private boolean canWind() {
        if (player == null || !player.isCurrentMediaItemSeekable()) return false;
        long d = player.getDuration();
        return d != C.TIME_UNSET && d > 60000;
    }
    /** how far behind the live edge (a live stream wound back or paused), ms */
    private long behindLive() {
        if (player == null || !player.isCurrentMediaItemLive()) return 0;
        long d = player.getDuration(); if (d == C.TIME_UNSET) return 0;
        return Math.max(0, d - player.getCurrentPosition());
    }
    private java.util.List<Tracks.Group> audioGroups() {
        java.util.List<Tracks.Group> out = new java.util.ArrayList<>();
        if (player == null) return out;
        for (Tracks.Group g : player.getCurrentTracks().getGroups()) if (g.getType() == C.TRACK_TYPE_AUDIO && g.isSupported()) out.add(g);
        return out;
    }
    private void flash(String s) { setNote(s); fill(); showBar(3500); h.removeCallbacks(clearNote); h.postDelayed(clearNote, 3500); }
    private void wind(long by) {
        if (ytVod()) { ytSeek(ytPos + by); return; }
        long d = player.getDuration(), to = Math.max(0, Math.min(d == C.TIME_UNSET ? Long.MAX_VALUE : d - 2000, player.getCurrentPosition() + by));
        player.seekTo(to);
        flash((by < 0 ? "⏪ " : "⏩ ") + Math.abs(by / 1000) + " ث" + (player.isCurrentMediaItemLive() ? "  · متأخر " + mmss(Math.max(0, d - to)) : "  · " + mmss(to)));
    }
    // ---- «ابحث وشغّل» (blue key): a bar floating at the top; type (the TV's keyboard or the phone remote's) and the closest
    // channels show under it; up/down pick, OK plays, BACK closes
    private LinearLayout sBox, sRes; private android.widget.EditText sIn; private boolean sOn; private int sSel;
    private final java.util.List<Integer> sHits = new java.util.ArrayList<>();
    // 🔢 the number being typed: its own big box, drawn the moment a digit is pressed (not through the bar, which may be hidden or busy)
    private TextView dig;
    private void buildDig(FrameLayout root) {
        dig = new TextView(this); dig.setTextColor(Color.WHITE); dig.setTextSize(44); dig.setTypeface(Typeface.DEFAULT_BOLD); dig.setGravity(Gravity.CENTER);
        dig.setPadding((int) dp(34), (int) dp(14), (int) dp(34), (int) dp(14)); dig.setVisibility(View.GONE);
        GradientDrawable d = new GradientDrawable(); d.setColor(0xE6101216); d.setCornerRadius(dp(24)); d.setStroke((int) dp(2), 0x66FFFFFF); dig.setBackground(d);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL); lp.topMargin = (int) dp(40);
        root.addView(dig, lp);
    }
    private void buildSearch(FrameLayout root) {
        sBox = new LinearLayout(this); sBox.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = new GradientDrawable(); d.setColor(0xF2101216); d.setCornerRadius(dp(22)); d.setStroke((int) dp(1), 0x40FFFFFF);
        sBox.setBackground(d); sBox.setPadding((int) dp(18), (int) dp(14), (int) dp(18), (int) dp(14));
        sIn = new android.widget.EditText(this); sIn.setSingleLine(true); sIn.setHint("🔎  ابحث وشغّل — اكتب اسم القناة"); sIn.setHintTextColor(0x99FFFFFF);
        sIn.setTextColor(Color.WHITE); sIn.setTextSize(22); sIn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START); sIn.setBackground(null);
        sIn.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        sBox.addView(sIn, new LinearLayout.LayoutParams(-1, -2));
        sRes = new LinearLayout(this); sRes.setOrientation(LinearLayout.VERTICAL); sBox.addView(sRes, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams((int) dp(760), -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL); p.topMargin = (int) dp(36);
        root.addView(sBox, p); sBox.setVisibility(View.GONE);
        sIn.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d2) { }
            public void onTextChanged(CharSequence a, int b, int c, int d2) { }
            public void afterTextChanged(android.text.Editable e) { sSel = 0; searchFill(); }
        });
        sIn.setOnEditorActionListener((v, act, ev) -> { searchGo(); return true; });
        sIn.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN;
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_DOWN: if (sSel < sHits.size() - 1) sSel++; searchMark(); return true;
                case KeyEvent.KEYCODE_DPAD_UP: if (sSel > 0) sSel--; searchMark(); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: searchGo(); return true;
                case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE: case KeyEvent.KEYCODE_PROG_BLUE: searchShow(false); return true;
            }
            return false;
        });
    }
    private static String sNorm(String x) {
        if (x == null) return "";
        return x.toLowerCase(Locale.ROOT).replaceAll("[\\[(][^\\])]*[\\])]", " ").replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي').replaceAll("\\s+", " ").trim();
    }
    private void searchFill() {
        sHits.clear(); sRes.removeAllViews();
        String q = sNorm(sIn.getText().toString()); if (q.isEmpty()) return;
        java.util.List<int[]> sc = new java.util.ArrayList<>();
        String[] words = q.split(" ");
        for (int k = 0; k < urls.length; k++) {
            String n = sNorm(nOf(k)); int score = n.startsWith(q) ? 3 : n.contains(q) ? 2 : 0;
            if (score == 0) { boolean all = true; for (String w : words) if (!n.contains(w)) { all = false; break; } if (all) score = 1; }
            if (score > 0) sc.add(new int[]{ score, k });
        }
        java.util.Collections.sort(sc, (a, b) -> b[0] != a[0] ? b[0] - a[0] : a[1] - b[1]);
        for (int x = 0; x < sc.size() && x < 7; x++) {
            int k = sc.get(x)[1]; sHits.add(k);
            TextView t = text(18, Typeface.DEFAULT, 0xE6FFFFFF); t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            String fl = fOf(k); t.setText((fl.isEmpty() ? "" : fl + "  ") + nOf(k) + "   · " + (k + 1));
            t.setPadding((int) dp(14), (int) dp(9), (int) dp(14), (int) dp(9));
            sRes.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        if (sHits.isEmpty()) { TextView t = text(16, Typeface.DEFAULT, 0x99FFFFFF); t.setText("ما لقيت قناة بهالاسم"); t.setPadding((int) dp(14), (int) dp(9), 0, (int) dp(9)); sRes.addView(t); }
        searchMark();
    }
    private void searchMark() {
        for (int x = 0; x < sRes.getChildCount() && x < sHits.size(); x++) {
            View v = sRes.getChildAt(x); GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(14));
            g.setColor(x == sSel ? 0x33FFFFFF : 0x00000000); v.setBackground(g);
        }
    }
    private void searchGo() { if (sSel < sHits.size()) { int k = sHits.get(sSel); searchShow(false); if (k != cur) { i = k; play(); } } }
    void searchShow(boolean on) {
        sOn = on; android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (on) {
            if (menuOn) menuShow(false); if (listOn) listShow(false); if (guideOn) guideShow(false);
            sIn.setText(""); sRes.removeAllViews(); sHits.clear(); sBox.setVisibility(View.VISIBLE); sIn.requestFocus();
            sIn.postDelayed(() -> { if (im != null) im.showSoftInput(sIn, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT); }, 150);
        } else { sBox.setVisibility(View.GONE); if (im != null) im.hideSoftInputFromWindow(sIn.getWindowToken(), 0); sIn.clearFocus(); }
    }
    void recall() {
        if (prevI < 0 || prevI >= urls.length || prevI == i) { flash("ما فيه قناة سابقة بعد"); return; }
        i = prevI; play();
    }
    /** 🔊 the next sound track (language / commentary), when the channel has more than one */
    private void nextAudio() {
        java.util.List<Tracks.Group> g = audioGroups();
        if (g.size() < 2) { flash("🔊 صوت واحد فقط في هذه القناة"); return; }
        int now = 0; for (int k = 0; k < g.size(); k++) if (g.get(k).isSelected()) now = k;
        audioPick = (now + 1) % g.size();
        Tracks.Group t = g.get(audioPick);
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setOverrideForType(new TrackSelectionOverride(t.getMediaTrackGroup(), 0)).build());
        String l = t.getTrackFormat(0).language, lb = t.getTrackFormat(0).label;
        flash("🔊 الصوت " + (audioPick + 1) + " من " + g.size() + (lb != null ? " · " + lb : l != null && !l.equals("und") ? " · " + l.toUpperCase(Locale.US) : ""));
    }
    /** ⏯ pause / go on; a live channel paused a while comes back at the live edge */
    private long pausedAt = 0;
    private void playPause(Boolean want) {
        if (siteNow != null && siteFrame) { h.removeCallbacks(siteHear); siteTap(); showBar(2500); return; }
        if (siteNow != null) { sitePaused = want != null ? !want : !sitePaused; ytJs("(function w(d){[].forEach.call(d.querySelectorAll('video.__dcv'),function(v){" + (sitePaused ? "v.pause()" : "v.play()") + "});[].forEach.call(d.querySelectorAll('iframe'),function(f){try{w(f.contentDocument)}catch(e){}})})(document)"); flash(sitePaused ? "⏸ متوقف · OK للمتابعة" : "▶ متابعة"); return; }
        if (ytNow != null) { ytPaused = want != null ? !want : !ytPaused; ytJs(ytPaused ? "P.pauseVideo()" : "P.playVideo()"); if (ytPaused) { setNote("⏸ متوقف مؤقتاً · ⏯ أو OK للمتابعة"); fill(); showBar(0); } else flash("▶ متابعة"); return; }
        boolean on = want != null ? want : !player.getPlayWhenReady();
        if (on) {
            boolean jumpLive = player.isCurrentMediaItemLive() && (!canWind() || System.currentTimeMillis() - pausedAt > 5 * 60000);
            if (jumpLive) player.seekToDefaultPosition();
            player.play(); flash(jumpLive ? "▶ رجوع للمباشر" : "▶ متابعة");
        } else { player.pause(); pausedAt = System.currentTimeMillis(); setNote("⏸ متوقف مؤقتاً · ⏯ أو OK للمتابعة"); fill(); showBar(0); }
    }

    private static String codec(Format f) {
        String m = f.sampleMimeType == null ? "" : f.sampleMimeType, c = f.codecs == null ? "" : f.codecs;
        if (m.contains("hevc") || c.startsWith("hvc1") || c.startsWith("hev1")) return "HEVC · H.265" + (c.matches("^(hvc1|hev1)\\.2\\..*") ? " Main10" : c.isEmpty() ? "" : " Main");
        if (m.contains("avc") || c.startsWith("avc")) {
            String p = c.length() >= 7 ? c.substring(5, 7).toUpperCase(Locale.US) : "";
            String prof = p.equals("42") ? "Baseline" : p.equals("4D") ? "Main" : p.equals("64") ? "High" : p.equals("6E") ? "High10" : "";
            return "AVC · H.264" + (prof.isEmpty() ? "" : " " + prof);
        }
        if (m.contains("av01") || c.startsWith("av01")) return "AV1";
        if (m.contains("vp9") || c.startsWith("vp09")) return "VP9";
        if (m.contains("mpeg2")) return "MPEG-2";
        return m.replace("video/", "").toUpperCase(Locale.US);
    }

    private static int bits(Format f) {
        String c = f.codecs == null ? "" : f.codecs;
        if (f.colorInfo != null && f.colorInfo.lumaBitdepth != Format.NO_VALUE) return f.colorInfo.lumaBitdepth;
        if (c.matches("^(hvc1|hev1)\\.2\\..*") || c.startsWith("avc1.6E") || c.startsWith("avc1.6e")) return 10;
        if (c.startsWith("vp09.02") || c.startsWith("av01.0.") && c.contains(".10.")) return 10;
        return 8;
    }

    private static String hdr(ColorInfo ci) {
        if (ci == null) return "SDR";
        if (ci.colorTransfer == C.COLOR_TRANSFER_ST2084) return "HDR10";
        if (ci.colorTransfer == C.COLOR_TRANSFER_HLG) return "HLG";
        return "SDR";
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            java.util.Calendar c = java.util.Calendar.getInstance();
            int hh = c.get(java.util.Calendar.HOUR) == 0 ? 12 : c.get(java.util.Calendar.HOUR);
            clock.setText(String.format(Locale.US, "%d:%02d", hh, c.get(java.util.Calendar.MINUTE)));
            if (bar.getAlpha() > 0) {
                // a bar that no timer will hide (a «reconnecting…» that ended, a pause that was resumed) never stays: with the picture playing, 2.5 s more
                if (bar.getAlpha() > 0.5f && hideAt == 0 && player != null && player.getPlayWhenReady() && player.getPlaybackState() == Player.STATE_READY && !offered && !listOn && !guideOn && !menuOn) showBar(2500);
                if (vod()) { progFill(); if (++tk % 5 == 0) fill(); } else fill();
            }
            h.postDelayed(this, vod() ? 1000 : 5000);
        }
    };

    void showBar(long ms) {
        bar.animate().cancel(); boolean was = bar.getAlpha() < 0.01f; bar.setAlpha(1f); bar.setTranslationY(0); if (nextBox != null) nextBox.setVisibility(View.GONE); if (sbox != null) sbox.setVisibility(View.GONE);
        if (was && barDirty) fill();
        h.removeCallbacks(hide); hideAt = ms > 0 ? System.currentTimeMillis() + ms : 0;
        if (ms > 0) h.postDelayed(hide, ms);
    }
    private final Runnable hide = () -> bar.animate().alpha(0f).translationY(dp(24)).setDuration(450).withEndAction(() -> { nextNowFirst(); scoresFill(); });

    private boolean retryNote;
    private void setNote(String s) { if (brw != null) brw.note(s); note.setText(s); note.setVisibility(s == null ? View.GONE : View.VISIBLE); }

    private final Runnable clearNote = () -> { if (!offered && errors == 0) setNote(null); };

    /** nothing on the screen for a while. On a busy line its first piece may still be coming: it is left to come while it does (up to 20 s), not cut and asked for again from its start (1 Jan: so a slow line never played anything) */
    private final Runnable stall = this::stalled; private long stallGot = -1, openAt, firstAt; private int loads;
    private void stalled() {
        long got = 0; try { got = player.getTotalBufferedDuration() + loads * 1000L; } catch (Throwable ignored) { } long w = System.currentTimeMillis() - openAt;
        if (!playedOnce && got > Math.max(0, stallGot) && w < 20000) { stallGot = got; net.postDelayed(stall, 3000); return; }
        if (!playedOnce) timed("nothing"); retry();
    }
    /** for his report: how long this one took, and where it stood. Neither its name nor its address */
    private void timed(String what) { try { long now = System.currentTimeMillis(); String u = String.valueOf(urls[i]); siteLog("قناة/حلقة " + what + " " + (now - openAt) + " ms · أول رد " + (firstAt > 0 ? (firstAt - openAt) + " ms" : "-") + " · قطع " + loads + " · محمّل " + player.getTotalBufferedDuration() + " ms · سرعة " + meter.getBitrateEstimate() / 1000 + " kbps" + (httpCode > 0 ? " · رمز " + httpCode : "") + " · " + (Iptv.seat(u) ? "اشتراك" : u.startsWith("https") ? "https" : "http") + (decoder.isEmpty() ? " · بدون فكّاك" : " · " + decoder) + (Update.siteBusy() ? " · المشغّل ينزل" : "")); } catch (Throwable ignored) { } }

    /** a drop or a stall: reconnect the same channel, a little later each time; after TRIES in a row, offer another player */
    private void retry() {
        net.removeCallbacksAndMessages(null);
        errors++;
        // 🛑 (29 Dec) a server that refuses or does not answer four times in a row is not asked again and again (that keeps the account shut): another server's source, the match's
        // next carrier, else a pause — then one try
        String hb = hostOf(urls[i]); long now = System.currentTimeMillis(); long[] f = HFAIL.get(hb); if (f == null || now - f[1] > 120_000) HFAIL.put(hb, f = new long[] { 0, 0 }); if (httpCode == 0 || httpCode == 401 || httpCode == 403 || httpCode == 429 || (httpCode > 440 && httpCode < 500) || httpCode >= 500) { f[0]++; f[1] = now; }   // (a channel that is only missing says nothing of its server)
        if (f[0] >= 4 && urls[i] != null && urls[i].startsWith("http")) {
            if (nextSource(hb)) return;
            if (nextCarrier("القناة ما اشتغلت — الناقل التالي")) return;
            if (++cools > 4) { offerOtherPlayer(); return; }
            retryNote = true; int w = Math.min(60, 15 * cools); setNote("⛔ سيرفر القائمة ما يستجيب" + (httpCode > 0 ? " (رمز " + httpCode + ")" : "") + " — أجرّب بعد " + w + " ثانية"); showBar(0);
            net.postDelayed(() -> { errors = 0; String key = first.containsKey(i) ? first.get(i) : urls[i]; String[] a = ALTS.get(key); if (a != null && (altAt.containsKey(i) ? altAt.get(i) : 0) < a.length) nextSource(); else open(); }, w * 1000L);
            final int at = i; final String u = urls[i]; new Thread(() -> { final String say = Iptv.account(u); if (!say.isEmpty()) runOnUiThread(() -> { if (!isFinishing() && i == at && u.equals(urls[i]) && errors > 0) { setNote("⛔ " + say + " · أجرّب بعد شوي"); showBar(0); } }); }, "acct").start(); return;
        }
        if (nextSource()) return;   // 🔁 one try on a source, then its other sources by name (asked 21 Dec: the wait was long)
        if (errors >= 3 && nextCarrier("القناة ما اشتغلت — الناقل التالي")) return;   // ⚽ a match: the next carrier by itself
        if (errors >= TRIES) { offerOtherPlayer(); return; }
        retryNote = true; setNote("إعادة الاتصال… (" + errors + " من " + TRIES + ")");
        showBar(0);
        net.postDelayed(() -> { open(); }, 1200L * errors);
    }

    void play() { rateBps = 0; segRate = false; try { play0(); } catch (Throwable t) { Crash.note(this, "player play: " + t); setNote("تعذّر تشغيل القناة · ↑↓ قناة ثانية"); } }
    private void play0() {
        holdOff(); stillOff(); tally(); since = System.currentTimeMillis(); sinceName = names != null && i < names.length && names[i] != null ? names[i] : "";
        errors = 0; offered = false; decoder = ""; audioPick = -1;
        if (cur >= 0 && cur != i) prevI = cur;
        cur = i;
        try { player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO).build()); } catch (Throwable ignored) { }
        net.removeCallbacksAndMessages(null);
        num.setText(String.valueOf(i + 1)); coverShow();
        String fl = fOf(i);
        name.setText((fl.isEmpty() ? "" : fl + "  ") + neat(names != null && i < names.length ? names[i] : ""));
        String g = groups != null && i < groups.length ? groups[i] : "";
        group.setText((g == null || g.isEmpty() ? "" : g + " · ") + (i + 1) + " من " + urls.length);
        ringBar();
        setNote(null);
        loadLogo(logos != null && i < logos.length ? logos[i] : null);
        fill();
        showBar(5500);
        // zapping: the bar changes at once, the stream opens only once the remote rests (400 ms)
        vodReport();   // an episode left for another: where it stopped
        player.stop(); seatFree();
        final int at = i;
        net.postDelayed(() -> { if (at != i) return; open(); }, 250);
    }

    private void loadLogo(String u) {
        logo.setImageDrawable(null);
        if (u == null || u.isEmpty()) { logo.setVisibility(View.GONE); return; }
        logo.setVisibility(View.VISIBLE);
        Bitmap c = LOGOS.get(u);
        if (c != null) { logo.setImageBitmap(c); return; }
        final int at = i;
        new Thread(() -> {
            try {
                java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                con.setConnectTimeout(6000); con.setReadTimeout(8000);
                Bitmap bm = small(con.getInputStream(), 256);
                if (bm != null) { LOGOS.put(u, bm); runOnUiThread(() -> { if (at == i) logo.setImageBitmap(bm); }); }
            } catch (Exception ignored) { }
        }, "logo").start();
    }

    private void offerOtherPlayer() {
        offered = true;
        setNote("القناة ما اشتغلت بعد " + TRIES + " محاولات · OK لفتحها في مشغّل آخر · ↑↓ قناة ثانية");
        showBar(0);
    }

    private void openOtherPlayer() {
        try {
            Intent v = new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(urls[i]), "video/*");
            startActivity(Intent.createChooser(v, "شغّل القناة في…"));
        } catch (Exception e) { setNote("ما فيه مشغّل ثاني على التلفزيون · ↑↓ قناة ثانية"); }
    }

    // the channel's number on the remote's digits, like a receiver (1.5 s after the last digit)
    // ---- 🔢 a channel's own 3-digit shortcut (☰ → «اختصار لهذه القناة»): typed anywhere, in the player or on the home page
    private int numFor = -1; private String numBuf = "";
    // the box: three big boxes in the middle of the screen; digits type straight in, ▲▼ change the digit under the cursor and
    // ◀ ▶ move it (for a remote with no digits), OK saves, back cancels
    private LinearLayout numBox; private TextView numDigits, numHint; private String numS = "";
    private void numOpen(int ch) {
        numFor = ch; String old = chNumOf(ch);
        numS = old; numBuf = "";
        if (numBox == null) {
            numBox = new LinearLayout(this); numBox.setOrientation(LinearLayout.VERTICAL); numBox.setGravity(Gravity.CENTER_HORIZONTAL);
            GradientDrawable b = new GradientDrawable(); b.setColor(0xF0101216); b.setCornerRadius(dp(28)); b.setStroke((int) dp(2), 0x40FFFFFF); numBox.setBackground(b);
            numBox.setPadding((int) dp(36), (int) dp(24), (int) dp(36), (int) dp(24));
            TextView t = text(22, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF); t.setText("🔢 اختصار لهذه القناة"); t.setGravity(Gravity.CENTER);
            numDigits = text(64, Typeface.create("sans-serif-medium", Typeface.BOLD), 0xFFFFFFFF); numDigits.setGravity(Gravity.CENTER); numDigits.setLetterSpacing(0.3f);
            numDigits.setTextDirection(View.TEXT_DIRECTION_LTR);
            numHint = text(17, Typeface.DEFAULT, 0xCCFFFFFF); numHint.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.topMargin = (int) dp(10);
            numBox.addView(t); numBox.addView(numDigits, lp); numBox.addView(numHint, lp);
            ((FrameLayout) bar.getParent()).addView(numBox, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        }
        numDraw(null); numBox.setVisibility(View.VISIBLE); numBox.bringToFront();
    }
    private void numDraw(String warn) {
        numDigits.setText(numS.isEmpty() ? "_" : numS + (numS.length() < 3 ? "_" : ""));
        numHint.setText(warn != null ? warn : label(numFor) + "\nرقم من خانة أو خانتين أو ثلاث (1 – 998) · ▲▼ يغيّر آخر رقم · ◀ يمسح · OK احفظ · رجوع إلغاء");
    }
    private void numClose() { numFor = -1; if (numBox != null) numBox.setVisibility(View.GONE); }
    private boolean numKey(int code) {
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) { numClose(); return true; }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) { if (numS.length() >= 3) numS = ""; numS += (char) ('0' + code - KeyEvent.KEYCODE_0); numBuf = ""; if (numS.length() < 3) { numDraw(null); return true; } return numSave(); }
        // no digits on the remote: ▲▼ change the last digit, ▶ adds one, ◀ takes the last one away
        if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) { if (numS.isEmpty()) numS = "1"; else { int d = numS.charAt(numS.length() - 1) - '0'; d = (d + (code == KeyEvent.KEYCODE_DPAD_UP ? 1 : 9)) % 10; numS = numS.substring(0, numS.length() - 1) + (char) ('0' + d); } numBuf = ""; numDraw(null); return true; }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DEL) { if (!numS.isEmpty()) numS = numS.substring(0, numS.length() - 1); numBuf = ""; numDraw(null); return true; }
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { if (numS.length() < 3) numS += "0"; numBuf = ""; numDraw(null); return true; }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) return numSave();
        return true;
    }
    private boolean numSave() {
        String c = numS;
        if (c.isEmpty()) { numDraw("⚠️ اكتب رقم من 1 إلى 998"); return true; }
        if (c.startsWith("0") || c.equals("999")) { numS = ""; numDraw("⚠️ " + c + " محجوز لاختصارات DriveCast — اختر من 1 إلى 998"); return true; }
        org.json.JSONObject o = chNumGet(this, c); String mine = chNumOf(numFor), msg;
        if (o != null && !urls[numFor].equals(o.optString("url"))) {   // 🔁 taken: the two channels swap (the other one gets this one's old number, if it had one)
            if (!mine.isEmpty()) { chNumSet(this, mine, o.optString("name"), o.optString("url")); msg = "🔁 تبدّلوا: " + c + " ← " + label(numFor) + " · " + mine + " ← " + o.optString("name"); }
            else { chNumDel(this, c); msg = "🔁 " + c + " صار لـ " + label(numFor) + " — «" + o.optString("name") + "» بدون رقم الحين"; }
        } else msg = "🔢 " + c + " ← " + label(numFor) + "  ·  اكتبه في أي مكان وتنفتح";
        chNumSet(this, c, nOf(numFor), urls[numFor]); flash(msg); numClose();
        return true;
    }
    static void chNumDel(android.content.Context c, String code) {
        try { org.json.JSONObject j = new org.json.JSONObject(Access.set(c).getString("chnum", "{}")); j.remove(code); Access.set(c).edit().putString("chnum", j.toString()).apply(); } catch (Exception ignored) { }
    }
    static void chNumSet(android.content.Context c, String code, String name, String url) {
        try {
            org.json.JSONObject j = new org.json.JSONObject(Access.set(c).getString("chnum", "{}"));
            java.util.Iterator<String> it = j.keys(); java.util.List<String> drop = new java.util.ArrayList<>();
            while (it.hasNext()) { String k = it.next(); if (url.equals(j.optJSONObject(k) == null ? "" : j.optJSONObject(k).optString("url"))) drop.add(k); }
            for (String k : drop) j.remove(k);   // one number per channel
            j.put(code, new org.json.JSONObject().put("name", name).put("url", url));
            Access.set(c).edit().putString("chnum", j.toString()).apply();
        } catch (Exception ignored) { }
    }
    static org.json.JSONObject chNumGet(android.content.Context c, String code) {
        try { return new org.json.JSONObject(Access.set(c).getString("chnum", "{}")).optJSONObject(code); } catch (Exception e) { return null; }
    }
    private String chNumOf(int k) {
        try { org.json.JSONObject j = new org.json.JSONObject(Access.set(this).getString("chnum", "{}")); java.util.Iterator<String> it = j.keys();
            while (it.hasNext()) { String c = it.next(); org.json.JSONObject x = j.optJSONObject(c); if (x != null && urls[k].equals(x.optString("url"))) return c; } } catch (Exception ignored) { }
        return "";
    }
    // ⬆️ 999 over a channel: the newest build fetched and installed by the TV's own debugging shell while this keeps playing;
    // only the install's last seconds restart the app (Android replaces it), and the home comes back by itself
    private void updQuiet() {
        Update.auto(getApplicationContext(), true);
        final long t0 = System.currentTimeMillis();
        h.post(new Runnable() { @Override public void run() {
            String st = Update.stage, nt = Update.note, msg;
            String[] v = nt.split("\\|");
            if ("check".equals(st)) msg = "⬆️ أدوّر على آخر نسخة…";
            else if ("latest".equals(st)) msg = "✅ عندك آخر نسخة" + (v.length == 2 ? " (رقم " + v[0] + ")" : "");
            else if ("found".equals(st)) msg = v.length == 2 ? "⬆️ عندك نسخة رقم " + v[0] + " — وفيه نسخة رقم " + v[1] + " · أبدأ التحديث" : "⬆️ فيه نسخة جديدة · أبدأ التحديث";
            else if ("down".equals(st)) msg = "⬇️ أنزّل النسخة " + (v.length == 2 ? v[1] + " " : "") + Update.pct + "٪";
            else if ("install".equals(st) || "restart".equals(st)) msg = "📦 أثبّت الحين — التطبيق بيسكّر ويرجع بالنسخة الجديدة";
            else if ("noadb".equals(st)) msg = "⚠️ التحديث بدون موافقة يحتاج «تصحيح الشبكة»: من الريموت ← المزيد ← ⚙️ التلفزيون ← 🔧";
            else if ("error".equals(st)) msg = "⚠️ ما تم التحديث: " + nt;
            else msg = null;
            if (msg != null) flash(msg);
            if (!"latest".equals(st) && !"error".equals(st) && !"noadb".equals(st) && !"restart".equals(st) && System.currentTimeMillis() - t0 < 10 * 60_000) h.postDelayed(this, 1500);
        } });
    }
    /** an array one longer: the first n kept (null → empty strings), `v` at n */
    private static String[] ext(String[] a, int n, String v) {
        String[] r = new String[n + 1]; for (int k = 0; k < n; k++) r[k] = a != null && k < a.length && a[k] != null ? a[k] : ""; r[n] = v == null ? "" : v; return r;
    }
    private final Runnable jump = () -> {
        String d = digits; digits = ""; if (dig != null) dig.setVisibility(View.GONE);
        org.json.JSONObject own = d.matches("[1-9]\\d{0,2}") ? chNumGet(this, d) : null;   // 🔢 a channel's own number: 1 to 3 digits
        if (own != null) {   // 🔢 a channel's own number: here if the list has it, else the home page plays it
            String u = own.optString("url");
            for (int k = 0; k < urls.length; k++) if (u.equals(urls[k])) { i = k; play(); return; }
            // not in this list: it joins the list and plays right here (before, the player closed, the home opened and the player came back)
            if (!u.isEmpty()) try {
                int n = urls.length; urls = java.util.Arrays.copyOf(urls, n + 1); urls[n] = u;
                names = ext(names, n, own.optString("name")); logos = ext(logos, n, own.optString("logo")); groups = ext(groups, n, "🔢");
                ccs = ext(ccs, n, ""); pls = ext(pls, n, ""); i = n; play(); return;
            } catch (Throwable t) { Crash.note(this, "chnum add: " + t); }
            HomeActivity hm = HomeActivity.alive; if (hm != null) { finish(); hm.run("window.chNumPlay && chNumPlay(" + own + ")"); } return;
        }
        if (d.equals("999")) { updQuiet(); return; }   // ⬆️ the update in the background; the channel keeps playing
        if (d.startsWith("0")) {   // 🔢 a shortcut (00 settings, 01 a tab, 061 beIN LIVE EVENT 1…): the home page's list
            HomeActivity hm = HomeActivity.alive; if (hm == null) return;
            if (!d.matches("06[1-9]")) finish();
            hm.run("window.shortcutGo && shortcutGo('" + d + "')"); return;
        }
        try { int n = Integer.parseInt(d); if (n >= 1 && n <= urls.length) { i = n - 1; play(); } } catch (Exception ignored) { }
    };

    // 👆 touch (a tablet through RustDesk, a touch screen): the same as the remote's keys — swipe ↑ next channel, ↓ the one before,
    // a tap opens the channel list (its rows are tapped to play), a swipe sideways in the list goes to its groups / playlists and
    // back, a long press is the channel's menu, a double tap pauses; a tap outside an open list closes it
    private android.view.GestureDetector touch;
    private void tapKey(int code) {
        try { long t = android.os.SystemClock.uptimeMillis(); key(code, new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0)); onKeyUp(code, new KeyEvent(t, t + 40, KeyEvent.ACTION_UP, code, 0)); }
        catch (Throwable x) { Crash.note(this, "player touch: " + x); }
    }
    private boolean inList(android.view.MotionEvent e) {
        if (!listOn || listPanel == null) return false;
        int[] o = new int[2]; listPanel.getLocationOnScreen(o);
        return e.getRawX() >= o[0] && e.getRawX() <= o[0] + listPanel.getWidth();
    }
    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (touch == null) {
            touch = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(android.view.MotionEvent ev) { return true; }
                @Override public boolean onSingleTapConfirmed(android.view.MotionEvent ev) {
                    if (inList(ev)) return false;
                    if (menuOn) { tapKey(KeyEvent.KEYCODE_BACK); return true; }
                    if (listOn) { listShow(false); return true; }
                    tapKey(KeyEvent.KEYCODE_DPAD_CENTER); return true;   // the list (as OK does)
                }
                @Override public boolean onDoubleTap(android.view.MotionEvent ev) { if (inList(ev) || listOn || menuOn) return false; tapKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); return true; }
                @Override public void onLongPress(android.view.MotionEvent ev) { if (inList(ev) || menuOn) return; if (listOn) listShow(false); menuShow(true); }
                @Override public boolean onFling(android.view.MotionEvent a, android.view.MotionEvent b, float vx, float vy) {
                    if (a == null || b == null) return false;
                    float dx = b.getX() - a.getX(), dy = b.getY() - a.getY();
                    if (Math.abs(dx) > Math.abs(dy) * 1.3 && Math.abs(dx) > 90) {   // sideways: in the list, up to the groups / playlists (towards its edge) and back in
                        if (listOn) { tapKey(dx > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT); return true; }
                        return false;
                    }
                    if (inList(a) || listOn || menuOn || guideOn) return false;
                    if (Math.abs(dy) > 90) { tapKey(dy < 0 ? KeyEvent.KEYCODE_CHANNEL_UP : KeyEvent.KEYCODE_CHANNEL_DOWN); return true; }
                    return false;
                }
            });
        }
        boolean used = touch.onTouchEvent(e);
        if (inList(e) || menuOn) return super.dispatchTouchEvent(e);   // the list and the menu scroll and take taps themselves
        return used || super.dispatchTouchEvent(e);
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) { PlayTest.halt(); try { boolean w = zzWarned; sleepArm(); if (w && code != KeyEvent.KEYCODE_BACK) { showBar(3000); return true; } return key(code, e); } catch (Throwable t) { Crash.note(this, "player key: " + t); return true; } }
    private boolean key(int code, KeyEvent e) {
        if (numFor >= 0) return numKey(code);   // 🔢 the shortcut box takes every key while it is open
        if (gbox != null && gbox.getVisibility() == View.VISIBLE && (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE)) { h.removeCallbacks(goalHide); goalHide.run(); return true; }
        if (code == KeyEvent.KEYCODE_SEARCH) { HomeActivity.voice(this, 78); return true; }   // 🎙️
        if (brw != null && brw.on() && brw.key(code, e)) return true;
        if (listOn && listKey(code, e)) return true;
        if (guideOn && guideKey(code, e)) return true;
        if (menuOn && menuKey(code, e)) return true;
        if ((code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) && brw != null && !brw.on() && !vod() && urls.length > 1 && !(android.os.Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode())) {   // a film or an episode: BACK leaves at once, as before
            if (e.getRepeatCount() == 0) { h.removeCallbacks(hide); hide.run(); brw.open(); } return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_CHANNEL_UP) { zap(1); return true; }
        if (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_CHANNEL_DOWN) { zap(-1); return true; }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            digits += (code - KeyEvent.KEYCODE_0);
            if (dig != null) { dig.setText(digits + "_"); dig.setVisibility(View.VISIBLE); dig.bringToFront(); }
            num.setText(digits + "_"); setNote("🔢 " + digits + "_"); showBar(2500); h.removeCallbacks(clearNote); h.postDelayed(clearNote, 2500);
            h.removeCallbacks(jump); h.postDelayed(jump, digits.length() >= 3 ? 600 : 1300); return true;
        }
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
        if (ok) {   // a short OK on release; held ≈ ½ s: the options
            if (e.getRepeatCount() == 0) { pOk = true; return true; }
            if ((e.getRepeatCount() == 5 || e.isLongPress()) && pOk) { pOk = false; menuShow(true); }   // remotes that send Android's long press rather than repeats too
            return true;
        }
        return keyRest(code, e, false);
    }
    /** ⏪ BACK from a channel: the guide, the groups, the side menu, then the home (Browse) */
    Browse brw;
    /** leaves for a page of the home */
    void leave(String js) { HomeActivity hm = HomeActivity.alive; if (hm != null && hm.web != null) hm.run(js); else OWED.add(js); finish(); }
    /** a short OK (on its release), or the keys after OK */
    private boolean keyRest(int code, KeyEvent e, boolean ok) {
        if (ok && System.currentTimeMillis() < offerUntil) {
            offerUntil = 0; setNote(null); h.removeCallbacks(goalHide); if (gbox != null) gbox.setVisibility(View.GONE);
            HomeActivity hm = HomeActivity.alive; if (hm != null) hm.run("window.playOffer && playOffer()");
            return true;
        }
        if (ok && offered) { openOtherPlayer(); return true; }
        if (ok && ytNow == null && ytIdOf(urls[i]) != null) { errors = 0; setNote(null); open(); return true; }   // a YouTube episode that did not play: once more
        if (ok && ytNow == null && siteNow == null && !player.getPlayWhenReady()) { playPause(true); return true; }
        if (ok && vod()) { playPause(null); return true; }   // an episode: OK pauses / plays (held: the options)
        boolean wind = canWind() || ytVod();
        // ◀ ▶ — a stream that can be wound: back / on 10 s (held: 30 s at a time). A plain live channel: ◀ the channel before
        // (like a receiver's «recall»), ▶ the picture's size
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            boolean right = code == KeyEvent.KEYCODE_DPAD_RIGHT;
            if (wind && vod()) { vodWind(right, e); return true; }
            if (wind && !inRing() && !player.isCurrentMediaItemLive()) { wind((right ? 1 : -1) * (e.getRepeatCount() > 2 ? 30000L : 10000L)); return true; }   // a live channel's ◀ ▶ are the recording's (short, on release) and recall / picture size (held)
            if (e.getRepeatCount() == 0) { lrCode = code; lrHeld = false; return true; }   // short: the guide, on release
            if (!(e.getRepeatCount() == 4 || e.isLongPress()) || lrCode != code || lrHeld) return true;
            lrHeld = true;
            if (!right) { recall(); return true; }
            fitMode = (fitMode + 1) % 3; fit();
            flash("حجم الصورة: " + FIT_NAMES[fitMode] + "  ▶ مطوّلاً"); return true;
        }
        // the remote's media keys
        switch (code) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_SPACE: playPause(null); return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY: playPause(true); return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE: playPause(false); return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: if (wind) wind(30000); else zap(1); return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND: if (wind) wind(-30000); else zap(-1); return true;
            case KeyEvent.KEYCODE_MEDIA_NEXT: zap(1); return true;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: zap(-1); return true;
            case KeyEvent.KEYCODE_LAST_CHANNEL: recall(); return true;
            case KeyEvent.KEYCODE_POUND: recall(); return true;   // # : the channel before
            case KeyEvent.KEYCODE_STAR: {   // * : the last goal's channel, for 3 minutes (the card itself goes after 20 s)
                if (System.currentTimeMillis() - goalAt > 180000) { flash("ما فيه هدف جديد"); return true; }
                goalAt = 0; HomeActivity hm = HomeActivity.alive; if (hm != null) hm.run("window.playOffer && playOffer()"); return true;
            }
            case KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK: case KeyEvent.KEYCODE_LANGUAGE_SWITCH: nextAudio(); return true;
            // the colour keys (the Hisense remote over CEC): red the matches on now, green the guide, yellow the channel before, blue search & play
            case KeyEvent.KEYCODE_PROG_RED: case KeyEvent.KEYCODE_PROG_GREEN: case KeyEvent.KEYCODE_PROG_YELLOW: case KeyEvent.KEYCODE_PROG_BLUE: colorKey(code); return true;
            case KeyEvent.KEYCODE_MEDIA_STOP: finish(); return true;
            case KeyEvent.KEYCODE_GUIDE: guideCh = cur >= 0 ? cur : i; guideAt = 0; guideShow(true); return true;
            case KeyEvent.KEYCODE_MENU: fill(); showBar(12000); tickerShow(); return true;
            default: break;
        }
        if (ok && urls.length > 1) { h.removeCallbacks(hide); hide.run(); listShow(true); return true; }   // OK: the list alone
        if (ok || code == KeyEvent.KEYCODE_INFO) { fill(); showBar(6000); return true; }
        return super.onKeyDown(code, e);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 78 && res == RESULT_OK) { HomeActivity.voiceResult(data); h.postDelayed(this::finish, 1500); }   // the answer is the home page's (its code waits while the player is in front)
    }

    // ---- ⚡ zapping like a receiver, the light way: 3 s after a channel starts playing, the channels ▲ ▼ and ◀ (the one
    // before) go to are «warmed» — their address resolved, the connection opened and their list read (a few KB, no picture
    // decoded), so the next zap skips the slow part. Never a channel on the same server as an Xtream-style account (one
    // connection: asking for another channel there would cut this one).
    private static final java.util.Map<String, Long> WARM = new java.util.HashMap<>();
    private final Runnable warmNext = () -> {
        if (player == null || urls.length < 2) return;
        java.util.LinkedHashSet<Integer> ks = new java.util.LinkedHashSet<>();
        ks.add(nextOf(1)); ks.add(nextOf(-1)); if (prevI >= 0 && prevI < urls.length) ks.add(prevI);
        ks.remove(i);
        String host = hostOf(urls[i]); boolean xt = Iptv.seat(urls[i]);
        for (int k : ks) {
            final String u = urls[k];
            if (u == null || !u.startsWith("http")) continue;
            if (Iptv.seat(u) || (xt && hostOf(u).equals(host))) continue;   // 🪑 an account's channel is never asked ahead, whatever its server
            Long at = WARM.get(u); if (at != null && System.currentTimeMillis() - at < 60_000) continue;
            WARM.put(u, System.currentTimeMillis());
            new Thread(() -> warm(u), "warm").start();
        }
    };
    private static String hostOf(String u) { try { return new java.net.URL(u).getHost(); } catch (Exception e) { return ""; } }
    private static void warm(String u) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
            c.setConnectTimeout(5000); c.setReadTimeout(5000); c.setInstanceFollowRedirects(true);
            Iptv.apply(c, u);
            String ct = String.valueOf(c.getContentType()).toLowerCase(Locale.ROOT);
            if (!(ct.contains("mpegurl") || u.contains(".m3u8"))) { c.disconnect(); return; }   // only a list (never a stream's bytes)
            byte[] b = new byte[65536]; int n = 0, r;
            try (java.io.InputStream in = c.getInputStream()) { while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r; }
            // a master list: its first variant's list too (that server is warmed as well)
            String body = new String(b, 0, n, "UTF-8");
            if (body.contains("#EXT-X-STREAM-INF")) {
                for (String line : body.split("\\r?\\n")) { line = line.trim(); if (!line.isEmpty() && !line.startsWith("#")) {
                    String v = new java.net.URL(c.getURL(), line).toString();
                    java.net.HttpURLConnection c2 = (java.net.HttpURLConnection) new java.net.URL(v).openConnection();
                    c2.setConnectTimeout(5000); c2.setReadTimeout(5000); Iptv.apply(c2, v);
                    try (java.io.InputStream in = c2.getInputStream()) { in.read(new byte[16384]); }
                    break; } }
            }
        } catch (Throwable ignored) { }
    }

    @Override
    protected void onStop() {
        super.onStop();
        HomeActivity.playing(false);
        vodReport();
        tally();
        if (live == this) live = null;
        net.removeCallbacksAndMessages(null); h.removeCallbacksAndMessages(null); zz.removeCallbacksAndMessages(null); cd.removeCallbacksAndMessages(null); sk.removeCallbacksAndMessages(null);
        Scan.paused = false;
        try { if (yt != null) { yt.loadUrl("about:blank"); yt.destroy(); yt = null; } } catch (Throwable ignored) { }
        try { if (player != null) { player.release(); if (live == null) seatFree(); } } catch (Throwable ignored) { }
        player = null;
        finish();
    }
}
