// 🔀 a channel's other sources are the same channel: Oman Sports, Oman TV and Oman Mubasher (live) never stand in for each other
// (asked 26 Dec); and a list whose server doesn't answer keeps the channels it had, an unchanged one isn't rebuilt.
const { chromium } = require('playwright'), path = require('path');
const CH = ['Oman Sports HD', 'Oman Sports 4K', 'OM: Oman Sport FHD', 'Oman TV HD', 'Oman TV FHD', 'Oman Mubasher HD', 'Oman Mubashir', 'Oman Live HD', 'Oman TV Live FHD', 'Kuwait Sport HD', 'Kuwait TV HD', 'KTV Sport Plus HD',
  'Dubai Sports 1 HD', 'Dubai Sports 2 HD', 'Dubai TV HD', 'Dubai One HD', 'beIN SPORTS 1 HD', 'beIN Sports 1 4K', 'beIN SPORTS 2 HD', 'beIN SPORTS NEWS HD', 'AD Sports 1 HD', 'AD Sports 1 FHD', 'AD Sports 2 HD', 'Abu Dhabi TV HD', 'Jordan Sport HD', 'Jordan TV HD', 'Iraqia Sport', 'Al Iraqia HD', 'Iraqia News'];
const kind = n => (/oman/i.test(n) ? (/sport/i.test(n) ? 'oman-sport' : /mubas|live/i.test(n) ? 'oman-live' : 'oman-tv') : n.toLowerCase().replace(/^\w\w: /, '').replace(/\b(hd|fhd|4k|uhd|al)\b/g, '').replace(/abu dhabi/, 'ad').replace(/sports?/, 'sport').replace(/\s+/g, ' ').trim());
const M3U = '#EXTM3U\n' + CH.map((n, i) => `#EXTINF:-1 group-title="G",${n}\nhttp://h.t/live/${i}.ts\n`).join('');
(async () => {
  const b = await chromium.launch(), bad = []; let up = true;
  const fresh = async () => { const cx = await b.newContext({ viewport: { width: 1920, height: 1080 } }); await cx.route('**/*', r => { const u = r.request().url(); if (u.startsWith('file:')) return r.continue(); if (u.includes('l.t/')) { return up ? r.fulfill({ body: M3U, contentType: 'text/plain', headers: { 'access-control-allow-origin': '*' } }) : r.abort(); } return r.abort(); }); return cx; };
  const URL = 'file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html');
  for (const q of ['', '?lite=1', '?gtv=1&lite=1']) {
    const cx = await fresh(), p = await cx.newPage(); p.on('pageerror', e => bad.push(q + ' page error: ' + e.message)); up = true;
    // a swap kept by the old version: gone at the first start of the new one
    await p.goto(URL + q); await p.evaluate(() => { localStorage.setItem('best', JSON.stringify({ 'oman sport': 'http://h.t/live/5.ts', 'bein sport 1': 'http://h.t/live/17.ts' })); delete localStorage.bestv; setPref('m3u', 'http://l.t/a.m3u'); });
    await p.reload(); await p.waitForTimeout(800); await p.evaluate(async () => { listsAt = 0; await loadLists(); });
    const o = await p.evaluate(CH => ({ best: BEST, n: ILIST.length, a: CH.map((n, i) => [n, altsOf({ name: n, url: 'http://h.t/live/' + i + '.ts' })]), il: ILIST.map(c => [c.name, c.url]) }), CH);
    if (Object.keys(o.best).some(k => /oman/.test(k))) bad.push(q + ' the old swap is still kept: ' + JSON.stringify(o.best));
    for (const [n, a] of o.a) for (const u of a) { const i = +(/live\/(\d+)\.ts/.exec(u) || [])[1]; if (CH[i] && kind(CH[i]) !== kind(n)) bad.push(`${q} «${n}» → «${CH[i]}»`); }
    for (const [n, u] of o.il) { const i = +(/live\/(\d+)\.ts/.exec(u) || [])[1]; if (CH[i] && kind(CH[i]) !== kind(n)) bad.push(`${q} list: «${n}» plays «${CH[i]}»`); }
    const sp = o.a[0][1].length; if (sp < 1) bad.push(q + ' Oman Sports has no other source (its own 4K / FHD)');
    // the server stops answering: the channels stay, after a restart too
    const n0 = o.n; up = false; await p.evaluate(async () => { listsAt = 0; await loadLists(); }); const n1 = await p.evaluate(() => ILIST.length); if (n1 < n0) bad.push(`${q} list down: ${n0} → ${n1} channels`);
    await p.reload(); await p.waitForTimeout(800); await p.evaluate(async () => { listsAt = 0; await loadLists(); }); const n2 = await p.evaluate(() => ILIST.length); if (n2 < n0) bad.push(`${q} list down + restart: ${n0} → ${n2} channels`);
    up = true; const same = await p.evaluate(async () => { listsAt = 0; await loadLists(); const a = ILIST; listsAt = 0; await loadLists(); return a === ILIST; }); if (!same) bad.push(q + ' an unchanged list was rebuilt');
    console.log(q || 'full', 'channels', n0, 'down', n1, 'restart', n2, 'Oman Sports →', sp, 'sources'); await cx.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + [...new Set(bad)].join('\n❌ ')); process.exit(1); } console.log('✅ alts');
})();
