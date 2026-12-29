#!/usr/bin/env bash
# ▶️ (30 Dec: «جرب تشغيلها كلها») every open channel of sources.json played for real in the player on the emulator, one after the other: two pictures of each a few seconds apart
# (they differ: it moves), and what its address answered. Only the broadcasters' open links: never an account's. Run by a commit on a try/… branch whose title has «play-all»
set -u
PKG=app.drivecast.tv.lite; O=back-test; mkdir -p $O; : > $O/report.md
shot() { adb exec-out screencap -p > "$O/$1.png"; }
adb install -r -g "$1" >/dev/null && echo "- installed" >> $O/report.md || { echo "- ❌ install" >> $O/report.md; exit 1; }
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow; adb shell cmd alarm set-timezone Asia/Muscat; adb shell cmd role add-role-holder --user 0 android.app.role.HOME $PKG
for L in com.google.android.tvlauncher com.google.android.apps.tv.launcherx com.android.tv.launcher; do adb shell pm disable-user --user 0 $L >/dev/null 2>&1; done
adb logcat -c; adb shell input keyevent KEYCODE_HOME; sleep 28; shot 00-home
js() { adb forward tcp:9333 localabstract:webview_devtools_remote_$(adb shell pidof $PKG | tr -d '\r' | cut -d' ' -f1) >/dev/null; node tools/cdp.mjs "$1"; }
python3 - <<'P' > /tmp/all.tsv
import json,re,subprocess
ONLY=(re.search(r'play-all \[([^\]]+)\]',subprocess.run(['git','log','-1','--format=%s'],capture_output=True,text=True).stdout) or [0,'.'])[1]   # «play-all [Bahrain]»: only these
J=json.load(open('app/src/main/assets/home/sources.json',encoding='utf-8')); D=J['direct']; N=J['open']+[n for n in D if n not in J['open']]; k=0
for n in N:
    l=[u for u in D[n] if not re.match(r'https?://\d+\.\d+\.\d+\.\d+',u) and not re.search(r'username=|password=|/live/[^/]+/[^/]+/\d+\.',u)]
    if not l or not re.search(ONLY,n): continue
    k+=1; print(f"{k:02d}\t{n}\t{'s' if '#dcsite' in l[0] else 'd'}\t{l[0]}\t"+'TV.watchFull('+json.dumps(json.dumps([{'name':n,'url':l[0],'group':'x','logo':'','alts':l[1:]}]))+',0);1')
P
adb logcat -G 8M; while IFS=$'\t' read -r k n t u j <&3; do
  c=$(curl -s -L -m 8 -o /dev/null -w '%{http_code}' -A 'Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120.0 Safari/537.36' "${u%%#*}"); js "$j" >/dev/null
  if [ $t = s ]; then sleep 26; else sleep 11; fi; f=$k-$(echo "$n" | tr -c 'A-Za-z0-9\n' '-'); shot $f-a; sleep 3; shot $f-b; echo -e "$f\t$n\t$t\t$c" >> $O/all.tsv
done 3< /tmp/all.tsv
adb logcat -d -b crash > $O/crash.txt; adb logcat -d | grep -iE "ExoPlayer|InvalidResponse|Playback|HttpDataSource|MediaCodec.*(error|fail)|Caused by|PlaylistStuck|BehindLive" | tail -400 > $O/log.txt
python3 - <<'P' >> $O/report.md
from PIL import Image, ImageChops
for l in open('back-test/all.tsv',encoding='utf-8'):
    f,n,t,c=l.rstrip('\n').split('\t')
    try:
        a,b=(Image.open(f'back-test/{f}-{x}.png').convert('L').resize((192,108)).crop((0,10,192,70)) for x in 'ab'); d=list(ImageChops.difference(a,b).getdata()); v=list(b.getdata())
        print(f"- {n} · {'site' if t=='s' else 'link'} · {c} · light {sum(v)/len(v):.0f} spread {max(v)-min(v)} · moved {sum(x>12 for x in d)*100//len(d)}%")
    except Exception as e: print('-',n,e)
P
cat $O/report.md; exit 0
