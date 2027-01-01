// 📡 (asked 27 Dec) a match's own channel: beIN 1 never opens as «beIN SPORTS 4K»; the replaced sources go back to the lists' own once; every Arab league, the English women's
// league and the EuroLeague have their channels; a channel none of the lists has is found in the world's open ones; the cards' names and channel are at the bottom.
const { chromium } = require('playwright'), path = require('path');
const T = Math.floor(Date.now() / 1000), H = { 'access-control-allow-origin': '*' }, J = o => ({ body: JSON.stringify(o), contentType: 'application/json', headers: H });
const CH = ['beIN SPORTS 4K', 'beIN SPORTS 1 SD', 'beIN SPORTS 1 FHD', 'beIN SPORTS 1 HD', 'beIN SPORTS 2 HD', 'ON Sport 1 HD', 'Oman Sports HD', 'Alkass One HD', 'Star Sport 1'];
const m3u = (l, h) => '#EXTM3U\n' + l.map((n, i) => `#EXTINF:-1 group-title="G",${n}\nhttp://${h}${i}.t/live/${i}.ts\n`).join('');
const OPEN = m3u(['Dubai Sports 1 (1080p) [Geo-blocked]', 'Dubai Sports 1 (720p)', 'Dubai Sports 2 (1080p)', 'Jordan Sport (720p)', 'KTV Sport (1080p)', 'Weird Channel'], 'o');
const COMM = { t: T, d: '', m: [['الرجاء', 'الوداد', 'المغربية الرياضية', 'خالد'], ['الأهلي', 'الزمالك', 'أون سبورت', '']] };
const BALL = { games: [{ id: 9, startTime: new Date(T * 1000 + 36e5).toISOString(), statusGroup: 2, homeCompetitor: { id: 1, name: 'دبي', score: -1 }, awayCompetitor: { id: 2, name: 'ريال مدريد', score: -1 } }] };
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [], ok = (c, t) => { if (!c) bad.push(t); };
  for (const q of ['', '?gtv=1&lite=1']) {
    const n = q || 'full', cx = await b.newContext({ viewport: { width: 1920, height: 1080 } }), p = await cx.newPage(); p.on('pageerror', e => bad.push(n + ' page error: ' + e.message));
    await cx.route('**/*', r => { const u = r.request().url(); if (u.startsWith('file:')) return r.continue(); if (u.includes('l.t/')) return r.fulfill({ body: m3u(CH, 'h'), headers: H }); if (/iptv\/index\.m3u/.test(u)) return r.fulfill({ body: OPEN, headers: H }); if (/comm\.json/.test(u)) return r.fulfill(J(COMM)); if (/competitions=569/.test(u)) return r.fulfill(J(BALL)); return r.abort(); });
    const url = 'file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q;
    await p.goto(url); await p.evaluate(() => { localStorage.bestv = '2'; localStorage.best = JSON.stringify({ 'bein sports 1': 'http://h0.t/live/0.ts' }); localStorage.homech = '[]'; localStorage.mfound = '{"x":1}'; }); await p.reload(); await p.waitForTimeout(1200);
    const o = await p.evaluate(async ({ q, T }) => {
      const W = window, z = ms => new Promise(r => setTimeout(r, ms)), out = {}; W.__w = []; TV.watchFull = (j, i) => W.__w.push([JSON.parse(j), i]); TV.kick = undefined;
      out.reset = [Object.keys(BEST).length, localStorage.mfound === '{"x":1}', localStorage.bestv];
      setPref('m3u', 'http://l.t/a.m3u'); if (!q) { setPref('mode', 'couch'); uiApply(); homeLayout(); } listsAt = 0; await loadLists(); await z(300);
      srcWorked('Star Sport 1', 'http://h0.t/live/0.ts'); out.auto4k = Object.values(BEST).length; srcWorked('Star Sport 1', 'http://h0.t/live/0.ts', true); out.hand4k = Object.values(BEST).length; BEST = {}; localStorage.removeItem('best');
      const L = (name, country) => matchChannels({ name, country: country || '' }, []);
      out.lg = Object.fromEntries(['الدوري الكويتي', 'الدوري البحريني', 'دوري نجوم العراق', 'الدوري الأردني', 'الدوري المغربي', 'الدوري التونسي', 'الدوري الجزائري', 'الدوري الليبي', 'الدوري السوداني', 'الدوري الفلسطيني', 'الدوري اليمني', 'الدوري المصري', 'الدوري القطري', 'الدوري الإماراتي', 'الدوري العماني', 'الدوري السعودي', 'الدوري السوري', 'الدوري اللبناني', 'كأس الخليج العربي', 'الدوري الإنجليزي الممتاز للسيدات', 'دوري أبطال أوروبا للسيدات', 'يوروليغ · كرة السلة', 'الدوري الإنجليزي الممتاز', 'الدوري الإسباني', 'الدوري الإيطالي', 'الدوري السعودي للسيدات'].map(x => [x, L(x)[0] || '']));
      const mk = (i, h, a, lg, st, ts, ch) => ({ id: 'm' + i, home: { name: h }, away: { name: a }, league: { name: lg }, status: st, timestamp: ts, score: { home: 1, away: 0 }, elapsed: 20, channels: ch ? [ch] : [] });
      MLIST = [mk(1, 'نيوكاسل', 'مانشستر سيتي', 'الدوري الإنجليزي', 'live', T - 1200, 'beIN SPORTS 1'), mk(2, 'الرجاء', 'الوداد', 'الدوري المغربي', 'live', T - 1300), mk(3, 'الأهلي', 'الزمالك', 'الدوري المصري', 'upcoming', T + 3000), mk(4, 'تشيلسي', 'أرسنال', 'الدوري الإنجليزي الممتاز للسيدات', 'upcoming', T + 3300), mk(5, 'السلط', 'الرمثا', 'الدوري الأردني', 'upcoming', T + 3400)]; DAYM = MLIST; DAYM.at = Date.now() + 1e9; MTAB = 'all';
      commAt = 0; COMM = null; await loadComm(); couchRows(); const row = document.querySelector(q ? '#g-cm' : '#s-cm');
      out.names = MLIST.map(m => mChannels(m)[0]); out.cards = [...row.querySelectorAll('[data-dm]')].map(x => ({ mid: !!x.querySelector('.sxc,.sxm'), b: (x.querySelector('.sxb') || {}).innerText }));
      const c1 = row.querySelector('[data-dm] .sxb'), r1 = c1 && c1.getBoundingClientRect(), k1 = c1 && c1.closest('[data-dm]').getBoundingClientRect(); out.low = r1 ? [Math.round(k1.bottom - r1.bottom), Math.round(r1.top - k1.top)] : null;
      const play = async i => { W.__w = []; const el = [...row.querySelectorAll('[data-dm]')].find(x => dmI(x.dataset.dm) === i); el ? el.click() : playMatch(i); for (let k = 0; k < 40 && !W.__w.length; k++) await z(100); const w = W.__w[0]; return w ? [w[0][w[1]].name, w[0][w[1]].url] : null; };
      out.lk = matchLinks(MLIST[3]).map(x => [x.want, x.c && x.c.name, x.local, x.found]);
      out.p1 = await play(0); out.p4 = await play(3); out.ask = (CTX && CTX.ask || []).map(x => x.c.name); { const k = out.ask.indexOf('Dubai Sports 1'), b = document.querySelector('[data-ctx="ask:' + k + '"]'); W.__w = []; if (b) { b.click(); for (let j = 0; j < 30 && !W.__w.length; j++) await z(100); const w = W.__w[0]; out.p4b = w && [w[0][w[1]].name, w[0][w[1]].url, w[0][w[1]].ring || 0]; } } out.p5 = await play(4); PUBR.clear();
      out.ball = (await s365Ball()).map(m => [m.league.name, m.home.name, mChannels(m)[0]]); return out;
    }, { q, T });
    ok(o.reset.join() === '0,false,4', n + ': sources not reset ' + o.reset); ok(o.auto4k === 0 && o.hand4k === 1, n + ': 4K kept by itself / not kept by hand ' + [o.auto4k, o.hand4k]);
    const none = Object.entries(o.lg).filter(([k, v]) => !v && k !== 'الدوري السعودي للسيدات').map(x => x[0]); ok(!none.length, n + ': no channel for ' + none.join('، ')); ok(!o.lg['الدوري السعودي للسيدات'], n + ': the men\'s channel for the Saudi women\'s league');
    ok(/bein/i.test(o.lg['الدوري الإنجليزي الممتاز']) && /dubai/i.test(o.lg['الدوري الإنجليزي الممتاز للسيدات']) && /dubai/i.test(o.lg['يوروليغ · كرة السلة']) && /bein/i.test(o.lg['دوري أبطال أوروبا للسيدات']), n + ': ' + JSON.stringify(o.lg));
    ok(/arr?i?yad/i.test(o.names[1]) && /on sport/i.test(o.names[2]), n + ': the day page\'s channels ' + o.names); ok(o.cards.length >= 5 && o.cards.every(c => !c.mid && c.b), n + ': cards ' + JSON.stringify(o.cards)); ok(o.low && o.low[0] <= 8 && o.low[1] > 60, n + ': the names are not at the bottom ' + o.low);
    ok(o.p1 && o.p1[1] === 'http://h3.t/live/3.ts', n + ': beIN 1 opened ' + o.p1); ok(!o.p4 && o.ask.includes('Dubai Sports 1') && o.p4b && o.p4b[0] === 'Dubai Sports 1' && o.p4b[1] === 'http://o1.t/live/1.ts' && !o.p4b[2], n + ': the women\'s match, its league on three channels: asked, never guessed (1 Jan) ' + JSON.stringify([o.p4, o.ask, o.p4b])); ok(o.p5 && /^https:\/\/jrtv-live\./.test(o.p5[1]), n + ': the Jordanian match opened ' + o.p5);
    ok(o.ball.length === 1 && /dubai/i.test(o.ball[0][2]), n + ': EuroLeague ' + JSON.stringify(o.ball)); console.log(n, JSON.stringify({ names: o.names, lk: o.lk, p1: o.p1, p4: o.p4, p5: o.p5, low: o.low, lg: o.lg }));
    if (process.env.SHOT) { await p.evaluate(q => document.querySelector(q ? '#g-cm' : '#s-cm').scrollIntoView({ block: 'center' }), q); await p.waitForTimeout(900); await p.screenshot({ path: process.env.SHOT + (q.replace(/\W/g, '') || 'full') + '.png' }); } await cx.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ carry');
})();
