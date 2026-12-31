package app.drivecast.tv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** ⚽ the pinned (⭐ / 🔔) matches' live scores at the screen's bottom-left (logos and score, one match under the other, as in the player), over every other app. It stays
 *  away while the home or the player is in front (they show the scores themselves), and when the setting «scorebar» is off. */
final class ScoreBar {
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static LinearLayout v; private static WindowManager wm; private static String text = ""; private static boolean polling;

    /** the ticker line of the pinned live matches (matches separated by ⚽); empty hides the pill */
    static void set(Context c, String t) {
        final Context app = c.getApplicationContext(); text = t == null ? "" : t.trim();
        H.post(() -> tick(app));
        if (!polling && !text.isEmpty()) { polling = true; H.postDelayed(new Runnable() { @Override public void run() { tick(app); if (text.isEmpty()) { polling = false; } else H.postDelayed(this, 4000); } }, 4000); }
    }

    private static boolean front() {
        HomeActivity a = HomeActivity.alive; PlayerActivity p = PlayerActivity.live;
        return (a != null && a.hasWindowFocus()) || (p != null && p.hasWindowFocus());
    }

    private static void tick(Context c) {
        try {
            boolean want = !text.isEmpty() && Access.set(c).getBoolean("scorebar", true) && Settings.canDrawOverlays(c) && !front();
            if (!want) { if (v != null) { wm.removeView(v); v = null; } return; }
            if (v == null) {
                wm = c.getSystemService(WindowManager.class); v = new LinearLayout(c); v.setOrientation(LinearLayout.VERTICAL);
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
                lp.gravity = Gravity.BOTTOM | Gravity.LEFT; lp.x = 36; lp.y = 30; wm.addView(v, lp);
            }
            fill(c);
        } catch (Throwable t) { v = null; }
    }

    // the same rows as the player's corner: home logo · score · away logo · minute, one under the other, 3 at most
    private static void fill(Context c) throws Exception {
        v.removeAllViews(); float d = c.getResources().getDisplayMetrics().density * 0.9f;   // 10% smaller
        // the 🔔 scores first; with none, the page's live list (JSON with the logos, sent as the ticker)
        String src = PlayerActivity.SCORES; if ("[]".equals(src) && text.startsWith("[")) src = text;
        org.json.JSONArray a = new org.json.JSONArray(src);
        String[] lines = text.startsWith("[") ? new String[0] : text.split("\\s*⚽\\s*"); int n = a.length() > 0 ? a.length() : lines.length;
        // a finished match («FT») stays 5 minutes, then goes (the page may not send the list again to take it out)
        java.util.Map<String, Long> seen = FT_SEEN; long now = System.currentTimeMillis();
        for (int k = 0; k < n; k++) { org.json.JSONObject x = a.optJSONObject(k); if (x == null || !"FT".equals(x.optString("t"))) continue; String key = x.optString("h") + x.optString("a"); seen.putIfAbsent(key, now); }
        for (int k = 0, shown = 0; k < n && shown < 3; k++) {
            org.json.JSONObject ft = a.optJSONObject(k);
            if (src == text && ft != null && now - ft.optLong("at", now) > 4 * 60_000L) continue;   // the page's live list not renewed for 4 minutes (a match that ended and was never taken out): gone
            if (ft != null && "FT".equals(ft.optString("t")) && now - seen.getOrDefault(ft.optString("h") + ft.optString("a"), now) > 5 * 60_000L) continue;
            org.json.JSONObject o = a.length() > 0 ? a.optJSONObject(k) : null; String line = a.length() > 0 ? a.optString(k) : lines[k];
            if (o == null && line.trim().isEmpty()) continue; shown++;
            LinearLayout row = new LinearLayout(c); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL); row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            GradientDrawable b = new GradientDrawable(); b.setColor(0xB8101216); b.setCornerRadius(18 * d); b.setStroke((int) d, 0x33FFFFFF); row.setBackground(b);
            row.setPadding((int) (10 * d), (int) (5 * d), (int) (10 * d), (int) (5 * d));
            if (o == null) row.addView(txt(c, line.trim(), 16, Typeface.DEFAULT_BOLD, 0xFFFFFFFF, 0));
            else {
                ImageView hl = new ImageView(c), al = new ImageView(c); int L = (int) (30 * d);
                row.addView(hl, new LinearLayout.LayoutParams(L, L));
                row.addView(txt(c, o.optString("s"), 19, Typeface.create("sans-serif-condensed", Typeface.BOLD), 0xFFFFFFFF, (int) (8 * d)));
                row.addView(al, new LinearLayout.LayoutParams(L, L));
                TextView mi = txt(c, PlayerActivity.minuteOf(o), 13, Typeface.DEFAULT_BOLD, 0xFFFF7B7B, 0); mi.setPadding((int) (8 * d), 0, 0, 0); row.addView(mi);
                logo(hl, o.optString("hl")); logo(al, o.optString("al"));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.topMargin = (int) (6 * d); v.addView(row, lp);
        }
    }
    private static final java.util.Map<String, Long> FT_SEEN = new java.util.HashMap<>();
    private static TextView txt(Context c, String s, int sp, Typeface f, int color, int pad) {
        TextView t = new TextView(c); t.setText(s); t.setTextSize(sp * 0.9f); t.setTypeface(f); t.setTextColor(color); t.setSingleLine(true); t.setPadding(pad, 0, pad, 0); return t;
    }
    static void logo(ImageView iv, String u) {
        if (u == null || u.isEmpty()) return;
        iv.setTag(u);   // the picture belongs to the last url asked for: a slower earlier download must not overwrite the newer team's logo
        android.graphics.Bitmap c0 = PlayerActivity.LOGOS.get(u); if (c0 != null) { iv.setImageBitmap(c0); return; }
        new Thread(() -> {
            try {
                java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(u).openConnection(); con.setConnectTimeout(6000); con.setReadTimeout(8000);
                android.graphics.Bitmap bm = PlayerActivity.small(con.getInputStream(), 96);
                if (bm != null) { PlayerActivity.LOGOS.put(u, bm); H.post(() -> { if (u.equals(iv.getTag())) iv.setImageBitmap(bm); }); }
            } catch (Exception ignored) { }
        }, "sblogo").start();
    }
}
