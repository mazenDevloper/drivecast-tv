package app.drivecast.tv;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 📚 A whole M3U list on the device (asked 22 Dec: every group, every channel, by «المزيد»). The list is read as a stream, to its end —
 * the page's own download stops at 12 MB, and a list whose films come first lost its last groups there. Films and episodes are dropped
 * while reading; the live channels are written group after group in one file, with an index (name, count, logo, place), so a group is
 * read alone when it is opened. No Android class here: it is tested on a plain JVM.
 */
final class M3uStore {
    static final String SPORT = "\u0001sport";   // every channel with «sport» in its name, whatever its group
    private static final Pattern GROUP = Pattern.compile("group-title=\"([^\"]*)\""), LOGO = Pattern.compile("tvg-logo=\"([^\"]*)\"");
    private static final Pattern VOD = Pattern.compile("\\.(mp4|mkv|avi|mov|m4v|wmv|flv)(\\?|$)|/(movie|movies|series|vod)/", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPORTN = Pattern.compile("sport|رياضي|رياضة|رياضه", Pattern.CASE_INSENSITIVE);
    static int BIG = 8_000_000;
    private static final int MAX = 60_000;       // live channels kept

    private static final class G { final ByteArrayOutputStream b = new ByteArrayOutputStream(); int n; String logo = ""; }

    static File dir(File cache, String url) {
        return new File(new File(cache, "m3ug"), Integer.toHexString(url.hashCode()) + "-" + url.length());
    }
    /** reads the list to its end; the number of live channels (0: not a list — the store on disk is left as it was) */
    static int build(InputStream in, File dir) throws IOException {
        Map<String, G> gs = new LinkedHashMap<>(); G sp = new G(); int all = 0; IOException cut = null;
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"), 1 << 16);
        StringBuilder head = new StringBuilder(); String inf = null, l;
        try {
            while (all < MAX && (l = r.readLine()) != null) {
                l = l.trim(); if (l.isEmpty() || l.startsWith("#EXTM3U") || l.startsWith("\uFEFF#EXTM3U")) continue;
                if (l.charAt(0) == '#') { if (l.startsWith("#EXTINF")) inf = l; if (head.length() < 8000) head.append(l).append('\n'); continue; }
                String i = inf, h = head.toString(); inf = null; head.setLength(0);
                if (i == null || !l.startsWith("http") || VOD.matcher(l).find()) continue;
                Matcher m = GROUP.matcher(i); String g = m.find() && !m.group(1).trim().isEmpty() ? m.group(1) : "أخرى";
                G x = gs.get(g); if (x == null) gs.put(g, x = new G());
                byte[] b = (h + l + "\n").getBytes("UTF-8"); x.b.write(b, 0, b.length); x.n++; all++;
                if (x.logo.isEmpty()) { Matcher lm = LOGO.matcher(i); if (lm.find()) x.logo = lm.group(1); }
                if (SPORTN.matcher(i.substring(i.lastIndexOf(',') + 1)).find()) { sp.b.write(b, 0, b.length); sp.n++; }
            }
        } catch (IOException e) { cut = e; }
        if (all == 0) { if (cut != null) throw cut; return 0; }
        if (cut != null && new File(dir, "index").exists()) throw cut;   // broken off half way: the whole one from before is better
        dir.mkdirs(); File data = new File(dir, "data.tmp"), idx = new File(dir, "index.tmp");
        StringBuilder ix = new StringBuilder(); long at = 0;
        try (BufferedOutputStream o = new BufferedOutputStream(new FileOutputStream(data))) {
            for (Map.Entry<String, G> e : gs.entrySet()) { at = put(o, ix, e.getKey(), e.getValue(), at); }
            put(o, ix, SPORT, sp, at);
        }
        try (FileOutputStream o = new FileOutputStream(idx)) { o.write(ix.toString().getBytes("UTF-8")); }
        File i0 = new File(dir, "index"), d0 = new File(dir, "data"); i0.delete(); d0.delete();
        if (!data.renameTo(d0) || !idx.renameTo(i0)) throw new IOException("store");
        if (cut != null) i0.setLastModified(DUE);   // half a list: shown, and asked again at the next start
        return all;
    }
    private static long put(BufferedOutputStream o, StringBuilder ix, String name, G g, long at) throws IOException {
        g.b.writeTo(o); int len = g.b.size();
        ix.append(at).append('\t').append(len).append('\t').append(g.n).append('\t').append(g.logo.replaceAll("[\\t\\n]", "")).append('\t').append(name.replaceAll("[\\t\\n]", " ")).append('\n');
        return at + len;
    }
    /** what a kept list holds, as one number (0: nothing kept) — the same number after a new read: nothing changed */
    static long sig(File dir) {
        java.util.zip.CRC32 c = new java.util.zip.CRC32(); File d = new File(dir, "data"); if (!d.exists() || !new File(dir, "index").exists()) return 0;
        try (FileInputStream in = new FileInputStream(d)) { byte[] b = new byte[1 << 16]; int r; while ((r = in.read(b)) > 0) c.update(b, 0, r); } catch (IOException e) { return 0; } return c.getValue() + 1;
    }
    // the index's date says what to do with it: DUE = ask the list's server again; TRIED = the server did not answer, the kept one serves until the next round
    static final long DUE = 1000, TRIED = 5000;
    static void stale(File dir) { File i = new File(dir, "index"); if (i.exists()) i.setLastModified(DUE); }
    static void tried(File dir) { File i = new File(dir, "index"); if (i.exists() && i.lastModified() <= DUE) i.setLastModified(TRIED); }
    static long at(File dir) { return new File(dir, "index").lastModified(); }
    private static String text(File f) throws IOException {
        byte[] b = new byte[(int) f.length()]; try (FileInputStream in = new FileInputStream(f)) { int n = 0, r; while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r; } return new String(b, "UTF-8");
    }
    /** the groups, a line each: count TAB logo TAB name (the sport one last) */
    static synchronized String groups(File dir) {
        try { StringBuilder o = new StringBuilder(); for (String l : text(new File(dir, "index")).split("\n")) { String[] p = l.split("\t", 5); if (p.length == 5) o.append(p[2]).append('\t').append(p[3]).append('\t').append(p[4]).append('\n'); } return o.toString(); }
        catch (IOException e) { return ""; }
    }
    /** one group as M3U text; null: every group (the sport copies left out) */
    static String group(File dir, String name) {
        try (RandomAccessFile f = new RandomAccessFile(new File(dir, "data"), "r")) {
            if (name == null && f.length() > BIG) {   // too much for the page at once (the Mi's memory): the first 60 of each group — a group opened is read whole
                StringBuilder o = new StringBuilder("#EXTM3U\n");
                for (String l : text(new File(dir, "index")).split("\n")) {
                    String[] p = l.split("\t", 5); if (p.length < 5 || p[4].equals(SPORT)) continue;
                    byte[] b = new byte[Math.min(Integer.parseInt(p[1]), 60_000)]; f.seek(Long.parseLong(p[0])); f.readFully(b);
                    String[] ls = new String(b, "UTF-8").split("\n"); int n = 0, end = b.length == Integer.parseInt(p[1]) ? ls.length : ls.length - 1;
                    StringBuilder one = new StringBuilder(); for (int k = 0; k < end && n < 60; k++) { one.append(ls[k]).append('\n'); if (!ls[k].startsWith("#")) { o.append(one); one.setLength(0); n++; } }
                }
                return o.toString();
            }
            long at = 0; int len = name == null ? (int) f.length() : -1;
            for (String l : text(new File(dir, "index")).split("\n")) {
                String[] p = l.split("\t", 5); if (p.length < 5) continue;
                if (name == null) { if (p[4].equals(SPORT)) len = (int) Long.parseLong(p[0]); }
                else if (p[4].equals(name)) { at = Long.parseLong(p[0]); len = Integer.parseInt(p[1]); break; }
            }
            if (len < 0) return "";
            byte[] b = new byte[len]; f.seek(at); f.readFully(b); return "#EXTM3U\n" + new String(b, "UTF-8");
        } catch (Exception e) { return ""; }
    }
    /** 🔎 the channels of a kept list whose NAME has the pattern, in every group, as M3U text (the first `max`) */
    static String find(File dir, String re, int max) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(new File(dir, "data")), "UTF-8"), 1 << 16)) {
            Pattern p = Pattern.compile(re, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE); int left = 0, n = 0;
            for (String l : text(new File(dir, "index")).split("\n")) { String[] q = l.split("\t", 5); if (q.length == 5 && !q[4].equals(SPORT)) left += Integer.parseInt(q[2]); }
            StringBuilder o = new StringBuilder("#EXTM3U\n"), one = new StringBuilder(); boolean hit = false; String l;
            while (left > 0 && n < max && (l = r.readLine()) != null) {
                one.append(l).append('\n');
                if (l.startsWith("#EXTINF")) hit = p.matcher(l.substring(l.lastIndexOf(',') + 1)).find();
                else if (!l.startsWith("#")) { left--; if (hit) { o.append(one); n++; } one.setLength(0); hit = false; }
            }
            return o.toString();
        } catch (Exception e) { return ""; }
    }
    /** 🌍 the world's open channels (iptv-org's whole index): looked in when none of the lists has a channel */
    static final String OPEN = "https://iptv-org.github.io/iptv/index.m3u";
    /** 📚 one group's channels read here, no page needed: [address, name, logo, country, list, agent, referrer, origin] */
    static java.util.List<String[]> channels(File dir, String group, String list) {
        java.util.List<String[]> o = new java.util.ArrayList<>(); String nm = "", lg = "", ua = "", rf = "", og = "";
        for (String l : group(dir, group).split("\n")) {
            l = l.trim(); if (l.isEmpty()) continue;
            if (l.startsWith("#EXTINF")) { nm = l.substring(l.lastIndexOf(',') + 1).trim(); Matcher m = LOGO.matcher(l); lg = m.find() ? m.group(1) : ""; }
            else if (l.startsWith("#EXTVLCOPT:")) { int e = l.indexOf('='); String k = e < 0 ? "" : l.substring(11, e).toLowerCase(java.util.Locale.ROOT), v = e < 0 ? "" : l.substring(e + 1).trim(); if (k.equals("http-user-agent")) ua = v; else if (k.startsWith("http-refer")) rf = v; else if (k.equals("http-origin")) og = v; }
            else if (l.startsWith("http")) { o.add(new String[] { l, nm.isEmpty() ? "قناة" : nm, lg, "", list, ua, rf, og }); nm = lg = ua = rf = og = ""; }
        }
        return o;
    }
    /** 🏷️ the group each of these channels belongs to in the kept list: by its address, else by its very name (small letters) */
    static void groupsOf(File dir, java.util.Set<String> urls, java.util.Set<String> names, java.util.Map<String, String> out) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(new File(dir, "data")), "UTF-8"), 1 << 16)) {
            for (String l : text(new File(dir, "index")).split("\n")) {
                String[] q = l.split("\t", 5); if (q.length < 5) continue; if (q[4].equals(SPORT)) return; int left = Integer.parseInt(q[2]); String x, nm = "";
                while (left > 0 && (x = r.readLine()) != null) {
                    if (x.startsWith("#EXTINF")) nm = x.substring(x.lastIndexOf(',') + 1).trim().toLowerCase(java.util.Locale.ROOT);
                    else if (!x.startsWith("#")) { left--; if (urls.contains(x)) out.putIfAbsent("u" + x, q[4]); if (names.contains(nm)) out.putIfAbsent("n" + nm, q[4]); nm = ""; }
                }
            }
        } catch (Exception ignored) { }
    }
    /** 🔎 every kept list searched by name with no page needed (the player's «بدّل المصدر» when Android has closed the home): [name, address] — the open channels last */
    static java.util.List<String[]> search(File cache, String re, int max) {
        java.util.List<String[]> o = new java.util.ArrayList<>(); File[] ds = new File(cache, "m3ug").listFiles(); File open = dir(cache, OPEN);
        java.util.List<File> l = new java.util.ArrayList<>(); if (ds != null) for (File d : ds) if (!d.equals(open)) l.add(d); if (at(open) > 0) l.add(open);
        for (File d : l) {
            String nm = null; int n = 0;
            for (String x : find(d, re, max).split("\n")) { if (x.startsWith("#EXTINF")) nm = x.substring(x.lastIndexOf(',') + 1).trim(); else if (nm != null && x.startsWith("http")) { o.add(new String[] { (d.equals(open) ? "🌍 " : "") + nm, x.trim() }); nm = null; if (++n >= max) break; } }
        }
        return o;
    }
    private M3uStore() { }
}
