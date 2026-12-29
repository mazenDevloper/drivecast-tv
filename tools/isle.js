// 🔴🏝 (asked 29 Dec) your teams' live match: its card in a row of its own above the channels (Mi and the sports modes), gone when it ends; and the island at the bottom-left has only your teams' matches
const { chromium } = require('playwright'), path = require('path');
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [], T = Math.floor(Date.now() / 1000);
  for (const q of ['', '?gtv=1&lite=1', '?lite=1']) {
    const n = q || 'full', p = await (await b.newContext({ viewport: { width: 1920, height: 1080 } })).newPage(), ok = (c, t) => { if (!c) bad.push(n + ': ' + t); }; p.on('pageerror', e => bad.push(e.message));
    await p.route('**/*', r => r.request().url().startsWith('file:') ? r.continue() : r.abort()); await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(1500);
    const o = await p.evaluate(async ({ q, T }) => {
      const gtv = q.includes('gtv'), out = {}, z = ms => new Promise(r => setTimeout(r, ms)); let I = '', K = ''; TV.playerScores = j => { I = j; }; TV.playerScoresClear = () => { I = '[]'; }; TV.setTicker = j => { K = j; };
      setPref('mode', q === '' ? 'couch' : 'sport'); uiApply(); homeLayout(); homeOrder(); const c0 = { name: 'beIN SPORTS 1', url: 'http://h.t/1.ts', logo: '', group: 'x' }; if (gtv) HOMEC = [{ ...c0, hr: 0 }]; else { LIVE = [c0]; IFAV = [c0]; }
      const mk = (i, h, a, lg, st, mine) => ({ id: 'm' + i, mine, home: { name: h }, away: { name: a }, league: { name: lg }, status: st, timestamp: st === 'upcoming' ? T + 7200 : T - 1200 - i, score: { home: 1, away: 0 }, elapsed: 20, elAt: Date.now(), channels: ['beIN SPORTS 1'] });
      const draw = async l => { MLIST = ROWL = DAYM = l; DAYM.at = Date.now() + 1e9; MTAB = 'all'; couchRows.now = 1; couchRows(); if (gtv) { GTVSIG = ''; gtvUi(); } await z(60);
        const el = document.querySelector(gtv ? '#g-my' : '#s-my'), ch = document.querySelector(gtv ? '#g-fav' : '#shLive'), day = document.querySelector(gtv ? '#g-cm' : '#s-cm'), R = x => x.getBoundingClientRect(), up = el.offsetHeight > 0, top = [...document.querySelectorAll('#homeScroll .f')].filter(x => x.offsetHeight).sort((a, b) => R(a).top - R(b).top)[0];
        return { up, n: el.querySelectorAll('.f').length, t: el.textContent, above: up && R(el).bottom <= R(ch).top + 1, first: up && el.contains(top), day: day.textContent, w: up ? el.firstChild.offsetWidth : 0, sz: up ? R(el.firstChild).height : 0 }; };
      const oth = mk(0, 'أوساسونا', 'خيتافي', 'الدوري الإسباني', 'live'), che = mk(1, 'نيوكاسل', 'تشيلسي', 'الدوري الإنجليزي', 'live'), sv = mk(2, 'السيب', 'النهضة', 'الدوري العماني', 'live', 1);
      out.none = await draw([oth, { ...che, status: 'upcoming', timestamp: T + 7200 }]); await remindRun(); out.i0 = I;
      out.on = await draw([oth, sv, che]); await remindRun(); out.i1 = JSON.parse(I).map(x => x.h); mFetch = async k => ({ matches: k === 'all' ? [oth, sv, che] : [] }); await matchAlerts(); out.k = JSON.parse(K).map(x => x.h); out.idx = MLIST[dmI('y0')].away.name;
      try { localStorage.setItem('mremind', JSON.stringify([mKey(oth)])); } catch (e) {} await remindRun(); out.i2 = JSON.parse(I).map(x => x.h);
      window.__shot = [oth, sv, che]; const f = document.querySelector((gtv ? '#g-my' : '#s-my') + ' .f'); f.focus(); out.off = await draw([oth, { ...sv, status: 'finished' }, { ...che, status: 'finished' }]); out.foc = document.activeElement !== document.body; await draw([oth, sv, che]); return out;
    }, { q, T });
    if (process.env.SHOT) { await p.evaluate(() => document.querySelector('#homeScroll').scrollTo(0, 0)); await p.waitForTimeout(500); await p.screenshot({ path: process.env.SHOT + (q.replace(/\W/g, '') || 'full') + '.png' }); }
    ok(!o.none.up && o.i0 === '[]', 'nothing of yours on: no row, no island ' + JSON.stringify([o.none, o.i0])); ok(o.on.up && o.on.n === 2 && /تشيلسي/.test(o.on.t) && /السيب/.test(o.on.t) && !/خيتافي/.test(o.on.t), 'the row ' + JSON.stringify(o.on)); ok(o.on.above && o.on.first, 'not above the channels ' + JSON.stringify(o.on));
    ok(!/تشيلسي|السيب/.test(o.on.day) && (q === '?lite=1' || /خيتافي/.test(o.on.day)), 'still in the day\'s row ' + o.on.day.slice(0, 200)); ok(o.i1.join() === 'نيوكاسل,السيب' && o.k.length === 2 && !o.k.includes('أوساسونا') && o.i2.join() === o.i1.join(), 'the island ' + JSON.stringify([o.i1, o.k, o.i2])); ok(o.idx === 'تشيلسي', 'OK opens ' + o.idx); ok(!o.off.up && o.foc, 'after the end ' + JSON.stringify([o.off.up, o.foc]));
    console.log(n, o.on.w, o.on.sz); await p.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ isle');
})();
