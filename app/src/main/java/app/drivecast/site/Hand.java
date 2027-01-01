package app.drivecast.site;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;

/**
 * 👆 The viewer's own hand on a site's page, only when he asks for it (signing in, once): the arrows move a pointer, OK presses, and a keyboard
 * made for the remote types into the page's field. What is typed goes to the page as key presses, letter by letter: nothing of it is kept, sent or logged here.
 */
final class Hand extends FrameLayout {
    interface Page { void press(float x, float y); void over(float x, float y); void scroll(int dy); void type(String t); void key(int code); void done(); }
    private final Page page; private final int d; private float x = -1, y = -1; private final Paint fill = new Paint(1), edge = new Paint(1); private final Path arrow = new Path();
    private final LinearLayout keys; private int r = 1, c = 0; private boolean shift, sym; private final TextView hint;

    private static final String[][] ABC = {
        { "1", "2", "3", "4", "5", "6", "7", "8", "9", "0" }, { "q", "w", "e", "r", "t", "y", "u", "i", "o", "p" }, { "a", "s", "d", "f", "g", "h", "j", "k", "l", "@" },
        { "z", "x", "c", "v", "b", "n", "m", ".", "_", "-" }, { "⇧", "#+=", "مسافة", "⌫", "⏎", "تم" }, { "@gmail.com", "@hotmail.com", "@icloud.com", ".com", "+968" } };
    private static final String[][] SYM = {
        { "1", "2", "3", "4", "5", "6", "7", "8", "9", "0" }, { "!", "#", "$", "%", "&", "*", "(", ")", "+", "=" }, { "/", "\\", "?", "'", "\"", ":", ";", ",", "~", "^" },
        { "<", ">", "[", "]", "{", "}", "|", "`", "_", "-" }, { "⇧", "abc", "مسافة", "⌫", "⏎", "تم" }, { "@gmail.com", "@hotmail.com", "@icloud.com", ".com", "+968" } };

    Hand(Context a, Page p) {
        super(a); page = p; d = Math.max(1, (int) getResources().getDisplayMetrics().density); setWillNotDraw(false); setVisibility(GONE);
        fill.setColor(0xFFFFFFFF); fill.setShadowLayer(4 * d, 0, 2 * d, 0xAA000000); edge.setColor(0xFF0B0F16); edge.setStyle(Paint.Style.STROKE); edge.setStrokeWidth(1.6f * d);
        arrow.moveTo(0, 0); arrow.lineTo(0, 21 * d); arrow.lineTo(5.4f * d, 16.4f * d); arrow.lineTo(9 * d, 24 * d); arrow.lineTo(12.6f * d, 22.4f * d); arrow.lineTo(9.2f * d, 15 * d); arrow.lineTo(15.6f * d, 15 * d); arrow.close();
        hint = new TextView(a); hint.setTextColor(Color.WHITE); hint.setTextSize(15); hint.setBackgroundColor(0xE60B0F16); hint.setPadding(18 * d, 8 * d, 18 * d, 8 * d); hint.setTextDirection(TEXT_DIRECTION_RTL);
        addView(hint, new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        keys = new LinearLayout(a); keys.setOrientation(LinearLayout.VERTICAL); keys.setBackgroundColor(0xF20B0F16); keys.setPadding(14 * d, 10 * d, 14 * d, 12 * d); keys.setLayoutDirection(LAYOUT_DIRECTION_LTR); keys.setVisibility(GONE);
        addView(keys, new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL)); draw();
    }
    boolean on() { return getVisibility() == VISIBLE; }
    boolean typing() { return keys.getVisibility() == VISIBLE; }
    void show(String t) { if (x < 0) { x = getResources().getDisplayMetrics().widthPixels / 2f; y = getResources().getDisplayMetrics().heightPixels / 2f; } hint.setText(t); keys.setVisibility(GONE); setVisibility(VISIBLE); invalidate(); }
    float[] at() { return new float[] { x, y }; }
    void hide() { setVisibility(GONE); keys.setVisibility(GONE); }
    /** a field of the page is ready for letters (or no more). In the lower half of the screen the field would be under the keyboard: the keyboard stands at the top then */
    void field(boolean on, boolean low) {
        if (!on() || on == typing()) return; shift = sym = false; r = 1; c = 0; draw(); LayoutParams p = (LayoutParams) keys.getLayoutParams(); p.gravity = (low ? Gravity.TOP : Gravity.BOTTOM) | Gravity.CENTER_HORIZONTAL; keys.setLayoutParams(p);
        keys.setVisibility(on ? VISIBLE : GONE); hint.setVisibility(on && low ? GONE : VISIBLE); invalidate();
    }

