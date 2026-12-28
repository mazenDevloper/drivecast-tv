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
    x = await press('ArrowLeft'); ok(x[0] === '1', '◀ ' + x); x = await press('ArrowDown'); ok(+x[0] > 2, '▼ ' + x); x = await press('ArrowUp'); ok(x[0] === '1', '▲ ' + x); x = await press('Escape'); ok(x[0] === '1' && !(await p.evaluate(() => document.querySelector('#serV').classList.contains('on'))), 'back on its card ' + x); await p.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ ser');
})();
