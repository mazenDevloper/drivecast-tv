// ⭐ (asked 28 Dec) the home's match cards: «المباريات المباشرة» plays the home's own channels first; then the named clubs' nearest match, its day written big
const { chromium } = require('playwright'), path = require('path'), H = { 'access-control-allow-origin': '*' }, T = Math.floor(Date.now() / 1000);
const m3u = (l, h) => '#EXTM3U\n' + l.map((n, i) => `#EXTINF:-1 group-title="G",${n}\nhttp://${h}${i}.t/${i}.ts\n`).join('');
const g = (id, dt, h, a, lg) => ({ id, startTime: new Date((T + dt) * 1000).toISOString(), statusGroup: 2, competitionId: 7, competitionDisplayName: lg, homeCompetitor: { id: id + 1, name: h, score: -1 }, awayCompetitor: { id: id + 2, name: a, score: -1 } });
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [];
  for (const q of ['', '?gtv=1&lite=1']) {
    const p = await (await b.newContext({ viewport: { width: 1920, height: 1080 } })).newPage(), ok = (c, t) => { if (!c) bad.push((q || 'full') + ': ' + t); }; p.on('pageerror', e => bad.push(e.message));
    await p.route('**/*', r => { const u = r.request().url(); if (u.startsWith('file:')) return r.continue(); if (/Competitors\//.test(u)) return r.fulfill({ body: '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96"><circle cx="48" cy="48" r="44" fill="#5b8def"/></svg>', contentType: 'image/svg+xml' }); if (u.includes('l.t/')) return r.fulfill({ body: m3u(['beIN SPORTS 1 FHD', 'beIN SPORTS 1 HD', 'beIN SPORTS 2 HD', 'Alkass One HD'], 'h'), headers: H }); if (/fixtures.*competitors=106,132/.test(u)) return r.fulfill({ body: JSON.stringify({ games: [g(50, 9 * 86400, 'ميلان', 'روما', 'الدوري الإيطالي'), g(60, 3 * 86400, 'إبسويتش تاون', 'تشيلسي', 'الدوري الإنجليزي')] }), contentType: 'application/json', headers: H }); return r.abort(); });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(1500);
    const o = await p.evaluate(async ({ q, T }) => {
      const z = ms => new Promise(r => setTimeout(r, ms)), out = {}, W = []; TV.watchFull = (j, i) => W.push([JSON.parse(j), i]); TV.kick = undefined; setPref('m3u', 'http://l.t/a.m3u'); if (!q) { setPref('mode', 'couch'); uiApply(); homeLayout(); } listsAt = 0; await loadLists(); await z(200);
      const mk = (i, h, a, lg, st, ts, ch) => ({ id: 'm' + i, home: { name: h }, away: { name: a }, league: { name: lg }, status: st, timestamp: ts, score: { home: 1, away: 0 }, elapsed: 20, channels: ch || [] });
      const mine = { name: 'beIN SPORTS 1', url: 'http://home.t/1.ts', logo: '', group: 'x' }; if (q) { HOMEC = [{ ...mine, hr: 0 }]; } else { IFAV = [mine]; LIVE = [mine, ...LIVE.filter(c => !/bein/i.test(c.name))]; }
      const row = () => document.querySelector(q ? '#g-cm' : '#s-cm'), draw = () => { ROWL = MLIST; DAYM = MLIST; DAYM.at = Date.now() + 1e9; MTAB = 'all'; couchRows.now = 1; couchRows(); if (q) { GTVSIG = ''; gtvUi(); } const c = [...row().children].map(x => x.dataset.act || x.dataset.dm), f = row().querySelector('.favm'); return { c: c.slice(0, 3), t: f && f.innerText.replace(/\s+/g, ' '), cls: f && f.className }; };
      FNEXT.at = 0; loadFnext.t = 0; await loadFnext();
      MLIST = [mk(0, 'نيوكاسل', 'فولهام', 'الدوري الإنجليزي', 'live', T - 1200, ['beIN SPORTS 1']), mk(1, 'أوساسونا', 'خيتافي', 'الدوري الإسباني', 'live', T - 900, ['beIN SPORTS 2'])]; out.far = draw();
      await livePlay(); await z(100); out.live = W[0] && W[0][0].slice(0, 2).map(x => x.url);
      window.__far = 1; const keep = MLIST; const el = row().querySelector('.favm'); out.idx = dmI(el.dataset.dm); out.after = draw().c.length; out.rowN = [...row().querySelectorAll('[data-dm]')].length; MLIST = keep;
      MLIST = [...keep.filter(m => !m.__fn), mk(2, 'العين', 'عجمان', 'دوري أدنوك للمحترفين', 'upcoming', T + 60, ['AD Sports 1'])]; out.today = draw(); out.dup = [...row().querySelectorAll('.sxb')].filter(x => /العين/.test(x.innerText)).length;
      MLIST[MLIST.length - 1] = mk(2, 'العين', 'عجمان', 'دوري أدنوك للمحترفين', 'live', T - 900, ['AD Sports 1']); out.now = draw(); return out;
    }, { q, T }); console.log(q || 'full', JSON.stringify(o));
    const wd = new Date((T + 3 * 86400) * 1000).toLocaleDateString('ar', { weekday: 'long', timeZone: 'Asia/Muscat' });
    ok(o.far.c.join() .startsWith('livem,f0') && o.far.t.includes(wd) && /تشيلسي/.test(o.far.t), 'the nearest, days away ' + JSON.stringify(o.far)); ok(o.live && o.live[0] === 'http://home.t/1.ts' && o.live[1] === 'http://h2.t/2.ts', 'the home\'s channel first ' + o.live);
    ok(o.rowN === 3, 'a far match joined the day\'s row ' + o.rowN); ok(/اليوم|بكرة/.test(o.today.t) && /العين/.test(o.today.t) && o.dup === 1, 'today ' + JSON.stringify(o.today) + o.dup); ok(/الآن/.test(o.now.t) && / on/.test(o.now.cls), 'on now ' + JSON.stringify(o.now));
    if (process.env.SHOT) { for (const k of ['far', 'today']) { await p.evaluate(([k, q, T]) => { MLIST = MLIST.slice(0, k === 'far' ? 2 : 3); if (k === 'today') { MLIST = MLIST.filter(m => !m.__fn).slice(0, 2); MLIST.push({ id: 'x', home: { name: 'العين' }, away: { name: 'عجمان' }, league: { name: 'دوري أدنوك للمحترفين' }, status: 'upcoming', timestamp: T + 600, channels: ['AD Sports 1'] }); } couchRows.now = 1; ROWL = DAYM = MLIST; DAYM.at = Date.now() + 1e9; couchRows(); if (q) { GTVSIG = ''; gtvUi(); } document.querySelector(q ? '#g-cm' : '#s-cm').scrollIntoView({ block: 'center' }); }, [k, q, T]); await p.waitForTimeout(400); await p.screenshot({ path: `${process.env.SHOT}${q ? 'mi' : 'full'}_${k}.png` }); } } await p.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ favnext');
})();
