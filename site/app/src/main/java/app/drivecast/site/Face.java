package app.drivecast.site;

import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/**
 * 📺 (31 Dec: «لا أريد أن أشعر أني دخلت موقع في مشغّل القنوات») the face of DriveCast's own channel player, drawn here too, because the picture is here: the same sheet at the bottom, the
 * same clock, channel list, options and goal pill, in the same places and with the same measures. (PlayerActivity: buildBar, fill0, buildList, buildMenu, goalBuild, countTick — what
 * changes there changes here.) It knows nothing of pages: Main tells it what is on.
 */
final class Face {
    static final class Row { int k; String n = "", cc = "", tm = "", on = "", g = ""; boolean fav; JSONArray e; }
    private final Main a; private final Handler h = new Handler(Looper.getMainLooper());
    private static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL), MEDB = Typeface.create("sans-serif-medium", Typeface.BOLD), BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    final LinearLayout bar; private final TextView num, name, group, prog, clock, note, hang, count, dig; private final ImageView logo; private final LinearLayout chips, nowRow; private final View pdone, pleft; private final View[] signal = new View[5];
    final FrameLayout cover; private final ImageView poster, ca, cb, cl; private final TextView csc, ct; private final LinearLayout cmid; private android.animation.ObjectAnimator beat;

    float dp(float v) { return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, a.getResources().getDisplayMetrics()); }
    private int px(float v) { return (int) dp(v); }
    TextView text(float sp, Typeface f, int c) { TextView t = new TextView(a); t.setTextSize(sp); t.setTypeface(f); t.setTextColor(c); return t; }
    static GradientDrawable box(int c, float r) { GradientDrawable d = new GradientDrawable(); d.setColor(c); d.setCornerRadius(r); return d; }

    Face(Main m, FrameLayout root) {
        a = m;
        // ---- while it connects: black as for any channel, with the two sides and the score (a match), the channel's own picture, or the episode's
        cover = new FrameLayout(a); cover.setBackgroundColor(Color.BLACK);
        poster = new ImageView(a); poster.setScaleType(ImageView.ScaleType.CENTER_CROP); poster.setAlpha(.42f); cover.addView(poster, new FrameLayout.LayoutParams(-1, -1));
        cmid = new LinearLayout(a); cmid.setGravity(Gravity.CENTER); cmid.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); ca = new ImageView(a); cb = new ImageView(a); cl = new ImageView(a);
        csc = text(50, MEDB, Color.WHITE); csc.setGravity(Gravity.CENTER); csc.setTextDirection(View.TEXT_DIRECTION_RTL);   // (the home side stands on the right: so does its number)
        csc.setPadding(px(34), 0, px(34), 0);
        cmid.addView(ca, new LinearLayout.LayoutParams(px(132), px(132))); cmid.addView(csc); cmid.addView(cb, new LinearLayout.LayoutParams(px(132), px(132))); cmid.addView(cl, new LinearLayout.LayoutParams(px(190), px(190)));
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER); mp.bottomMargin = px(46); cover.addView(cmid, mp);
        ct = text(30, MEDB, Color.WHITE); ct.setGravity(Gravity.CENTER); ct.setMaxLines(5); FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(px(760), -2, Gravity.CENTER); tp.bottomMargin = px(46); cover.addView(ct, tp);
        root.addView(cover, new FrameLayout.LayoutParams(-1, -1));

        // ---- the sheet
        bar = new LinearLayout(a); bar.setOrientation(LinearLayout.VERTICAL); bar.setPadding(px(22), px(14), px(22), px(14)); bar.setElevation(dp(16)); bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xB81E252C, 0xD0121820, 0xE00A0E12 }); glass.setCornerRadius(dp(24)); glass.setStroke(px(1), 0x40FFFFFF); bar.setBackground(glass);
        LinearLayout top = new LinearLayout(a); top.setGravity(Gravity.CENTER_VERTICAL); top.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        logo = new ImageView(a); logo.setScaleType(ImageView.ScaleType.FIT_CENTER); top.addView(logo, new LinearLayout.LayoutParams(px(132), px(132)));
        LinearLayout names = new LinearLayout(a); names.setOrientation(LinearLayout.VERTICAL); names.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); names.setGravity(Gravity.LEFT);
        name = text(21, BOLD, Color.WHITE); name.setMaxLines(2); name.setMaxWidth(px(620)); name.setGravity(Gravity.LEFT);
        group = text(12, MED, 0xCCE9EEF2); group.setSingleLine(true); group.setGravity(Gravity.LEFT);
        prog = text(13, MED, 0xFF9FE3B4); prog.setSingleLine(true); prog.setGravity(Gravity.LEFT); prog.setEllipsize(TextUtils.TruncateAt.END); prog.setVisibility(View.GONE);
        names.addView(name); names.addView(group); names.addView(prog);
        nowRow = new LinearLayout(a); nowRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); LinearLayout track = new LinearLayout(a); track.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); track.setBackground(box(0x33FFFFFF, dp(2)));
        pdone = new View(a); pdone.setBackground(box(0xFF3DDC97, dp(2))); pleft = new View(a); track.addView(pdone, new LinearLayout.LayoutParams(0, -1, 0f)); track.addView(pleft, new LinearLayout.LayoutParams(0, -1, 1f));
        nowRow.addView(track, new LinearLayout.LayoutParams(0, px(4), 1f)); LinearLayout.LayoutParams nrp = new LinearLayout.LayoutParams(-1, -2); nrp.topMargin = px(6); names.addView(nowRow, nrp); nowRow.setVisibility(View.GONE);
        chips = new LinearLayout(a); chips.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(-1, -2); chp.topMargin = px(10); names.addView(chips, chp);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1); nl.setMarginStart(px(12)); top.addView(names, nl);
        LinearLayout sig = new LinearLayout(a); sig.setGravity(Gravity.BOTTOM);
        for (int k = 0; k < 5; k++) { View v = new View(a); v.setBackground(box(0x40FFFFFF, dp(2))); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(4), px(6 + k * 3)); p.setMarginStart(px(2)); sig.addView(v, p); signal[k] = v; }
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, px(20)); sp.setMarginStart(px(12)); top.addView(sig, sp);
        clock = text(15, MED, 0xE6FFFFFF); LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2); cp.setMarginStart(px(12)); top.addView(clock, cp);
        num = text(22, BOLD, Color.WHITE); num.setMinWidth(px(46)); num.setGravity(Gravity.CENTER); num.setBackground(box(0x26FFFFFF, dp(12))); num.setPadding(px(10), px(3), px(10), px(3));
        LinearLayout.LayoutParams nup = new LinearLayout.LayoutParams(-2, -2); nup.leftMargin = px(14); top.addView(num, nup); bar.addView(top);
        note = text(13, MED, 0xFFFFD27A); note.setVisibility(View.GONE); LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2); np.topMargin = px(8); bar.addView(note, np);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); lp.setMargins(px(40), 0, px(40), px(26)); root.addView(bar, lp);

        hang = text(26, MED, Color.WHITE); hang.setShadowLayer(dp(6), 0, dp(1), 0x99000000); hang.setAlpha(.38f); FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL); hp.topMargin = px(22); root.addView(hang, hp); hang.setVisibility(View.GONE);
        count = text(17, MEDB, Color.WHITE); count.setShadowLayer(dp(5), 0, dp(1), 0xCC000000); count.setBackground(box(0xB3101216, dp(16))); count.setPadding(px(14), px(6), px(14), px(6)); FrameLayout.LayoutParams cdp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL); cdp.topMargin = px(66); root.addView(count, cdp); count.setVisibility(View.GONE);
        buildList(root); buildMenu(root); buildGoal(root);
        dig = text(44, Typeface.DEFAULT_BOLD, Color.WHITE); dig.setGravity(Gravity.CENTER); dig.setPadding(px(34), px(14), px(34), px(14)); GradientDrawable dd = box(0xE6101216, dp(24)); dd.setStroke(px(2), 0x66FFFFFF); dig.setBackground(dd); FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL); dlp.topMargin = px(40); root.addView(dig, dlp); dig.setVisibility(View.GONE);
        tick.run();
    }

    // ---------------------------------------------------------------- pictures
    private static final android.util.LruCache<String, Bitmap> PICS = new android.util.LruCache<>(90);
    void pic(ImageView v, String u, int max) {
        String w = u == null ? "" : u; v.setTag(w); Bitmap b = w.isEmpty() ? null : PICS.get(w); v.setImageBitmap(b); v.setVisibility(w.isEmpty() ? View.GONE : View.VISIBLE); if (w.isEmpty() || b != null) return;
        new Thread(() -> { Bitmap x = load(w, max); if (x != null) { PICS.put(w, x); h.post(() -> { if (w.equals(v.getTag())) v.setImageBitmap(x); }); } }, "pic").start();
    }
    private static Bitmap load(String u, int max) {
        try {
            byte[] b; if (u.startsWith("data:")) b = android.util.Base64.decode(u.substring(u.indexOf(',') + 1), 0);
            else { java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection(); c.setConnectTimeout(6000); c.setReadTimeout(8000); java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] q = new byte[16384]; int n; try (java.io.InputStream in = c.getInputStream()) { while ((n = in.read(q)) > 0 && o.size() < 6_000_000) o.write(q, 0, n); } b = o.toByteArray(); }
            BitmapFactory.Options z = new BitmapFactory.Options(); z.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(b, 0, b.length, z); z.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(z.outWidth, z.outHeight) / max))); z.inJustDecodeBounds = false; return BitmapFactory.decodeByteArray(b, 0, b.length, z);
        } catch (Throwable t) { return null; }
    }

    // ---------------------------------------------------------------- while it connects
    /** a match: its two sides and the score (or its hour) */
    void coverMatch(String l, String r, String sc) { poster.setVisibility(View.GONE); cl.setVisibility(View.GONE); ct.setVisibility(View.GONE); pic(ca, l, 300); pic(cb, r, 300); csc.setText("\u200F" + sc); csc.setVisibility(sc.isEmpty() ? View.GONE : View.VISIBLE); on(); }
    /** a channel: its own picture. An episode: the series' picture behind its name */
    void coverOne(String logo, String img, String t) { ca.setVisibility(View.GONE); cb.setVisibility(View.GONE); csc.setVisibility(View.GONE); pic(cl, logo, 420); pic(poster, img, 960); ct.setText(t); ct.setVisibility(t.isEmpty() ? View.GONE : View.VISIBLE); on(); }
    /** the last picture of the same match, dim behind them (back from the guide without another choice) */
    void behind(Bitmap b) { poster.setTag("still"); poster.setImageBitmap(b); poster.setVisibility(View.VISIBLE); }
    private void on() { cover.animate().cancel(); cover.setAlpha(1f); cmid.setAlpha(1f); ct.setAlpha(1f); cover.setVisibility(View.VISIBLE); if (beat == null) { beat = android.animation.ObjectAnimator.ofFloat(cmid, "alpha", 1f, .55f); beat.setDuration(950); beat.setRepeatCount(-1); beat.setRepeatMode(android.animation.ValueAnimator.REVERSE); } if (!beat.isStarted()) beat.start(); }
    void still(boolean b) { if (beat != null) { if (b) { beat.cancel(); cmid.setAlpha(.8f); } else if (!beat.isStarted()) beat.start(); } }
    void uncover(boolean soft) { if (beat != null) beat.cancel(); if (cover.getVisibility() != View.VISIBLE) return; if (!soft) { cover.setVisibility(View.GONE); return; } cover.animate().alpha(0f).setStartDelay(220).setDuration(260).withEndAction(() -> cover.setVisibility(View.GONE)); }
    boolean covered() { return cover.getVisibility() == View.VISIBLE; }

    // ---------------------------------------------------------------- the sheet
    void who(String n, String title, String sub, String logoUrl) { num.setText(n); num.setVisibility(n.isEmpty() ? View.GONE : View.VISIBLE); name.setText(title); group.setText(sub); group.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE); pic(logo, logoUrl, 256); }
    void title(String t) { name.setText(t); }
    private void part(float f) { ((LinearLayout.LayoutParams) pdone.getLayoutParams()).weight = f; ((LinearLayout.LayoutParams) pleft.getLayoutParams()).weight = 1f - f; pdone.requestLayout(); nowRow.setVisibility(View.VISIBLE); }
    /** the programme on now and the one after it, with how far it has gone */
    void guide(JSONArray e) {
        String t = ""; long now = System.currentTimeMillis() / 1000; nowRow.setVisibility(View.GONE);
        for (int q = 0; e != null && q < e.length(); q++) { JSONArray r = e.optJSONArray(q); if (r == null) continue; long st = r.optLong(0), en = r.optLong(1); if (en <= now) continue; if (st <= now) { int left = (int) ((en - now) / 60); t = "▸ الآن: " + r.optString(2) + (left > 0 ? "  (باقي " + left + " د)" : ""); part(Math.max(.02f, Math.min(1f, (now - st) / (float) Math.max(1, en - st)))); } else { t += (t.isEmpty() ? "" : "   ·   ") + "بعده " + hm(st) + "  " + r.optString(2); break; } }
        prog.setText(t); prog.setVisibility(t.isEmpty() ? View.GONE : View.VISIBLE);
    }
    /** an episode: where it is */
    void where(long p, long d) { if (d <= 0) { prog.setVisibility(View.GONE); nowRow.setVisibility(View.GONE); return; } p = Math.min(p, d); prog.setText("▶ " + mmss(p) + " / " + mmss(d) + "   ·   باقي " + mmss(d - p)); prog.setVisibility(View.VISIBLE); part(Math.max(.01f, p / (float) d)); }
    void state(boolean ready, boolean paused, boolean ad, int height) {
        chips.removeAllViews(); if (paused) chip("⏸ متوقف", 0xE6F2994A, 0xFF1A0E00, 13); else if (!ready) chip("⏳ يتصل…", 0x40FFFFFF, Color.WHITE, 13); else if (ad) chip("إعلان", 0x40FFFFFF, Color.WHITE, 13);
        if (height > 0 && ready) { String q = height >= 2100 ? "4K UHD" : height >= 1400 ? "QHD" : height >= 1000 ? "FHD" : height >= 700 ? "HD" : "SD"; chip(q, height >= 2100 ? 0xFFF5C94C : height >= 1000 ? 0xFF3DDC97 : height >= 700 ? 0xFF4DA3FF : 0xFF8A96A3, 0xFF07110C, 15); }
        int n = ready ? 5 : 1; for (int k = 0; k < 5; k++) ((GradientDrawable) signal[k].getBackground()).setColor(k < n ? (n <= 2 ? 0xFFF2994A : 0xFF3DDC97) : 0x40FFFFFF);
    }
    /** nothing comes: no word of connecting */
    void off() { chips.removeAllViews(); for (int k = 0; k < 5; k++) ((GradientDrawable) signal[k].getBackground()).setColor(0x40FFFFFF); }
    private void chip(String t, int bg, int fg, float sp) { TextView c = text(sp, MEDB, fg); c.setText(t); c.setSingleLine(true); c.setBackground(box(bg, dp(10))); c.setPadding(px(10), px(4), px(10), px(4)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMarginEnd(px(6)); chips.addView(c, p); }
    void note(String s) { note.setText(s); note.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE); }
    private final Runnable unnote = () -> note(null), hide = () -> { bar().animate().alpha(0f).translationY(dp(24)).setDuration(450); };
    private LinearLayout bar() { return bar; }
    void show(long ms) { bar.animate().cancel(); bar.setAlpha(1f); bar.setTranslationY(0); bar.setVisibility(View.VISIBLE); h.removeCallbacks(hide); if (ms > 0) h.postDelayed(hide, ms); }
    void gone() { h.removeCallbacks(hide); bar.animate().cancel(); bar.setAlpha(0f); }
    boolean shown() { return bar.getVisibility() == View.VISIBLE && bar.getAlpha() > .5f; }
    void flash(String s, long ms) { note(s); show(ms); h.removeCallbacks(unnote); h.postDelayed(unnote, ms); }

    // ---------------------------------------------------------------- the clock, and the last ten minutes before the adhan and the iqamah
    private boolean clockOn; private long[] iq, ad; private JSONArray prayers;
    private static long[] at(String v) { try { String[] p = v.split("@"); return new long[] { Long.parseLong(p[0]), Long.parseLong(p[1]) }; } catch (Exception e) { return null; } }
    void times(JSONObject f) { clockOn = f.optInt("clock", 1) == 1; iq = at(f.optString("iq")); ad = at(f.optString("ad")); prayers = f.optJSONArray("pray"); tick.run(); }
    private final Runnable tick = new Runnable() { @Override public void run() {
        h.removeCallbacks(this); Calendar c = Calendar.getInstance(); int q = c.get(Calendar.HOUR); String t = (q == 0 ? 12 : q) + ":" + String.format(Locale.US, "%02d", c.get(Calendar.MINUTE)); clock.setText(t); hang.setText(t + (c.get(Calendar.AM_PM) == Calendar.AM ? " ص" : " م")); hang.setVisibility(clockOn && !small ? View.VISIBLE : View.GONE);
        String out = null; long now = System.currentTimeMillis(); try { if (iq != null && iq[1] > now && iq[1] - now <= 600_000L) out = "إقامة " + prayers.optString((int) iq[0]) + " بعد " + mmss((iq[1] - now) / 1000); else if (ad != null && ad[1] > now && ad[1] - now <= 600_000L) out = "أذان " + prayers.optString((int) ad[0]) + " بعد " + mmss((ad[1] - now) / 1000); } catch (Throwable ignored) { }
        if (out == null || small) count.setVisibility(View.GONE); else { count.setText("🕌 " + out); count.setVisibility(View.VISIBLE); } h.postDelayed(this, out != null ? 1000 : 5000);
    } };
    private boolean small;
    /** in the corner over the home: the picture alone */
    void small(boolean s) { small = s; if (s) { list(false); menu(false); bar.setVisibility(View.GONE); gbox.setVisibility(View.GONE); dig.setVisibility(View.GONE); } tick.run(); }
    void digits(String s) { dig.setText(s + "_"); dig.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE); }

    // ---------------------------------------------------------------- OK: the channel list at the side, and the chosen channel's guide beside it
    private FrameLayout panel, epgCol; private ListView lv; private BaseAdapter ad_; private TextView head, epgHead; private LinearLayout epgRows; private boolean listOn; private int sel, lsel, level; private String lg = "";
    private List<Row> rows = new ArrayList<>(), view = new ArrayList<>(); private final List<String> groups = new ArrayList<>(); private final Map<String, Integer> counts = new HashMap<>();
    private static final String ALL = "الكل"; private final Runnable listHide = () -> list(false), epgFill = this::epg;
    private void buildList(FrameLayout root) {
        panel = new FrameLayout(a); panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, new int[] { 0xF0101216, 0xD8101216, 0x00101216 }));
        LinearLayout b = new LinearLayout(a); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(px(18), px(26), px(30), px(20)); head = text(15, MEDB, Color.WHITE); head.setGravity(Gravity.END); head.setPadding(0, 0, px(10), px(12)); b.addView(head);
        lv = new ListView(a); lv.setDivider(null); lv.setDividerHeight(0); lv.setSelector(new ColorDrawable(0)); lv.setVerticalScrollBarEnabled(false); lv.setFocusable(false); lv.setItemsCanFocus(false);
        ad_ = new BaseAdapter() { @Override public int getCount() { return level == 0 ? view.size() : groups.size(); } @Override public Object getItem(int q) { return q; } @Override public long getItemId(int q) { return q; } @Override public View getView(int q, View v, ViewGroup p) { LinearLayout r = v instanceof LinearLayout ? (LinearLayout) v : row(); bind(r, q); return r; } };
        lv.setAdapter(ad_); b.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f)); TextView tip = text(10.5f, Typeface.DEFAULT, 0x99FFFFFF); tip.setGravity(Gravity.END); tip.setText("↑↓ اختر · ▶ المجموعات · ◀ ارجع · OK شغّل"); tip.setPadding(0, px(10), px(10), 0); b.addView(tip);
        panel.addView(b, new FrameLayout.LayoutParams(-1, -1)); root.addView(panel, new FrameLayout.LayoutParams(px(400), -1, Gravity.RIGHT)); panel.setVisibility(View.GONE);
        epgCol = new FrameLayout(a); epgCol.setBackground(new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, new int[] { 0xE6101216, 0xC0101216, 0x00101216 })); LinearLayout eb = new LinearLayout(a); eb.setOrientation(LinearLayout.VERTICAL); eb.setPadding(px(40), px(26), px(14), px(20));
        epgHead = text(14, MEDB, 0xB3FFFFFF); epgHead.setGravity(Gravity.END); epgHead.setPadding(0, 0, px(8), px(12)); epgHead.setSingleLine(true); epgHead.setEllipsize(TextUtils.TruncateAt.END); eb.addView(epgHead); epgRows = new LinearLayout(a); epgRows.setOrientation(LinearLayout.VERTICAL); eb.addView(epgRows, new LinearLayout.LayoutParams(-1, 0, 1f));
        epgCol.addView(eb, new FrameLayout.LayoutParams(-1, -1)); FrameLayout.LayoutParams ep = new FrameLayout.LayoutParams(px(420), -1, Gravity.RIGHT); ep.rightMargin = px(400); root.addView(epgCol, ep); epgCol.setVisibility(View.GONE);
    }
    private LinearLayout row() {
        LinearLayout r = new LinearLayout(a); r.setGravity(Gravity.CENTER_VERTICAL); r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); r.setPadding(px(12), px(9), px(12), px(9)); TextView n = text(13, MEDB, 0x99FFFFFF); n.setMinWidth(px(40)); TextView t = text(13.8f, Typeface.DEFAULT, Color.WHITE); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END); t.setPadding(px(8), 0, 0, 0);
        r.addView(n); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f)); r.setLayoutParams(new AbsListView.LayoutParams(-1, -2)); return r;
    }
    private static String flag(String cc) { if (cc == null || !cc.matches("[A-Za-z]{2}")) return ""; String u = cc.toUpperCase(Locale.US); return new String(Character.toChars(0x1F1E6 + u.charAt(0) - 'A')) + new String(Character.toChars(0x1F1E6 + u.charAt(1) - 'A')) + "  "; }
    private void bind(LinearLayout r, int q) {
        TextView n = (TextView) r.getChildAt(0), t = (TextView) r.getChildAt(1); boolean me, open;
        if (level == 1) { String g = groups.get(q); Integer c = counts.get(g); me = q == lsel; open = g.equals(lg.isEmpty() ? ALL : lg); n.setText(c == null ? "" : String.valueOf(c)); t.setText((open ? "▶  " : "") + g); }
        else {
            Row x = view.get(q); me = q == sel; open = x.k == a.playing(); n.setText(String.valueOf(x.k + 1)); android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder((open ? "▶  " : "") + (x.fav ? "⭐ " : "") + flag(x.cc) + x.n);
            if (!x.tm.isEmpty()) { int s = sb.length(); sb.append("  ").append(x.tm); sb.setSpan(new android.text.style.ForegroundColorSpan(me ? 0xFF0A8F4E : 0xFF39FF88), s, sb.length(), 0); sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), s, sb.length(), 0); } if (!x.on.isEmpty()) sb.append("  ·  ").append(x.on); t.setText(sb);
        }
        r.setBackground(me ? box(0xF2FFFFFF, dp(14)) : open ? box(0x3334C759, dp(14)) : null); t.setTextColor(me ? 0xFF111111 : Color.WHITE); n.setTextColor(me ? 0xFF555555 : 0x99FFFFFF);
    }
    /** every channel of DriveCast's lists: {rows:[[k, name, cc, time, group, favourite, guide]], groups:[[name, how many]]} */
    void rows(List<Row> l, List<String> gs, Map<String, Integer> cs) { rows = l; groups.clear(); groups.addAll(gs); counts.clear(); counts.putAll(cs); if (listOn) { int k = sel < view.size() ? view.get(sel).k : a.playing(); of(lg); sel = place(k); mark(); } }
    Row row(int k) { for (Row r : rows) if (r.k == k) return r; return null; }
    private void of(String g) { lg = ALL.equals(g) ? "" : g; view = new ArrayList<>(); for (Row r : rows) if (lg.isEmpty() || lg.equals(r.g)) view.add(r); }
    private int place(int k) { for (int q = 0; q < view.size(); q++) if (view.get(q).k == k) return q; return 0; }
    boolean listed() { return listOn; }
    void list(boolean on) {
        if (on == listOn) return; listOn = on; h.removeCallbacks(listHide); h.removeCallbacks(epgFill);
        if (!on) { epgCol.setVisibility(View.GONE); panel.animate().alpha(0f).translationX(dp(60)).setDuration(200).withEndAction(() -> { if (!listOn) panel.setVisibility(View.GONE); }); return; }
        level = 0; of(""); sel = place(a.playing()); gone(); panel.animate().cancel(); panel.setVisibility(View.VISIBLE); panel.setAlpha(0f); panel.setTranslationX(dp(40)); panel.animate().alpha(1f).translationX(0).setDuration(140); mark();
    }
    private void mark() {
        ad_.notifyDataSetChanged(); head.setText(level == 1 ? "المجموعات  ·  ◀ رجوع" : (lg.isEmpty() ? groups.size() > 1 ? ALL : "📺 القنوات" : lg) + "  ·  " + (view.isEmpty() ? 0 : Math.min(sel, view.size() - 1) + 1) + " من " + view.size());
        h.removeCallbacks(epgFill); if (level == 0) h.postDelayed(epgFill, 90); else epgCol.setVisibility(View.GONE); int at = level == 0 ? sel : lsel; Runnable mid = () -> lv.setSelectionFromTop(at, Math.max(0, lv.getHeight() / 2 - px(20))); if (lv.getHeight() > 0) mid.run(); else lv.post(mid); h.removeCallbacks(listHide); h.postDelayed(listHide, 10000);
    }
    private void epg() {
        if (!listOn || level != 0 || sel >= view.size()) { epgCol.setVisibility(View.GONE); return; } Row x = view.get(sel); epgHead.setText("📅  " + x.n); epgRows.removeAllViews(); long now = System.currentTimeMillis() / 1000; int c = 0;
        for (int q = 0; x.e != null && q < x.e.length() && c < 14; q++) { JSONArray r = x.e.optJSONArray(q); if (r == null || r.optLong(1) <= now) continue; c++; long st = r.optLong(0); boolean on = st <= now; LinearLayout w = new LinearLayout(a); w.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); w.setGravity(Gravity.CENTER_VERTICAL); w.setPadding(px(10), px(8), px(10), px(8));
            TextView tm = text(13, MEDB, on ? 0xFF34C759 : 0x99FFFFFF); tm.setMinWidth(px(64)); tm.setText(hm(st)); TextView ti = text(on ? 16 : 15, on ? MEDB : Typeface.DEFAULT, on ? Color.WHITE : 0xD9FFFFFF); ti.setSingleLine(true); ti.setEllipsize(TextUtils.TruncateAt.END); ti.setPadding(px(10), 0, 0, 0); ti.setText(r.optString(2)); w.addView(tm); w.addView(ti, new LinearLayout.LayoutParams(0, -2, 1f)); if (on) w.setBackground(box(0x2634C759, dp(12))); epgRows.addView(w); }
        if (c == 0) { TextView t = text(15, Typeface.DEFAULT, 0x99FFFFFF); t.setGravity(Gravity.END); t.setText("لا يوجد دليل برامج لهذه القناة"); t.setPadding(0, px(8), px(8), 0); epgRows.addView(t); }
        if (epgCol.getVisibility() != View.VISIBLE) { epgCol.setAlpha(0f); epgCol.setVisibility(View.VISIBLE); epgCol.animate().alpha(1f).setDuration(140); }
    }
    boolean listKey(int c, KeyEvent e) {
        int n = level == 0 ? view.size() : groups.size(), d = c == KeyEvent.KEYCODE_DPAD_DOWN || c == KeyEvent.KEYCODE_CHANNEL_DOWN ? 1 : c == KeyEvent.KEYCODE_DPAD_UP || c == KeyEvent.KEYCODE_CHANNEL_UP ? -1 : 0; boolean first = e.getRepeatCount() == 0;
        if (d != 0) { if (n > 0) { if (level == 0) sel = (sel + d + n) % n; else lsel = (lsel + d + n) % n; mark(); } return true; }
        switch (c) {
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (first && level == 0 && groups.size() > 1) { level = 1; lsel = Math.max(0, groups.indexOf(lg.isEmpty() ? ALL : lg)); mark(); } return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (first && level == 1) { level = 0; mark(); } return true;
            case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE: if (first) { if (level == 1) { level = 0; mark(); } else list(false); } return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: if (!first || n == 0) return true;
                if (level == 1) { String g = groups.get(lsel); of(g); Integer all = counts.get(g); if (view.isEmpty() || (!lg.isEmpty() && all != null && view.size() < all)) { list(false); a.back("list:" + g); return true; } level = 0; sel = place(a.playing()); mark(); return true; }   // (a group DriveCast has not read here yet: its own list opens on it)
                Row r = view.get(sel); list(false); if (r.k != a.playing()) a.go(r); return true;
        } return false;
    }

    // ---------------------------------------------------------------- OK held: the options (and what is asked when something does not play)
    private FrameLayout mpanel; private TextView mhead, msub; private LinearLayout mcol; private boolean menuOn, sticky; private int msel; private Runnable[] acts = {}; private final Runnable menuHide = () -> menu(false);
    private void buildMenu(FrameLayout root) {
        mpanel = new FrameLayout(a); LinearLayout b = new LinearLayout(a); b.setOrientation(LinearLayout.VERTICAL); GradientDrawable d = box(0xF2101216, dp(24)); d.setStroke(px(1), 0x26FFFFFF); b.setBackground(d); b.setPadding(px(18), px(18), px(18), px(14));
        mhead = text(16, MEDB, Color.WHITE); mhead.setGravity(Gravity.CENTER); mhead.setPadding(0, 0, 0, px(12)); mhead.setSingleLine(true); mhead.setEllipsize(TextUtils.TruncateAt.END); b.addView(mhead); msub = text(14, Typeface.DEFAULT, 0xCCE9EEF2); msub.setGravity(Gravity.CENTER); msub.setPadding(px(10), 0, px(10), px(12)); b.addView(msub);
        mcol = new LinearLayout(a); mcol.setOrientation(LinearLayout.VERTICAL); b.addView(mcol); TextView tip = text(11, Typeface.DEFAULT, 0x99FFFFFF); tip.setGravity(Gravity.CENTER); tip.setPadding(0, px(10), 0, 0); tip.setText("↑↓ اختر  ·  OK  ·  رجوع"); b.addView(tip); mpanel.addView(b, new FrameLayout.LayoutParams(px(520), -2, Gravity.CENTER)); root.addView(mpanel, new FrameLayout.LayoutParams(-1, -1)); mpanel.setVisibility(View.GONE);
    }
    boolean asking() { return menuOn; }
    boolean must() { return menuOn && sticky; }
    void menu(boolean on) { menuOn = on; h.removeCallbacks(menuHide); mpanel.setVisibility(on ? View.VISIBLE : View.GONE); }
    /** stay: it waits for an answer (nothing plays behind it); else it goes by itself after 15 s, as the options do */
    void menu(String t, String s, List<String> l, List<Runnable> r, boolean stay) {
        list(false); gone(); mhead.setText(t); msub.setText(s); msub.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE); acts = r.toArray(new Runnable[0]); msel = 0; sticky = stay; mcol.removeAllViews(); if (stay) { still(true); cmid.setAlpha(0f); ct.setAlpha(0f); }
        for (String x : l) { TextView w = text(16, Typeface.DEFAULT, Color.WHITE); w.setText(x); w.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL); w.setTextDirection(View.TEXT_DIRECTION_RTL); w.setPadding(px(16), px(11), px(16), px(11)); mcol.addView(w, new LinearLayout.LayoutParams(-1, -2)); } menu(true); mmark();
    }
    private void mmark() { for (int q = 0; q < mcol.getChildCount(); q++) { TextView t = (TextView) mcol.getChildAt(q); t.setBackground(q == msel ? box(0xF2FFFFFF, dp(14)) : null); t.setTextColor(q == msel ? 0xFF111111 : Color.WHITE); } h.removeCallbacks(menuHide); if (!sticky) h.postDelayed(menuHide, 15000); }
    /** true: the key was the menu's. BACK on a question that waits is left to Main */
    boolean menuKey(int c, KeyEvent e) {
        int n = acts.length; boolean first = e.getRepeatCount() == 0; if ((c == KeyEvent.KEYCODE_DPAD_UP || c == KeyEvent.KEYCODE_DPAD_DOWN) && n > 0) { msel = (msel + (c == KeyEvent.KEYCODE_DPAD_UP ? n - 1 : 1)) % n; mmark(); return true; }
        if (c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER) { if (first && msel < n) { Runnable r = acts[msel]; menu(false); r.run(); } return true; }
        if (c == KeyEvent.KEYCODE_BACK || c == KeyEvent.KEYCODE_ESCAPE) { if (sticky) return false; if (first) menu(false); return true; } return c == KeyEvent.KEYCODE_DPAD_LEFT || c == KeyEvent.KEYCODE_DPAD_RIGHT || (sticky && c == KeyEvent.KEYCODE_CHANNEL_UP);
    }

    // ---------------------------------------------------------------- ⚽ a goal in a match he follows (told by DriveCast)
    private LinearLayout gbox; private TextView gtxt, gscore; private ImageView glogo, glogo2, gphoto; long goalUntil; private final Runnable goalHide = () -> { goalUntil = 0; gbox().animate().alpha(0f).setDuration(300).withEndAction(() -> gbox().setVisibility(View.GONE)); };
    private LinearLayout gbox() { return gbox; }
    private void buildGoal(FrameLayout root) {
        gbox = new LinearLayout(a); gbox.setGravity(Gravity.CENTER_VERTICAL); gbox.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); GradientDrawable b = box(0xEE101216, dp(40)); b.setStroke(px(2), 0xFF34C759); gbox.setBackground(b); gbox.setPadding(px(12), px(9), px(14), px(9));
        TextView btn = text(13, MEDB, 0xFF101216); btn.setText("⏪  شاهد الهدف"); btn.setGravity(Gravity.CENTER); btn.setBackground(box(Color.WHITE, dp(40))); btn.setPadding(px(14), px(9), px(14), px(9)); gbox.addView(btn);
        glogo2 = new ImageView(a); glogo2.setPadding(px(2), px(2), px(2), px(2)); glogo2.setAlpha(.92f); glogo2.setBackground(box(0xCC000000, dp(8))); LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(px(30), px(30)); l2.leftMargin = px(14); gbox.addView(glogo2, l2);
        gscore = text(23, MEDB, Color.WHITE); gscore.setTextDirection(View.TEXT_DIRECTION_LTR); LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2); sp.leftMargin = px(10); gbox.addView(gscore, sp);
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL); TextView gl = text(22, MEDB, 0xFF34C759); gl.setText("هدف!"); gl.setGravity(Gravity.CENTER); col.addView(gl); gtxt = text(11, MED, 0xFFB5C2BA); gtxt.setGravity(Gravity.CENTER); gtxt.setTextDirection(View.TEXT_DIRECTION_RTL); gtxt.setSingleLine(true); gtxt.setEllipsize(TextUtils.TruncateAt.END); gtxt.setMaxWidth(px(200)); col.addView(gtxt);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2); cp.leftMargin = cp.rightMargin = px(10); gbox.addView(col, cp); gphoto = new ImageView(a); gphoto.setScaleType(ImageView.ScaleType.CENTER_CROP); gphoto.setClipToOutline(true); gphoto.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); } }); LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(px(50), px(50)); pp.rightMargin = px(8); gbox.addView(gphoto, pp);
        glogo = new ImageView(a); glogo.setPadding(px(4), px(4), px(4), px(4)); glogo.setBackground(box(0xCC000000, dp(12))); gbox.addView(glogo, new LinearLayout.LayoutParams(px(50), px(50))); FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT); lp.setMargins(px(36), 0, 0, px(84)); root.addView(gbox, lp); gbox.setVisibility(View.GONE);
    }
    void goal(JSONObject g) {
        if (small) return; goalUntil = System.currentTimeMillis() + 20000; String sub = g.optString("sub"), sc = g.optString("sc"), side = g.optString("side"); gtxt.setText(!sub.isEmpty() ? sub : g.optString("t").replace('\n', ' ').replace("⚽ ", "")); pic(glogo, g.optString("logo"), 120); pic(gphoto, g.optString("photo"), 120); pic(glogo2, g.optString("logo2"), 96); boolean hs = sc.matches("\\d+-\\d+"); gscore.setVisibility(hs ? View.VISIBLE : View.GONE);
        if (hs) { String[] ab = sc.split("-"); android.text.SpannableString s = new android.text.SpannableString(ab[0] + " – " + ab[1]); if (side.equals("home")) s.setSpan(new android.text.style.ForegroundColorSpan(0xFF34C759), 0, ab[0].length(), 0); else if (side.equals("away")) s.setSpan(new android.text.style.ForegroundColorSpan(0xFF34C759), ab[0].length() + 3, s.length(), 0); gscore.setText(s); }
        gbox.animate().cancel(); if (gbox.getVisibility() != View.VISIBLE) { gbox.setAlpha(0f); gbox.setVisibility(View.VISIBLE); } gbox.animate().alpha(1f).setDuration(250); h.removeCallbacks(goalHide); h.postDelayed(goalHide, 20000);
    }
    void goalOff() { h.removeCallbacks(goalHide); goalHide.run(); }

    // ----------------------------------------------------------------
    static String hm(long s) { Calendar c = Calendar.getInstance(); c.setTimeInMillis(s * 1000); int q = c.get(Calendar.HOUR); return (q == 0 ? 12 : q) + ":" + String.format(Locale.US, "%02d", c.get(Calendar.MINUTE)); }
    static String mmss(long t) { t = Math.max(0, t); return t >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60) : String.format(Locale.US, "%d:%02d", t / 60, t % 60); }
    void end() { h.removeCallbacksAndMessages(null); if (beat != null) beat.cancel(); }
}
