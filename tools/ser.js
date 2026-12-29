// 🎞 (asked 28 Dec) a series opened: its first episode is chosen and looks it, the arrows walk the episodes, and closing goes back to its card
const { chromium } = require('playwright'), path = require('path'), H = { 'access-control-allow-origin': '*' };
const eps = (t, n) => Array.from({ length: n }, (_, i) => `#EXTINF:-1 group-title="مسلسلات",${t} الحلقة ${i + 1}\nhttp://v.t/series/${encodeURIComponent(t)}/b/${i + 1}.mp4`).join('\n');
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [];
  for (const q of ['', '?lite=1']) {
    const p = await (await b.newContext({ viewport: { width: 1920, height: 1080 } })).newPage(), ok = (c, t) => { if (!c) bad.push((q || 'full') + ': ' + t); }; p.on('pageerror', e => bad.push(e.message));
    await p.route('**/*', r => { const u = r.request().url(); return u.startsWith('file:') ? r.continue() : u.includes('l.t/') ? r.fulfill({ body: '#EXTM3U\n#EXTINF:-1 group-title="G",MBC 1\nhttp://a.t/1.ts\n' + eps('ليالي الشمال', 40) + '\n' + eps('بيت العز', 12), headers: H }) : r.abort(); });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(1000);
    await p.evaluate(async () => { setPref('mode', 'series'); setPref('m3u', 'http://l.t/a.m3u'); uiApply(); homeLayout(); listsAt = 0; await loadLists(); }); await p.waitForFunction(() => SER.length > 1, null, { timeout: 25000 }); await p.evaluate(() => serUi());
    const at = () => p.evaluate(() => { const a = document.activeElement; return [a.dataset.sep ?? a.dataset.ser ?? '', getComputedStyle(a).backgroundColor]; }), press = async k => { await p.keyboard.press(k); await p.waitForTimeout(150); return at(); };
    await p.evaluate(() => document.querySelector('#s-ser [data-ser="1"]').focus()); let x = await press('Enter'); await p.waitForTimeout(600); x = await at(); ok(x[0] === '0' && x[1] === 'rgb(255, 255, 255)', 'the first episode ' + x);
    x = await press('ArrowLeft'); ok(x[0] === '1', '◀ ' + x); x = await press('ArrowDown'); ok(+x[0] > 2, '▼ ' + x); x = await press('ArrowUp'); ok(x[0] === '1', '▲ ' + x); x = await press('Escape'); ok(x[0] === '1' && !(await p.evaluate(() => document.querySelector('#serV').classList.contains('on'))), 'back on its card ' + x);
    // ▶️ (asked 29 Dec) every episode plays in the player: one from YouTube like the others (with its spare uploads, from where it stopped), one that only Shahid has is looked for, and no other app is ever opened
    const o = await p.evaluate(async () => { const W = [], out = [], z = ms => new Promise(r => setTimeout(r, ms)); for (const k of ['youtube', 'link', 'storeFind', 'open', 'external']) TV[k] = u => { out.push(k + ':' + u); }; TV.watchFull = (j, i) => W.push(['full', JSON.parse(j), i]); TV.vod = (j, i) => W.push(['vod', JSON.parse(j), i]);
      const r = SER.find(x => /بيت العز/.test(x.title)), v = (e, id) => ({ title: 'مسلسل بيت العز الحلقة ' + e, id, len: '45:00', vf: 1 }); r.eps.push({ s: r.eps[0].s, e: 14, sh: 'https://shahid.mbc.net/x', c: { url: 'shahid:x', name: 'x' } }); const g = getText; getText = async u => /youtube\.com\/results/.test(u) ? '' : g(u);
      serPlay(r, r.eps[0], 0); ytMerge(r, [v(13, 'AAAAAAAAAAA'), v(13, 'BBBBBBBBBBB')]); const y = r.eps.find(x => x.e === 13); serPlay(r, y, 65e3); vodPos(y.c.url, 9e5, 27e5); const w = SERW[r.key]; await shGo(r, r.eps.find(x => x.e === 14)); await z(100);
      const n = W.length; ytParse = () => [v(14, 'CCCCCCCCCCC')]; await shGo(r, r.eps.find(x => x.e === 14)); return { out, a: W[0][0], b: [W[1][0], W[1][1][W[1][2]], W[1][1].length], w: [w.e, w.pos], n, c: W[2] && W[2][1][W[2][2]].url }; });
    ok(!o.out.length, 'another app was opened ' + o.out); ok(o.a === 'vod' && o.b[0] === 'full' && /AAAAAAAAAAA/.test(o.b[1].url) && o.b[1].vod === 1 && o.b[1].st === 65e3 && /BBBBBBBBBBB/.test((o.b[1].alts || []).join()) && o.b[2] === 13, 'the YouTube episode ' + JSON.stringify(o)); ok(o.w[0] === 13 && o.w[1] === 9e5 && o.n === 2 && /CCCCCCCCCCC/.test(o.c || ''), 'kept / found ' + JSON.stringify(o)); await p.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ ser');
})();
