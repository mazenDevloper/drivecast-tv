#!/usr/bin/env bash
# ⏪ BACK from the player in three steps, and no black screen on the way home (an emulator with the Lite edition): screenshots in ./back-test/
set -u
PKG=app.drivecast.tv.lite; O=back-test; mkdir -p $O; : > $O/report.md
key() { adb shell input keyevent "$1"; sleep "${2:-0.8}"; }; shot() { adb exec-out screencap -p > "$O/$1.png"; }
say() { echo "- $*" >> $O/report.md; }
setsid nohup bash -c 'cd /tmp && mkdir -p hls && cd hls && ffmpeg -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=440 -t 60 -c:v libx264 -preset ultrafast -g 50 -c:a aac -hls_time 4 -hls_list_size 0 a.m3u8 && exec python3 -m http.server 8099' >/dev/null 2>&1 < /dev/null &
adb install -r -g "$1" >/dev/null && say installed || { say "❌ install"; exit 1; }
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow; adb shell cmd alarm set-timezone Asia/Muscat
adb shell cmd role add-role-holder --user 0 android.app.role.HOME $PKG
for L in com.google.android.tvlauncher com.google.android.apps.tv.launcherx com.android.tv.launcher; do adb shell pm disable-user --user 0 $L >/dev/null 2>&1; done
adb logcat -c; key KEYCODE_HOME 25; shot 00-home
pid() { adb shell pidof $PKG | tr -d '\r' | cut -d' ' -f1; }
js() { adb forward tcp:9333 localabstract:webview_devtools_remote_$(pid) >/dev/null; node tools/cdp.mjs "$1"; }
WATCH='const G=["SPORTS | رياضة","OMAN | عمان","UAE | الامارات","KUWAIT | الكويت","EGYPT | مصر","SYRIA | سوريا","MOVIES | أفلام","NEWS","KIDS","MUSIC","QATAR | قطر","IRAQ | العراق","JORDAN | الاردن"],now=Math.floor(Date.now()/1000),L=[];G.forEach((g,a)=>{for(let k=1;k<=9;k++)L.push({name:g.split(" ")[0]+"_Channel_"+k,url:"http://10.0.2.2:8099/a.m3u8?x="+a+"_"+k,group:g,logo:"",epg:k%3?[[now-1200,now+1800,"برنامج الصباح "+k],[now+1800,now+5400,"نشرة الأخبار"],[now+5400,now+9000,"مسلسل السهرة"]]:[]})});TV.watchFull(JSON.stringify(L),11);1'
js "setPref('ghome','on');setTimeout(()=>location.reload(),1500);1"; sleep 20; shot 00-home-mi
js "$WATCH"; sleep 14; shot 01-player
key KEYCODE_BACK 2; shot 02-back1-guide
key KEYCODE_DPAD_DOWN; key KEYCODE_DPAD_DOWN; key KEYCODE_DPAD_CENTER 6; shot 03-ok-plays-in-window
key KEYCODE_DPAD_UP; key KEYCODE_DPAD_UP; key KEYCODE_DPAD_UP; key KEYCODE_DPAD_RIGHT 1; shot 04-next-programme
key KEYCODE_BACK 1.5; shot 05-back2-groups
key KEYCODE_DPAD_DOWN; key KEYCODE_DPAD_DOWN 1.5; shot 06-another-group
key KEYCODE_BACK 1.5; shot 07-back3-menu
key KEYCODE_DPAD_RIGHT; key KEYCODE_DPAD_RIGHT; key KEYCODE_DPAD_CENTER 5; key KEYCODE_DPAD_CENTER 3; shot 08-full-again
adb shell dumpsys activity activities | grep -m1 -E 'ResumedActivity' | grep -q PlayerActivity && say "✅ still in the player after OK OK" || say "❌ left the player"
key KEYCODE_BACK; key KEYCODE_BACK; key KEYCODE_BACK; key KEYCODE_BACK 3; shot 08b-last-back-the-channel   # (29 Dec) the last BACK: the channel again; «الرئيسية» in the menu (the cursor is on it) leaves
adb shell dumpsys activity activities | grep -m1 -E 'ResumedActivity' | grep -q PlayerActivity && say "✅ the fourth BACK is the channel again" || say "❌ the fourth BACK left the player"
key KEYCODE_BACK; key KEYCODE_BACK; key KEYCODE_BACK; adb shell input keyevent KEYCODE_DPAD_CENTER; for n in 1 2 3 4 5 6; do shot 09-home-$n; done
adb shell dumpsys activity activities | grep -m1 -E 'ResumedActivity' | grep -q HomeActivity && say "✅ OK on «الرئيسية» is the home" || say "❌ not home"
# 🏷️ (28 Dec) the groups are whole whatever the channel was opened from
python3 - <<'P' > /tmp/hls/list.m3u
print('#EXTM3U')
for g,n in (('FOOTBALL',5),('OMAN | عمان',6),('BEIN SPORTS | بي ان',12),('KUWAIT | الكويت',4),('EGYPT | مصر',30),('MBC',9)):
    for k in range(1,n+1): print(f'#EXTINF:-1 group-title="{g}",{g.split(" |")[0]} {k}\nhttp://10.0.2.2:8099/a.m3u8?g={g[:4]}{k}')
