// 🔁 (asked 28 Dec) ▲▼ after a match's card go round its carriers only; the Mi's cards: the Omani league, the named clubs, the rest of your teams, then every other live match;
// «مباشر» on the home's channels with a match on now; the bare «bein 1 · 2 · 3» off the home.
const { chromium } = require('playwright'), path = require('path');
const T = Math.floor(Date.now() / 1000), H = { 'access-control-allow-origin': '*' };
const CH = ['bein 1 HD', 'bein 2', 'BEIN 3 FHD', 'beIN SPORTS 4K', 'beIN SPORTS 1 SD', 'beIN SPORTS 1 FHD', 'beIN SPORTS 1 HD', 'beIN SPORTS 2 HD', 'beIN SPORTS 3 HD', 'Oman Sports HD', 'Alkass One HD', 'AD Sports 1 HD', 'Dubai Sports 1 HD', 'MBC 1 HD', 'Rotana Cinema', 'Star Sport 1'];
const m3u = (l, h) => '#EXTM3U\n' + l.map((n, i) => `#EXTINF:-1 group-title="G",${n}\nhttp://${h}${i}.t/live/${i}.ts\n`).join('');
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [], ok = (c, t) => { if (!c) bad.push(t); };
  for (const q of ['', '?gtv=1&lite=1']) {
    const n = q || 'full', cx = await b.newContext({ viewport: { width: 1920, height: 1080 } }), p = await cx.newPage(); p.on('pageerror', e => bad.push(n + ' page error: ' + e.message));
    await cx.route('**/*', r => { const u = r.request().url(); if (u.startsWith('file:')) return r.continue(); if (u.includes('l.t/')) return r.fulfill({ body: m3u(CH, 'h'), headers: H }); return r.abort(); });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(1200);
    const o = await p.evaluate(async ({ q, T, STORE }) => {
      const W = window, z = ms => new Promise(r => setTimeout(r, ms)), out = {}; W.__w = []; TV.watchFull = (j, i) => W.__w.push([JSON.parse(j), i]); TV.kick = undefined;
      setPref('m3u', 'http://l.t/a.m3u'); if (!q) { setPref('mode', 'couch'); uiApply(); homeLayout(); } listsAt = 0; await loadLists(); await z(300);
      if (q) { TV.m3uFind = (u, re, max, cb) => setTimeout(() => W[cb](new RegExp(re, 'i').test('Alkass Two HD') ? STORE : '#EXTM3U'), 30); HOMEC = await homeBuild([]); GTVSIG = ''; }
      const mk = (i, h, a, lg, st, ts, ch, x) => ({ id: 'm' + i, home: { name: h }, away: { name: a }, league: { name: lg }, status: st, timestamp: ts, score: { home: 1, away: 0 }, elapsed: 20, channels: ch || [], ...x });
      MLIST = [mk(0, 'نيوكاسل', 'مانشستر سيتي', 'الدوري الإنجليزي', 'live', T - 1200, ['beIN SPORTS 1']), mk(1, 'إشبيلية', 'فالنسيا', 'الدوري الإسباني', 'live', T - 1300, ['beIN SPORTS 3', 'Alkass 1', 'Alkass 2']), mk(2, 'جنوى', 'بارما', 'الدوري الإيطالي', 'live', T - 1000, ['AD Sports 1']),
        mk(3, 'أرسنال', 'فولهام', 'الدوري الإنجليزي', 'upcoming', T + 1000, ['beIN SPORTS 2'], { mine: 1 }), mk(4, 'السد', 'الريان', 'الدوري القطري', 'upcoming', T + 6000, ['Alkass 1']), mk(5, 'ايفرتون', 'تشيلسي', 'الدوري الإنجليزي', 'upcoming', T + 7000, ['beIN SPORTS 1']), mk(6, 'السيب', 'النصر', 'دوري عمانتل', 'upcoming', T + 9000),
        mk(7, 'الأهلي', 'الزمالك', 'الدوري المصري', 'upcoming', T + 500), mk(8, 'الأهلي', 'الفتح', 'الدوري السعودي', 'upcoming', T + 8000), mk(9, 'العين', 'الوصل', 'دوري أدنوك للمحترفين', 'live', T - 600, ['AD Sports 1']), mk(10, 'إنتر ميلان', 'تورينو', 'الدوري الإيطالي', 'upcoming', T + 400), mk(11, 'النصر', 'الهلال', 'الدوري السعودي', 'upcoming', T + 450), mk(12, 'ميلان', 'روما', 'الدوري الإيطالي', 'upcoming', T + 7500)];
      DAYM = MLIST; DAYM.at = Date.now() + 1e9; MTAB = 'all'; couchRows(); if (q) gtvUi(); await z(200); const row = document.querySelector(q ? '#g-cm' : '#s-cm');
      out.fav = MLIST.map(favTeam).map(x => x ? 1 : 0).join(''); out.order = dayCards().cmS.map(c => (/data-dm="(d\d+)"/.exec(c.html) || [])[1]).filter(Boolean).map(dmI); out.fcard = FAVS.map(m => MLIST.indexOf(m)); out.my = MYLIVE.map(m => MLIST.indexOf(m) + (liveNow(m) ? '' : '!')); out.nm = MLIST.map(m => gtvName(m) + ' < ' + mChannels(m).slice(0, 4).join('/'));
      out.home = [...document.querySelectorAll('#g-fav .gch')].map(x => [x.querySelector('span').textContent, !!x.querySelector('.glv')]);
      const play = async i => { W.__w = []; const el = [...row.querySelectorAll('[data-dm]')].find(x => dmI(x.dataset.dm) === i), t0 = performance.now(); el ? el.click() : playMatch(i); for (let k = 0; k < 60 && !W.__w.length; k++) await z(50); const w = W.__w[0]; if (!w) return null; const R = w[0][w[1]].ring || 0, mk0 = w[0][0].mk, n = w[0].slice(0, R).filter(x => x.mk === mk0).length, heads = w[0].slice(0, R).filter((x, k, a) => !k || x.mk !== a[k - 1].mk); return { ring: R, mts: heads.map(x => x.mt), uniq: new Set(heads.map(x => x.mk)).size, dupe: heads.length - new Set(heads.map(x => x.url)).size, i: w[1], n, rk: w[0][w[1]].rk, all: w[0].length, l: w[0].slice(0, n).map(x => x.name), next: (w[0][n] || {}).name, mt: w[0][0].mt, ms: Math.round(performance.now() - t0) }; };
      await ownIxRun(); await warmNames(); out.hc = q ? HOMEC.filter(c => k1N(c.name) === 'bein 1').map(c => c.name) : ''; out.a = await play(0); out.b = await play(1); return out;
    }, { q, T, STORE: '#EXTM3U\n#EXTINF:-1 group-title="K",Alkass Two HD\nhttp://s1.t/k2.ts\n' });
    console.log(n, JSON.stringify(o));
    ok(o.fav === '0000111011001', n + ': the clubs ' + o.fav);
    ok(o.a && o.a.i === 0 && o.a.rk === 'm' && o.a.l.length >= 2 && /^beIN SPORTS 1 F?HD$/.test(o.a.l[0]) && o.a.l.every(x => /1/.test(x) && !/4k/i.test(x)) && o.a.all > o.a.n, n + ': one carrier → its own copies ' + JSON.stringify(o.a));
    ok(o.b && o.b.rk === 'm' && o.b.l.join() === (q ? 'beIN SPORTS 3 HD,Alkass One HD,Alkass Two HD' : 'beIN SPORTS 3 HD,Alkass One HD'), n + ': the carriers ' + JSON.stringify(o.b));
    for (const x of [o.a, o.b]) ok(x && x.mts.length >= 3 && x.uniq === x.mts.length && !x.dupe && x.ring > x.mts.length, n + ': ▲▼ the matches on now, each once with its carriers ' + JSON.stringify(x));
    if (q) { ok(o.order.join() === '6,12,8,3,1,0,2,10,11,7' && o.fcard.join() === '4,5' && o.my.join() === '9', n + ': the order ' + o.order + ' · cards ' + o.fcard + ' · above ' + o.my); ok(!o.home.some(x => /^be ?in \d/i.test(x[0])) && ['1', '2', '3'].every(k => o.home.some(x => x[0] === 'beIN SPORTS ' + k)), n + ': the bare beIN ' + JSON.stringify(o.home));
      const on = o.home.filter(x => x[1]).map(x => x[0]).sort().join(); ok(on === 'AD Sports 1,Alkass One,beIN SPORTS 1,beIN SPORTS 3', n + ': «مباشر» on ' + on); }
    if (process.env.SHOT) { await p.screenshot({ path: process.env.SHOT + (q.replace(/\W/g, '') || 'full') + '.png' }); } await cx.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ ring');
})();
