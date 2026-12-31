// 💡 the hint line follows the page, and a long OK on a plain button goes home
const { chromium } = require('playwright'), path = require('path');
(async () => {
  const b = await chromium.launch(), p = await (await b.newContext({ viewport: { width: 1920, height: 1080 } })).newPage(), errs = [];
  p.on('pageerror', e => errs.push(e.message)); await p.route('**/*', r => r.request().url().startsWith('file:') ? r.continue() : r.abort());
  await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html')); await p.waitForTimeout(1500);
  const h0 = await p.textContent('#hint'); await p.evaluate(() => { show('apps'); const x = document.createElement('button'); x.id = 'zz'; x.className = 'f'; x.textContent = 'x'; document.querySelector('#p-apps .scroll').appendChild(x); x.focus(); });
  const h1 = await p.textContent('#hint'); await p.keyboard.down('Enter'); await p.waitForTimeout(800); await p.keyboard.up('Enter'); await p.waitForTimeout(200);
  const on = await p.evaluate(() => document.querySelector('.page.on').id);
  console.log(JSON.stringify({ h0, h1, on }) + (errs.length ? ' errors: ' + errs.join('|') : ''));
  await b.close(); if (errs.length || !h0 || !h1.includes('الرئيسية') || on !== 'p-home') process.exit(1);
})();
