// 🪶 a long list that grew then was hidden shrinks back, and still grows again when its page returns
const { chromium } = require('playwright'), path = require('path');
(async () => {
  const b = await chromium.launch(), p = await (await b.newContext({ viewport: { width: 1920, height: 1080 } })).newPage(), errs = [];
  p.on('pageerror', e => errs.push(e.message)); await p.route('**/*', r => r.request().url().startsWith('file:') ? r.continue() : r.abort());
  await p.goto('file://' + path.resolve(__dirname, '../app/src/main/assets/home/index.html')); await p.waitForTimeout(1500);
  const r = await p.evaluate(async () => {
    show('apps'); const box = document.createElement('div'); document.querySelector('#p-apps .scroll').appendChild(box);
    chunkList(box, Array.from({ length: 1000 }, (_, i) => i), (c, i) => `<button class="f" data-i="${i}">${c}</button>`);
    box.querySelector('[data-i="30"]').focus(); await new Promise(r => setTimeout(r, 100)); for (let k = 0; k < 10; k++) { const l = box.lastElementChild; l.focus(); await new Promise(r => setTimeout(r, 20)); }
    const grown = box.children.length; show('home'); trimHidden(); const trimmed = box.children.length;
    show('apps'); const last = box.lastElementChild; last.focus(); await new Promise(r => setTimeout(r, 50)); const again = box.children.length;
    return { grown, trimmed, again, first: box.firstElementChild.dataset.i };
  });
  console.log(JSON.stringify(r) + (errs.length ? ' errors: ' + errs.join('|') : ''));
  await b.close(); if (errs.length || !(r.grown > r.trimmed && r.trimmed <= 36 && r.again > r.trimmed && r.first === '0')) process.exit(1);
})();
