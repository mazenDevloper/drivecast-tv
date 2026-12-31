#!/usr/bin/env bash
# 📺 one player to the eye (31 Dec): a match whose carriers are a broadcaster's page (made up: site/tools/mock.mjs) and his own channels, walked with the remote on an emulator with both apps. Screenshots and what was in front at
# each step in ./one-test/. $1 DriveCast TV, $2 the site player
set -u; O=one-test; mkdir -p $O; PKG=app.drivecast.tv; A="timeout 25 adb"; T0=$(date +%s); : > $O/report.md
say() { echo "- $*" >> $O/report.md; }; shot() { timeout 20 adb exec-out screencap -p > $O/$1.png; }
key() { $A shell input keyevent $1; sleep "${2:-0.6}"; }; hold() { $A shell input keyevent --longpress $1; sleep "${2:-1}"; }
top() { $A shell dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity|ResumedActivity' | grep -oE 'app\.drivecast\.[a-z]+/[A-Za-z.]*' | tail -1; }
is() { local t; for _ in 1 2 3 4 5 6 7 8; do t=$(top); case "$t" in *$2*) say "✅ $1 ($t)"; return;; esac; sleep 1; done; say "❌ $1: in front is «$t», not $2"; }
snd() { say "$1: $($A shell dumpsys audio 2>/dev/null | grep -E 'AudioPlaybackConfiguration' | grep -c 'state:started') sounding"; }
js() { adb forward tcp:9333 localabstract:webview_devtools_remote_$(adb shell pidof $PKG | tr -d '\r' | cut -d' ' -f1) >/dev/null; timeout 15 node tools/cdp.mjs "$1"; }
save() { $A logcat -d -s DCS:V > $O/dcs.txt; $A logcat -d | grep -iE "AndroidRuntime|FATAL|ANR in|awbms|Crash" | tail -80 > $O/errors.txt; }
setsid nohup bash -c 'mkdir -p /tmp/hls && cd /tmp/hls && ffmpeg -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=440 -t 60 -c:v libx264 -preset ultrafast -g 50 -c:a aac -hls_time 4 -hls_list_size 0 a.m3u8 && exec python3 -m http.server 8099' >/dev/null 2>&1 < /dev/null &
setsid nohup node site/tools/mock.mjs > $O/mock.txt 2>&1 < /dev/null &
timeout 240 adb install -r -g "$1" >> $O/install.txt 2>&1; timeout 240 adb install -r -g "$2" >> $O/install.txt 2>&1; $A logcat -G 16M
$A shell appops set $PKG SYSTEM_ALERT_WINDOW allow; $A shell cmd alarm set-timezone Asia/Muscat; $A shell cmd role add-role-holder --user 0 android.app.role.HOME $PKG; $A shell settings put global adb_enabled 1
$A logcat -c; $A shell am start -n $PKG/.HomeActivity > /dev/null; sleep 30; key 4 2; shot 00-home; js "typeof TV.siteVer + TV.siteVer() + ' ' + location.href" >> $O/report.md
cat > /tmp/ring.js <<'J'
(() => { const M = 'http://10.0.2.2:8123', H = 'http://10.0.2.2:8099/a.m3u8?x=', now = Math.floor(Date.now() / 1000), page = (n, u, sn, x) => 'site:' + JSON.stringify({ live: 1, site: 'mock' + sn.length, sname: sn, name: n, url: M + u, free: 1, wait: 14, ...x });
  const m = (h, a, k, sc) => ({ mt: h + ' × ' + a, mk: k, group: '⚽ ' + h + ' × ' + a, ring: 5, rk: 'm', auto: 1, mx: JSON.stringify({ a: M + '/crest/a.png', b: M + '/crest/b.png', sc }) }), A = m('فولهام', 'أرسنال', 'k1', '1 - 0'), B = m('الاتحاد', 'التعاون', 'k2', '2 - 1'), C = m('السد', 'الدحيل', 'k3', '8:30');
  const epg = t => [[now - 1500, now + 1200, t], [now + 1200, now + 4800, 'البرنامج الثاني'], [now + 4800, now + 8000, 'البرنامج الثالث']];
  const L = [{ ...A, name: 'TOD', url: page('فولهام × أرسنال', '/m/11', 'TOD') }, { ...A, name: 'beIN SPORTS 1 HD', url: H + 'bein1' }, { ...B, name: 'ثمانية', url: page('الاتحاد × التعاون', '/m/12', 'ثمانية') }, { ...B, name: 'Thmanyah 1', url: H + 'thm1' }, { ...C, name: 'Alkass one', url: H + 'kass1' },
    ...['MBC 1 (1080p)', 'Oman Sports TV (1080p) [Not 24/7]', 'MBC 4 (1080p)', 'AR:Dubai_Sport_2', 'Al Jazeera', 'KTV 2 (1080p)', 'Oman TV Mubashir (1080p)', 'National Geographic', 'MBC Action', 'MBC 2'].map((n, i) => ({ name: n, url: H + 'c' + i, group: i % 2 ? 'عُمان' : 'MBC', pl: 'قوائمي', cc: i % 2 ? 'om' : 'ae', epg: epg(n + ' الآن') }))];
  TV.setMatches(JSON.stringify([{ k: 'k1', t: 'فولهام ١-٠ أرسنال · ٢٠′', sc: '1 - 0', lg: '', ch: [] }, { k: 'k2', t: 'الاتحاد ٢-١ التعاون · ٦٧′', sc: '2 - 1', lg: '', ch: [] }, { k: 'k3', t: 'السد × الدحيل · 8:30', sc: '8:30', lg: '', ch: [] }]));
  const X = window.__case || 0; if (X === 1) { L[0].url = page('فولهام × أرسنال', '/nothing', 'TOD', { site: 'dead' }); } TV.watchFull(JSON.stringify(L), 0); return L.length; })()
