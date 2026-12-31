// 🌐 (asked 29 Dec) a change in the repository's sources.json / leagues.json reaches a running app without an update; a broken or older file never does; it is still there at the next start
const { chromium } = require('playwright'), path = require('path'), fs = require('fs'), H = { 'access-control-allow-origin': '*' }, D = path.resolve(__dirname, '../app/src/main/assets/home/');
const S = JSON.parse(fs.readFileSync(D + '/sources.json')), L = JSON.parse(fs.readFileSync(D + '/leagues.json'));
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [];
  for (const q of ['', '?gtv=1&lite=1']) {
    const cx = await b.newContext(), p = await cx.newPage(), ok = (c, t) => { if (!c) bad.push((q || 'full') + ': ' + t); }, seen = []; let src = 'oops <html>', lg = '{"leagues":[]}'; p.on('pageerror', e => bad.push(e.message));
    await cx.route('**/*', r => { const u = r.request().url(); if (u.startsWith('file:')) return r.continue(); seen.push(u); const f = x => r.fulfill({ body: x, headers: H });
      return /home\/sources\.json/.test(u) ? f(src) : /home\/leagues\.json/.test(u) ? f(lg) : u.includes('new.t/') ? f('{"moved":1}') : u.includes('open.t/') ? f('#EXTM3U\n#EXTINF:-1,Syria Extra One (720p)\nhttp://x.t/1.m3u8\n') : u.includes('youtube.com/results') ? f('') : r.abort(); });
    await p.goto('file://' + D + '/index.html' + q); await p.waitForTimeout(800);
    const st = () => p.evaluate(() => [SRC.teams, SRC.lists.length, LEAGUES.leagues.length, matchChannels({ name: 'الدوري السوري', country: 'syria' }, [])[0], SRC.direct.length]);
    const a = await st(); await p.evaluate(() => rcFresh()); ok(JSON.stringify(await st()) === JSON.stringify(a) && a[4] >= 8, 'a broken file was taken ' + a);
    src = JSON.stringify({ ...S, updated: '2020-01-01', teams: '1' }); await p.evaluate(() => rcFresh()); ok((await st())[0] === S.teams, 'an older file was taken');
    src = JSON.stringify({ ...S, updated: '2099-01-01', teams: '5,6', lists: ['http://open.t/a.m3u'], names: [['Syria Extra 1', 'syria extra one|سوريا اكسترا']], direct: { 'Direct One': ['http://d.t/1.m3u8', 'javascript:alert(1)'] }, moved: [['https://old.t/', 'https://new.t/v2/']], episodes: { youtube: { on: false }, shahid: { on: false } } });
    lg = JSON.stringify({ ...L, updated: '2099-01-01', leagues: L.leagues.map(r => JSON.stringify(r.channels) === JSON.stringify(['Ana Syria']) || /سوري/.test(r.label) ? { ...r, channels: ['Syria Extra 1'] } : r) });
    await p.evaluate(() => rcFresh()); const n = await st(); ok(n[0] === '5,6' && n[1] === 1 && n[3] === 'Syria Extra 1' && n[4] === 1, 'the new files did not arrive ' + n);
    const o = await p.evaluate(async () => { const m = await getJ('https://old.t/api'), y = {}; const r = { key: 'x', title: 'ليالي الشمال', eps: [{ s: 1, e: 1, c: {} }, { s: 1, e: 3, c: {} }] }; await ytFill(r, () => {}); return { m, same: hk('سوريا اكسترا HD') === hk('Syria Extra 1'), w: (await wideFind('Syria Extra 1')).map(c => c.url), d: (await wideFind('Direct One')).map(c => c.url) }; });
    ok(o.m && o.m.moved && seen.includes('https://new.t/v2/api'), 'a moved service'); ok(o.same && o.w[0] === 'http://x.t/1.m3u8' && o.d.join() === 'http://d.t/1.m3u8', 'channels ' + JSON.stringify(o)); ok(!seen.some(u => /youtube\.com\/results.*(%D9%84%D9%8A%D8%A7%D9%84%D9%8A)/.test(u)), 'the episodes\' source was not switched off');
    await p.reload(); await p.waitForTimeout(600); const k = await st(); ok(k[0] === '5,6' && k[3] === 'Syria Extra 1', 'not kept at the next start ' + k); console.log(q || 'full', a, n, JSON.stringify(o)); await cx.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ sources');
})();