P
js "setPref('m3u','http://10.0.2.2:8099/list.m3u');setTimeout(()=>location.reload(),1500);1"; sleep 40; js "JSON.stringify([GFULL.map(g=>[g.t,g.n]),GTVF.length])" >> $O/groups.txt
FAV="playChannel([{name:'BEIN SPORTS 1',url:'http://10.0.2.2:8099/a.m3u8?g=BEIN1',group:'bein sports',logo:''}],0);1"
MAT="matchGo({home:{name:'A'},away:{name:'B'},league:{name:'x'},channels:[],timestamp:1},{c:{name:'BEIN SPORTS 1',url:'http://10.0.2.2:8099/a.m3u8?g=BEIN1',group:'x',logo:''}});1"
js "$FAV"; sleep 9; key KEYCODE_BACK 3; shot 20-fav-guide; key KEYCODE_BACK 1.5; shot 21-fav-groups; key KEYCODE_BACK; key KEYCODE_DPAD_CENTER 3
js "$MAT"; sleep 9; key KEYCODE_BACK 3; shot 22-match-guide; key KEYCODE_BACK 1.5; shot 23-match-groups
key KEYCODE_BACK; key KEYCODE_DPAD_CENTER 3
# ⚽ (29 Dec) a match: ▲▼ the other matches on now, ◀ ▶ the channels that carry the one playing
RING="const it=(m,n,k)=>({name:n,url:'http://10.0.2.2:8099/a.m3u8?r='+m+k,group:m,mt:m,mk:m,ring:5,rk:'m',auto:1,logo:''});TV.watchFull(JSON.stringify([it('AIN-AJMAN','AD Sports 1',1),it('AIN-AJMAN','Dubai Sports 1',2),it('NASR-SAMAIL','Oman Sports',3),it('EVERTON-CITY','beIN 1',4),it('EVERTON-CITY','beIN 1 B',5),{name:'OTHER',url:'http://10.0.2.2:8099/a.m3u8?r=9',group:'x',logo:''}]),0);1"
js "$RING"; sleep 7; key KEYCODE_DPAD_RIGHT 1.2; shot 30-ring-right; key KEYCODE_DPAD_RIGHT 1.2; shot 31-ring-right-again; key KEYCODE_DPAD_UP 1.2; shot 32-ring-up; key KEYCODE_DPAD_RIGHT 1.2; shot 33-ring-only-carrier; key KEYCODE_DPAD_UP 1.2; key KEYCODE_DPAD_LEFT 1.2; shot 34-ring-up-left; key KEYCODE_DPAD_DOWN 1.2; key KEYCODE_DPAD_UP 1.2; shot 35-ring-down-up-same-carrier
# 🛑 (29 Dec) a list's server that refuses: not asked again and again, said so; a channel of another server plays at once
for n in 1 2 3; do key KEYCODE_BACK 1; done; key KEYCODE_DPAD_CENTER 3
js "const u=k=>'http://10.0.2.2:8097/live/u/p/'+k+'.ts';TV.watchFull(JSON.stringify([{name:'DEAD 1',url:u(1),group:'x',logo:'',alts:[u(2),u(3),u(4),u(5),u(6),u(7)]},{name:'GOOD',url:'http://10.0.2.2:8099/a.m3u8?g=ok',group:'x',logo:''}]),0);1"
sleep 14; shot 36-server-refuses; key KEYCODE_DPAD_UP 5; shot 37-other-server-plays
# ▶️ (29 Dec) an episode from YouTube inside the player: it plays, winds, pauses; an embed that is not allowed stays here
for n in 1 2 3; do key KEYCODE_BACK 1; done; key KEYCODE_DPAD_CENTER 3
js "TV.watchFull(JSON.stringify([{name:'EP 1',url:'https://www.youtube.com/watch?v=aqz-KE-bpKQ',group:'x',logo:'',vod:1,st:60000},{name:'EP 2',url:'http://10.0.2.2:8099/a.m3u8?g=ok',group:'x',logo:'',vod:1}]),0);1"
sleep 5; shot 38a-youtube; sleep 9; shot 38b-youtube; key KEYCODE_DPAD_RIGHT 3; shot 38-youtube-episode; adb logcat -d | grep -iE 'chromium|youtube' | tail -25 > $O/yt.txt; curl -s -m 15 -o /dev/null -w 'yt embed %{http_code}\n' -e https://mazendevloper.github.io/ https://www.youtube.com/embed/aqz-KE-bpKQ >> $O/yt.txt; key KEYCODE_DPAD_CENTER 2; shot 39-youtube-paused; key KEYCODE_BACK 3
# 🎞️ (29 Dec) an episode of the lists: the films' player, as before; then one whose server refuses (says why)
js "TV.vod(JSON.stringify([{name:'OWN 1',url:'http://10.0.2.2:8099/a.m3u8?g=ep1',st:0},{name:'OWN 2',url:'http://10.0.2.2:8097/series/u/p/2.mp4',st:0}]),0);1"; sleep 8; shot 40-own-episode
adb shell dumpsys activity activities | grep -m1 -E 'ResumedActivity' | grep -q VodActivity && say "✅ an own episode in the films' player" || say "❌ an own episode elsewhere"
key KEYCODE_DPAD_DOWN 9; shot 41-own-refused; key KEYCODE_BACK 3
# 🌐 (29 Dec) the broadcasters' own pages inside the player (from another country some refuse their picture: what the page shows is looked at)
site() { js "TV.watchFull(JSON.stringify([{name:'$1',url:'$2',group:'x',logo:''},{name:'NEXT',url:'http://10.0.2.2:8099/a.m3u8?g=ok',group:'x',logo:''}]),0);1"; sleep 24; shot $3; }
site ALKASS 'https://shoof.alkass.net/live?ch=one#dcsite' 50-site-alkass; site SHARJAH 'https://maraya.sba.net.ae/live/2#dcsite' 51-site-sharjah; sleep 20; shot 51b-site-sharjah; site KSA 'https://www.aloula.sa/live/ksa-sports1#dcsite' 52-site-ksa; site ARRYADIA 'https://snrtlive.ma/arryadia#dcsite' 53-site-arryadia
site DUBAI 'https://www.dubaiplus.net/live_tv?lang=en-US#dcsite=Live~%D9%85%D8%A8%D8%A7%D8%B4%D8%B1~%D8%A7%D9%84%D8%A8%D8%AB%20%D8%A7%D9%84%D9%85%D8%A8%D8%A7%D8%B4%D8%B1%3EDubai%20Sports%201~%D8%AF%D8%A8%D9%8A%20%D8%A7%D9%84%D8%B1%D9%8A%D8%A7%D8%B6%D9%8A%D8%A9%201' 54-site-dubai; sleep 14; shot 54b-site-dubai; sleep 14; shot 54c-site-dubai; sleep 20; shot 54d-site-dubai; site THMANYAH 'https://thmanyah.com/#dcsite=@' 55-site-thmanyah
for u in 'https://shoof.alkass.net/live?ch=one' https://maraya.sba.net.ae/live/2 https://www.aloula.sa/live/ksa-sports1 https://snrtlive.ma/arryadia https://www.dubaiplus.net/live_tv https://thmanyah.com/ 'https://www.media.gov.kw/LiveTV.aspx?PanChannel=KTVSports'; do curl -sL -m 15 -o /dev/null -w "%{http_code} %{url_effective}\n" -A 'Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/124 Safari/537.36' "$u"; done > $O/sites.txt 2>&1
key KEYCODE_BACK; key KEYCODE_BACK; for n in 1 2 3; do key KEYCODE_BACK 1; done; key KEYCODE_DPAD_CENTER 3
for n in 1 2 3; do key KEYCODE_BACK 1; done; key KEYCODE_DPAD_CENTER 3; js "$MAT"; sleep 6; adb shell run-as $PKG id >/dev/null 2>&1; js "for(;;);" >/dev/null 2>&1 & sleep 3; key KEYCODE_BACK 5; shot 24-page-dead-guide; key KEYCODE_BACK 1.5; shot 25-page-dead-groups; adb shell am force-stop $PKG; sleep 1; adb shell am start -n $PKG/app.drivecast.tv.HomeActivity >/dev/null; sleep 14; js "$WATCH"; sleep 8
key KEYCODE_BACK; key KEYCODE_BACK; key KEYCODE_BACK; key KEYCODE_DPAD_CENTER 3
# the page's renderer stopped for memory while a channel plays (what a small box does)
js "$WATCH"; sleep 8; adb root >/dev/null 2>&1; sleep 4; for r in $(adb shell ps -A | grep -E 'webview.*sandboxed|sandboxed_process' | awk '{print $2}'); do adb shell kill -9 $r; done; sleep 2
for n in 1 2 3; do key KEYCODE_BACK 0.6; done; adb shell input keyevent KEYCODE_DPAD_CENTER; for n in 1 2 3 4 5 6 7 8; do shot 10-killed-$n; done; sleep 8; shot 10-killed-9
# a cold start, as after an update
adb shell am force-stop $PKG; adb shell am start -n $PKG/app.drivecast.tv.HomeActivity >/dev/null; for n in 1 2 3 4 5 6 7 8; do shot 11-cold-$n; done; sleep 10; shot 11-cold-9
for n in $(seq 1 12); do key KEYCODE_DPAD_DOWN 0.4; done; sleep 1; shot 12-app-row
adb logcat -d -b crash > $O/crash.txt; grep -q $PKG $O/crash.txt && say "❌ crash" || say "✅ no crash"
adb forward tcp:18080 tcp:8080 >/dev/null; curl -fsS -m 5 http://127.0.0.1:18080/crash > $O/problems.txt 2>/dev/null; adb logcat -d | grep -iE "drivecast|AndroidRuntime|Displayed" | tail -80 > $O/log.txt
python3 - <<'P' >> $O/report.md
import glob
from PIL import Image
for f in sorted(glob.glob('back-test/*.png')):
    try: im=Image.open(f).convert('L').resize((96,54)); v=list(im.getdata()); print(f"- {f[10:]}: light {sum(v)/len(v):.0f}, spread {max(v)-min(v)}{'  ⬛' if max(v)-min(v)<25 else ''}")
    except Exception as e: print('-',f,e)
P
cat $O/report.md; pkill -f 'http.server 8099'; exit 0
