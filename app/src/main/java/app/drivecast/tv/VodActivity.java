package app.drivecast.tv;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 🎞️ the media player for episodes and films (not the channels' player): its own progress bar, ◀ ▶ wind 10 s, OK pause / play,
 * ▲ ▼ the episode before / after, BACK leaves. Starts where the episode stopped and tells the page where it stops (vodPos), so
 * «كمّل المشاهدة» and the next episode keep working. Media3's own controls: light and made for the remote.
 */
public class VodActivity extends Activity {
    private ExoPlayer player; private PlayerView view; private TextView title;
    private final List<String> urls = new ArrayList<>(), names = new ArrayList<>(); private final List<List<String>> alts = new ArrayList<>(); private String altOn;
    private final Handler h = new Handler(Looper.getMainLooper()); private int again;

    static Intent of(Context c, String json, int index) {
        return new Intent(c, VodActivity.class).putExtra("items", json).putExtra("index", index).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); PlayerActivity.give();   // 🪑 the channel on screen (or in the corner) lets its connection go before the film asks for one
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        FrameLayout root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
        view = new PlayerView(this);
        view.setControllerShowTimeoutMs(3500); view.setShowNextButton(true); view.setShowPreviousButton(true);
        view.setShowRewindButton(true); view.setShowFastForwardButton(true); view.setKeepScreenOn(true);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        title = new TextView(this); title.setTextColor(Color.WHITE); title.setTextSize(22); title.setShadowLayer(8, 0, 2, 0xE0000000);
        title.setPadding(48, 32, 48, 0); title.setGravity(Gravity.RIGHT);
        root.addView(title, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        setContentView(root);

        int index = getIntent().getIntExtra("index", 0); long start = 0;
        List<MediaItem> items = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(getIntent().getStringExtra("items"));
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.getJSONObject(k); if (Iptv.barred(o.optString("url"))) { finish(); return; }   // 🪑 (the tests' emulator)
                urls.add(o.optString("url")); names.add(o.optString("name")); JSONArray al = o.optJSONArray("alts"); List<String> l = new ArrayList<>(); for (int q = 0; al != null && q < al.length() && q < 2; q++) if (al.optString(q).startsWith("http")) l.add(al.optString(q)); alts.add(l);
                if (k == index) start = o.optLong("st", 0);
                items.add(new MediaItem.Builder().setUri(o.optString("url"))
                    .setMediaMetadata(new MediaMetadata.Builder().setTitle(o.optString("name")).build()).build());
            }
        } catch (Exception e) { finish(); return; }
        if (items.isEmpty()) { finish(); return; }

        final boolean mine = !urls.isEmpty() && Iptv.seat(urls.get(0)); final String was = "Mozilla/5.0 (Linux; Android 12) DriveCastTV";   // 🪪 the lists' own episodes are asked under the name their channels are (a server may turn an unknown one away with 404); refused, once under the other
        Net.Http http = new Net.Http(mine ? Iptv.uaFor(urls.get(0)) : was, 15000, 20000);   // 🌐 Cronet when ready (see Net)
        player = new ExoPlayer.Builder(this).setMediaSourceFactory(new DefaultMediaSourceFactory(new androidx.media3.datasource.DefaultDataSource.Factory(this, http)))   // http, and the TV's own recordings (file://)
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build();
        view.setPlayer(player);
        player.setMediaItems(items, Math.max(0, Math.min(index, items.size() - 1)), start > 0 ? start : C.TIME_UNSET);
        player.addListener(new Player.Listener() {
            @Override public void onMediaItemTransition(MediaItem m, int why) { if (why != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) { again = 0; altOn = null; } report(); showTitle(); nowSrc(); }
            @Override public void onPlayerError(PlaybackException e) {
                int code = 0; for (Throwable q = e; q != null; q = q.getCause()) if (q instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) { code = ((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) q).responseCode; break; }
                boolean net = e.errorCode >= PlaybackException.ERROR_CODE_IO_UNSPECIFIED && e.errorCode < PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED;
                h.removeCallbacks(hideTitle); title.setVisibility(View.VISIBLE);
                final int k = player == null ? -1 : player.getCurrentMediaItemIndex(); if (k < 0 || k >= urls.size()) return; final long at = Math.max(0, player.getCurrentPosition());
                if (net && ++again == 1) { title.setText("⏳ أعيد المحاولة…"); if (mine && code >= 400) http.setUserAgent(was); h.postDelayed(() -> { if (player != null) { player.prepare(); player.play(); } }, 2500); return; }   // the server has not let the channel before go yet (some say so with 404)
                if (net && !alts.get(k).isEmpty()) {   // 🔁 the server gave its episodes new numbers: the address it gives now, then the same episode in another of your lists (one after the other, never two together)
                    altOn = alts.get(k).remove(0); title.setText("⏳ أجيب الرابط الجديد للحلقة…"); player.replaceMediaItem(k, new MediaItem.Builder().setUri(altOn).setMediaMetadata(new MediaMetadata.Builder().setTitle(names.get(k)).build()).build());
                    h.postDelayed(() -> { if (player != null) { player.seekTo(k, at); player.prepare(); player.play(); } }, PlayerActivity.SEAT_REST); return; }
                final String w = "⚠️ ما اشتغلت هالحلقة (" + (code > 0 ? "رمز " + code : net ? "السيرفر ما رد" : "صيغة " + e.errorCode) + ")"; title.setText(w + " — جرّب التالية (▼)"); altOn = null;
                if (net && Iptv.seat(urls.get(k))) new Thread(() -> { String say = Iptv.account(urls.get(k)).replace("العطل من هالقناة", "الحلقة نفسها مو موجودة في السيرفر"); runOnUiThread(() -> { if (player != null && !say.isEmpty() && String.valueOf(title.getText()).startsWith(w)) title.setText(w + "\n" + say); }); }, "vod-why").start();
            }
            @Override public void onIsPlayingChanged(boolean on) { if (on) { again = 0; if (altOn != null) { int k = player.getCurrentMediaItemIndex(); String js = "window.vodAlt&&vodAlt(" + JSONObject.quote(urls.get(k)) + "," + JSONObject.quote(altOn) + ")"; altOn = null; HomeActivity a = HomeActivity.alive; if (a != null) a.runOnUiThread(() -> a.run(js)); } if (String.valueOf(title.getText()).startsWith("⏳")) showTitle(); } }
        });
        long rest = PlayerActivity.rest(); if (rest > 0) h.postDelayed(() -> { if (player != null) { player.prepare(); player.play(); } }, rest); else { player.prepare(); player.play(); }   // 🪑 the channel before is let go first
        showTitle();
        h.postDelayed(tick, 15000);
    }

    private final Runnable hideTitle = () -> title.setVisibility(View.GONE);
    private void showTitle() {
        if (player == null) return; int k = player.getCurrentMediaItemIndex();
        title.setText(k >= 0 && k < names.size() ? names.get(k) : ""); title.setVisibility(View.VISIBLE);
        h.removeCallbacks(hideTitle); h.postDelayed(hideTitle, 4000);
    }

    // where it is, every 15 s and on leaving: the page keeps it per series (vodPos)
    private final Runnable tick = new Runnable() { @Override public void run() { report(); h.postDelayed(this, 15000); } };
    private void report() {
        if (player == null) return; int k = player.getCurrentMediaItemIndex(); long dur = player.getDuration();
        if (k < 0 || k >= urls.size() || dur <= 0 || dur == C.TIME_UNSET) return;
        String js = "window.vodPos && vodPos(" + JSONObject.quote(urls.get(k)) + "," + player.getCurrentPosition() + "," + dur + ")";
        HomeActivity a = HomeActivity.alive; if (a != null) a.runOnUiThread(() -> a.run(js));
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (player != null && e.getAction() == KeyEvent.ACTION_DOWN && !view.isControllerFullyVisible()) {
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_LEFT: player.seekBack(); view.showController(); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: player.seekForward(); view.showController(); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                    if (player.isPlaying()) player.pause(); else player.play(); view.showController(); return true;
                case KeyEvent.KEYCODE_DPAD_UP: if (player.hasPreviousMediaItem()) { player.seekToPreviousMediaItem(); } return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (player.hasNextMediaItem()) { player.seekToNextMediaItem(); } return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    /** ⏺ what plays here now (the recorder never takes this subscription's one connection) */
    static volatile String playing; static volatile VodActivity live;
    static JSONObject probe() {
        final VodActivity p = live; if (p == null) return null; final JSONObject o = new JSONObject(); final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        p.runOnUiThread(() -> { try { int k = p.player.getCurrentMediaItemIndex(); o.put("vod", 1).put("name", p.names.get(k)).put("k", k).put("of", p.urls.size()).put("title", String.valueOf(p.title.getText())).put("seat", Iptv.seat(p.urls.get(k)) ? 1 : 0); androidx.media3.exoplayer.DecoderCounters d = p.player.getVideoDecoderCounters(); o.put("frames", d == null ? 0 : d.renderedOutputBufferCount).put("state", p.player.getPlaybackState()).put("playing", p.player.isPlaying() ? 1 : 0).put("pos", p.player.getCurrentPosition()).put("dur", p.player.getDuration()).put("w", p.player.getVideoSize().width).put("h", p.player.getVideoSize().height); if (p.player.getPlayerError() != null) o.put("err", p.player.getPlayerError().getErrorCodeName()); } catch (Throwable ignored) { } l.countDown(); });
        try { l.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { } return o;
    }
    private void nowSrc() { try { int k = player == null ? -1 : player.getCurrentMediaItemIndex(); playing = k >= 0 && k < urls.size() ? urls.get(k) : null; } catch (Throwable t) { playing = null; } }
    @Override protected void onPause() { super.onPause(); report(); if (player != null) player.pause(); playing = null; HomeActivity.playing(false); }
    @Override protected void onResume() { super.onResume(); live = this; if (player != null) player.play(); nowSrc(); HomeActivity.playing(true); }
    @Override protected void onDestroy() { if (live == this) live = null; h.removeCallbacksAndMessages(null); report(); if (player != null) { player.release(); player = null; } super.onDestroy(); }
}
