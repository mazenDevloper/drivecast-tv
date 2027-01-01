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
  key 22 22 23; key 21 23; sleep 1; key 20 20 20 20 23; sleep 1; shot a6-typed; key 4; sleep 1; key $(rep 20 8); key 23; sleep 2; key 23 23 23 23; sleep 1; shot a7-password; key 4; sleep 1; key $(rep 20 8); key 23; sleep 12; shot a8-signed; sleep 8; shot a9-plays; snd "after signing in"; sleep 12; shot a10-sound; snd "after the page silenced it twice"; key 85; sleep 2; shot a11-paused; key 23; sleep 2; key 23; sleep 2; shot a12-list; key 4; sleep 1; $A shell input keyevent --longpress 23; sleep 2; shot a12-options; key 4; sleep 1; key 19; sleep 12; shot a13-second; snd "second channel"; save
  go "again: still signed in" "$CH"; sleep 16; shot b1-again; snd "opened again"; save
  go "a match by its sides" '[{"url":"'$M'/today","name":"الهلال × النصر","live":1,"site":"mock","sname":"قناة التجربة","list":"a[href*=\"/m/\"]","want":[["الهلال","Al Hilal"],["النصر","Al Nassr"]]}]'; sleep 16; shot c1-match; snd "the match"; save
  go "no match named" '[{"url":"'$M'/today","name":"مباريات اليوم","live":1,"site":"mock","sname":"قناة التجربة","list":"a[href*=\"/m/\"]","want":[]}]'; sleep 22; shot d1-choose; key 20 23; sleep 9; shot d2-chosen; save
  H='[{"url":"'$M'/hard","name":"القناة الأولى","live":1,"site":"mock","sname":"قناة التجربة","press":["^القناة القديمة$"]}]'
  go "the page changed: by hand, once" "$H"; sleep 42; shot e1-lost; key 20 23; sleep 2; shot e2-hand; key 23; sleep 12; shot e3-his; snd "opened by hand"; save
  go "then by itself" "$H"; sleep 18; shot e4-learnt; snd "learnt"; save
  go "falls back to the list" "$H" 0 1; sleep 3; save
  tel() { $A shell "am broadcast -a app.drivecast.SITE_DO --es do '$1'" >> $O/start.txt 2>&1; sleep 1; }   # as DriveCast TV hands on what his phone sends
  go "signing in from the phone" '[{"url":"'$M'/login","name":"الرياضية 1","live":1,"site":"mock2","sname":"قناة التجربة"}]'; sleep 14; key 23; sleep 3; tel "m 0 -345"; tel t; sleep 2; shot g1-phone; tel "x phone@test.com"; tel tab; tel "x s3cret Pw"; sleep 1; shot g2-typed; tel enter; sleep 6; shot g3-in; save
