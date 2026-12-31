package app.drivecast.tv;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/**
 * 📡 asks Android for the screen capture (no dialog once PROJECT_MEDIA is allowed) and takes the answer itself: asked from the
 * home screen, the answer waited until the home came back to the front, so with a channel playing the capture never started
 * (the phone's «الشاشة واللمس» and another TV's 📺 input stayed «wait»)
 */
public class CaptureActivity extends Activity {
    private static volatile long askedAt;

    static void ask(Context c) {
        long now = System.currentTimeMillis();
        if (Cast.grant != null || now - askedAt < 10000) return;
        askedAt = now;
        try { c.startActivity(new Intent(c, CaptureActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); }
        catch (Exception e) { Crash.note(c, "cast ask: " + e); }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { startActivityForResult(getSystemService(android.media.projection.MediaProjectionManager.class).createScreenCaptureIntent(), 88); }
        catch (Exception e) { Crash.note(this, "cast ask: " + e); finish(); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res == RESULT_OK && data != null) { Cast.grant = data; Cast.start(getApplicationContext()); }
        else Crash.note(this, "cast: capture refused (" + res + ")");
        finish(); overridePendingTransition(0, 0);
    }
}
