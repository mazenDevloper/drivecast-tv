// ⚽🎞️ (asked 26 Dec) the live matches' card leads the row and «الشاشات» is in the last one; OK plays the live matches one each (▲▼ go round them); the commentator on
// the cards; the links looked at once as a match starts, a dead one replaced; a series completed from Shahid's list, those episodes opening in Shahid's app.
const { chromium } = require('playwright'), path = require('path');
const T = Math.floor(Date.now() / 1000), J = o => ({ body: JSON.stringify(o), contentType: 'application/json', headers: { 'access-control-allow-origin': '*' } });
const CH = ['beIN SPORTS 1 HD', 'beIN SPORTS 1 FHD', 'beIN SPORTS 2 HD', 'beIN SPORTS 3 HD', 'Oman Sports HD', 'MBC 1 HD'];
const M3U = '#EXTM3U\n' + CH.map((n, i) => `#EXTINF:-1 group-title="G",${n}\nhttp://h${i}.t/live/${i}.ts\n`).join('') + [1, 2, 3, 5].map(e => `#EXTINF:-1 group-title="مسلسلات",شجر الحور الحلقة ${e}\nhttp://h.t/series/s/${e}.mp4\n`).join('');
const COMM = { t: T, d: '', m: [['نيوكاسل', 'مانشستر سيتي', 'BEIN SPORTS 1', 'علي سعيد الكعبي'], ['إيفرتون', 'سندرلاند', 'BEIN SPORTS 3', 'محمد بركات']] };
const EPS = { success: true, productList: { hasMore: false, products: [1, 2, 3, 4, 5, 6, 7].map(n => ({ id: n, number: n, title: 'ح' + n, productUrl: { url: 'https://shahid.mbc.net/ar/player/episodes/x/id-' + n }, pricingPlans: [{ type: n < 5 ? 'AVOD' : 'SVOD' }] })) } };
(async () => {
  const b = await chromium.launch(), bad = [], ok = (c, t) => { if (!c) bad.push(t); };
  for (const q of ['', '?gtv=1&lite=1', '?lite=1']) {
    const series = q === '?lite=1', cx = await b.newContext({ viewport: { width: 1920, height: 1080 } }), p = await cx.newPage(); p.on('pageerror', e => bad.push(q + ' page error: ' + e.message));
    await cx.route('**/*', r => { const u = r.request().url(); if (u.startsWith('file:')) return r.continue(); if (u.includes('l.t/')) return r.fulfill({ body: M3U, headers: { 'access-control-allow-origin': '*' } }); if (/comm\.json/.test(u)) return r.fulfill(J(COMM)); if (/product\/playlist/.test(u)) return r.fulfill(J(EPS)); return r.abort(); });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(1200);
    const o = await p.evaluate(async ({ q, T, series }) => {
      const W = window; W.__w = []; TV.watchFull = (j, i) => W.__w.push([JSON.parse(j), i]); TV.link = u => W.__link = u; TV.vod = (j, i) => W.__vod = [JSON.parse(j), i];
      setPref('m3u', 'http://l.t/a.m3u'); if (series) setPref('mode', 'series'); else if (!q) { setPref('mode', 'couch'); uiApply(); homeLayout(); } listsAt = 0; await loadLists();
      if (series) {
        SHC = [{ k: 's', t: 'شجر الحور', n: shNorm('شجر الحور'), pl: '77', sn: 3, u: 'https://shahid.mbc.net/x' }]; APPS = [{ pkg: 'net.mbc.shahidTV', label: 'Shahid' }];
        shWeb = () => true; const r = SER.find(x => /شجر/.test(x.title)); if (!r) return { err: 'no series' }; serOpen(String(SER.indexOf(r))); await new Promise(z => setTimeout(z, 900));
        const eps = r.eps.map(x => x.s + ':' + x.e + (x.sh ? 's' : '')), btn = [...document.querySelectorAll('.sere button')].map(x => x.textContent), head = document.querySelector('#serV small').textContent;
        document.querySelectorAll('.sere button')[0].click(); await new Promise(z => setTimeout(z, 50)); const free = W.__w.pop(), none = W.__vod; if (free) vodPos(free[0][0].url, 6e5, 27e5); const kept = (SERW[r.key] || {}).e;
        serOpen(String(SER.indexOf(r))); await new Promise(z => setTimeout(z, 200)); [...document.querySelectorAll('.sere button')].find(x => /٥/.test(x.textContent)).click(); await new Promise(z => setTimeout(z, 50)); const vod = W.__vod;
        serOpen(String(SER.indexOf(r))); await new Promise(z => setTimeout(z, 200)); [...document.querySelectorAll('.sere button')].find(x => /٤/.test(x.textContent)).click(); await new Promise(z => setTimeout(z, 100));
        const four = W.__w.pop(), link = W.__link; shWeb = () => false; SITEON = true; TV.sitePlay = (j, i) => W.__s = [JSON.parse(j), i]; serPlay(r, r.eps[1], 7e4); const own = W.__s && [W.__s[1], W.__s[0].length, W.__s[0][1].st, W.__link || '', W.__w.length].join(); { SERIDX.clear(); delete SERW[r.key]; SET.sitelast = JSON.stringify({ url: W.__s[0][1].url, pos: 9e4, dur: 27e5, at: 5e12 }); siteLast(); const a = SERW[r.key] || {}; SET.sitelast = JSON.stringify({ url: W.__s[0][0].url, pos: 1e4, dur: 27e5, at: 4e12 }); siteLast(); W.__back = [a.e, a.pos, (SERW[r.key] || {}).e].join(); } SITEON = false; serPlay(r, r.eps[0], 0); const app = W.__link; APPS = []; W.__vod = null; serPlay(r, r.eps[0], 0); const plain = W.__vod && W.__vod[0].length; return { back: W.__back, own, app, plain, eps, btn, head, vod: vod && vod[0].length, link, none: !none, kept, free: free && [free[1], free[0].map(x => x.url.replace(/.*id-/, '') + (x.alts || []).length + x.vod).join()], four: four && four[1] };
      }
      const mk = (i, h, a, st, ts, ch) => ({ id: 'm' + i, home: { name: h }, away: { name: a }, league: { name: 'الدوري الإنجليزي' }, status: st, timestamp: ts, score: { home: 1, away: 0 }, elapsed: 20, channels: [ch] });
      MLIST = [mk(1, 'نيوكاسل', 'مانشستر سيتي', 'live', T - 1200, 'beIN SPORTS 1'), mk(2, 'إيفرتون', 'سندرلاند', 'live', T - 1300, 'beIN SPORTS 3'), mk(3, 'فولهام', 'برايتون', 'upcoming', T + 30, 'beIN SPORTS 2')]; DAYM = MLIST; DAYM.at = Date.now() + 1e9; MTAB = 'all';
      commAt = 0; COMM = null; await loadComm(); couchRows(); const row = document.querySelector(q ? '#g-cm' : '#s-cm'), cards = [...row.querySelectorAll('.f')];
      const last = q ? [...document.querySelectorAll('#gtv .grow, #g-upd')].filter(r => r.querySelector('.f')).pop() : document.querySelector('#s-scr');
      const out = { first: cards[0].dataset.act, html: row.innerHTML, scrIn: !!row.querySelector('.scrcard'), scrLast: !!(last && last.querySelector('.scrcard')) };
      cards[0].click(); await new Promise(z => setTimeout(z, 700)); const w = W.__w[0]; out.play = w && { i: w[1], l: w[0].slice(0, 3).map(x => [x.name, x.mt || '', x.cm || '', x.ring || 0, (x.alts || []).length]) };
      return out;
    }, { q, T, series });
    if (series) { ok(!o.err && o.eps.join() === '1:1,1:2,1:3,1:4s,1:5,1:6s,1:7s', 'series: episodes ' + JSON.stringify(o)); ok(o.vod === 4, 'series: the player got ' + o.vod + ' episodes, not the 4 of the list'); ok(o.none && o.free && o.free[0] === 0 && o.free[1] === '1#dcsite11,2#dcsite11,3#dcsite11,4#dcsite01' && o.four === 3 && o.kept === 1, 'series: the free episodes are not played from Shahid ' + JSON.stringify([o.none, o.free, o.four, o.kept])); ok(/shahid\.mbc\.net.*id-1$/.test(o.app) && o.plain === 4, 'series: an older browser: Shahid app, else the list ' + JSON.stringify([o.app, o.plain])); ok(o.back === '2,90000,2', 'series: the place told while the page was away ' + o.back); ok(o.own === '1,4,70000,,0', 'series: DriveCast\'s Shahid player ' + o.own); ok(!o.link, 'series: another app was opened for episode 4 ' + o.link); console.log('series', o.eps.join(' '), '|', o.head); }
    else {
      const n = q || 'full'; ok(o.first === 'livem', n + ': first card is ' + o.first); ok(!o.scrIn && o.scrLast, n + ': «الشاشات» not in the last row'); ok(/علي سعيد الكعبي/.test(o.html) && /محمد بركات/.test(o.html), n + ': no commentator on the cards');
      ok(o.play && o.play.i === 0 && o.play.l[0][1] && o.play.l[1][1] && o.play.l[0][1] !== o.play.l[1][1], n + ': live list ' + JSON.stringify(o.play)); ok(o.play && o.play.l[0].join().includes('محمد') || o.play && o.play.l[0].join().includes('الكعبي'), n + ': no commentator in the player');
      console.log(n, JSON.stringify(o.play));
    }
    if (process.env.SHOT) { await p.waitForTimeout(400); await p.screenshot({ path: process.env.SHOT + (q.replace(/\W/g, '') || 'full') + '.png' }); } await cx.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ fan');
})();