elif [ "$2" = guide ]; then   # 📖 (1 Jan) a guide of channels on one page: Dubai+'s way (a big «play»), and STARZPLAY's (tabs, forty channels, the first one plays by itself)
  node tools/mock.mjs > $O/mock.txt 2>&1 & sleep 1; M=http://10.0.2.2:8123; tel() { $A shell "am broadcast -a app.drivecast.SITE_DO --es do '$1'" >> $O/start.txt 2>&1; sleep 1; }; note() { $A shell log -t DCS "=== $1"; }
  D='[{"url":"'$M'/guide/g1?channel=1","name":"دبي الرياضية 1","live":1,"site":"gd","sname":"دليل","nudge":["img:Dsports_1_"],"mine":1},{"url":"'$M'/guide/g1?channel=2","name":"دبي الرياضية 2","live":1,"site":"gd","sname":"دليل","nudge":["img:Dsports_2_"],"mine":1}]'
  go "its big play" "$D"; sleep 17; shot h1-first; note "the next one, on the same page"; key 19; sleep 1; shot h2-to; sleep 8; shot h3-second; note "and back"; key 20; sleep 9; shot h4-back; save
  G='[{"url":"'$M'/guide/g2","name":"أبوظبي الرياضية 2","live":1,"site":"gs","sname":"دليل","press":["([أا]بو ?ظبي الرياضية|ad ?sports?) ?(2|٢)( |$)"],"mine":1},{"url":"'$M'/guide/g2","name":"أبوظبي الرياضية 1","live":1,"site":"gs","sname":"دليل","press":["([أا]بو ?ظبي الرياضية|ad ?sports?) ?(1|١)( |$)"],"mine":1}]'
  go "a channel far down" "$G"; sleep 24; shot h5-far; note "the other one"; key 19; sleep 10; shot h6-other; save
  S='[{"url":"'$M'/shoof?ch=one","name":"الكأس 1","live":1,"site":"gk","sname":"الكأس","same":"^الكأس ?1( hd)?$","mine":1},{"url":"'$M'/shoof?ch=two","name":"الكأس 2","live":1,"site":"gk","sname":"الكأس","same":"^الكأس ?2( hd)?$","mine":1},{"url":"'$M'/shoof?ch=three","name":"الكأس 3","live":1,"site":"gk","sname":"الكأس","same":"^الكأس ?3( hd)?$","mine":1}]'
  go "a channel by its address, its page names the others" "$S"; sleep 22; shot k1-first; note "its name there"; key 19; sleep 1; shot k2-to; sleep 7; shot k3-second; note "one more"; key 19; sleep 8; shot k4-third; save
  U=$(echo "$S" | sed 's/ch=\([a-z]*\)/ch=\1\&kind=bare/g; s/"gk"/"gb"/g'); go "the same with no names on it" "$U"; sleep 12; for q in one two three; do note "bare $q"; key 19; sleep 11; done; shot k5-bare; save
  T='[{"url":"'$M'/tvnow?kind=page","name":"beIN 2","live":1,"site":"gt","sname":"دليل","press":["^be ?in ?sports? ?2( ?hd)?$"],"mine":1},{"url":"'$M'/tvnow?kind=page","name":"beIN 3","live":1,"site":"gt","sname":"دليل","press":["^be ?in ?sports? ?3( ?hd)?$"],"mine":1}]'
  go "a channel that opens a page of its own" "$T"; sleep 20; shot k6-page; note "the next one, from there"; key 19; sleep 16; shot k7-next; save
  note "left, and opened again: the engine is still there"; key 4; sleep 1; key 4; sleep 4; $A shell dumpsys activity activities | grep -m2 "ResumedActivity" >> $O/start.txt; $A shell "am start -n $P/.Main --es eps '$S' --ei i 0" >> $O/start.txt 2>&1; sleep 9; shot k8-again; save
  X='[{"url":"'$M'/guide/g2","name":"قناة بلا اسم","live":1,"site":"gx","sname":"دليل","press":["^لا شيء$"],"mine":1}]'
  go "one it cannot know: by hand, once" "$X"; for _ in $(seq 1 40); do $A logcat -d -s DCS:I | sed '1,/=== one it cannot know/d' | grep -q answer && break; sleep 2; done; sleep 2; shot h7-asks; key 23; sleep 3; shot h8-hand; tel "m 465 -366"; tel t; sleep 9; shot h9-his; save
  go "then by itself" "$X"; sleep 20; shot h10-learnt; save
