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
  // (1 Jan) the one pressed is asked for first and waited for; a few neighbours only. And a home channel opens from what is known, however old the lists are
  const q = await p.evaluate(async () => {
    const B = 'https://x.example/abc', asked = [], all = Array.from({ length: 40 }, (_, k) => ({ name: 'C' + k, url: 'sx:' + k, sx: { base: B, t: 'tv', id: 'c' + k } })); let out = null; const wait = ms => new Promise(r => setTimeout(r, ms));
    TV.watchFull = (j, k) => { out = JSON.parse(j)[k].url; };
    window.getText = async u => { if (!u.includes('/stream/')) { asked.push('LIST ' + u); return ''; } asked.push(u); await wait(u.includes('/c20.') ? 5000 : 200); return JSON.stringify({ streams: [{ url: 'https://s.example/' + u.split('/').pop().replace('.json', '') + '.m3u8' }] }); };
    const t0 = Date.now(); await playChannel(all, 20); const sx = { ms: Date.now() - t0, n: asked.filter(u => u.includes('/stream/')).length, first: /c20/.test(asked.find(u => u.includes('/stream/')) || ''), out: /c20\.m3u8/.test(out || '') };
    asked.length = 0; ILIST = [{ name: 'X1', url: 'https://a.example/new.m3u8' }]; listsAt = Date.now() - 50 * 60e3; const t1 = Date.now(), c = await resolveChannel({ name: 'X1', url: 'https://a.example/old.m3u8' });
    return { sx, lists: { ms: Date.now() - t1, asked: asked.length, url: c.url } };
  });
  console.log(JSON.stringify(q)); if (!(q.sx.ms > 4900 && q.sx.ms < 7000 && q.sx.n <= 9 && q.sx.first && q.sx.out) || q.lists.ms > 200 || q.lists.asked || !/new/.test(q.lists.url)) { console.log('❌ opening'); process.exitCode = 1; }
  console.log(JSON.stringify(r) + (errs.length ? ' errors: ' + errs.join('|') : ''));
  await b.close(); if (errs.length || r.n !== 2 || r.g !== 'Italia' || !r.searchSkipped || r.url !== 'https://s.example/v2.m3u8') process.exit(1);
})();
