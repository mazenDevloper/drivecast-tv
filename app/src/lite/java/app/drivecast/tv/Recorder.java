package app.drivecast.tv;

import android.content.Context;
import java.io.File;

/** 🪶 Lite: no background recording — the full edition has it (src/full). */
final class Recorder {
    static void init(Context c) { }
    static void del(Context c, String id) { }
    static String list(Context c) { return "[]"; }
    static File file(Context c, String id, String name) { return null; }
    static String playUrl(Context c, String id) { return ""; }
}