elif [ "$2" = real ]; then
  EP=$(cat episode.txt)
  go "an episode of Shahid" '[{"url":"'$EP'#dcsite","name":"مسلسل · ح1","vod":1,"st":0}]'; for k in 1 2 3 4 5 6 7 8; do sleep 8; [ $((k%2)) = 0 ] && shot s$k; snd "shahid $((k*8)) s"; done; save
  go "Sharjah Sports (free, no account)" '[{"url":"https://maraya.sba.net.ae/live/2","name":"الشارقة الرياضية","live":1,"site":"sharjah","sname":"مرايا","free":1}]'; sleep 34; shot v1-sharjah; snd "sharjah 34 s"; sleep 10; shot v2-sharjah; snd "sharjah 44 s"; save
  go "Idman TV (free, AzTV's own player)" '[{"url":"https://www.aztv.az/live-tv/player/idmantv","name":"إدمان","live":1,"site":"idman","sname":"AzTV","free":1}]'; sleep 30; shot v5-idman; snd "idman 30 s"; sleep 8; shot v6-idman; save
  go "KSA Sports 1" '[{"url":"https://www.aloula.sa/live/ksa-sports1","name":"السعودية الرياضية 1","live":1,"site":"ksa","sname":"الأولى","free":1}]'; sleep 34; shot v3-ksa; snd "ksa 34 s"; save
  go "Arryadia" '[{"url":"https://snrtlive.ma/arryadia","name":"الرياضية المغربية","live":1,"site":"snrt","sname":"SNRT","free":1}]'; sleep 34; shot v4-arryadia; snd "arryadia 34 s"; save
  go "Dubai Sports 1" '[{"url":"https://www.dubaiplus.net/epg?channel=702096936067","name":"دبي الرياضية 1","live":1,"site":"dubai","sname":"دبي+"},{"url":"https://www.dubaiplus.net/epg?channel=702096936079","name":"دبي الرياضية 2","live":1,"site":"dubai","sname":"دبي+"}]'; sleep 26; shot t1-dubai; key 23; sleep 4; shot t2-dubai-hand; save
elif [ "$2" = sure ]; then   # 🎯 (1 Jan, match day) never another channel or match than the one asked for, with the TV's own touch
  node tools/mock.mjs > $O/mock.txt 2>&1 & sleep 1; M=http://10.0.2.2:8123; note() { $A shell log -t DCS "=== $1"; }; N='"not":["دبي ريسنج 1","Dubai Racing 1","img:Racing_1_","img:Racing_2_","img:SamaTV_"'
  D='[{"url":"'$M'/mix?a=1","name":"دبي الرياضية 1","en":"Dubai Sports 1","live":1,"site":"gd","sname":"دليل","nudge":["img:Dsports_1_"],'$N',"img:Dsports_2_","Dubai Sports 2"],"mine":1},{"url":"'$M'/mix?a=1","name":"دبي الرياضية 2","en":"Dubai Sports 2","live":1,"site":"gd","sname":"دليل","nudge":["img:Dsports_2_"],'$N',"img:Dsports_1_","Dubai Sports 1"],"mine":1}]'
  go "Dubai Sports 1, racing plays by itself" "$D"; for k in 1 2 3 4 5 6; do sleep 3; shot n1-$k; done; snd "Dubai Sports 1"; note "Dubai Sports 2, on the same page"; key 19; sleep 10; shot n2-second; save
  G='[{"url":"'$M'/mix?kind=ad","name":"أبوظبي الرياضية 2","en":"AD Sports 2","live":1,"site":"gs","sname":"دليل","press":["([أا]بو ?ظبي الرياضية|ad ?sports?) ?(2|٢)( |$)"],"not":["AD Sports 1"],"mine":1}]'
  go "AD Sports 2, the news plays by itself" "$G"; for k in 1 2 3 4 5; do sleep 3; shot n3-$k; done; save
  go "racing whatever is pressed" "$(echo "$D" | sed 's/mix?a=1/mix?kind=stuck/g; s/"gd"/"gq"/g')"; sleep 32; shot n4-stuck; snd "stuck (must be 0)"; save
  L='"live":1,"site":"gm","sname":"مباريات","list":"a[href*=\"/day/live/\"]","want":[["الأهلي","الأهلي السعودي","Al-Ahli Saudi FC"],["نيوم","NEOM SC"]],"mine":1'
  go "Neom x Al-Ahli" '[{"url":"'$M'/day","name":"نيوم × الأهلي",'"$L"'}]'; sleep 18; shot n5-match; snd "the match"; save
  go "Neom x Al-Ahli, not there" '[{"url":"'$M'/day?gone=1","name":"نيوم × الأهلي",'"$L"'}]'; sleep 24; shot n6-gone; snd "not there (must be 0)"; save
  go "its address is another match now" '[{"url":"'$M'/day/live/neom-vs-al-ahli-303?now=al-nassr-vs-al-hilal-301","page":"'$M'/day?gone=1","direct":1,"name":"نيوم × الأهلي",'"$L"'}]'; sleep 30; shot n7-moved; snd "another match (must be 0)"; save
