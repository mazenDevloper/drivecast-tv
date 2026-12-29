// 🌍 (asked 29 Dec) the open sports channels: a row of the home from sources.json, nothing asked by itself, the check from this TV puts those that answer first, OK opens with the
// spare links, and each link stands behind the same channel of the owner's lists
const { chromium } = require('playwright'), path = require('path'), S = require('../app/src/main/assets/home/sources.json');
const L = '#EXTM3U\n#EXTINF:-1 group-title="G",OMAN SPORTS HD\nhttp://acc.t:80/live/me/secret/1.ts\n#EXTINF:-1 group-title="G",BAHRAIN SPORTS 1 HD\nhttp://acc.t:80/live/me/secret/2.ts\n';
(async () => {
  const b = await chromium.launch({ args: ['--allow-file-access-from-files'] }), bad = [], ok = (c, t) => { if (!c) bad.push(t); };
  for (const n of S.open) { const l = S.direct[n]; ok(l && l.length, 'no links for ' + n); ok((l || []).every(u => !/username=|password=|\/live\/[^/]+\/[^/]+\/\d+\./.test(u)), 'an account in ' + n); }
  for (const q of ['', '?lite=1', '?gtv=1&lite=1']) {
    const n = q || 'full', cx = await b.newContext({ viewport: { width: 1920, height: 1080 } }), p = await cx.newPage(); p.on('pageerror', e => bad.push(n + ' page error: ' + e.message));
    await cx.route('**/*', r => { const u = r.request().url(); if (u.startsWith('file:')) return r.continue(); if (u.includes('l.t/')) return r.fulfill({ body: L, headers: { 'access-control-allow-origin': '*' } }); return r.abort(); });
    await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html') + q); await p.waitForTimeout(2200);
    const o = await p.evaluate(async ({ q, S }) => {
      const z = ms => new Promise(r => setTimeout(r, ms)), W = [], out = {}, asked = []; TV.watchFull = (j, i) => W.push([JSON.parse(j), i]); TV.kick = (j, n) => { const l = JSON.parse(j); asked.push(...l); setTimeout(() => window[n]({ ...Object.fromEntries(l.map(u => [u, /streamlock|omsport/.test(u) ? 1 : 0])), _why: Object.fromEntries(l.filter(u => /jrtv/.test(u)).map(u => [u, 403]).concat(l.filter(u => /esite-lab/.test(u)).map(u => [u, 404]))), _as: Object.fromEntries(l.filter(u => /omsport/.test(u)).map(u => [u, 'UA1'])) }), 5); }; TV.iptvHeaders = j => { out.hdr = j; };
      setPref('m3u', 'http://l.t/a.m3u'); if (!/gtv/.test(q)) { setPref('mode', 'sports'); uiApply(); homeLayout(); } listsAt = 0; await loadLists(); openUi(); await z(500);
      const row = document.querySelector(/gtv/.test(q) ? '#g-op' : '#s-op'), names = () => [...row.querySelectorAll('[data-ilist]')].map(x => x.querySelector('span').textContent);
      out.n = names().length; out.seen = row.getBoundingClientRect().height > 50; out.auto = asked.length; row.querySelector('[data-act="opchk"]').click(); await z(900); out.first = names().slice(0, 3); out.why = Object.fromEntries(OPENALL.map(c => [c.name, openSt(c) === 1 ? 'تعمل' : openWhy(c)])); out.left = names().length; out.sasked = asked.some(u => /#dcsite/.test(u)); { const c = OPENL.find(c => c.name === 'Sharjah Sports'); out.site = !!c && /maraya\.sba\.net\.ae\/live\/2#dcsite/.test(c.url); } out.panel = $('#ctxBody').textContent; ctxClose(); out.say = row.querySelector('small').textContent; out.asked = asked.length; out.acc = asked.some(u => /acc\.t/.test(u));
      row.querySelector('[data-i="1"]').click(); await z(900); const w = W.pop(); out.play = w && w[0][w[1]]; out.alts = altsFor('OMAN SPORTS HD', 'http://acc.t:80/live/me/secret/1.ts'); out.bah = altsFor('BAHRAIN SPORTS 1 HD', 'x').length;
      const SH = S.direct['Sharjah Sports'][0], KS = S.direct['KSA Sports 1'][0]; siteSaid(SH, '0'); siteSaid(KS, '1'); out.said = names(); out.salt = altsFor('Sharjah Sports HD', 'x').includes(SH); row.querySelector('[data-act="opchk"]').click(); await z(900); out.again = names(); ctxClose(); row.scrollIntoView({ block: 'center' }); return out;
    }, { q, S });
    ok(o.n === S.open.length && o.seen, n + ': the row has ' + o.n + ' seen ' + o.seen); ok(!o.auto, n + ': asked by itself'); ok(o.first.join() === 'Oman Sports TV,Bahrain Sports 1,Bahrain Sports 2', n + ': those that answer first ' + o.first); ok(!o.acc && o.asked === [...new Set(S.open.flatMap(n => S.direct[n]))].filter(u => !/#dcsite/.test(u)).length, n + ': asked ' + o.asked); ok(/٣|3/.test(o.say), n + ': says ' + o.say);
    ok(o.left === 3 + S.open.filter(n => S.direct[n].some(u => /#dcsite/.test(u))).length && o.site && !o.sasked && /محجوبة هنا/.test(o.panel) && /Jordan Sport 403/.test(o.panel), n + ': only what plays is left ' + o.left + ' ' + o.panel.slice(0, 200));
    ok(o.why['Jordan Sport'] === 'محجوبة هنا' && o.why['Al Iraqia Sport'] === 'رابطها تغيّر' && /from|الموقع/.test(o.panel) && /UA1/.test(o.hdr || ''), n + ': the reasons ' + JSON.stringify([o.why, o.hdr]).slice(0, 500));
    ok(o.play && /streamlock/.test(o.play.url), n + ': opened ' + JSON.stringify(o.play)); ok(o.alts.some(u => /omsport/.test(u)) && o.bah >= 1, n + ': the spare sources ' + JSON.stringify(o.alts) + o.bah);
    ok(!o.said.includes('Sharjah Sports') && !o.salt && o.said.indexOf('KSA Sports 1') === 3 && o.again.includes('Sharjah Sports'), n + ': a page that asks for a sign-in is left, one that played goes up, the check tries again ' + JSON.stringify([o.said, o.salt, o.again]));
    if (process.env.SHOT) { await p.waitForTimeout(500); await p.screenshot({ path: process.env.SHOT + (q.replace(/\W/g, '') || 'full') + '.png' }); } await cx.close();
  }
  await b.close(); if (bad.length) { console.log('❌ ' + bad.join('\n❌ ')); process.exit(1); } console.log('✅ open');
})();