    /** from his phone: a finger's move, and its touch */
    void move(float dx, float dy) { float ny = y + dy; if (ny > getHeight() - 6 * d || ny < 0) page.scroll((int) (dy * 1.5f)); x = Math.max(0, Math.min(getWidth() - 4 * d, x + dx)); y = Math.max(0, Math.min(getHeight() - 6 * d, ny)); invalidate(); }
    void tap() { if (typing()) keys.setVisibility(GONE); invalidate(); page.press(x, y); }

    private String[][] map() { return sym ? SYM : ABC; }
    private void draw() {
        keys.removeAllViews(); String[][] m = map(); r = Math.max(0, Math.min(m.length - 1, r)); c = Math.max(0, Math.min(m[r].length - 1, c));
        for (int i = 0; i < m.length; i++) {
            LinearLayout row = new LinearLayout(getContext()); row.setGravity(Gravity.CENTER);
            for (int j = 0; j < m[i].length; j++) {
                String k = m[i][j]; TextView t = new TextView(getContext()); boolean me = i == r && j == c; t.setText(shift && k.length() == 1 ? k.toUpperCase(java.util.Locale.ROOT) : k); t.setGravity(Gravity.CENTER); t.setTextSize(k.length() > 3 ? 14 : 19);
                t.setTextColor(me ? Color.BLACK : Color.WHITE); t.setBackgroundColor(me ? Color.WHITE : k.equals("⇧") && shift ? 0xFF1F8A70 : 0x33FFFFFF);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams((m[i].length == 10 ? 46 : k.equals("مسافة") ? 140 : m[i].length == 5 ? 95 : 70) * d, 38 * d); p.setMargins(2 * d, 2 * d, 2 * d, 2 * d); row.addView(t, p);
            }
            keys.addView(row);
        }
    }
    private void hit() {
        String k = map()[r][c];
        switch (k) {
            case "⇧": shift = !shift; break;
            case "#+=": case "abc": sym = !sym; break;
            case "مسافة": page.type(" "); break;
            case "⌫": page.key(KeyEvent.KEYCODE_DEL); break;
            case "⏎": page.key(KeyEvent.KEYCODE_ENTER); field(false, false); break;
            case "تم": field(false, false); break;
            default: page.type(shift && k.length() == 1 ? k.toUpperCase(java.util.Locale.ROOT) : k); if (shift) shift = false;
        }
        if (typing()) draw();
    }
    /** true = the key is ours */
    boolean on(KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN; int k = e.getKeyCode(), n = e.getRepeatCount();
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER, back = k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE;
        int dx = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0, dy = k == KeyEvent.KEYCODE_DPAD_UP ? -1 : k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0;
        if (back) { if (!down && !e.isCanceled()) { if (typing()) field(false, false); else page.done(); } return true; }
        if (typing()) {
            if (dx != 0 || dy != 0) { if (down) { String[][] m = map();
                if (dy != 0) { float at = (c + .5f) / m[r].length; r = (r + dy + m.length) % m.length; c = Math.min(m[r].length - 1, (int) (at * m[r].length)); } else c = (c + dx + m[r].length) % m[r].length; draw(); } return true; }
            if (ok) { if (down && (n == 0 || (map()[r][c].equals("⌫") && n % 2 == 0))) hit(); return true; }
            if (e.isPrintingKey() || k == KeyEvent.KEYCODE_DEL || k == KeyEvent.KEYCODE_SPACE) { if (down) { if (k == KeyEvent.KEYCODE_DEL) page.key(k); else { int u = e.getUnicodeChar(); if (u > 0) page.type(String.valueOf((char) u)); } } return true; }   // a real keyboard, the remote's numbers, or the phone's
            return false;
        }
        if (dx != 0 || dy != 0) { if (down) { float s = Math.min(46, 9 + n * 3.2f) * d; float ny = y + dy * s; if (ny > getHeight() - 6 * d || ny < 0) page.scroll((int) (dy * 120 * d)); x = Math.max(0, Math.min(getWidth() - 4 * d, x + dx * s)); y = Math.max(0, Math.min(getHeight() - 6 * d, ny)); page.over(x, y); invalidate(); } return true; }
        if (ok) { if (down && n == 0) page.press(x, y); return true; }
        int roll = k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN || k == KeyEvent.KEYCODE_MEDIA_NEXT || k == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ? 1 : k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP || k == KeyEvent.KEYCODE_MEDIA_PREVIOUS || k == KeyEvent.KEYCODE_MEDIA_REWIND ? -1 : 0;
        if (roll != 0) { if (down && n % 4 == 0) page.scroll((int) (roll * getHeight() * .5f)); return true; }   // the list under the pointer, half a screen at a time
        return false;
    }
    @Override protected void onDraw(Canvas g) { super.onDraw(g); if (x < 0) return; g.save(); g.translate(x, y); g.drawPath(arrow, fill); g.drawPath(arrow, edge); g.restore(); }
}