elif [ "$2" = handy ]; then   # his own hand on a long guide: down its list with CH-, a channel pressed, BACK, kept, and the next time by itself
  node tools/mock.mjs > $O/mock.txt 2>&1 & sleep 1; M=http://10.0.2.2:8123; H='[{"url":"'$M'/handy","name":"قناة بعيدة","live":1,"site":"hd","sname":"دليل","press":["^لا توجد هنا$"],"mine":1}]'
  go "by hand, far down" "$H"; for _ in $(seq 1 60); do $A logcat -d -s DCS:V | grep -q answer && break; sleep 1; done; sleep 2; shot y1-lost; key 23; sleep 2; key $(rep 21 38); sleep 1; shot y2-hand; key 166; sleep 2; key 166; sleep 2; shot y3-up; key 167; sleep 2; shot y3a-down; key 23; sleep 5; shot y4-pressed; key 4; sleep 10; shot y5-kept; save
  go "the next time" "$H"; sleep 14; shot y6-again; save
elif [ "$2" = after ]; then   # (1 Jan, 06:17: «فيه شي يعيق القنوات») what the player still holds of the TV once it was left: the video decoder, the memory, the processor, the network
  held() { { echo "## $1"; $A shell dumpsys media.resource_manager | sed -n '/Processes:/,$p' | head -60; echo "-- processes"; $A shell ps -A -o PID,RSS,STAT,NAME | grep "drivecast"; echo "-- cpu"; $A shell top -b -n 2 -d 2 | grep drivecast; echo "-- frozen"; $A shell dumpsys activity processes | grep -iE "drivecast.*(frozen|cached)|isFrozen=true" | head; echo "-- memory"; $A shell cat /proc/meminfo | head -3; } >> $O/held.txt 2>&1; }
  held "before"; go "Sharjah" '[{"url":"https://maraya.sba.net.ae/live/2","name":"الشارقة الرياضية","live":1,"site":"sharjah","sname":"مرايا","free":1}]'; sleep 32; shot z1; held "while it plays"; key 4; sleep 1; key 4; sleep 4; shot z2; held "5 s after leaving"; sleep 20; held "30 s after leaving"; sleep 60; held "90 s after leaving"; save
elif [ "$2" = ep ]; then   # a series on the page of the one who gives it, watched as an episode of ours: the poster until it comes, OK, ◀▶, ▲▼, its options, and where it stopped told to the home
  L=$(cat episodes.json); $A logcat -c; until_() { for _ in $(seq 1 40); do $A logcat -d -s DCS:V | sed "1,/=== $1/d" | grep -q "$2" && break; sleep 1; done; };
  $A shell log -t DCS "=== one"; $A shell am force-stop $P; $A shell "am start -n $P/.Main --es eps '$L' --ei i 0" >> $O/start.txt 2>&1; sleep 1; shot e1-first; sleep 5; shot e2-poster; until_ one "playing\|plays"; sleep 1; shot e3-comes; snd "the first episode"; sleep 14; shot e4-on; snd "14 s later"
  key 23; sleep 1; shot e5-paused; snd "paused"; key 23; sleep 2; key 22; sleep 0.3; key 22; sleep 0.3; key 22; sleep 0.4; shot e6-wind; sleep 7; shot e7-after; snd "after winding"
  $A shell log -t DCS "=== two"; key $(rep 22 18); shot f1-end; until_ two "open "; sleep 1; shot f2-next; until_ two "plays 0"; sleep 7; shot f3-on; snd "the second, by itself at the end of the first"; hold23() { $A shell input keyevent --longpress 23; }; hold23; sleep 1; shot f4-options; key 4; sleep 1; shot f5
  key 19; $A shell log -t DCS "=== three"; until_ three "answer"; sleep 0.5; shot g1-vip; key 19; $A shell log -t DCS "=== four"; until_ four "plays"; sleep 6; shot g2-fourth; snd "the fourth"; key 19; sleep 1; shot g3-last; key 20; sleep 2; shot g4-back; key 4; sleep 2; shot g5-left; save
