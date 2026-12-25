package app.drivecast.tv;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 🖼 The home's pictures (channel logos, teams, match cards) kept on the device (asked 25 Dec: they were fetched again at every start —
 * the WebView's own cache is small on the Mi and is emptied first when room is short). A picture seen once is served from its file; one not here yet
 * goes the usual way and is saved quietly behind, one at a time. No Android class here: it is tested on a plain JVM.
 */
final class ImgStore {
    static final long ROOM = 80L << 20, KEEP = 60L << 20, MISS = 86_400_000L; static final int ONE = 700 << 10;
    private final File dir; private final Set<String> asked = ConcurrentHashMap.newKeySet();
    private final ExecutorService q = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "img-store"); t.setPriority(Thread.MIN_PRIORITY); return t; });
    ImgStore(File d) { dir = d; d.mkdirs(); q.execute(this::prune); }

    static String key(String url) {
        try { StringBuilder s = new StringBuilder(); for (byte b : MessageDigest.getInstance("SHA-1").digest(url.getBytes("UTF-8"))) s.append(String.format("%02x", b)); return s.toString(); }
        catch (Exception e) { return Integer.toHexString(url.hashCode()); }
    }
    /** the picture's file; one of no length: this address answered «not there» today; null: not here */
    File get(String url) {
        File f = new File(dir, key(url)); if (!f.isFile()) return null;
        if (f.length() == 0) { if (System.currentTimeMillis() - f.lastModified() < MISS) return f; f.delete(); return null; }
        if (System.currentTimeMillis() - f.lastModified() > MISS) f.setLastModified(System.currentTimeMillis());   // used lately: the last to go
        return f;
    }
    void want(String url) { if (asked.size() < 4000 && asked.add(url)) q.execute(() -> { try { save(url); } catch (Throwable e) { asked.remove(url); } }); }
    void save(String url) throws IOException {
        File f = new File(dir, key(url)); if (f.isFile() && f.length() > 0) return;
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(8000); c.setReadTimeout(12000);
        c.setRequestProperty("Accept", "image/webp,image/png,image/svg+xml,image/*;q=0.8"); c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) DriveCastTV");
        try {
            int code = c.getResponseCode();
            if (code == 404 || code == 410) { new FileOutputStream(f).close(); return; }
            if (code != 200) throw new IOException("HTTP " + code);
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
            try (InputStream in = c.getInputStream()) { while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > ONE) return; } }
            byte[] d = o.toByteArray(); if (mime(d) == null) return;   // a page, an error text: never kept as a picture
            File t = new File(dir, f.getName() + ".tmp"); try (FileOutputStream w = new FileOutputStream(t)) { w.write(d); } t.renameTo(f);
        } finally { c.disconnect(); }
    }
    static String mimeOf(File f) { byte[] b = new byte[300]; try (FileInputStream in = new FileInputStream(f)) { int n = in.read(b); return n <= 0 ? null : mime(Arrays.copyOf(b, n)); } catch (IOException e) { return null; } }
    static String mime(byte[] d) {
        if (d.length < 12) return null;
        String h = new String(d, 0, Math.min(d.length, 300), java.nio.charset.StandardCharsets.ISO_8859_1);
        if (h.startsWith("RIFF") && h.startsWith("WEBP", 8)) return "image/webp";
        if ((d[0] & 255) == 0x89 && h.startsWith("PNG", 1)) return "image/png";
        if ((d[0] & 255) == 0xFF && (d[1] & 255) == 0xD8) return "image/jpeg";
        if (h.startsWith("GIF8")) return "image/gif";
        if (h.startsWith("ftypavif", 4)) return "image/avif";
        String t = h.trim(); if (t.startsWith("<svg") || (t.startsWith("<?xml") || t.startsWith("<!--") || t.startsWith("\u00EF\u00BB\u00BF<")) && h.contains("<svg")) return "image/svg+xml";
        return null;
    }
    void prune() {
        File[] a = dir.listFiles(); if (a == null) return; long all = 0; for (File f : a) all += f.length(); if (all < ROOM) return;
        long[] at = new long[a.length]; Integer[] ix = new Integer[a.length]; for (int k = 0; k < a.length; k++) { at[k] = a[k].lastModified(); ix[k] = k; }
        Arrays.sort(ix, (x, y) -> Long.compare(at[x], at[y])); for (int k : ix) { if (all < KEEP) break; long n = a[k].length(); if (a[k].delete()) all -= n; }
    }
}
