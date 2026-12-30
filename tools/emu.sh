#!/usr/bin/env bash
# the site player on an emulator: $1 the APK, $2 = mock (a made-up site: signing in, choosing, sound, learning) | real (free pages, and one that asks for an account) | asks (Alkass and its «sign in with Google», STARZPLAY, Thmanyah: heavy pages, the emulator may not survive them)
set -u; O=site-test; mkdir -p $O; A="timeout 25 adb"; P=app.drivecast.site; T0=$(date +%s)
timeout 180 adb install -r -g "$1" > $O/install.txt 2>&1; $A logcat -G 16M; $A logcat -c
shot() { timeout 20 adb exec-out screencap -p > $O/$1.png; echo "$(( $(date +%s) - T0 )) s shot $1"; }
key() { $A shell input keyevent "$@"; }
snd() { echo "$1: $($A shell dumpsys audio 2>/dev/null | grep -E "AudioPlaybackConfiguration" | grep -c "state:started") track(s) sounding" >> $O/sound.txt; }
go() { $A shell am force-stop $P; sleep 1; $A shell log -t DCS "=== $1"; $A shell "am start -n $P/.Main --es eps '$2' --ei i ${3:-0} --ei fb ${4:-0}" >> $O/start.txt 2>&1; }
save() { $A logcat -d -s DCS:V > $O/dcs.txt; $A logcat -d | grep -iE "AndroidRuntime|FATAL|GeckoSession|JavaScript Error" | tail -80 > $O/errors.txt; }
rep() { for _ in $(seq 1 $2); do echo -n "$1 "; done; }
if [ "$2" = mock ]; then
  node tools/mock.mjs > $O/mock.txt 2>&1 & sleep 1; M=http://10.0.2.2:8123
  CH='[{"url":"'$M'/live","name":"الرياضية 1","live":1,"site":"mock","sname":"قناة التجربة","press":["^الرياضية 1$"]},{"url":"'$M'/live","name":"الرياضية 2","live":1,"site":"mock","sname":"قناة التجربة","press":["^الرياضية 2$"]}]'
  go "sign in once" "$CH"; sleep 28; shot a1-asks; key 23; sleep 3; shot a2-hand; key 20 20 20; sleep 1; key 23; sleep 5; shot a3-login; key $(rep 19 19); sleep 1; shot a4-pointer; key 23; sleep 3; shot a5-keyboard
  key 22 22 23; key 21 23; sleep 1; key 20 20 20 20 23; sleep 1; shot a6-typed; key 4; sleep 1; key $(rep 20 8); key 23; sleep 2; key 23 23 23 23; sleep 1; shot a7-password; key 4; sleep 1; key $(rep 20 8); key 23; sleep 12; shot a8-signed; sleep 8; shot a9-plays; snd "after signing in"; sleep 12; shot a10-sound; snd "after the page silenced it twice"; key 23; sleep 2; shot a11-paused; key 23; sleep 2; key 20; sleep 2; shot a12-strip; key 21 23; sleep 12; shot a13-second; snd "second channel"; save
  go "again: still signed in" "$CH"; sleep 16; shot b1-again; snd "opened again"; save
  go "a match by its sides" '[{"url":"'$M'/today","name":"الهلال × النصر","live":1,"site":"mock","sname":"قناة التجربة","list":"a[href*=\"/m/\"]","want":[["الهلال","Al Hilal"],["النصر","Al Nassr"]]}]'; sleep 16; shot c1-match; snd "the match"; save
  go "no match named" '[{"url":"'$M'/today","name":"مباريات اليوم","live":1,"site":"mock","sname":"قناة التجربة","list":"a[href*=\"/m/\"]","want":[]}]'; sleep 22; shot d1-choose; key 21 23; sleep 9; shot d2-chosen; save
  H='[{"url":"'$M'/hard","name":"القناة الأولى","live":1,"site":"mock","sname":"قناة التجربة","press":["^القناة القديمة$"]}]'
  go "the page changed: by hand, once" "$H"; sleep 42; shot e1-lost; key 21; sleep 1; key 23; sleep 2; shot e2-hand; key 23; sleep 12; shot e3-his; snd "opened by hand"; save
  go "then by itself" "$H"; sleep 18; shot e4-learnt; snd "learnt"; save
  go "falls back to the list" "$H" 0 1; sleep 3; save
  tel() { $A shell "am broadcast -a app.drivecast.SITE_DO --es do '$1'" >> $O/start.txt 2>&1; sleep 1; }   # as DriveCast TV hands on what his phone sends
  go "signing in from the phone" '[{"url":"'$M'/login","name":"الرياضية 1","live":1,"site":"mock2","sname":"قناة التجربة"}]'; sleep 14; key 23; sleep 3; tel "m 0 -345"; tel t; sleep 2; shot g1-phone; tel "x phone@test.com"; tel tab; tel "x s3cret Pw"; sleep 1; shot g2-typed; tel enter; sleep 6; shot g3-in; save
