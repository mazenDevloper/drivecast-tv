// ⚡ first load + a held arrow through a 3000-item list, on a CPU slowed 4×. Fails above LOAD_MS (first rows) / HOLD_MS (p90 per press).
const { chromium } = require('playwright'), path = require('path');
const LOAD = +(process.env.LOAD_MS || 3000), HOLD = +(process.env.HOLD_MS || 120);
(async () => {
  const b = await chromium.launch(), p = await (await b.newContext({ viewport: { width: 1920, height: 1080 } })).newPage(), errs = [];
  p.on('pageerror', e => errs.push(e.message)); await p.route('**/*', r => r.request().url().startsWith('file:') ? r.continue() : r.abort());
  const c = await p.context().newCDPSession(p); await c.send('Emulation.setCPUThrottlingRate', { rate: 4 });
  const t0 = Date.now(); await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html'));
  await p.waitForFunction(() => document.querySelectorAll('.f').length > 5, null, { timeout: 20000 }); const load = Date.now() - t0;
  await p.waitForTimeout(1500);
  await p.evaluate(() => { SET.anim = 'off'; const pg = document.querySelector('.page.on'), d = document.createElement('div'); d.style.cssText = 'display:flex;flex-wrap:wrap'; d.innerHTML = Array.from({ length: 3000 }, (_, i) => `<button class="f" data-id="${i}" style="width:150px;height:90px">${i}</button>`).join(''); pg.appendChild(d); d.firstChild.focus(); });
  const lat = []; for (let k = 0; k < 40; k++) { const s = Date.now(); await p.keyboard.press('ArrowRight'); await p.evaluate(() => new Promise(r => requestAnimationFrame(r))); lat.push(Date.now() - s); }
  lat.sort((a, b) => a - b); const p90 = lat[36];
  console.log(`first rows ${load} ms (limit ${LOAD}) · held arrow p90 ${p90} ms, max ${lat[39]} ms (limit ${HOLD})` + (errs.length ? ' · page errors: ' + errs.slice(0, 3).join(' | ') : ''));
  await b.close(); if (errs.length || load > LOAD || p90 > HOLD) process.exit(1);
})();
