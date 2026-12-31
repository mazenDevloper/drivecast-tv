package app.drivecast.tv;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * ⏪ (asked 28 Dec) BACK from a channel, in three steps, the channel playing on in a small window all the while:
 *   1) GUIDE  — the group's channels, each with its programmes along the hours
 *   2) GROUPS — the groups come in from the left, the guide pushed aside
 *   3) MENU   — the side menu opens (search, television, matches, my list, settings…); BACK once more: the channel again, on the whole screen (asked 29 Dec);
 *             «الرئيسية» — where the cursor is when the menu opens — leaves for the home
 * ◀ goes the same way as BACK, ▶ comes back. OK on a channel plays it in the small window; OK again fills the screen.
 * One view that draws everything by itself (no list views, no nested layouts): a press redraws some fifty words, nothing is laid out.
 * The measures are of a 960×540 screen, scaled to the real one.
 */
@SuppressLint("ViewConstructor")
final class Browse extends View {
    static final int OFF = 0, GUIDE = 1, GROUPS = 2, MENU = 3;
    private static final int ACC = 0xFF3DDC97, WHITE = 0xFFFFFFFF, INK = 0xFF15141C, PILL = 0xFFECEBF7;
    private static final float RAIL = 56, RAILX = 214, GW = 258, PX = 24, PY = 18, PW = 300, PH = 169, TX = 268, MIN = 160f / 30, Y0 = 232, RH = 48;
    private static final int ROWS = 6;
    private final PlayerActivity a;
    int st = OFF;
    private int gi, mi, cell, topRow; private long t0; private String note;
    private boolean okD, okL, want;   // want: the channel playing is not in its group yet (it is being read)
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Typeface bold = Typeface.create("sans-serif-medium", Typeface.BOLD), plain = Typeface.create("sans-serif", Typeface.NORMAL);
    private final RectF r = new RectF(), r2 = new RectF(); private final Path path = new Path();
    private Shader back; private int backH;
    private final Map<Integer, List<Object[]>> prog = new HashMap<>();   // channel → [start s, end s, title]
    private final Set<String> asked = new HashSet<>();
    private final java.util.concurrent.ExecutorService io = java.util.concurrent.Executors.newFixedThreadPool(2);
    private final List<String[]> menu = new ArrayList<>();   // [what, its name]

    Browse(PlayerActivity a) { super(a); this.a = a; setVisibility(GONE); setSoundEffectsEnabled(false); }
    boolean on() { return st != OFF; }

