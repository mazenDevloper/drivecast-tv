// 🗂 the folder column folds when the cursor is in the channels and unfolds when it comes back
const { chromium } = require('playwright'), path = require('path');
(async () => {
  const b = await chromium.launch(), p = await (await b.newContext({ viewport: { width: 1920, height: 1080 } })).newPage(), errs = [];
  p.on('pageerror', e => errs.push(e.message)); await p.route('**/*', r => r.request().url().startsWith('file:') ? r.continue() : r.abort());
  await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html')); await p.waitForTimeout(1200);
  const r = await p.evaluate(async () => {
    const d = document.createElement('div'); d.className = 'ibrowse'; d.style.cssText = 'position:fixed;top:100px;left:0;right:0;z-index:9';
    d.innerHTML = '<div class="glist" id="tg"><button class="chip f">🇸🇦 الرياضة <small>12</small></button><button class="chip f">أفلام</button></div><div class="grid ch"><button class="f" id="c1">قناة</button><button class="f">قناة ٢</button></div>'; document.body.appendChild(d);
    const w = () => Math.round(document.getElementById('tg').getBoundingClientRect().width), wait = () => new Promise(r => setTimeout(r, 400));
    document.querySelector('#tg .chip').focus(); await wait(); const open = w(); document.getElementById('c1').focus(); await wait(); const folded = w(); document.querySelector('#tg .chip').focus(); await wait();
    return { open, folded, back: w() };
  });
  console.log(JSON.stringify(r) + (errs.length ? ' errors: ' + errs.join('|') : ''));
  await b.close(); if (errs.length || !(r.folded < 100 && r.open > 200 && r.back > 200)) process.exit(1);
})();
