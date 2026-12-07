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
import android.widget.TextView;

/** ⚽ the pinned (⭐ / 🔔) matches' live scores in a small pill at the screen's bottom-left, over every other app. It stays
 *  away while the home or the player is in front (they show the scores themselves), and when the setting «scorebar» is off. */
final class ScoreBar {
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static TextView v; private static WindowManager wm; private static String text = ""; private static boolean polling;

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
            String[] parts = text.split("\\s*⚽\\s*"); StringBuilder sb = new StringBuilder();
            for (int k = 0; k < parts.length && k < 3; k++) { if (parts[k].isEmpty()) continue; if (sb.length() > 0) sb.append("   ⚽   "); sb.append(parts[k]); }
            if (v == null) {
                wm = c.getSystemService(WindowManager.class); v = new TextView(c);
                v.setTextColor(Color.WHITE); v.setTextSize(18); v.setTypeface(Typeface.DEFAULT_BOLD); v.setSingleLine(true); v.setPadding(28, 12, 28, 12); v.setMaxWidth(c.getResources().getDisplayMetrics().widthPixels * 3 / 5);
                GradientDrawable bg = new GradientDrawable(); bg.setColor(0xCC101216); bg.setCornerRadius(40); v.setBackground(bg);
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
                lp.gravity = Gravity.BOTTOM | Gravity.LEFT; lp.x = 36; lp.y = 30; wm.addView(v, lp);
            }
            v.setText(sb.toString());
        } catch (Throwable t) { v = null; }
    }
}