elif [ "$2" = check ]; then   # «تأكد منها كلها»: made-up services one is signed in to, and two real ones (nobody is signed in to them here), one after the other in one go (not Alkass: its sign-in page is more than this emulator's drawing can bear); then what was found
  node tools/mock.mjs > $O/mock.txt 2>&1 & sleep 1; M=http://10.0.2.2:8123; LK() { echo '{"live":1,"link":1,"check":1,"site":"'$1'","sname":"'$2'","name":"'$2'","url":"'$3'","page":"'$4'"}'; }
  go "signed in" '[{"live":1,"link":1,"site":"pay","sname":"قناة الدفع","name":"x","url":"'$M'/ar/code?c=1","page":"'$M'/ar/sports/football","list":"a[href*=\"/sports/\"][href*=\"-vs-\"]","want":[]}]'; sleep 45; shot c0; save
  go "all of them" "[$(LK pay 'قناة الدفع' $M/ar/sign-in $M/ar/sports/football),$(LK dubai 'دبي+' https://www.dubaiplus.net/epg?channel=702096936067 https://www.dubaiplus.net/epg?channel=702096936067),$(LK ad ستارزبلاي https://starzplay.com/ar https://starzplay.com/ar/live),$(LK me 'قناتي' $M/ar/me $M/ar/me)]"; sleep 6; shot c1; sleep 22; shot c2
  for _ in $(seq 1 90); do [ "$($A logcat -d -s DCS:I | sed '1,/=== all of them/d' | grep -c answer)" -ge 4 ] && break; sleep 2; done; sleep 2; shot c3; key 20 20; sleep 1; shot c4; key 23; sleep 8; shot c5; save
elif [ "${2%-*}" = seek ]; then   # an episode from where he stopped, moved far ahead, back, and many times one after the other: does the page's player follow?
  L=$(sed 's/"st": 0/"st": 1500000/' episodes.json); note() { $A shell log -t DCS "=== $1"; }; go "from the 25th minute" "$L"; sleep 42; shot k1-from; snd "from the 25th minute"
  note "nine minutes on"; key $(rep 22 6); sleep 1; shot k2-on; sleep 16; shot k3-on; snd "nine minutes on"; note "back"; key $(rep 21 5); sleep 16; shot k4-back; snd "back"; note "held"; $A shell "for k in 1 2 3 4 5 6 7 8 9 10; do input keyevent 22; sleep 0.15; done"; sleep 18; shot k5-held; snd "ten taps with a pause between"; note "to the end"; key $(rep 22 14); sleep 24; shot k6-end; save
elif [ "$2" = enter ]; then   # the sign-in pages themselves, as he meets them: Google's own window behind a site's button (typed into from the phone, never sent), and Dubai+'s form
  asked() { for _ in $(seq 1 45); do $A logcat -d -s DCS:I | tail -1 | grep -q "answer" && break; sleep 1; done; sleep 2; }
  tel() { $A shell "am broadcast -a app.drivecast.SITE_DO --es do '$1'" >> $O/start.txt 2>&1; sleep 1; }
  node tools/mock.mjs > $O/mock.txt 2>&1 & sleep 1
  go "Google's window" '[{"url":"http://10.0.2.2:8123/g","name":"الرياضية 1","live":1,"site":"mock3","sname":"قناة التجربة"}]'; asked; key 23; sleep 3; key 23; sleep 14; tel "x someone@example.com"; sleep 2; shot x1-typed; save
  go "Alkass: its sign-in page" '[{"url":"https://shoof.alkass.net/live-tv?ch=one","name":"الكأس 1","live":1,"site":"alkass","sname":"شووف الكأس"}]'; asked; key 23; sleep 8; shot x2-alkass; $A shell input tap 960 440; sleep 10; shot x3-alkass; save; sleep 8; shot x4-alkass; save
