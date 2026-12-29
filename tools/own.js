// ⚽ (asked 29 Dec) a match opens from your own m3u, not on an open channel of the same name; a dead link gives its place before it opens; an open channel only when you have none (and it says so)
const { chromium } = require('playwright'), path = require('path'), H = { 'access-control-allow-origin': '*' };
const LIST = '#EXTM3U\n' + [['AD Sports 1 HD', 'ad1'], ['AD Sports 1 FHD', 'ad1f'], ['Dubai Sports 1 HD', 'du1'], ['beIN SPORTS 1 HD', 'b1'], ['MBC 1', 'm1']].map(([n, u]) => `#EXTINF:-1 group-title="SPORT",${n}\nhttp://my.t/${u}.ts`).join('\n');
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [], T = Math.floor(Date.now() / 1000);
  for (const q of ['', '?gtv=1&lite=1']) {
    const n = q || 'full', p = await (await b.newContext()).newPage(), ok = (c, t) => { if (!c) bad.push(n + ': ' + t); }; p.on('pageerror', e => bad.push(n + ' ' + e.message));
    await p.route('**/*', r => { const u = r.request().url(); return u.startsWith('file:') ? r.continue() : u.includes('l.t/') ? r.fulfill({ body: LIST, headers: H }) : r.abort(); });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(1200);
    const o = await p.evaluate(async ({ q, T, LIST }) => {
      const W = [], out = {}, z = ms => new Promise(r => setTimeout(r, ms)), say = []; TV.watchFull = (j, i) => W.push([JSON.parse(j), i]); const t0 = toast; toast = (...a) => { say.push(a[0]); return t0(...a); };
      setPref('m3u', 'http://l.t/a.m3u'); listsAt = 0; await loadLists(); if (q) TV.m3uFind = (u, re, max, cb) => setTimeout(() => window[cb]('#EXTM3U\n' + LIST.split('#EXTINF').slice(1).filter(x => new RegExp(re, 'i').test(x.split('\n')[0].split(',').pop())).map(x => '#EXTINF' + x).join('')), 5);
      const pub = (name, u) => ({ name, url: 'http://open.t/' + u + '.m3u8', logo: '', group: 'x', arl: 1, st: 'ok', cc: 'ae' }); GSP = [pub('AD Sports 1', 'ad1'), pub('Sharjah Sports', 'sh')]; ILIST = [pub('AD Sports 1', 'ad1b'), pub('Oman Sports', 'om'), ...ILIST]; if (q) { HOMEC = [{ name: 'AD Sports 1', url: 'http://open.t/ad1.m3u8', hr: 0 }]; GTVSIG = ''; }
      const mk = (i, h, a, lg, ch) => ({ id: 'm' + i, home: { name: h }, away: { name: a }, league: { name: lg }, status: 'live', timestamp: T - 900 - i, score: { home: 0, away: 0 }, elapsed: 15, channels: ch }), A = mk(1, 'العين', 'عجمان', 'دوري أدنوك للمحترفين', ['AD Sports 1']), B = mk(2, 'النصر', 'سمائل', 'دوري جندال العماني', []), C = mk(3, 'إيفرتون', 'مانشستر سيتي', 'الدوري الإنجليزي', ['beIN SPORTS 1']);
      const play = async m => { MLIST = ROWL = [A, B, C]; LKC.clear(); NAMEDC.clear(); W.length = 0; say.length = 0; favNext(); await (q ? gtvMatchPlay(MLIST.indexOf(m)) : playMatch(MLIST.indexOf(m))); await z(100); const w = W[0]; if (!w) return null; const R = w[0][w[1]].ring; return { u: w[0].slice(0, R).filter(x => x.mk === w[0][0].mk).map(x => x.url), heads: w[0].slice(0, R).filter((x, k, a) => !k || x.mk !== a[k - 1].mk).map(x => x.url), alts: w[0][0].alts, say: say.slice() }; };
      TV.kick = undefined; out.a = await play(A); const asked = []; const dead = d => { KICK.clear(); TV.kick = (j, cb) => { const l = JSON.parse(j); asked.push(l); setTimeout(() => window[cb] && window[cb](Object.fromEntries(l.map(u => [u, d.includes(u) ? 0 : 1]))), 20); }; };
      dead(['http://my.t/ad1.ts']); out.d = await play(A); out.asked = asked.flat(); TV.kick = undefined; KICK.clear(); out.b = await play(B); LKC.clear(); KICK.clear(); TV.kick = undefined; W.length = 0; await livePlay(); await z(100); out.l = W[0] && W[0][0].filter(x => x.mk).map(x => x.url); return out;
    }, { q, T, LIST });
    console.log(n, JSON.stringify(o)); const my = u => /^http:\/\/my\.t/.test(u);
    ok(o.a && o.a.u.length >= 2 && o.a.u.every(my) && /ad1/.test(o.a.u[0]), 'not from your list ' + JSON.stringify(o.a)); ok(o.a && o.a.heads.length === 3, 'the matches ' + JSON.stringify(o.a.heads)); ok(o.a && !(o.a.alts || []).some((u, i, l) => !my(u) && l.slice(i + 1).some(my)), 'an open source before yours ' + o.a.alts);
    ok(o.d && o.d.u[0] === 'http://my.t/ad1f.ts' && o.asked.every(my), 'opened on a dead one ' + JSON.stringify([o.d && o.d.u, o.asked])); ok(o.b && /open\.t\/om/.test(o.b.u[0]) && o.b.say.some(x => /مو في قوائمك/.test(x)), 'none of yours: an open one, said so ' + JSON.stringify(o.b)); ok(o.l && o.l.length >= 3 && o.l.indexOf('http://my.t/ad1.ts') < o.l.indexOf('http://my.t/du1.ts') && o.l.filter(u => /ad1|du1|b1/.test(u)).every(my), 'the live card ' + o.l); await p.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ own');
})();
