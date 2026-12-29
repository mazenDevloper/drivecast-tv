// 🇹🇷🇴🇲 (asked 29 Dec) beIN 1 never opens the Turkish one (whatever way the list writes it, or when only its group says so), nor takes it as a spare source; an Omani match on the channel
// its guide gives it (Oman Sports / Oman Mubashir), or said not to be on television; and «فحص قنوات الدوريات»
const { chromium } = require('playwright'), path = require('path'), H = { 'access-control-allow-origin': '*' };
const L = [['TR;bein sport 1', 'TR SPORTS'], ['TR: BEIN SPORTS 1 HD', 'TR'], ['beIN SPORTS 1 HD', 'TURKEY'], ['beIN SPORTS 1 FHD', '|TR| SPOR'], ['FR| BEIN SPORTS 1 FHD', 'FRANCE'], ['AR: beIN Sports 1 HD', 'BEIN SPORTS'], ['beIN SPORTS 1 FHD', 'AR | BEIN'], ['Oman Sports TV HD', 'OMAN'], ['Oman TV Mubashir', 'OMAN'], ['ANA SYRIA HD', 'SYRIA']];
const LIST = '#EXTM3U\n' + L.map(([n, g], i) => `#EXTINF:-1 group-title="${g}",${n}\nhttp://h.t/${i}.ts`).join('\n'), TURK = [0, 1, 2, 3, 4].map(i => `http://h.t/${i}.ts`);
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [];
  for (const q of ['', '?gtv=1&lite=1']) {
    const n = q || 'full', p = await (await b.newContext()).newPage(), ok = (c, t) => { if (!c) bad.push(n + ': ' + t); }; p.on('pageerror', e => bad.push(n + ' ' + e.message));
    await p.route('**/*', r => { const u = r.request().url(); return u.startsWith('file:') ? r.continue() : u.includes('l.t/') ? r.fulfill({ body: LIST, headers: H }) : r.abort(); });
    await p.addInitScript(() => { if (!localStorage.best) { localStorage.best = JSON.stringify({ 'bein sports 1': 'http://h.t/0.ts', 'mbc 1': 'http://m.t/1.ts' }); localStorage.bestv = '3'; } });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(1200);
    const o = await p.evaluate(async ({ q, LIST }) => {
      const out = {}, W = [], T = Math.floor(Date.now() / 1000), z = ms => new Promise(r => setTimeout(r, ms)); out.best = BEST; TV.watchFull = (j, i) => W.push(JSON.parse(j)[i]); TV.kick = undefined;
      setPref('m3u', 'http://l.t/a.m3u'); listsAt = 0; await loadLists(); if (q) { TV.m3uFind = (u, re, max, cb) => setTimeout(() => window[cb]('#EXTM3U\n' + LIST.split('#EXTINF').slice(1).filter(x => new RegExp(re, 'i').test(x.split('\n')[0].split(',').pop())).map(x => '#EXTINF' + x).join('')), 5); HOMEC = await homeBuild([]); }
      out.home = q ? HOMEC.map(c => c.name + '=' + c.url) : []; out.names = ILIST.filter(c => /h\.t/.test(c.url)).map(c => c.name);
      const mk = (i, h, a, lg, t, ch) => ({ id: 'm' + i, home: { name: h }, away: { name: a }, league: { name: lg }, status: 'live', timestamp: T + t, score: { home: 0, away: 0 }, elapsed: 5, channels: ch || [] }), play = async m => { MLIST = ROWL = [m, ...MLIST.filter(x => x !== m)]; W.length = 0; await (q ? gtvMatchPlay(0) : playMatch(0)); await z(150); return W[0]; };
      MLIST = []; const e = await play(mk(1, 'إيفرتون', 'مانشستر سيتي', 'الدوري الإنجليزي', -60, ['beIN SPORTS 1'])); out.b = e && e.url; out.alts = [...(e && e.alts || []), ...altsFor(e ? e.name : '', e ? e.url : '')];
      const h = Math.floor(T / 3600) * 3600, sl = (a, m, t) => [h + a * 60, h + m * 60, t];
      EPG = { 'OmanSports.om': [sl(-60, 0, 'الأستوديو'), sl(0, 45, 'دوري جندال لكرة القدم 2026 - 2027 - الحلقة 41'), sl(45, 60, 'الأستوديو التحليلي'), sl(60, 110, 'دوري جندال لكرة القدم 2026 - 2027 - الحلقة 41'), sl(110, 400, 'كرة طائرة')], 'OmanTVMubashir.om': [sl(-60, 180, 'أخبار'), sl(180, 300, 'دوري جندال - السيب × صور'), sl(300, 400, 'أخبار')] };
      const at = (m, a) => { m.timestamp = h + a * 60; return m; }, A = at(mk(2, 'النصر', 'سمائل', 'دوري جندال العماني', 0), 0), B = at(mk(3, 'بهلا', 'المصنعة', 'دوري جندال العماني', 0), 60), C = at(mk(4, 'السيب', 'صور', 'دوري جندال العماني', 0), 180); MLIST = ROWL = [A, B, C];
      const S = m => [gtvName(m), omSay(m), mChannels(m)[0]]; out.om = [S(A), S(B), S(C)]; const c = await play(C); out.live = c && c.name; const a = await play(A); out.sport = a && a.name;
      const D = at(mk(5, 'الشباب', 'عمان', 'دوري جندال العماني', 0), 0); MLIST = ROWL = [A, D]; A.__oms = D.__oms = null; out.two = [S(A), S(D)];
      TV.kick = (j, cb) => setTimeout(() => window[cb](Object.fromEntries(JSON.parse(j).map(u => [u, /9\.ts|7\.ts/.test(u) ? 1 : 0]))), 5); PUBR.clear(); pubFind = async () => []; openLists = async () => []; await lgCheck(); out.chk = [...document.querySelectorAll('#ctxBody small')].map(x => x.textContent); W.length = 0; await ctxDo('lg0'); await z(100); out.ana = W[0] && W[0].url; return out;
    }, { q, LIST });
    console.log(n, JSON.stringify(o)); ok(o.b === 'http://h.t/5.ts' || o.b === 'http://h.t/6.ts', 'beIN 1 opened ' + o.b); ok(!o.alts.some(u => TURK.includes(u)), 'a Turkish spare ' + o.alts); ok(!o.home.some(x => TURK.some(u => x.endsWith('=' + u))), 'on the home ' + o.home); ok(!o.best['bein sports 1'] && o.best['mbc 1'], 'the learnt source ' + JSON.stringify(o.best));
    ok(o.om[0][0] === 'Oman Sport' && !o.om[0][1] && /^غير منقولة/.test(o.om[1][1]) && !o.om[1][0] && o.om[2][2] === 'Oman Live' && !o.om[2][1], 'Oman ' + JSON.stringify(o.om)); ok(/Mubashir/.test(o.live) && /Sports/.test(o.sport), 'Oman opens ' + o.live + ' / ' + o.sport); ok(o.two.every(x => /غير مؤكد/.test(x[1])), 'two at once ' + JSON.stringify(o.two));
    ok(/🟢/.test(o.chk[0]) && /القنوات المفتوحة لكن/.test(o.chk[1]) && /⚪/.test(o.chk[2]) && /🟢/.test(o.chk[5]) && /🔴/.test(o.chk[6]) && o.ana === 'http://h.t/9.ts', 'the check ' + JSON.stringify([o.chk, o.ana])); await p.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ tr');
})();
