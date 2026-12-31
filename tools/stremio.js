// 🎬 a Stremio addon link opens in the M3U browser (folders = its tv catalogs) and a channel's stream link is asked for on play
const { chromium } = require('playwright'), path = require('path');
(async () => {
  const b = await chromium.launch(), p = await (await b.newContext({ viewport: { width: 1920, height: 1080 } })).newPage(), errs = [];
  p.on('pageerror', e => errs.push(e.message)); await p.route('**/*', r => r.request().url().startsWith('file:') ? r.continue() : r.abort());
  await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html')); await p.waitForTimeout(1200);
  const r = await p.evaluate(async () => {
    const B = 'https://x.example/abc', seen = [];
    window.getText = async u => { seen.push(u); return u.endsWith('/manifest.json') ? JSON.stringify({ name: 'T', catalogs: [{ type: 'sport', id: 'a', name: 'S • Italia' }, { type: 'sport', id: 's', name: 'search', extra: [{ name: 'search', isRequired: true }] }] })
      : u.includes('/catalog/sport/a') ? JSON.stringify({ metas: [{ id: 'v1', name: 'Rai 1' }, { id: 'v2', name: 'Rai 2' }] }) : JSON.stringify({ streams: [{ url: 'https://s.example/' + u.split('/').pop().replace('.json', '') + '.m3u8' }] }); };
    await m3uvOpen(B + '/manifest.json');
    const all = M3UV.all, res = await sxResolve(all[1]); if (!seen.some(u => u.includes('/stream/sport/v2'))) throw new Error('stream url');
    return { n: all.length, g: all[0].group, searchSkipped: !seen.some(u => u.includes('/catalog/sport/s')), url: res && res.url, domGroups: document.querySelectorAll('#m3uvGroups .chip').length };
  });
  console.log(JSON.stringify(r) + (errs.length ? ' errors: ' + errs.join('|') : ''));
  await b.close(); if (errs.length || r.n !== 2 || r.g !== 'Italia' || !r.searchSkipped || r.url !== 'https://s.example/v2.m3u8') process.exit(1);
})();
