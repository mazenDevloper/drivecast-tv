// 🌐 (asked 31 Dec) «مجاني عالمي» and «اشتراكاتي»: two rows of the full home from sources.json. Nothing of them is asked before OK; OK plays the channel with its spare links;
// a service opens its own app when the TV has it, else its page in the store; those whose matches play here (sites with «acct», asked the same day) come first and open their account. The Lite home has neither row
const { chromium } = require('playwright'), path = require('path'), S = require('../app/src/main/assets/home/sources.json');
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [], ok = (c, t) => { if (!c) bad.push(t); }, hosts = new Set(S.world.flatMap(x => x.slice(2)).map(u => new URL(u).host)), AC = S.sites.filter(x => x.acct), SUBS = S.subs.filter(x => !AC.some(a => x.slice(2).includes(a.app)));
  for (const x of S.world) ok(x.length > 2 && x.slice(2).every(u => /^https:/.test(u) && !/username=|password=|\/live\/[^/]+\/[^/]+\/\d+\./.test(u)), 'the links of ' + x[0]);
  for (const q of ['', '?lite=1', '?gtv=1&lite=1']) {
    const n = q || 'full', cx = await b.newContext({ viewport: { width: 1920, height: 1080 } }), p = await cx.newPage(), asked = []; p.on('pageerror', e => bad.push(n + ' page error: ' + e.message));
    await cx.route('**/*', r => { const u = r.request().url(); if (u.startsWith('file:')) return r.continue(); if (hosts.has(new URL(u).host)) asked.push(u); return process.env.SHOT && !hosts.has(new URL(u).host) ? r.continue() : r.abort(); });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(2500);
    const o = await p.evaluate(async () => {
      const z = ms => new Promise(r => setTimeout(r, ms)), W = [], O = [], M = [], out = {}, $$ = q => [...document.querySelectorAll(q)], seen = q => document.querySelector(q).getBoundingClientRect().height > 50;
      TV.watchFull = (j, i) => W.push([JSON.parse(j), i]); TV.open = x => O.push(x); TV.store = x => M.push(x); TV.apps = () => JSON.stringify([{ pkg: 'com.osn.go', label: 'OSN', art: '' }]); loadApps(); openUi(); await z(400);
      out.lite = LITE; out.w = $$('#s-wd [data-ilist]').length; out.seen = [seen('#shWorld'), seen('#shSubs')]; out.ac = $$('#s-sb button').map(x => x.dataset.act === 'offacct' ? x.dataset.k : '').join(); out.subs = $$('#s-sb button:not([data-act])').map(x => x.dataset.pkg || '+' + x.dataset.store); if (LITE) return out;
      document.querySelector('#s-sb [data-pkg]').click(); document.querySelector('#s-sb [data-store]').click(); out.O = O; out.M = M;
      document.querySelector('#s-wd [data-i="0"]').click(); await z(900); const w = W.pop(); out.play = w && w[0][w[1]]; const v = voiceFind(['شغل الجزيرة الوثائقية']); out.voice = v && v.why;
      setPref('h-world', 'off'); homeLayout(); out.off = seen('#shWorld'); setPref('h-world', 'on'); homeLayout(); closePlayer(); return out;
    });
    if (o.lite) ok(!o.w && !o.seen[0] && !o.seen[1], n + ': the rows are not for it ' + JSON.stringify(o));
    else { ok(o.w === S.world.length && o.seen[0] && o.seen[1], n + ': the rows ' + JSON.stringify([o.w, o.seen])); ok(o.subs.length === SUBS.length && o.subs[0] === 'com.osn.go' && o.O[0] === 'com.osn.go' && o.M[0] === SUBS[0][2], n + ': the services ' + JSON.stringify([o.subs, o.O, o.M])); ok(o.ac.replace(/,+$/, '') === AC.map(x => x.k).join() && AC[0].k === 'tod', n + ': his accounts first ' + o.ac);
      ok(o.play && o.play.url === S.world[0][2] && JSON.stringify(o.play).includes(S.world[0][3]), n + ': opened ' + JSON.stringify(o.play)); ok(/الجزيرة الوثائقية/.test(o.voice || ''), n + ': by voice ' + o.voice); ok(!o.off, n + ': still there when hidden'); }
    ok(!asked.length, n + ': asked before OK ' + asked.slice(0, 3));
    if (process.env.SHOT && !q) { await p.evaluate(() => document.querySelector('#shWorld').scrollIntoView()); await p.waitForTimeout(6000); await p.screenshot({ path: process.env.SHOT + 'world.png' }); await p.evaluate(() => document.querySelector('#shSubs').scrollIntoView()); await p.waitForTimeout(1000); await p.screenshot({ path: process.env.SHOT + 'subs.png' }); } await cx.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ world');
})();