elif [ "$2" = paid ]; then   # a service one pays for (made up): his account linked once, from the phone; then a match on its own page, by its two sides; its address changed since: looked for
  node tools/mock.mjs > $O/mock.txt 2>&1 & sleep 1; M=http://10.0.2.2:8123; LS='"list":"a[href*=\"/sports/\"][href*=\"-vs-\"]"'; R=/ar/sports/football/premier-league/regular-season
  tel() { $A shell "am broadcast -a app.drivecast.SITE_DO --es do '$1'" >> $O/start.txt 2>&1; sleep 1; }
  go "his account linked" '[{"url":"'$M'/ar","page":"'$M'/ar/sports/football","name":"ربط الحساب","live":1,"link":1,"site":"tod","sname":"قناة الدفع",'"$LS"',"want":[]}]'; sleep 2; shot p0-coming; sleep 16; shot p1-link; key 23; sleep 2; shot p2-form; tel "m 0 -330"; tel t; sleep 1; tel "x someone@example.com"; tel tab; tel "x 123456"; sleep 1; shot p3-typed; tel enter; sleep 9; shot p4-in; sleep 9; shot p5-check; sleep 14; shot p6-done; save
  IT() { echo '[{"url":"'$1'","page":"'$M'/ar/sports/football","direct":1,"name":"فولهام × أرسنال","live":1,"site":"tod","sname":"قناة الدفع",'"$LS"',"want":[["فولهام","Fulham"],["آرسنال","Arsenal"]]}]'; }
  go "a match on its own page" "$(IT $M$R/fulham-vs-arsenal-5051592)"; sleep 24; shot q1-match; snd "its match"; save
  go "its address changed" "$(IT $M/gone/x-vs-y-1)"; sleep 58; shot q2-found; snd "found again"; save
  N='[{"url":"'$M$R'/nottingham-forest-vs-wolverhampton-wanderers-5051700","page":"'$M'/ar/sports/football","direct":1,"name":"نوتنجهام × ولفرهامبتون","live":1,"site":"tod3","sname":"قناة الدفع","wait":24,'"$LS"',"want":[["نوتنجهام فورست"],["ولفرهامبتون"]]}]'
  go "a «watch» of its own words: by hand, once (his list behind)" "$N" 0 1; sleep 34; shot s1-ask; key 23; sleep 2; shot s2-hand; key 23; sleep 11; shot s3-his; snd "by hand"; save
  go "then by itself" "$N" 0 1; sleep 22; shot s4-learnt; snd "learnt"; save
elif [ "$2" = theirs ]; then   # TOD and Thmanyah as they answer the test's network (the United States): what is said to him, and what the list gives
  go "TOD" '[{"url":"https://www.tod.tv/ar/sports/football","name":"TOD","live":1,"site":"tod","sname":"TOD","list":"a[href*=\"/sports/\"][href*=\"-vs-\"]","want":[]}]'; sleep 24; shot r1-tod; save
  go "Thmanyah" '[{"url":"https://app.thmanyah.com/ar","name":"ثمانية","live":1,"site":"thmanyah","sname":"ثمانية","ua":"own","list":"a[href*=\"/live/\"]","want":[["كذا"],["كذا كذا"]]}]'; sleep 40; shot r2-thmanyah; save
  go "Thmanyah: linking" '[{"url":"https://app.thmanyah.com/ar","page":"https://app.thmanyah.com/ar","name":"ثمانية","live":1,"link":1,"site":"thmanyah","sname":"ثمانية","ua":"own","list":"a[href*=\"/live/\"]","want":[]}]'; sleep 26; shot r3-thmanyah-link; sleep 6; shot r4-thmanyah-link; save
