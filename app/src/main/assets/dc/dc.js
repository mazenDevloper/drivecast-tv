// Shahid's own page, driven by the remote: the episode (the long video) fills the screen; its advertisements are left as the page shows them
let x = null, from = 0, begun = 0, hold = 0, end = 0, n = 0;
const port = browser.runtime.connectNative('dc');
port.onMessage.addListener(m => {
  if ('from' in m) from = m.from;
  if (!x) return;
  if ('to' in m) x.currentTime = m.to;
  if ('pause' in m) { hold = m.pause; hold ? x.pause() : x.play(); }
});
const css = document.createElement('style');
css.textContent = `.__dcv{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;transform:none!important;opacity:1!important;z-index:2147483647!important;background:#000!important;object-fit:contain!important}
.__dca{transform:none!important;filter:none!important;perspective:none!important;contain:none!important;will-change:auto!important;clip-path:none!important;overflow:visible!important;z-index:2147483647!important}`;
document.documentElement.append(css);
const big = on => { if (x.classList.contains('__dcv') === on) return; x.classList.toggle('__dcv', on); for (let p = x.parentElement; p && p !== document.documentElement; p = p.parentElement) p.classList.toggle('__dca', on); };
// the cookies question is put out of sight, never answered: that is the viewer's to give
const cookies = () => { for (const b of document.querySelectorAll('button')) if (/^(حسناً|OK|Okay)$/i.test(b.textContent.trim())) for (let p = b.parentElement; p && p !== document.body; p = p.parentElement) if (getComputedStyle(p).position === 'fixed' && /خصوصيتك|privacy|cookie/i.test(p.textContent) && !p.querySelector('video')) { p.style.setProperty('display', 'none', 'important'); return; } };
setInterval(() => {
  n++; cookies();
  const all = [...document.querySelectorAll('video')]; x = all.find(v => v.duration > 300) || null;
  if (!x) return port.postMessage({ ad: all.some(v => !v.paused && v.currentTime > 0 && v.duration > 0) });
  const ad = all.some(v => v !== x && !v.paused && v.readyState > 2 && v.currentTime > 0) || !!(begun && x.paused && !hold && !end && !x.ended);
  if (!begun && !ad && !x.paused && x.readyState > 2 && x.currentTime > 0) { begun = 1; x.muted = false; x.volume = 1; if (from > 0 && from < x.duration - 60) x.currentTime = from; }
  // shortcut: a page that never starts by itself is asked once at 25 s, unless something stands over it (an advertisement in a frame)
  if (!begun && n === 25 && x.paused && ![...document.querySelectorAll('iframe')].some(f => f.getBoundingClientRect().width > innerWidth / 2)) x.play().catch(() => {});
  big(!!begun && !ad);
  if (begun && !end && (x.ended || x.duration - x.currentTime < 3)) { end = 1; x.pause(); return port.postMessage({ t: x.duration | 0, d: x.duration | 0, end: true }); }
  if (!end) port.postMessage({ t: x.currentTime | 0, d: x.duration | 0, p: x.paused, ad });
}, 1000);