J
R="$(cat /tmp/ring.js)"
rec() { ($A shell "screenrecord --size 640x360 --bit-rate 3000000 --time-limit $2 /data/local/tmp/$1.mp4" >/dev/null 2>&1 < /dev/null &) ; sleep 1; }   # what the eye sees between one and the other, four pictures a second
got() { adb pull /data/local/tmp/$1.mp4 /tmp/$1.mp4 >/dev/null 2>&1; ffmpeg -loglevel error -y -i /tmp/$1.mp4 -vf "fps=4,scale=320:-1,tile=8x7" -frames:v 1 $O/$1.png; }
rec r1-open 14; js "$R" >/dev/null; sleep 15; got r1-open; rec r2-zap 14; key 19 5; key 19 3; key 19 5; sleep 3; got r2-zap; rec r3-back 14; key 4 2; key 4 1; key 4 1; key 4 1; sleep 9; got r3-back; key 86 3; key 3 2
say "the match opens on the page"; js "$R" >/dev/null; for n in 1 2 3 4 5; do shot 01-open-$n; done; is "TOD is in front" site/; sleep 9; shot 02-plays; snd "the page"; save
key 19 0.2; shot 03-next-1; sleep 7; shot 03-next-2; is "the second match, on its page" site/
key 19 0.2; shot 04-own-1; sleep 1; shot 04-own-2; sleep 6; shot 04-own-3; is "the third, on his own channel" PlayerActivity; snd "his channel"
key 19 0.2; shot 05-again-1; sleep 1; shot 05-again-2; sleep 12; shot 05-again-3; is "round to the first match" site/
key 22 0.3; shot 06-carrier-1; sleep 6; shot 06-carrier-2; is "▶ the next carrier: his channel" PlayerActivity; key 22 0.3; sleep 13; shot 07-carrier-3; is "▶ the page again" site/; save
key 23 1.6; shot 08-list; for _ in 1 2 3 4 5 6; do key 20 0.25; done; shot 08-list-down; key 22 0.8; shot 08-groups; key 21 0.6; key 23 1; shot 09-from-list-1; sleep 6; shot 09-from-list-2; is "a channel from the list" PlayerActivity
hold 21 1; sleep 13; shot 10-recall; is "◀ held: the one before" site/; hold 23 1.2; shot 11-options; key 4 0.6; key 164 0.1; key 85 1.2; shot 11-paused; key 85 1
key 4 2.2; shot 12-back1; is "BACK: the guide" PlayerActivity; key 4 1.4; shot 12-back2; key 4 1.4; shot 12-back3; key 4 14; shot 12-back4; is "the fourth BACK: the match again" site/; save
js "TV.playerGoal('هدف! الاتحاد','http://10.0.2.2:8123/crest/a.png','','2-1','http://10.0.2.2:8123/crest/b.png','بنزيما · 67′','home')" >> $O/report.md; sleep 1.5; shot 13-goal; key 4 0.8
js "TV.setMatches(JSON.stringify([{k:'k1',t:'فولهام ٢-٠ أرسنال · ٣١′',sc:'2 - 0',ch:[]}]))" >/dev/null; key 165 1; shot 13-score
key 3 4; shot 14-corner; is "HOME: the home, the match in the corner" HomeActivity; snd "in the corner"; js "$R" >/dev/null; sleep 14; shot 15-from-home; snd "opened again from the home"; $A shell dumpsys activity activities | grep -E "Hist #|\* Task" | grep -E "drivecast" | cut -c1-160 >> $O/tasks.txt; save
key 86 3; is "STOP: the home" HomeActivity; js "window.__case=1;1" >/dev/null; js "$R" >/dev/null; sleep 6; shot 16-dead-1; for _ in $(seq 1 12); do $A logcat -d -s DCS:I | tail -3 | grep -q "answer" && break; sleep 2; done; sleep 0.6; shot 16-dead-2; sleep 1.6; shot 16-dead-3; key 20 0.4; shot 16-dead-4; key 19 0.3; key 23 0.4; sleep 1; shot 16-dead-5; save
key 4 1; key 3 3; shot 17-home; save
# 🔑 (1 Jan: four accounts linked, one remembered) an account linked while the TV has taken the home page's memory: the word is kept by the app, and the page knows it when it is back
$A root >/dev/null 2>&1; sleep 4; $A wait-for-device; js "OFFIN={};OFFOK={};delete localStorage.offin;TV.siteKeep('tod','out');offIn('tod')+' '+TV.siteAcc()" | sed 's/^/- before: /' >> $O/report.md
js "TV.siteOpen(JSON.stringify([{live:1,link:1,site:'tod',sname:'TOD',name:'ربط TOD',url:'http://10.0.2.2:8123/ar/code?c=1',page:'http://10.0.2.2:8123/ar/sports/football',list:\"a[href*='/sports/'][href*='-vs-']\",want:[]}]),0,0);1" >/dev/null; sleep 6; shot 18-link-1; R0=$($A shell pgrep -f webview:sandboxed | tr '\r\n' '  '); $A shell "kill -9 $R0" ; sleep 1; say "the home page's memory taken: $R0 → $($A shell pgrep -f webview:sandboxed | tr '\r\n' '  ')"
for _ in $(seq 1 30); do sleep 2; case "$(top)" in *HomeActivity*) break;; esac; done; shot 18-link-2; sleep 14; shot 18-link-3; is "back at the home" HomeActivity; L=$(js "offIn('tod')+' '+TV.siteAcc()+' '+JSON.parse(remoteAccts()).l.map(x=>x.k+x.in+'/'+x.m).join()" | tail -1); say "after: $L"; case "$L" in *true*) say "✅ linked, though the page was away";; *) say "❌ the word was lost";; esac; save
$A logcat -c; js "OFFIN={};TV.siteKeep('tod','out');offCheck();1" >/dev/null; sleep 9; shot 19-check-1; for _ in $(seq 1 80); do $A logcat -d -s DCS:I | grep -c "answer" > /tmp/na; [ "$(cat /tmp/na)" -ge 5 ] && break; sleep 2; done; sleep 2; shot 19-check-2; $A logcat -d -s DCS:V > $O/dcs-check.txt; key 20 0.5; shot 19-check-3; key 4 1; key 4 2; save
$A shell dumpsys meminfo app.drivecast.site 2>/dev/null | grep -E "TOTAL" | head -2 >> $O/report.md; say "$(( $(date +%s) - T0 )) s"; pkill -f http.server; pkill -f mock.mjs; exit 0
