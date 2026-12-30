// 🏛️ (30 Dec: «تغنيني عن قائمة m3u وديناميكيه») a match from its broadcaster's own source: their YouTube channel while it is on the air, their site in the site player once it has played on this TV
// (his own list behind it), the site player fetched when it is missing; nothing of it for a channel he chose himself, for beIN, or for a match hours away. Never an account's address given away
const { chromium } = require('playwright'), path = require('path');
const T = Math.floor(Date.now() / 1000), H = { 'access-control-allow-origin': '*' };
const M3U = '#EXTM3U\n' + ['AD Sports 1 HD', 'beIN SPORTS 1 HD', 'Alkass One HD'].map((n, i) => `#EXTINF:-1 group-title="G",${n}\nhttp://acc.t:2095/live/user/pass/${i + 1}.ts\n`).join('');
const card = (id, title, live) => ({ lockupViewModel: { contentId: id, contentImage: { t: live ? { imageName: 'LIVE' } : { text: '6:04:41' } }, metadata: { lockupMetadataViewModel: { title: { content: title } } } } });
const YT = l => `<html><script>var ytInitialData = ${JSON.stringify({ a: l.map(x => card(...x)) })};</script></html>`;
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [], ok = (c, t) => { if (!c) bad.push(t); };
  for (const q of ['', '?lite=1', '?gtv=1&lite=1']) {
    const n = q || 'full', cx = await b.newContext({ viewport: { width: 1920, height: 1080 } }), p = await cx.newPage(); p.on('pageerror', e => bad.push(n + ' page error: ' + e.message)); let air = [['aaaaaaaaaa1', 'مباشر | مهرجان ليوا الدولي 2027', 1], ['aaaaaaaaaa2', 'مباشر - دوري أدنوك للمحترفين', 1], ['aaaaaaaaaa3', 'مباشر - دوري أدنوك للمحترفين', 0]];
    await cx.route('**/*', r => { const u = r.request().url(); if (u.startsWith('file:')) return r.continue(); if (u.includes('l.t/')) return r.fulfill({ body: M3U, headers: H }); if (/youtube\.com\/channel\/UCF8Fpc7bPHC8Jrflci-mUiQ\/streams/.test(u)) return r.fulfill({ body: YT(air), contentType: 'text/html', headers: H }); if (/youtube\.com\/.*\/streams/.test(u)) return r.fulfill({ body: YT([['bbbbbbbbbb1', 'مباراة قديمة', 0]]), contentType: 'text/html', headers: H }); return r.abort(); });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(1000);
    const run = (f, a) => p.evaluate(f, a);
    await run(async ({ q, T }) => {
      const W = window; W.z = ms => new Promise(r => setTimeout(r, ms)); W.__w = []; W.__s = []; W.__t = []; W.__v = 4; W.__g = 0; TV.watchFull = (j, i) => W.__w.push([JSON.parse(j), i]); TV.kick = undefined; TV.ytIn = () => true; TV.siteVer = () => W.__v; TV.siteOpen = (j, i, f) => W.__s.push([JSON.parse(j), i, f]); TV.siteGet = () => W.__g++; const t0 = toast; toast = (t, ms) => { W.__t.push(t); t0(t, ms); };
      setPref('m3u', 'http://l.t/a.m3u'); if (!q.includes('gtv')) { setPref('mode', 'couch'); uiApply(); homeLayout(); } listsAt = 0; await loadLists(); await z(300);
      const mk = (i, h, a, lg, st, ts, ch) => ({ id: 'm' + i, home: { name: h }, away: { name: a }, league: { name: lg }, status: st, timestamp: ts, score: { home: 1, away: 0 }, elapsed: 20, channels: ch ? [].concat(ch) : [] });
      W.L = [mk(1, 'الجزيرة', 'بني ياس', 'الدوري الإماراتي', 'live', T - 1200, 'Abu Dhabi Sports 1'), mk(2, 'العدالة السعودي', 'الزلفي', 'الدوري السعودي - الدرجة الأولى', 'live', T - 900, 'Thmanyah 1'), mk(3, 'نيوكاسل', 'مانشستر سيتي', 'الدوري الإنجليزي', 'live', T - 1200, 'beIN SPORTS 1'), mk(4, 'السد', 'الدحيل', 'دوري نجوم قطر', 'live', T - 600, 'Alkass 1'), mk(5, 'العين', 'الوصل', 'الدوري الإماراتي', 'upcoming', T + 5 * 3600, 'Abu Dhabi Sports 1')];
      const keep = () => { MLIST = W.L; DAYM = MLIST; DAYM.at = Date.now() + 1e9; MTAB = 'all'; TODAYM = MLIST; }; keep(); W.go = async (i, ms = 3500) => { keep(); LKC.clear(); W.__w = []; W.__s = []; W.__t = []; (GTVH ? gtvMatchPlay : playMatch)(i); for (let k = 0; k < ms / 100 && !W.__w.length && !W.__s.length && !W.__g; k++) await z(100); await z(150); return { w: W.__w[0] && { l: W.__w[0][0].slice(0, 5).map(x => [x.name, x.url]), i: W.__w[0][1], rn: (W.__w[0][0][W.__w[0][1]] || {}).ring }, s: W.__s[0], t: W.__t, g: W.__g }; };
    }, { q, T });
    // 1) on the air on YouTube: that first, his own channel behind it in the same ring
    let o = await run(() => go(0)); ok(o.w && /watch\?v=aaaaaaaaaa2$/.test(o.w.l[o.w.i][1]), n + ': UAE league live → ' + JSON.stringify(o.w || o)); ok(o.w && o.w.l.some(x => /acc\.t/.test(x[1])), n + ': his own channel is not behind it ' + JSON.stringify(o.w)); ok(!(o.w && o.w.l.some(x => /aaaaaaaaaa1/.test(x[1]))), n + ': another sport offered');
    // 2) off the air, the site never opened here: as before, from his list
    air = [['aaaaaaaaaa3', 'مباشر - دوري أدنوك للمحترفين', 0]]; o = await run(async () => { OFFYT.clear(); const n0 = Date.now; Date.now = () => n0() + 31e3; const r = await go(0); Date.now = n0; return r; }); ok(o.w && /acc\.t/.test(o.w.l[o.w.i][1]) && !o.s, n + ': off the air → ' + JSON.stringify(o));
    // 3) the site has played here: first, the right channel first, his list behind; it does not play → his list at once
    o = await run(async () => { OFFYT.clear(); siteTold('ad', 'أبوظبي الرياضية 1', '1', false); const n0 = Date.now; Date.now = () => n0() + 62e3; const r = await go(0); Date.now = n0; W0 = __s; __w = []; siteTold('ad', 'أبوظبي الرياضية 1', 'none', true); await z(1600); r.after = __w[0] && __w[0][0][__w[0][1]].url; r.keep = OFFOK.ad; return r; }); ok(o.s && o.s[0][0].site === 'ad' && /starzplay/.test(o.s[0][0].url) && /1$/.test(o.s[0][0].name) && o.s[2] === 1 && !o.w, n + ': the site first → ' + JSON.stringify(o.s || o)); ok(/acc\.t/.test(o.after || '') && o.keep === 1, n + ': then his list → ' + o.after + ' ' + o.keep);
    ok(!JSON.stringify(o.s || '').includes('acc.t'), n + ': an account’s address given to the site player');
    // 4) nothing of his own carries it: the site, with the two sides to look for
    o = await run(() => go(1)); ok(o.s && o.s[0][0].site === 'thmanyah' && o.s[0][0].list && o.s[0][0].want[0].includes('العدالة') && o.s[0][0].want[1].includes('الزلفي') && o.s[2] === 0, n + ': Thmanyah → ' + JSON.stringify(o));
    // 5) beIN, and a match hours away: untouched
    o = await run(() => go(2)); ok(o.w && /acc\.t.*\/2\.ts/.test(o.w.l[o.w.i][1]) && !o.s, n + ': beIN → ' + JSON.stringify(o)); o = await run(() => go(4)); ok(o.w && /acc\.t/.test(o.w.l[o.w.i][1]) && !o.s, n + ': hours away → ' + JSON.stringify(o));
    // 6) an older site player (or none): fetched, then the site opens by itself
    o = await run(async () => { __v = 2; const r = await go(1); r.g1 = __g; __g = 0; __v = 4; siteGot('done', 100, ''); await z(1500); r.then = __s[0] && __s[0][0][0].site; __g = 0; return r; }); ok(o.g1 === 1 && !o.s && o.then === 'thmanyah', n + ': the player fetched → ' + JSON.stringify({ g: o.g1, s: o.s, t: o.then }));
    // an installed site player older than the release: brought up to date by itself, once per version — at once for a newer one, not again within six hours for the same; never put on a TV that has none
    o = await run(async () => { const S0 = SRC.sitev, r = []; const at = v => { offGet.on = 0; __v = v; __g = 0; offAuto(); r.push(__g); }; localStorage.offup = '3|' + Date.now(); SRC.sitev = 4; at(3); at(3); at(4); at(0); SRC.sitev = 5; at(4); SRC.sitev = S0; offGet.on = 0; __v = 4; __g = 0; localStorage.removeItem('offup'); return { r }; }); ok(o.r.join() === '1,0,0,0,1', n + ': updated by itself, once a version ' + o.r);
    // 7) a channel he chose for the match himself stays first
    o = await run(async () => { siteTold('alkass', 'x', '1', false); const c = ILIST.find(x => /bein/i.test(x.name)); MPICK[mpKey('Alkass 1')] = { url: c.url, name: c.name }; const r = await go(3); delete MPICK[mpKey('Alkass 1')]; return r; }); ok(!o.s && o.w, n + ': his own choice → ' + JSON.stringify(o));
    // 8) the cards: each opens its source
    o = await run(async () => { openUi(); const el = document.querySelector(GTVH ? '#g-op' : '#s-op'), l = [...el.querySelectorAll('[data-act^="off"]')]; const r = { k: l.map(x => x.dataset.act + ':' + x.dataset.k) }; __s = []; __w = []; await offOpen('offsite', 'dubai'); r.d = __s[0]; OFFYT.set('ad', { at: Date.now(), l: [{ id: 'aaaaaaaaaa2', title: 'مباشر - دوري أدنوك للمحترفين', live: true }] }); await offOpen('offyt', 'ad'); await z(300); r.y = __w[0] && __w[0][0][__w[0][1]].url; return r; });
    ok(['offyt:ad', 'offsite:ad', 'offsite:dubai', 'offsite:alkass', 'offsite:thmanyah', 'offsite:sharjah'].every(x => o.k.includes(x)), n + ': cards ' + o.k); ok(o.d && o.d[0].length >= 2 && /702096936067/.test(o.d[0][0].url) && o.d[0][0].live === 1, n + ': Dubai card ' + JSON.stringify(o.d)); ok(/aaaaaaaaaa2/.test(o.y || ''), n + ': AD on YouTube card ' + o.y);
    console.log(n, 'ok so far', bad.length ? bad.length + ' bad' : ''); await cx.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ off');
})();
