#!/usr/bin/env bash
# ⬇️ (31 Dec: «ضغطت الأيقونة وما صار شي») the site player brought and put on the TV by the app itself, for real: an old one is there, «اربطه» is pressed, the new one comes from a made-up release (the line cut once in the middle), is put on
# and what was pressed for opens by itself. $1 DriveCast TV (its release address made ours), $2 the old site player, $3 the new one, $4 the edition before this (what went wrong in it; may be missing)
set -u; O=get-test; mkdir -p $O; PKG=app.drivecast.tv; SP=app.drivecast.site; A="timeout 25 adb"; T0=$(date +%s); : > $O/report.md
say() { echo "- $*" >> $O/report.md; }; shot() { timeout 20 adb exec-out screencap -p > $O/$1.png; }; sec() { echo $(( $(date +%s) - T0 )); }
top() { $A shell dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -oE '[a-z.]+/[A-Za-z.]*' | tail -1; }; ver() { $A shell dumpsys package $SP | grep -m1 -oE 'versionCode=[0-9]+'; }; pid() { $A shell pidof $PKG | tr -d '\r'; }
js() { adb forward tcp:9333 localabstract:webview_devtools_remote_$(pid | cut -d' ' -f1) >/dev/null; timeout 15 node tools/cdp.mjs "$1"; }
sheet() { js "document.querySelector('#ctx').classList.contains('on')?document.querySelector('.ctxbox').innerText.replace(/\\s+/g,' '):'-'" | tail -1; }
home() { timeout 240 adb install -r -d -g "$1" >> $O/install.txt 2>&1; for o in SYSTEM_ALERT_WINDOW REQUEST_INSTALL_PACKAGES; do $A shell appops set $PKG $o allow; done; $A shell cmd role add-role-holder --user 0 android.app.role.HOME $PKG; $A shell am start -n $PKG/.HomeActivity > /dev/null; sleep 28; $A shell input keyevent 4; sleep 2; }
setsid nohup node tools/get-serve.mjs "$3" 8098 > $O/serve.txt 2>&1 < /dev/null &
$A logcat -G 16M; $A shell "toybox netstat -ltn 2>/dev/null | grep 5555 || echo 'no 5555'" >> $O/report.md; timeout 240 adb install -r -g "$2" >> $O/install.txt 2>&1; say "the site player there: $(ver)"
if [ -f "$4" ]; then   # the edition he has
  home "$4"; a=$(pid); $A logcat -c; js "offLink('tod')" >> $O/report.md 2>&1; sleep 1; shot a1-before; sleep 6; shot a2-before; b=$(pid); say "before: pressed; the app's process $a → $b; $(ver); $(timeout 20 adb logcat -d | grep -m1 -oE "WebView method was called on thread '[a-z-]+'")"; timeout 20 adb logcat -d | grep -E "AndroidRuntime|WebView method" | head -30 > $O/before.txt
  timeout 60 adb uninstall $PKG >> $O/install.txt 2>&1
fi
home "$1"; $A logcat -c; say "now: $(js "TV.siteVer()+' '+(typeof offGet)" | tail -1)"; js "offLink('tod')" > /dev/null 2>&1; shot b1-pressed; say "$(sec) s the sheet: $(sheet)"
for k in $(seq 1 75); do sleep 2; t=$(top); [ $((k % 3)) = 1 ] && [ $k -lt 40 ] && { shot "b2-$(printf %02d $k)"; say "$(sec) s $(sheet) · $(ver) · $t"; }
  case "$t" in *packageinstaller*) shot b3-asks; $A shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; x=$($A shell cat /sdcard/u.xml | tr '>' '\n' | grep -iE 'text="(update|install|تحديث|تثبيت)"' | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | tail -1 | grep -oE '[0-9]+' | tr '\n' ' '); set -- $x; say "$(sec) s Android asks: $x"; [ -n "$x" ] && $A shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ));; $SP/*) break;; esac; done
sleep 1; shot b4-opens; sleep 14; shot b5-opens; say "$(sec) s in front: $(top) · $(ver)"; $A shell input keyevent 4; sleep 3; $A shell input keyevent 3; sleep 2
timeout 20 adb logcat -d | grep -iE "FATAL|AndroidRuntime|ANR in" | head -20 > $O/errors.txt; $A shell "run-as $PKG cat files/crash.txt 2>/dev/null | head -12" > $O/notes.txt; js "TV.crashes?TV.crashes():''" >> $O/notes.txt 2>&1; [ "$(ver)" = "versionCode=99" ] && say "✅ brought, put on, and opened by itself" || say "❌ it did not come"; say "$(sec) s"; pkill -f get-serve.mjs; exit 0
