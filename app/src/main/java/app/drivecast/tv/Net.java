package app.drivecast.tv;

import android.content.Context;

import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.cronet.CronetDataSource;
import androidx.media3.datasource.cronet.CronetUtil;

import org.chromium.net.CronetEngine;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 🌐 The players' network: Chrome's own stack (Cronet — HTTP/2, QUIC, connection reuse, better on a weak line) taken from
 * Google Play services (nothing added to the APK), else Android's plain HTTP as before. Built once, in the background, at the
 * home screen's start (so a channel never waits for it). A channel that fails on Cronet → plain HTTP for the rest of the
 * session (the switch is read at each request, so the next try already uses it). Setting «cronet» = off: plain HTTP always.
 */
final class Net {
    private Net() { }
    static volatile CronetEngine eng;
    static volatile boolean off;            // this session: Cronet failed a channel → plain HTTP
    private static volatile boolean warming;
    private static final ExecutorService EX = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "cronet"); t.setDaemon(true); return t; });

    static void warm(Context c) {
        if (eng != null || warming || off) return; warming = true;
        final Context a = c.getApplicationContext();
        new Thread(() -> {
            try { if (!"off".equals(Access.set(a).getString("cronet", "on"))) eng = CronetUtil.buildCronetEngine(a, Iptv.ua(), true); }
            catch (Throwable t) { eng = null; }
            finally { warming = false; }
        }, "cronet-warm").start();
    }

    static boolean on() { return eng != null && !off; }

    /** a channel failed on the network while Cronet carried it: plain HTTP from now on (this session) */
    static boolean fallBack() { if (!on()) return false; off = true; return true; }

    /** the players' HTTP: Cronet when ready, plain HTTP otherwise — chosen per request, the same headers on both */
    static final class Http implements DataSource.Factory {
        final DefaultHttpDataSource.Factory plain;
        private CronetDataSource.Factory cro; private CronetEngine croOf;
        private String ua; private Map<String, String> hd = java.util.Collections.emptyMap();
        private final int connMs, readMs;
        Http(String ua, int connMs, int readMs) {
            this.ua = ua; this.connMs = connMs; this.readMs = readMs;
            plain = new DefaultHttpDataSource.Factory().setUserAgent(ua).setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(connMs).setReadTimeoutMs(readMs);
        }
        Http setUserAgent(String u) { ua = u; plain.setUserAgent(u); if (cro != null) cro.setUserAgent(u); return this; }
        Http setDefaultRequestProperties(Map<String, String> h) { hd = h == null ? java.util.Collections.emptyMap() : h; plain.setDefaultRequestProperties(hd); if (cro != null) cro.setDefaultRequestProperties(hd); return this; }
        /** Cronet only for https (HTTP/2 and QUIC exist only there); plain http — the IPTV / Xtream servers — stays on the old
         *  stack: those servers allow 1 connection per account, and Cronet's kept-alive socket of the channel before counted as
         *  a 2nd viewer (401 / 429 on every channel switch) */
        @Override public DataSource createDataSource() {
            CronetEngine e = eng;
            if (e == null || off) return plain.createDataSource();
            if (cro == null || croOf != e) {
                cro = new CronetDataSource.Factory(e, EX).setUserAgent(ua).setDefaultRequestProperties(hd)
                        .setConnectionTimeoutMs(connMs).setReadTimeoutMs(readMs).setHandleSetCookieRequests(true);
                croOf = e;
            }
            return new Pick(cro.createDataSource(), plain.createDataSource());
        }
    }

    /** the source chosen when it opens (by the address): https → Cronet, anything else → plain HTTP */
    static final class Pick implements DataSource {
        private final DataSource cro, plain; private DataSource now;
        private final java.util.List<androidx.media3.datasource.TransferListener> ls = new java.util.ArrayList<>();
        Pick(DataSource cro, DataSource plain) { this.cro = cro; this.plain = plain; }
        @Override public void addTransferListener(androidx.media3.datasource.TransferListener l) { cro.addTransferListener(l); plain.addTransferListener(l); }
        @Override public long open(androidx.media3.datasource.DataSpec d) throws java.io.IOException {
            now = !off && eng != null && "https".equalsIgnoreCase(d.uri.getScheme()) ? cro : plain;
            return now.open(d);
        }
        @Override public int read(byte[] b, int o, int n) throws java.io.IOException { return now.read(b, o, n); }
        @Override public android.net.Uri getUri() { return now == null ? null : now.getUri(); }
        @Override public Map<String, java.util.List<String>> getResponseHeaders() { return now == null ? java.util.Collections.emptyMap() : now.getResponseHeaders(); }
        @Override public void close() throws java.io.IOException { DataSource n = now; now = null; if (n != null) n.close(); }
    }
}
