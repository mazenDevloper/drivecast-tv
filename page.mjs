import { firefox } from 'playwright'; import fs from 'fs'; fs.mkdirSync('out', { recursive: true });
const T = (x, n = 15000) => Promise.race([x, new Promise(r => setTimeout(() => r('late'), n))]).catch(e => String(e).slice(0, 150));
const b = await firefox.launch({ firefoxUserPrefs: { 'media.autoplay.default': 0 } });
for (const k of ['medeniyyettv', 'aztv']) {
  const p = await (await b.newContext({ viewport: { width: 1280, height: 720 } })).newPage(), u = new Set();
  p.on('request', r => { const x = r.url(); if (/m3u8|\.mpd/.test(x)) u.add(x.split('?')[0]); });
  await p.goto('https://www.aztv.az/live-tv/player/' + k, { timeout: 45000 }).catch(e => console.log(String(e).slice(0, 200))); await p.waitForTimeout(20000); const s1 = await T(p.screenshot({ path: `out/page-${k}.png`, timeout: 12000 }));
  fs.appendFileSync('out/report.md', `- ${k} ${p.url()} "${await T(p.title())}" shot:${typeof s1} ${[...u].join(' ')}\n`);
}
const p = await (await b.newContext()).newPage(); await p.goto('https://www.aztv.az/live-tv', { timeout: 45000 }).catch(() => {}); await p.waitForTimeout(6000);
fs.appendFileSync('out/report.md', '- links ' + await T(p.evaluate(() => JSON.stringify([...document.querySelectorAll('a[href*="live-tv"],a[href*="player"]')].map(a => [a.textContent.trim().slice(0, 40), a.href]).slice(0, 40)))) + '\n'); process.exit(0);