    // ---------------------------------------------------------------- open · step · close
    void open() {
        a.pi = 0; a.listsBuild(); int c = Math.max(0, a.cur);
        // opened on the channel's own group, whole: a match's carrier is in «⚽ A × B» with a few others only, so its group in the lists is taken (asked 28 Dec)
        String g0 = a.gOf(c), g1 = g0.startsWith(PlayerActivity.HOMEG) ? g0 : a.realOf(c); int at = g1 == null ? -1 : a.lists.indexOf(g1);
        a.li = Math.max(0, at >= 0 ? at : g0.startsWith("⚽ ") ? 0 : a.lists.indexOf(g0)); a.listView(); want = a.posLike(c) < 0;
        gi = a.li; a.sel = Math.max(0, a.posLike(c)); topRow = Math.max(0, a.sel - 2); prog.clear(); cell = 0; okD = okL = false; clockTick();
        menu.clear();
        menu.add(new String[] { "search", "بحث" }); menu.add(new String[] { "tv", "التلفاز" }); menu.add(new String[] { "matches", "المباريات" });
        if (find(MOVIES) >= 0) menu.add(new String[] { "movies", "أفلام" });
        if (find(SERIES) >= 0) menu.add(new String[] { "series", "مسلسلات" });
        if (a.lists.contains(PlayerActivity.FAVL)) menu.add(new String[] { "fav", "قائمتي" });
        menu.add(new String[] { "home", "الرئيسية" }); menu.add(new String[] { "settings", "الإعدادات" });
        setVisibility(VISIBLE); bringToFront(); go(GUIDE);
        if (a.li == 0) a.gxAll();
    }
    void close() { st = OFF; setVisibility(GONE); removeCallbacks(tick); removeCallbacks(pick); frame(); }
    private void go(int to) { st = to; if (to == MENU) for (mi = menu.size() - 1; mi > 0 && !"home".equals(menu.get(mi)[0]); mi--) { } if (to == GROUPS) gi = a.li; frame(); invalidate(); }
    private float shift() { return st == GROUPS ? RAIL + GW : st == MENU ? RAILX + GW : 0; }
    /** the picture's place: the small window while this is open, else the whole screen */
    void frame() {
        View root = (View) getParent(); if (root == null) return; float s = root.getWidth() / 960f;
        for (View v : new View[] { a.view, a.yt, a.still }) {
            if (v == null) continue; FrameLayout.LayoutParams q;
            if (st == OFF || s <= 0) q = new FrameLayout.LayoutParams(-1, -1);
            else { q = new FrameLayout.LayoutParams(Math.round(PW * s), Math.round(PH * s), Gravity.TOP | Gravity.LEFT); q.leftMargin = Math.round((shift() + PX) * s); q.topMargin = Math.round(PY * s); v.setScaleX(1f); v.setScaleY(1f); }
            v.setLayoutParams(q);
        }
        for (View v : new View[] { a.hang, a.nextBox, a.count }) if (v != null) v.setAlpha(st == OFF ? 1f : 0f);   // (the clock over the picture: not in the small window)
        if (st == OFF) root.post(a::fit);
    }
    void note(String s) { note = s; if (on()) invalidate(); }
    /** a group's channels came from the store */
    void grown(String g, boolean quiet) {
        if (!on() || a.li >= a.lists.size() || !(g.equals(a.lists.get(a.li)) || (a.li == 0 && !quiet))) return;
        int ch = a.sel < a.lview.length ? a.lview[a.sel] : -1, keep = a.sel, up = a.sel - topRow; a.listView(); int at = want ? a.posLike(a.cur) : ch < 0 ? -1 : a.posLike(ch); if (want && at >= 0) { want = false; up = Math.min(2, at); }
        a.sel = at >= 0 ? at : Math.max(0, Math.min(keep, a.lview.length - 1)); topRow = Math.max(0, a.sel - up); prog.clear(); invalidate();
    }
    private final Runnable tick = this::clockTick;
    private void clockTick() { long now = System.currentTimeMillis() / 1000, h = now - now % 1800; if (cell == 0) t0 = h; prog.clear(); removeCallbacks(tick); postDelayed(tick, 30_000); invalidate(); }

    private static final java.util.regex.Pattern MOVIES = java.util.regex.Pattern.compile("(?i)movie|film|cinema|[أا]فلام|سينما"), SERIES = java.util.regex.Pattern.compile("(?i)series|مسلسل|دراما");
    private int find(java.util.regex.Pattern re) { for (int q = 1; q < a.lists.size(); q++) if (re.matcher(a.lists.get(q)).find()) return q; return -1; }