elif [ "$2" = real ]; then
  EP=$(cat episode.txt)
  go "an episode of Shahid" '[{"url":"'$EP'#dcsite","name":"مسلسل · ح1","vod":1,"st":0}]'; for k in 1 2 3 4 5 6 7 8; do sleep 8; [ $((k%2)) = 0 ] && shot s$k; snd "shahid $((k*8)) s"; done; save
  go "Sharjah Sports (free, no account)" '[{"url":"https://maraya.sba.net.ae/live/2","name":"الشارقة الرياضية","live":1,"site":"sharjah","sname":"مرايا","free":1}]'; sleep 34; shot v1-sharjah; snd "sharjah 34 s"; sleep 10; shot v2-sharjah; snd "sharjah 44 s"; save
  go "KSA Sports 1" '[{"url":"https://www.aloula.sa/live/ksa-sports1","name":"السعودية الرياضية 1","live":1,"site":"ksa","sname":"الأولى","free":1}]'; sleep 34; shot v3-ksa; snd "ksa 34 s"; save
  go "Arryadia" '[{"url":"https://snrtlive.ma/arryadia","name":"الرياضية المغربية","live":1,"site":"snrt","sname":"SNRT","free":1}]'; sleep 34; shot v4-arryadia; snd "arryadia 34 s"; save
  go "Dubai Sports 1" '[{"url":"https://www.dubaiplus.net/epg?channel=702096936067","name":"دبي الرياضية 1","live":1,"site":"dubai","sname":"دبي+"},{"url":"https://www.dubaiplus.net/epg?channel=702096936079","name":"دبي الرياضية 2","live":1,"site":"dubai","sname":"دبي+"}]'; sleep 26; shot t1-dubai; key 23; sleep 4; shot t2-dubai-hand; save
elif [ "$2" = enter ]; then   # the sign-in pages themselves, as he meets them: Google's own window behind a site's button (typed into from the phone, never sent), and Dubai+'s form
  asked() { for _ in $(seq 1 45); do $A logcat -d -s DCS:I | tail -1 | grep -q "answer" && break; sleep 1; done; sleep 2; }
  tel() { $A shell "am broadcast -a app.drivecast.SITE_DO --es do '$1'" >> $O/start.txt 2>&1; sleep 1; }
  node tools/mock.mjs > $O/mock.txt 2>&1 & sleep 1
  go "Google's window" '[{"url":"http://10.0.2.2:8123/g","name":"الرياضية 1","live":1,"site":"mock3","sname":"قناة التجربة"}]'; asked; key 23; sleep 3; key 23; sleep 14; tel "x someone@example.com"; sleep 2; shot x1-typed; save
  go "Alkass: its sign-in page" '[{"url":"https://shoof.alkass.net/live-tv?ch=one","name":"الكأس 1","live":1,"site":"alkass","sname":"شووف الكأس"}]'; asked; key 23; sleep 8; shot x2-alkass; $A shell input tap 960 440; sleep 10; shot x3-alkass; save; sleep 8; shot x4-alkass; save
elif [ "$2" = asks ]; then
  go "Alkass 1" '[{"url":"https://shoof.alkass.net/live-tv?ch=one","name":"الكأس 1","live":1,"site":"alkass","sname":"شووف الكأس"}]'; sleep 16; shot u1-alkass; save; key 23; sleep 5; shot u3-alkass-hand; $A shell input tap 960 470; sleep 3; shot u4-google; sleep 8; shot u5-google; save
  go "AD Sports" '[{"url":"https://starzplay.com/ar/live","name":"أبوظبي الرياضية 1","live":1,"site":"starz","sname":"ستارزبلاي","press":["أبو ?ظبي الرياضية ?1|AD Sports ?1"]}]'; sleep 16; shot u2-starz; save
  go "Thmanyah, as the engine itself" '[{"url":"https://app.thmanyah.com/ar","name":"ثمانية","live":1,"site":"thmanyah","sname":"ثمانية","ua":"own","list":"a[href*=\"/live/\"]","want":[]}]'; sleep 34; shot w1-thmanyah; sleep 10; shot w2-thmanyah; save
fi
save; echo "$(( $(date +%s) - T0 )) s done"; exit 0
