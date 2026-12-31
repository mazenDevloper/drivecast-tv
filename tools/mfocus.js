// 🎯 the cursor stays on the same match when the list redraws (a live match appears in front of it)
const { chromium } = require('playwright'), path = require('path');
(async () => {
  const b = await chromium.launch(), p = await (await b.newContext({ viewport: { width: 1920, height: 1080 } })).newPage(), errs = [];
  p.on('pageerror', e => errs.push(e.message)); await p.route('**/*', r => r.request().url().startsWith('file:') ? r.continue() : r.abort());
  await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html')); await p.waitForTimeout(1500);
  const r = await p.evaluate(async () => {
    const T = Date.now() / 1000 | 0, mk = (i, st) => ({ id: 'm' + i, status: st, timestamp: T + i * 3600, omanTime: '2' + i + ':00', league: { name: 'L' + i }, home: { name: 'H' + i }, away: { name: 'A' + i }, score: { home: 1, away: 0 } });
    let list = [1, 2, 3, 4, 5, 6].map(i => mk(i, 'upcoming')); window.mFetch = async k => k === 'mine' ? { matches: [] } : { matches: list.slice() };
    show('matches'); await loadMatches();
    const c = document.querySelector('[data-mid="m4"]'); c.focus(); const before = document.activeElement.dataset.mid;
    list = [mk(9, 'live'), ...list]; await loadMatches();
    const a = document.activeElement; const same = a.dataset.mid;
    list = list.filter(x => x.id !== 'm4'); await loadMatches(); const gone = document.activeElement;
    ambient(true); ambient(false); const back = document.querySelector('.page.on').id;
    return { before, same, goneOk: !!gone.closest('#s-matches'), back };
  });
  console.log(JSON.stringify(r) + (errs.length ? ' errors: ' + errs.join('|') : ''));
  await b.close(); if (errs.length || r.same !== 'm4' || !r.goneOk || r.back !== 'p-matches') process.exit(1);
})();
