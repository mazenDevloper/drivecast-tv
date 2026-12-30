package app.drivecast.geckotest;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import org.mozilla.geckoview.*;

/** Does Shahid's own page play a free episode in a current Firefox engine on this TV? Its true identity, as a desktop page; the page's state goes to logcat (GKT) */
public class Main extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String u = getIntent().getDataString();
        GeckoRuntime rt = GeckoRuntime.create(this, new GeckoRuntimeSettings.Builder().consoleOutput(true).remoteDebuggingEnabled(true).build());
        rt.getWebExtensionController().ensureBuiltIn("resource://android/assets/watch/", "watch@drivecast.app").accept(x -> Log.i("GKT", "watch ready"), e -> Log.e("GKT", "watch: " + e));
        GeckoSession s = new GeckoSession(new GeckoSessionSettings.Builder().userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP).viewportMode(GeckoSessionSettings.VIEWPORT_MODE_DESKTOP).build());
        s.setPermissionDelegate(new GeckoSession.PermissionDelegate() {
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession q, ContentPermission p) {
                boolean ok = p.permission == PERMISSION_MEDIA_KEY_SYSTEM_ACCESS || p.permission == PERMISSION_AUTOPLAY_AUDIBLE || p.permission == PERMISSION_AUTOPLAY_INAUDIBLE;
                Log.i("GKT", "permission " + p.permission + " " + ok); return GeckoResult.fromValue(ok ? ContentPermission.VALUE_ALLOW : ContentPermission.VALUE_DENY);
            }
        });
        s.setContentDelegate(new GeckoSession.ContentDelegate() { @Override public void onCrash(GeckoSession q) { Log.e("GKT", "content crash"); } @Override public void onKill(GeckoSession q) { Log.e("GKT", "content killed"); } });
        GeckoView v = new GeckoView(this); setContentView(v); s.open(rt); v.setSession(s);
        s.loadUri(u == null ? "about:blank" : u); Log.i("GKT", "open " + u);
    }
    @Override protected void onStop() { super.onStop(); finish(); System.exit(0); }
}