elif [ "${2%-*}" = tod ]; then   # TOD's own pages as a visitor meets them (no account, nothing sent): its sign-in, a match before its hour, its channels
  LS='"list":"a[href*=\"/sports/\"][href*=\"-vs-\"]"'; tel() { $A shell "am broadcast -a app.drivecast.SITE_DO --es do '$1'" >> $O/start.txt 2>&1; sleep 1; }
  go "TOD: a match of tomorrow" '[{"url":"https://www.tod.tv/ar/sports/football","page":"https://www.tod.tv/ar/sports/football","name":"ليدز × إيفرتون","live":1,"site":"tod","sname":"TOD","wait":26,'"$LS"',"want":[["ليدز يونايتد","Leeds United"],["إيفرتون","Everton"]]}]'; sleep 32; shot r1-match; sleep 24; shot r2-match; save
  go "TOD: its sign-in" '[{"url":"https://www.tod.tv/ar/sign-in","page":"https://www.tod.tv/ar/sports/football","name":"ربط","live":1,"link":1,"site":"tod","sname":"TOD",'"$LS"',"want":[]}]'; sleep 22; shot r3-signin; tel "x someone@example.com"; sleep 2; shot r4-typed; save
  go "TOD: its channels" '[{"url":"https://www.tod.tv/ar/live","name":"قنوات","live":1,"site":"tod2","sname":"TOD","wait":20}]'; sleep 34; shot r5-live; save
elif [ "$2" = thm ]; then   # Thmanyah: is a match's page before it begins the same number as its live one?
  T() { echo '[{"url":"'$1'","name":"ثمانية","live":1,"site":"thm'$2'","sname":"ثمانية","ua":"own","wait":18,"free":1}]'; }
  go "a match of yesterday by /match/" "$(T https://app.thmanyah.com/ar/match/9z626iz97an3l1ouhph1c8t90 1)"; sleep 40; shot w1; save
  go "the same by /live/" "$(T https://app.thmanyah.com/ar/live/9z626iz97an3l1ouhph1c8t90 2)"; sleep 40; shot w2; save
  go "today's by its two sides" '[{"url":"https://app.thmanyah.com/ar","page":"https://app.thmanyah.com/ar","name":"ضمك × الجبلين","live":1,"site":"thm3","sname":"ثمانية","ua":"own","wait":20,"list":"a[href*=\"/live/\"],a[href*=\"/match/\"]","want":[["ضمك"],["الجبلين"]]}]'; sleep 60; shot w3; save
elif [ "$2" = asks ]; then
  go "Alkass 1" '[{"url":"https://shoof.alkass.net/live-tv?ch=one","name":"الكأس 1","live":1,"site":"alkass","sname":"شووف الكأس"}]'; sleep 16; shot u1-alkass; save; key 23; sleep 5; shot u3-alkass-hand; $A shell input tap 960 470; sleep 3; shot u4-google; sleep 8; shot u5-google; save
  go "AD Sports" '[{"url":"https://starzplay.com/ar/live","name":"أبوظبي الرياضية 1","live":1,"site":"starz","sname":"ستارزبلاي","press":["أبو ?ظبي الرياضية ?1|AD Sports ?1"]}]'; sleep 16; shot u2-starz; save
  go "Thmanyah, as the engine itself" '[{"url":"https://app.thmanyah.com/ar","name":"ثمانية","live":1,"site":"thmanyah","sname":"ثمانية","ua":"own","list":"a[href*=\"/live/\"]","want":[]}]'; sleep 34; shot w1-thmanyah; sleep 10; shot w2-thmanyah; save
fi
save; echo "$(( $(date +%s) - T0 )) s done"; exit 0