    // ---------------------------------------------------------------- the remote
    private final Runnable pick = this::picked;
    private void picked() { if (!on()) return; a.li = gi; a.listView(); a.sel = Math.max(0, a.posLike(a.cur)); want = false; topRow = Math.max(0, a.sel - 2); cell = 0; prog.clear(); invalidate(); if (a.li == 0) a.gxAll(); }
    private void pickNow() { removeCallbacks(pick); if (a.li != gi) pick.run(); }
    private void row(int d) {
        want = false; int n = a.lview.length; if (n == 0) return; int k = a.sel + d; a.sel = Math.abs(d) == 1 ? (k + n) % n : Math.max(0, Math.min(n - 1, k)); cell = 0; long now = System.currentTimeMillis() / 1000; t0 = now - now % 1800;
        if (a.sel < topRow) topRow = a.sel; if (a.sel > topRow + ROWS - 1) topRow = a.sel - ROWS + 1; invalidate();
    }
    /** true = the key was this screen's */
    boolean key(int code, KeyEvent e) {
        boolean first = e.getRepeatCount() == 0, ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER, bk = code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE;
        if (bk) { if (!first) return true; if (st == MENU) { close(); a.fill(); a.showBar(3000); return true; } if (st == GROUPS) pickNow(); go(st + 1); return true; }
        if (ok) {
            if (first) { okD = true; okL = false; }
            else if (okD && !okL && st == GUIDE && (e.getRepeatCount() >= 6 || e.isLongPress()) && a.sel < a.lview.length) { okL = true; boolean f = a.favToggle(a.lview[a.sel]); note(f ? "⭐ أُضيفت إلى المفضّلة" : "أُزيلت من المفضّلة"); postDelayed(() -> note(null), 2500); }
            return true;
        }
        int d = code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0, pg = code == KeyEvent.KEYCODE_CHANNEL_DOWN || code == KeyEvent.KEYCODE_PAGE_DOWN ? ROWS : code == KeyEvent.KEYCODE_CHANNEL_UP || code == KeyEvent.KEYCODE_PAGE_UP ? -ROWS : 0;
        boolean left = code == KeyEvent.KEYCODE_DPAD_LEFT, right = code == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (st == GUIDE) {
            if (d != 0) { row(d); return true; } if (pg != 0) { row(pg); return true; }
            if (right) { List<Object[]> l = a.sel < a.lview.length ? progs(a.lview[a.sel]) : null; if (l != null && cell + 1 < l.size()) { cell++; see(l); } return true; }
            if (left) { if (cell > 0) { cell--; see(progs(a.lview[a.sel])); } else if (first) go(GROUPS); return true; }
        } else if (st == GROUPS) {
            int n = a.lists.size(); if (d == 0) d = pg;
            if (d != 0 && n > 0) { gi = Math.abs(d) == 1 ? (gi + d + n) % n : Math.max(0, Math.min(n - 1, gi + d)); removeCallbacks(pick); postDelayed(pick, 140); invalidate(); return true; }
            if (right && first) { pickNow(); if (a.lview.length > 0) go(GUIDE); return true; }
            if (left && first) { pickNow(); go(MENU); return true; }
        } else {
            if (d != 0) { mi = (mi + d + menu.size()) % menu.size(); invalidate(); return true; }
            if (right && first) { go(GROUPS); return true; }
        }
        // the numbers go to the row of that number; the volume and the media keys do their own work; the rest (menu, guide, colours) nothing here
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) { if (st == GUIDE) digit(code - KeyEvent.KEYCODE_0); return true; }
        return left || right || code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_GUIDE || code == KeyEvent.KEYCODE_INFO || (code >= KeyEvent.KEYCODE_PROG_RED && code <= KeyEvent.KEYCODE_PROG_BLUE);
    }
    private int num; private long numAt;
    private void digit(int x) { long now = System.currentTimeMillis(); num = now - numAt > 1500 ? x : num * 10 + x; numAt = now; int n = a.lview.length; if (num < 1 || n == 0) return; a.sel = Math.min(n, num) - 1; topRow = Math.max(0, a.sel - 2); cell = 0; invalidate(); }
    boolean up(int code) {
        if (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return false;
        if (!okD) return true; okD = false; if (okL) return true;
        if (st == GUIDE) {
            if (a.sel >= a.lview.length) return true; int k = a.lview[a.sel]; a.zapPick(k);
            if (a.same(k, a.cur)) { close(); a.fill(); a.showBar(3000); } else { note = null; a.i = k; a.play(); a.fill(); invalidate(); }
        } else if (st == GROUPS) { pickNow(); if (a.lview.length > 0) go(GUIDE); }
        else act(menu.get(mi)[0]);
        return true;
    }
    private void act(String w) {
        switch (w) {
            case "tv": go(GROUPS); return;
            case "movies": case "series": case "fav": { int q = w.equals("fav") ? a.lists.indexOf(PlayerActivity.FAVL) : find(w.equals("movies") ? MOVIES : SERIES); if (q >= 0) { gi = q; pickNow(); } go(GROUPS); return; }
            case "search": close(); a.searchShow(true); return;
            case "matches": a.leave("show('matches');setTimeout(()=>{const t=document.querySelector('#tabs [data-page=matches]');if(t)t.focus()},250)"); return;
            case "settings": a.leave("settings(true)"); return;
            default: a.finish();
        }
    }
    private void see(List<Object[]> l) { long now = System.currentTimeMillis() / 1000, b = now - now % 1800; if (cell > 0 && cell < l.size()) { long s0 = (Long) l.get(cell)[0]; b = Math.max(b, s0 - s0 % 1800 - 1800); } t0 = b; invalidate(); }

    // ---------------------------------------------------------------- what is drawn
    private List<Object[]> progs(int k) {
        List<Object[]> l = prog.get(k); if (l != null) return l; l = new ArrayList<>();
        for (org.json.JSONArray x : a.progs(k)) try { l.add(new Object[] { x.getLong(0), x.getLong(1), x.getString(2) }); } catch (Exception ignored) { }
        prog.put(k, l); return l;
    }
    private void text(Canvas c, String s, float x, float mid, float size, int color, Typeface f, float max, Paint.Align al) {
        if (s == null || s.isEmpty() || max < 6) return; t.setTextSize(size); t.setColor(color); t.setTypeface(f); t.setTextAlign(al);
        CharSequence v = t.measureText(s) <= max ? s : TextUtils.ellipsize(s, t, max, TextUtils.TruncateAt.END); c.drawText(v, 0, v.length(), x, mid - (t.ascent() + t.descent()) / 2, t);
    }
    private void box(Canvas c, float l, float tp, float w, float h, float rad, int color) { r.set(l, tp, l + w, tp + h); p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawRoundRect(r, rad, rad, p); }

    @Override protected void onDraw(Canvas c) {
        if (st == OFF || getWidth() == 0) return; float s = getWidth() / 960f, H = getHeight() / s, sh = shift();
        c.save(); c.scale(s, s);
        if (back == null || backH != getHeight()) { backH = getHeight(); back = new LinearGradient(0, 0, 0, H, 0xFF1D1B26, 0xFF101322, Shader.TileMode.CLAMP); }
        c.save(); c.clipOutRect(sh + PX, PY, sh + PX + PW, PY + PH); p.setShader(back); p.setStyle(Paint.Style.FILL); c.drawRect(0, 0, 960, H, p); p.setShader(null); c.restore();   // everything but the picture's window
        c.save(); c.clipRect(sh, 0, 960, H); c.translate(sh, 0); guide(c, H); c.restore();
        if (st != GUIDE) { groups(c, H, st == MENU ? RAILX : RAIL); rail(c, H); }
        c.restore();
    }
    /** no guide for it: a match's carrier says its match */
    private String none(int k) { String m = a.matchName(k); return m.isEmpty() ? "لا توجد معلومات" : m; }
    private String dateOf(long ms) { try { return new java.text.SimpleDateFormat("EEEE، d MMMM", new Locale("ar")).format(new java.util.Date(ms)); } catch (Throwable x) { return ""; } }
    private void guide(Canvas c, float H) {
        long now = System.currentTimeMillis() / 1000; int k = a.sel < a.lview.length ? a.lview[a.sel] : -1;
        if (note != null) { box(c, PX, PY + PH - 34, PW, 34, 0, 0xB3000000); text(c, note, PX + PW / 2, PY + PH - 17, 11.5f, WHITE, plain, PW - 16, Paint.Align.CENTER); }
        // the chosen programme: its name, its time and how far it has gone, what comes after
        if (k >= 0) {
            List<Object[]> l = progs(k); float R = 936, W = R - (PX + PW + 24); Object[] g = cell < l.size() ? l.get(cell) : null;
            text(c, PlayerActivity.neat(a.nOf(k)), R, 34, 14, ACC, bold, W, Paint.Align.RIGHT);
            text(c, g == null ? none(k) : (String) g[2], R, 64, 21, WHITE, bold, W, Paint.Align.RIGHT);
            if (g != null) {
                long b = (Long) g[0], e = (Long) g[1]; String tm = PlayerActivity.clock(b) + " – " + PlayerActivity.clock(e); text(c, tm, R, 94, 14, 0xD9FFFFFF, plain, W, Paint.Align.RIGHT); float x = R - t.measureText(tm) - 14;
                if (b <= now && e > b) { box(c, x - 60, 92.5f, 60, 3, 1.5f, 0x40FFFFFF); float w = 60f * (now - b) / (e - b); box(c, x - w, 92.5f, w, 3, 1.5f, ACC); x -= 74; }
                text(c, (e - b) / 60 + " دقيقة", x, 94, 13, 0x99FFFFFF, plain, 90, Paint.Align.RIGHT);
                if (cell + 1 < l.size()) text(c, "التالي  " + PlayerActivity.clock((Long) l.get(cell + 1)[0]) + "  ·  " + l.get(cell + 1)[2], R, 122, 13, 0x99FFFFFF, plain, W, Paint.Align.RIGHT);
            }
        }
        // the hours
        text(c, dateOf(now * 1000) + "  " + PlayerActivity.clock(now), PX, 213, 12, 0xD9FFFFFF, plain, TX - PX - 34, Paint.Align.LEFT);
        for (int q = 0; q < 6; q++) { long m = t0 + q * 1800L; text(c, PlayerActivity.clock(m), TX + (m - t0) / 60f * MIN, 213, 13, 0xD9FFFFFF, plain, 120, q == 0 ? Paint.Align.LEFT : Paint.Align.CENTER); }
        p.setColor(0x33FFFFFF); c.drawRect(PX, 227, 960, 228, p);
        // the channels
        int n = a.lview.length; topRow = Math.max(0, Math.min(topRow, n - ROWS)); if (n == 0) text(c, "ما فيه قنوات في هالمجموعة", PX + 14, Y0 + 24, 14, 0x99FFFFFF, plain, 300, Paint.Align.LEFT);
        for (int q = topRow; q < Math.min(n, topRow + ROWS + 1); q++) {
            float y = Y0 + (q - topRow) * RH, mid = y + RH / 2; if (y > H) break; int ch = a.lview[q]; boolean me = q == a.sel && st == GUIDE; int col = me ? ACC : WHITE;
            text(c, String.valueOf(q + 1), 38, mid, q < 999 ? 14 : 10.5f, col, bold, 34, Paint.Align.CENTER);
            logo(c, ch, 58, y + 7, 46, RH - 14);
            text(c, PlayerActivity.neat(a.nOf(ch)), 114, mid, 14, col, bold, a.same(ch, a.cur) ? 128 : 144, Paint.Align.LEFT);
            if (a.same(ch, a.cur)) { path.reset(); path.moveTo(249, mid - 5); path.lineTo(258, mid); path.lineTo(249, mid + 5); path.close(); p.setColor(ACC); c.drawPath(path, p); }
            c.save(); c.clipRect(TX, y, 960, y + RH);
            List<Object[]> l = progs(ch);
            if (l.isEmpty()) cellAt(c, TX, 962, y, none(ch), me);
            else for (int z = 0; z < l.size(); z++) { Object[] g = l.get(z); float x1 = TX + ((Long) g[0] - t0) / 60f * MIN, x2 = TX + ((Long) g[1] - t0) / 60f * MIN; if (x2 <= TX) continue; if (x1 > 960) break; cellAt(c, x1, x2, y, (String) g[2], me && z == cell); }
            c.restore();
        }
        float nx = TX + (now - t0) / 60f * MIN; if (nx >= TX && nx < 960) { p.setColor(ACC); c.drawRect(nx - .6f, 228, nx + .6f, H, p); c.drawCircle(nx, 228, 3.2f, p); }
    }
    private void cellAt(Canvas c, float x1, float x2, float y, String s, boolean me) {
        float l = Math.max(TX - 8, x1); box(c, l + .8f, y + 2, Math.max(2, x2 - l - 1.6f), RH - 4, 5, me ? PILL : 0x1CFFFFFF);
        float a1 = Math.max(TX, x1) + 10, w = Math.min(956, x2) - a1 - 8; text(c, s, a1, y + RH / 2, 13.5f, me ? INK : 0xE6FFFFFF, me ? bold : plain, w, Paint.Align.LEFT);
    }
    private void groups(Canvas c, float H, float x) {
        p.setColor(0xFF1A1923); c.drawRect(x, 0, x + GW, H, p); int n = a.lists.size(); float rh = 46, top = H / 2 - rh / 2 + 10;
        float y0 = Math.min(26, Math.max(H - 20 - n * rh, top - gi * rh)); if (n * rh < H - 46) y0 = 26;
        c.save(); c.clipRect(x, 0, x + GW, H);
        for (int q = 0; q < n; q++) { float y = y0 + q * rh; if (y > H) break; if (y < -rh) continue; boolean me = q == gi;
            if (me) box(c, x + 10, y + 1, GW - 20, rh - 2, 6, st == GROUPS ? PILL : 0x26FFFFFF);
            text(c, a.lists.get(q), x + 28, y + rh / 2, 17, me && st == GROUPS ? INK : WHITE, plain, GW - 52, Paint.Align.LEFT); }
        c.restore();
    }
    private void rail(Canvas c, float H) {
        boolean open = st == MENU; float w = open ? RAILX : RAIL; p.setColor(0xFF272633); c.drawRect(0, 0, w, H, p);
        text(c, open ? "DriveCast" : "DC", open ? 20 : w / 2, 46, open ? 22 : 19, ACC, bold, w - 12, open ? Paint.Align.LEFT : Paint.Align.CENTER);
        int n = menu.size(); float rh = 46, y0 = Math.max(96, (H - 60 - (n - 1) * rh) / 2 + 20);
        for (int q = 0; q < n; q++) { float mid = q == n - 1 ? H - 34 : y0 + q * rh; boolean me = open && q == mi; int col = me ? INK : open || "tv".equals(menu.get(q)[0]) ? WHITE : 0xB3FFFFFF;
            if (me) box(c, 10, mid - 21, w - 20, 42, 6, PILL);
            icon(c, menu.get(q)[0], open ? 34 : w / 2, mid, col); if (open) text(c, menu.get(q)[1], 60, mid, 17, col, plain, w - 74, Paint.Align.LEFT); }
    }
    /** a line icon, 18 across, its middle at (x, y) */
    private void icon(Canvas c, String w, float x, float y, int col) {
        p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.7f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(col); path.reset();
        switch (w) {
            case "search": c.drawCircle(x - 1.5f, y - 1.5f, 5.8f, p); c.drawLine(x + 3, y + 3, x + 8, y + 8, p); break;
            case "tv": r2.set(x - 9, y - 7, x + 9, y + 5); c.drawRoundRect(r2, 1.8f, 1.8f, p); c.drawLine(x - 4, y + 8.5f, x + 4, y + 8.5f, p); break;
            case "matches": c.drawCircle(x, y, 8.4f, p); for (int q = 0; q < 5; q++) { double an = Math.PI * (2 * q / 5.0 - .5); float px = (float) Math.cos(an), py = (float) Math.sin(an); if (q == 0) path.moveTo(x + px * 3.4f, y + py * 3.4f); else path.lineTo(x + px * 3.4f, y + py * 3.4f); c.drawLine(x + px * 3.4f, y + py * 3.4f, x + px * 8f, y + py * 8f, p); } path.close(); c.drawPath(path, p); break;
            case "movies": r2.set(x - 9, y - 7.5f, x + 9, y + 7.5f); c.drawRoundRect(r2, 2, 2, p); c.drawLine(x - 4.8f, y - 7.5f, x - 4.8f, y + 7.5f, p); c.drawLine(x + 4.8f, y - 7.5f, x + 4.8f, y + 7.5f, p); c.drawLine(x - 9, y, x - 4.8f, y, p); c.drawLine(x + 4.8f, y, x + 9, y, p); break;
            case "series": r2.set(x - 9, y - 3.5f, x + 9, y + 8); c.drawRoundRect(r2, 2, 2, p); c.drawLine(x - 6.5f, y - 6.2f, x + 6.5f, y - 6.2f, p); c.drawLine(x - 4, y - 9, x + 4, y - 9, p); break;
            case "fav": path.moveTo(x - 5.5f, y - 8); path.lineTo(x + 5.5f, y - 8); path.lineTo(x + 5.5f, y + 8.5f); path.lineTo(x, y + 4.2f); path.lineTo(x - 5.5f, y + 8.5f); path.close(); c.drawPath(path, p); break;
            case "home": path.moveTo(x - 9, y); path.lineTo(x, y - 8.5f); path.lineTo(x + 9, y); path.moveTo(x - 6, y - 2); path.lineTo(x - 6, y + 8); path.lineTo(x + 6, y + 8); path.lineTo(x + 6, y - 2); c.drawPath(path, p); break;
            default: c.drawCircle(x, y, 3, p); c.drawCircle(x, y, 6.4f, p); for (int q = 0; q < 8; q++) { double an = Math.PI * q / 4; float px = (float) Math.cos(an), py = (float) Math.sin(an); c.drawLine(x + px * 6.6f, y + py * 6.6f, x + px * 9, y + py * 9, p); }
        }
        p.setStyle(Paint.Style.FILL);
    }
    private void logo(Canvas c, int k, float x, float y, float w, float h) {
        box(c, x, y, w, h, 4, 0x1FFFFFFF); final String u = a.logos != null && k < a.logos.length ? a.logos[k] : null; if (u == null || u.isEmpty()) return;
        Bitmap b = PlayerActivity.LOGOS.get(u);
        if (b == null) { if (u.startsWith("http") && asked.size() < 4000 && asked.add(u)) try { io.execute(() -> { if (!on()) { post(() -> asked.remove(u)); return; } try { java.net.HttpURLConnection n = (java.net.HttpURLConnection) new java.net.URL(u).openConnection(); n.setConnectTimeout(5000); n.setReadTimeout(6000); Bitmap m; try (java.io.InputStream in = n.getInputStream()) { m = PlayerActivity.small(in, 160); } if (m != null) { PlayerActivity.LOGOS.put(u, m); postInvalidate(); } } catch (Throwable ignored) { } }); } catch (Throwable ignored) { } return; }
        float z = Math.min((w - 4) / b.getWidth(), (h - 4) / b.getHeight()), bw = b.getWidth() * z, bh = b.getHeight() * z; r2.set(x + (w - bw) / 2, y + (h - bh) / 2, x + (w + bw) / 2, y + (h + bh) / 2); p.setColor(WHITE); p.setFilterBitmap(true); c.drawBitmap(b, null, r2, p);
    }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(tick); io.shutdownNow(); }
}
