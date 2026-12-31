// 🪑 THE OWNER'S RED LINE (29 Dec): his subscription is one person on one connection. An address that carries an account is opened by the player alone, for the channel being watched:
// nothing scans it, checks it, warms it, records it or opens it on a second screen. A change that breaks this does not get released.
const { chromium } = require('playwright'), path = require('path'), fs = require('fs'), R = f => fs.readFileSync(path.resolve(__dirname, '..', f), 'utf8');
const bad = [], ok = (c, t) => { if (!c) bad.push(t); }, H = { 'access-control-allow-origin': '*' };
// ---- the TV's own code
const dirs = ['app/src/main/java/app/drivecast/tv/', 'app/src/full/java/app/drivecast/tv/', 'app/src/lite/java/app/drivecast/tv/'], J = {};
for (const d of dirs) for (const f of fs.readdirSync(path.resolve(__dirname, '..', d))) J[d + f] = R(d + f);
const P = J[dirs[0] + 'PlayerActivity.java'], S = J[dirs[0] + 'Scan.java'], V = J[dirs[0] + 'VodActivity.java'];
const players = Object.keys(J).filter(f => /ExoPlayer\.Builder\(/.test(J[f])).map(f => path.basename(f)).sort().join();
ok(players === 'PlayerActivity.java,VodActivity.java', 'only the two players may open a stream: ' + players);
ok((P.match(/ExoPlayer\.Builder\(/g) || []).length === 1 && (V.match(/ExoPlayer\.Builder\(/g) || []).length === 1, 'one player each');
ok(/live != this\) give\(\)/.test(P) && /super\.onCreate\(b\); PlayerActivity\.give\(\)/.test(V), 'a new player: the one before lets go first');
ok(/player\.stop\(\); \} catch \(Throwable ignored\) \{ \} seatFree\(\); out = true;/.test(P) && /else siteClose\(\);/.test(P) && /static void give\(\) \{ siteClose\(\); giveOwn\(\); \}/.test(P), 'a broadcaster\'s page (31 Dec: a carrier like the others) and a channel: the one lets go before the other opens');
ok((S.match(/Iptv\.seat\(u\)/g) || []).length >= 3, 'the scan leaves the accounts out');
const I = J[dirs[0] + 'Iptv.java']; ok(/boolean EMU = .*ranchu/.test(I) && /boolean barred\(String url\) \{ return EMU && seat\(url\)/.test(I) && /m\.find\(\) \|\| barred\(url\)/.test(I) && /private void open\(\) \{[\s\S]{0,260}Iptv\.barred\(urls\[i\]\)/.test(P) && /Iptv\.barred\(/.test(V), 'the tests\' emulator (GitHub) never opens an account, nor asks its server');
ok(/if \(Iptv\.seat\(u\) \|\|/.test(P.slice(P.indexOf('warmNext = () ->'), P.indexOf('void warm(String'))), 'nothing of an account is warmed ahead');
for (const f in J) { ok(!/MediaRecorder|MediaMetadataRetriever|MediaExtractor|PreloadMediaSource|DownloadManager\.Request/.test(J[f]), f + ': opens media beside the player'); if (/Recorder\.java$/.test(f)) ok(!/openConnection|openStream|new URL\(/.test(J[f]), f + ' records again'); }
// ---- the page: an account's list, everything that runs by itself, then every check by hand
const NM = ['beIN SPORTS 1 HD', 'beIN SPORTS 2 HD', 'MBC 1', 'Oman Sports HD', 'Ana Syria', 'TV6 Algerie', 'Sudan Sport', 'Oman Live', 'Alkass One HD', 'AD Sports 1 HD'];
const L = '#EXTM3U\n' + NM.map((n, i) => `#EXTINF:-1 group-title="G",${n}\nhttp://acc.t:8080/${i % 2 ? 'live/' : ''}me/secret/${i}${i % 2 ? '.ts' : ''}\n`).join('') + '#EXTINF:-1 group-title="G",Open One\nhttp://open.t/x/index.m3u8\n';
// as on a TV: the page's stand-in bridge is not taken for a preview
const HOME = process.env.HOME_PAGE ? fs.readFileSync(process.env.HOME_PAGE, 'utf8') : R('app/src/main/assets/home/index.html'), PAGE = HOME.replace('const TV = window.TV || FAKE;', 'const TV = window.TV = { ...FAKE };'); ok(PAGE !== HOME, 'the bridge line moved');
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] });
  for (const q of ['', '?lite=1', '?gtv=1&lite=1']) {
    const n = q || 'full', cx = await b.newContext({ viewport: { width: 1920, height: 1080 } }), p = await cx.newPage(), net = []; p.on('pageerror', e => bad.push(n + ' page error: ' + e.message));
    await cx.route('**/*', r => { const u = r.request().url(); if (/home\/index\.html/.test(u)) return r.fulfill({ body: PAGE, contentType: 'text/html; charset=utf-8' }); if (u.startsWith('file:')) return r.continue(); if (/acc\.t/.test(u) && !/player_api|get\.php/.test(u)) net.push(u); if (u.includes('l.t/')) return r.fulfill({ body: L, headers: H }); return r.abort(); });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(1000);
    const o = await p.evaluate(async () => {
      const W = window, z = ms => new Promise(r => setTimeout(r, ms)), out = { scan: [], kick: [], play: [] }, T = Math.floor(Date.now() / 1000);
      TV.scanStart = j => { out.scan.push(...JSON.parse(j)); return true; }; TV.scanState = () => '{"r":{},"t":0}'; TV.kick = (j, n) => { out.kick.push(...JSON.parse(j)); setTimeout(() => W[n]({}), 5); }; TV.watchFull = (j, i) => out.play.push(JSON.parse(j)[i].url);
      const st0 = W.setTimeout; W.setTimeout = (f, ms, ...a) => st0(f, Math.min(ms || 0, 400), ...a);   // what waits a minute runs now
      OFFIN = { tod: 1 }; TV.siteVer = () => 6; TV.siteOpen = j => out.play.push('site ' + j);   // (a linked service: its pages are opened by the player alone too)
      setPref('m3u', 'http://l.t/a.m3u'); listsAt = 0; await loadLists(); await z(2500); out.n = ILIST.filter(c => /acc\.t/.test(c.url)).length;
      MLIST = [{ id: 'm1', home: { name: 'أ' }, away: { name: 'ب' }, league: { name: 'الدوري الإنجليزي' }, status: 'live', timestamp: T - 60, score: { home: 0, away: 0 }, channels: ['beIN SPORTS 1'] }]; try { await remindRun(); couchRows(); } catch (e) { out.e = String(e); }
      await z(800); out.auto = [...out.scan, ...out.kick, ...out.play].length;
      W.setTimeout = st0; scanAll(); scanList([...ILIST, { url: 'http://open.t/y/index.m3u8' }], 'x'); await lgCheck(); await z(300); out.lg = $('#ctxBody').textContent; return out;
    });
    const mine = l => l.filter(u => /acc\.t|^site[: ]|tod\.tv/.test(u));
    ok(o.n >= 9, n + ': the account\'s channels are in the list ' + o.n); ok(!o.e, n + ' ' + o.e);
    ok(!o.auto, n + ': something ran by itself ' + JSON.stringify([o.scan, o.kick, o.play]).slice(0, 300)); ok(!mine(o.scan).length && !mine(o.kick).length && !net.length, n + ': an account\'s channel was opened by a check ' + [...mine(o.scan), ...mine(o.kick), ...net].slice(0, 3));
    ok(o.scan.some(u => /open\.t/.test(u)), n + ': an open channel is still scanned by hand'); ok(/من قائمتك · OK يشغّلها/.test(o.lg) && !/الرابط ما يرد/.test(o.lg), n + ': the leagues\' card ' + o.lg.slice(0, 200)); await cx.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ seat');
})();
