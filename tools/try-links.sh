#!/usr/bin/env bash
set -u
PKG=app.drivecast.tv.lite; O=back-test; mkdir -p $O; : > $O/report.md
adb install -r -g "$1" >/dev/null; adb shell cmd role add-role-holder --user 0 android.app.role.HOME $PKG; for L in com.google.android.tvlauncher com.google.android.apps.tv.launcherx com.android.tv.launcher; do adb shell pm disable-user --user 0 $L >/dev/null 2>&1; done
adb logcat -c; adb shell input keyevent KEYCODE_HOME; sleep 28; adb forward tcp:8080 tcp:8080; g() { curl -s -m 8 http://127.0.0.1:8080$1; }; g /status >> $O/report.md; echo >> $O/report.md
js() { adb forward tcp:9333 localabstract:webview_devtools_remote_$(adb shell pidof $PKG | tr -d '\r' | cut -d' ' -f1) >/dev/null; node tools/cdp.mjs "$1"; }
js "TV.watchFull(JSON.stringify([{name:'SHARJAH',url:'https://maraya.sba.net.ae/live/2#dcsite',group:'x',logo:''}]),0);1"; for n in 1 2 3; do sleep 9; adb exec-out screencap -p > $O/sh-$n.png; g /now >> $O/report.md; echo >> $O/report.md; done
curl -s -m 8 -X POST -d '{"f":"playtest","go":1}' http://127.0.0.1:8080/rc >> $O/report.md; sleep 25; adb exec-out screencap -p > $O/pt-1.png; for n in $(seq 1 60); do sleep 10; g /playtest | grep -q '"on":0' && break; done; g /playtest > $O/playtest.json; g /playtest.jpg > $O/sheet.jpg; sleep 2; adb exec-out screencap -p > $O/pt-2.png; g /crash | head -20 > $O/crash-note.txt; adb logcat -d -b crash | head -40 > $O/crash.txt; exit 0
