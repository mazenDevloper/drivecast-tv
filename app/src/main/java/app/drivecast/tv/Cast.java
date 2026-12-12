package app.drivecast.tv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/**
 * 📡 the TV's screen for the phone or a browser (instead of RustDesk / Madar, whose control the box's system switches off):
 * Android's own screen capture into a small picture (960 wide), handed out as JPEG by the message server (/screen.jpg).
 * The capture is asked once from the home screen; with the PROJECT_MEDIA app-op allowed over adb, Android grants it with no
 * dialog. It runs only while someone watches: 3 min with no picture asked → it stops, and the next viewer starts it again.
 * The control (taps, swipes, keys) goes through DriveCast's own mouse service — the one accessibility service this box keeps.
 */
public class Cast extends Service {
    static volatile Cast on;
    static volatile Intent grant;          // the capture permission (Android hands it to the home screen once)
    static volatile long askedAt;          // the last picture asked (the capture stops when no one asks)
    private MediaProjection mp; private VirtualDisplay vd; private ImageReader ir;
    private HandlerThread ht; private Handler h;
    private int w, hh; private volatile byte[] jpeg; private volatile long jpegAt;

    /** a picture of the screen now (JPEG), or null while the capture starts */
    static byte[] frame(Context c) {
        askedAt = System.currentTimeMillis();
        Cast s = on;
        if (s == null) { start(c); return null; }
        return s.grab();
    }

    static void start(Context c) {
        if (on != null) return;
        if (grant == null) {   // no permission yet: the home screen asks Android (no dialog once the app-op is allowed)
            HomeActivity a = HomeActivity.alive;
            if (a != null) a.runOnUiThread(a::askCapture);
            return;
        }
        Intent i = new Intent(c, Cast.class);
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); } catch (Exception e) { Crash.note(c, "cast start: " + e); }
    }

    @Override public void onCreate() {
        super.onCreate();
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("cast", "بث الشاشة", NotificationManager.IMPORTANCE_LOW));
            Notification n = (Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "cast") : new Notification.Builder(this))
                .setContentTitle("DriveCast · بث الشاشة").setSmallIcon(android.R.drawable.ic_menu_view).build();
            if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(7, n);
        } catch (Exception e) { Crash.note(this, "cast fg: " + e); stopSelf(); return; }
        Intent g = grant;
        if (g == null) { stopSelf(); return; }
        try {
            MediaProjectionManager pm = getSystemService(MediaProjectionManager.class);
            mp = pm.getMediaProjection(android.app.Activity.RESULT_OK, (Intent) g.clone());
        } catch (Exception e) { Crash.note(this, "cast projection: " + e); grant = null; stopSelf(); return; }
        if (mp == null) { grant = null; stopSelf(); return; }
        DisplayMetrics m = getResources().getDisplayMetrics();
        android.view.WindowManager wm = getSystemService(android.view.WindowManager.class);
        DisplayMetrics real = new DisplayMetrics(); wm.getDefaultDisplay().getRealMetrics(real);
        w = 960; hh = Math.round(960f * real.heightPixels / Math.max(1, real.widthPixels)); if (hh % 2 == 1) hh++;
        ht = new HandlerThread("cast"); ht.start(); h = new Handler(ht.getLooper());
        ir = ImageReader.newInstance(w, hh, PixelFormat.RGBA_8888, 2);
        try {
            mp.registerCallback(new MediaProjection.Callback() { @Override public void onStop() { stopSelf(); } }, h);
            vd = mp.createVirtualDisplay("drivecast-cast", w, hh, m.densityDpi / 2, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir.getSurface(), null, h);
        } catch (Exception e) { Crash.note(this, "cast display: " + e); stopSelf(); return; }
        on = this;
        h.postDelayed(idle, 15000);
    }

    /**
     * 🔊 the TV's sound (what its apps play, Android 10+), raw 16-bit stereo 48 kHz, for another TV showing this one (InputActivity):
     * that TV plays it at its own volume, and this one keeps playing at its own
     */
    static void audio(Context c, java.io.OutputStream out) throws Exception {
        askedAt = System.currentTimeMillis();
        if (on == null) start(c);
        for (int k = 0; k < 60 && (on == null || on.mp == null); k++) Thread.sleep(100);
        Cast s = on;
        if (s == null || s.mp == null || Build.VERSION.SDK_INT < 29) { out.write("HTTP/1.1 503 Wait\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII)); return; }
        android.media.AudioPlaybackCaptureConfiguration cfg = new android.media.AudioPlaybackCaptureConfiguration.Builder(s.mp)
            .addMatchingUsage(android.media.AudioAttributes.USAGE_MEDIA).addMatchingUsage(android.media.AudioAttributes.USAGE_GAME).addMatchingUsage(android.media.AudioAttributes.USAGE_UNKNOWN).build();
        int ch = android.media.AudioFormat.CHANNEL_IN_STEREO, enc = android.media.AudioFormat.ENCODING_PCM_16BIT;
        android.media.AudioRecord r = new android.media.AudioRecord.Builder()
            .setAudioFormat(new android.media.AudioFormat.Builder().setEncoding(enc).setSampleRate(48000).setChannelMask(ch).build())
            .setBufferSizeInBytes(Math.max(android.media.AudioRecord.getMinBufferSize(48000, ch, enc), 19200) * 2).setAudioPlaybackCaptureConfig(cfg).build();
        try {
            out.write("HTTP/1.1 200 OK\r\nContent-Type: audio/L16;rate=48000;channels=2\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            r.startRecording();
            byte[] b = new byte[3840];   // 20 ms
            while (on == s) { int n = r.read(b, 0, b.length); if (n < 0) break; if (n > 0) { out.write(b, 0, n); out.flush(); askedAt = System.currentTimeMillis(); } }
        } finally { try { r.stop(); } catch (Exception ignored) { } r.release(); }
    }

    // no picture asked for 3 minutes: stop (no work at all while no one watches)
    private final Runnable idle = new Runnable() { @Override public void run() {
        if (System.currentTimeMillis() - askedAt > 180000) { stopSelf(); return; }
        h.postDelayed(this, 15000);
    } };

    /** the latest frame as JPEG (re-encoded at most ~10 times a second, whatever the number of viewers) */
    private byte[] grab() {
        long now = System.currentTimeMillis();
        if (jpeg != null && now - jpegAt < 90) return jpeg;
        Image img = null;
        try {
            img = ir.acquireLatestImage();
            if (img == null) return jpeg;
            Image.Plane p = img.getPlanes()[0]; ByteBuffer buf = p.getBuffer();
            int stride = p.getRowStride() / p.getPixelStride();
            Bitmap bm = Bitmap.createBitmap(stride, hh, Bitmap.Config.ARGB_8888); bm.copyPixelsFromBuffer(buf);
            Bitmap crop = stride == w ? bm : Bitmap.createBitmap(bm, 0, 0, w, hh);
            ByteArrayOutputStream o = new ByteArrayOutputStream(80_000);
            crop.compress(Bitmap.CompressFormat.JPEG, 62, o);
            if (crop != bm) crop.recycle(); bm.recycle();
            jpeg = o.toByteArray(); jpegAt = now;
        } catch (Exception e) { /* a frame lost: the next one comes */ }
        finally { if (img != null) img.close(); }
        return jpeg;
    }

    // ───────────── 🎞️ the video mode (like scrcpy): the same capture through an H.264 encoder, streamed to the phone ─────────────
    // Each frame goes out as [4 bytes length][4 bytes time in ms][1 byte flags: 1 = codec config (SPS/PPS), 2 = key frame][H.264
    // Annex-B]. The phone wraps it into fragmented MP4 for the browser's own player (MSE). Only while someone watches: the
    // last viewer gone → the capture goes back to the small pictures (then stops after 3 min, as before).
    static final java.util.List<java.io.OutputStream> VIEW = new java.util.concurrent.CopyOnWriteArrayList<>();
    static volatile boolean hwBad;                 // the box's hardware encoder refused once → the software one from then on
    private android.media.MediaCodec enc; private android.view.Surface encIn; private Thread encT;
    private volatile byte[] cfg; private volatile int ew, eh;
    private final Object vLock = new Object();

    /** the viewer's connection: starts the capture and the encoder, writes the head (with the size), then the video while it watches */
    static void stream(Context c, java.io.OutputStream out) throws Exception {
        long t0 = System.currentTimeMillis(); Cast s = on;
        while (s == null && System.currentTimeMillis() - t0 < 10000) { askedAt = System.currentTimeMillis(); start(c); Thread.sleep(300); s = on; }
        if (s == null || !s.videoOn()) {
            out.write("HTTP/1.1 503 Busy\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII)); out.flush(); return;
        }
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nCache-Control: no-store\r\nX-Size: " + s.ew + "x" + s.eh + "\r\nConnection: close\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        out.flush();
        VIEW.add(out);
        try {
            byte[] cf = s.cfg; if (cf != null) send(out, cf, 0, 1);
            s.keyFrame();
            while (VIEW.contains(out)) { askedAt = System.currentTimeMillis(); Thread.sleep(500); }
        } finally {
            VIEW.remove(out);
            final Cast cs = s;
            if (VIEW.isEmpty() && cs.h != null) cs.h.postDelayed(() -> { if (VIEW.isEmpty()) cs.videoOff(); }, 3000);
        }
    }
    private static void send(java.io.OutputStream o, byte[] b, long ms, int flags) throws java.io.IOException {
        byte[] hd = { (byte) (b.length >>> 24), (byte) (b.length >>> 16), (byte) (b.length >>> 8), (byte) b.length,
                (byte) (ms >>> 24), (byte) (ms >>> 16), (byte) (ms >>> 8), (byte) ms, (byte) flags };
        synchronized (o) { o.write(hd); o.write(b); o.flush(); }
    }
    private void keyFrame() { try { android.os.Bundle p = new android.os.Bundle(); p.putInt(android.media.MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0); android.media.MediaCodec e = enc; if (e != null) e.setParameters(p); } catch (Exception ignored) { } }

    /** the encoder on (once for all viewers): hardware first (1280 wide), the software one (960 wide) if it refuses */
    private boolean videoOn() {
        synchronized (vLock) {
            if (enc != null) return true;
            DisplayMetrics real = new DisplayMetrics(); getSystemService(android.view.WindowManager.class).getDefaultDisplay().getRealMetrics(real);
            for (int pass = hwBad ? 1 : 0; pass < 2 && enc == null; pass++) {
                int W = pass == 0 ? 1280 : 960, H = Math.round(W * (float) real.heightPixels / Math.max(1, real.widthPixels) / 16f) * 16;
                android.media.MediaCodec e = null;
                try {
                    e = pass == 0 ? android.media.MediaCodec.createEncoderByType("video/avc") : soft();
                    android.media.MediaFormat f = android.media.MediaFormat.createVideoFormat("video/avc", W, H);
                    f.setInteger(android.media.MediaFormat.KEY_COLOR_FORMAT, android.media.MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
                    f.setInteger(android.media.MediaFormat.KEY_BIT_RATE, pass == 0 ? 4_000_000 : 2_500_000);
                    f.setInteger(android.media.MediaFormat.KEY_FRAME_RATE, 30);
                    f.setInteger(android.media.MediaFormat.KEY_I_FRAME_INTERVAL, 3);
                    f.setLong(android.media.MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000);   // a still screen still sends a frame
                    if (Build.VERSION.SDK_INT >= 29) f.setFloat(android.media.MediaFormat.KEY_MAX_FPS_TO_ENCODER, 30f);
                    f.setInteger(android.media.MediaFormat.KEY_PRIORITY, 0);   // real time
                    e.configure(f, null, null, android.media.MediaCodec.CONFIGURE_FLAG_ENCODE);
                    encIn = e.createInputSurface(); e.start();
                    enc = e; ew = W; eh = H;
                } catch (Throwable t) {
                    if (pass == 0) hwBad = true;
                    Crash.note(this, "cast encoder " + (pass == 0 ? "hw" : "sw") + ": " + t);
                    try { if (e != null) e.release(); } catch (Throwable ignored) { }
                    try { if (encIn != null) encIn.release(); } catch (Throwable ignored) { } encIn = null;
                }
            }
            if (enc == null) return false;
            try { vd.resize(ew, eh, getResources().getDisplayMetrics().densityDpi / 2); vd.setSurface(encIn); }
            catch (Exception x) { Crash.note(this, "cast video surface: " + x); videoOff(); return false; }
            final android.media.MediaCodec e = enc;
            encT = new Thread(() -> drain(e), "cast-enc"); encT.start();
            for (int i = 0; i < 30 && cfg == null; i++) try { Thread.sleep(100); } catch (InterruptedException ignored) { }
            return true;
        }
    }
    private static android.media.MediaCodec soft() throws java.io.IOException {
        for (String n : new String[]{"c2.android.avc.encoder", "OMX.google.h264.encoder"}) try { return android.media.MediaCodec.createByCodecName(n); } catch (Exception ignored) { }
        throw new java.io.IOException("no software H.264 encoder");
    }
    /** the encoder's output to every viewer; a viewer that can't take it is dropped (its connection closes) */
    private void drain(android.media.MediaCodec e) {
        android.media.MediaCodec.BufferInfo bi = new android.media.MediaCodec.BufferInfo(); long t0 = -1;
        while (enc == e) {
            int ix; try { ix = e.dequeueOutputBuffer(bi, 100_000); } catch (Exception x) { break; }
            if (ix < 0) continue;
            try {
                ByteBuffer ob = e.getOutputBuffer(ix);
                if (ob != null && bi.size > 0) {
                    byte[] b = new byte[bi.size]; ob.position(bi.offset); ob.get(b);
                    boolean conf = (bi.flags & android.media.MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0, key = (bi.flags & android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
                    if (conf) cfg = b;
                    if (t0 < 0 && !conf) t0 = bi.presentationTimeUs;
                    long ms = conf || t0 < 0 ? 0 : (bi.presentationTimeUs - t0) / 1000;
                    for (java.io.OutputStream o : VIEW) try { send(o, b, ms, conf ? 1 : key ? 2 : 0); } catch (Exception x) { VIEW.remove(o); }
                }
            } catch (Exception ignored) { }
            finally { try { e.releaseOutputBuffer(ix, false); } catch (Exception ignored) { } }
        }
    }
    /** back to the small pictures (the JPEG viewer and the 3-minute idle stop keep working as before) */
    private void videoOff() {
        synchronized (vLock) {
            android.media.MediaCodec e = enc; if (e == null) return; enc = null; cfg = null;
            try { if (vd != null) { vd.setSurface(ir.getSurface()); vd.resize(w, hh, getResources().getDisplayMetrics().densityDpi / 2); } } catch (Exception ignored) { }
            try { if (encT != null) encT.join(500); } catch (InterruptedException ignored) { }
            try { e.stop(); } catch (Exception ignored) { } try { e.release(); } catch (Exception ignored) { }
            try { if (encIn != null) encIn.release(); } catch (Exception ignored) { } encIn = null;
        }
    }

    @Override public int onStartCommand(Intent i, int f, int id) { return START_NOT_STICKY; }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() {
        on = null; grant = null;   // a capture permission serves one capture: the next viewer asks again (no dialog)
        videoOff(); VIEW.clear();
        try { if (vd != null) vd.release(); } catch (Exception ignored) { }
        try { if (ir != null) ir.close(); } catch (Exception ignored) { }
        try { if (mp != null) mp.stop(); } catch (Exception ignored) { }
        if (ht != null) ht.quitSafely();
        super.onDestroy();
    }
}
