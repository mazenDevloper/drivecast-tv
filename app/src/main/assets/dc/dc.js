// DriveCast's hand on a broadcaster's own page. The player (Main.java) says what is wanted of it (conf.mode): «vod» an episode, «live» a channel or a match,
// «hand» nothing at all: the viewer himself has the pointer (signing in, once). The page plays with its own player, by its own rules and with the viewer's own
// account; what is done here is what he would do with a mouse: choose the channel, press play, turn the sound on, fill the screen. Advertisements are left as they are.
// Nothing the viewer types is read here, and a page's check of the visitor is left to the page and to him.
const TOP = window === window.top;
let port = null, C = null, x = null, n = 0, begun = 0, hold = 0, end = 0, last = 0, clip = 0, still = 0, fixes = 0, fit = 0, quiet = 0, looked = 0, done = 0, up = 0, calm = 0, idle = 0, sent = '', maps = '', pressed = [], signs = [], frame = null;
const say = m => { try { if (port) port.postMessage(C && C.q ? { ...m, q: C.q } : m); } catch (e) { port = null; } };   // (q: which channel this is said of: on a guide the page stays, and its last words of the one before are not of this one)
function link() {
  port = browser.runtime.connectNative('dc');
  port.onMessage.addListener(m => {
    if (m.conf) { const at = x; C = { press: [], step: 0, ...m.conf }; C.names = [...(C.names || []), ...(/^img:/.test(C.tile || '') && (C.names || []).length ? [C.tile] : [])].map(nid).filter(Boolean); C.not = (C.not || []).map(nid).filter(t => t && !C.names.includes(t)); C.place = C.watched ? seg(location.href) : seg(C.url); C.path0 = path(location.href); C.came = C.step > 0 && C.step >= C.press.length && !C.stay && !!C.url && path(C.url) !== path(location.href); /* (a channel pressed in the guide led to this page: it is its own) */ if (C.stay) { if (at) at.muted = true; big(false); clean(false); wide(null); x = null; } if (C.host && C.mode !== 'vod' && browser.runtime.sendMessage) browser.runtime.sendMessage({ keep: C.host }).catch(() => {}); n = last = clip = still = done = up = calm = idle = begun = 0; sent = maps = ''; C.t0 = performance.now(); dirty = 1; signs = []; if (C.mode === 'hand') { big(false); wide(null); } return; }
    if (m.frame) return wide([...document.querySelectorAll('iframe')].sort((a, b) => (b.src === m.frame) - (a.src === m.frame) || area(b) - area(a))[0]);   // the player stands in another site's frame: that frame fills the screen
    if (m.ins) { const f = document.activeElement; if (f && C && C.mode === 'hand') document.execCommand('insertText', false, m.ins); return; }   // letters that have no key (Arabic), from his phone
    if ('fit' in m) { fit = m.fit; if (x && x.classList.contains('__dcv')) shape(x); }
    if (m.roll) return roll(m.roll);
    if (m.fr) { if (C) { C.fr = 1; if (C.mark) C.mark.moved = 1; } return; }   // (its picture stands in a frame, and waits there, unheard, until this page is known to show what was asked for)
    if (m.free) { if (C) C.hold1 = 0; return; }
    if ('fin' in m) { if (C) { C.fin = 1; look(); } return; }
    if ('hush' in m) { quiet = m.hush; if (x) quiet ? x.muted = true : loud(x); }   // the adhan: silent until it ends
    if (!x) return;
    if ('to' in m) goal(m.to);
    if ('pause' in m) { hold = m.pause; hold ? x.pause() : x.play().catch(() => {}); }
  });
}

const css = document.createElement('style');
css.textContent = `.__dcv{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;min-width:0!important;min-height:0!important;margin:0!important;border:0!important;transform:none!important;opacity:1!important;visibility:visible!important;z-index:2147483647!important;background:#000!important;object-fit:contain!important}
.__dca{transform:none!important;filter:none!important;perspective:none!important;contain:none!important;will-change:auto!important;clip-path:none!important;overflow:visible!important;z-index:2147483647!important;opacity:1!important}
.__dcv.__dcf1{object-fit:cover!important}.__dcv.__dcf2{object-fit:fill!important}
.__dcon :is(button,a,svg,img,input,[role=button],[role=slider],[role=toolbar],[class*=cursor-pointer],[data-testid*=btn i],[data-testid*=button i]):not(.__dca){visibility:hidden!important}.__dcon .__dcv.__dcv.__dcv{visibility:visible!important}`;
(document.head || document.documentElement).append(css);
const area = e => { try { const r = e.getBoundingClientRect(); return Math.max(0, r.width) * Math.max(0, r.height); } catch (_) { return 0; } };
const seen = e => area(e) > 16 && getComputedStyle(e).visibility !== 'hidden';
/** on the screen now, with nothing over it (a menu that is folded away says «log in» too, out of sight) */
const shown = e => { const r = e.getBoundingClientRect(), a = (r.left + r.right) / 2, b = (r.top + r.bottom) / 2; if (a < 0 || b < 0 || a > innerWidth || b > innerHeight) return false; for (let p = e; p && p !== document.body; p = p.parentElement) if (+getComputedStyle(p).opacity < .1) return false; const t = document.elementFromPoint(a, b); return !t || t === e || e.contains(t) || t.contains(e); };
const text = e => String(e.getAttribute('aria-label') || e.innerText || e.getAttribute('alt') || e.getAttribute('title') || '').replace(/\s+/g, ' ').trim();
const all = q => [...document.querySelectorAll(q)];
// 🪶 (1 Jan: «بطء في التحميل») a TV's processor has the page itself to run: its words are read once for all that is asked of them, without laying anything out, and again only when it has changed. What is
// found so is then looked at on the screen (seen), so that a word out of sight stays unseen
let dirty = 1, said = [], top0 = ''; const HIT = 'a,button,[role=button],[role=tab],[role=link],[role=menuitem],li,h1,h2,h3,h4,h5';
new MutationObserver(() => { dirty = 1; }).observe(document.documentElement, { subtree: true, childList: true, characterData: true, attributes: true, attributeFilter: ['aria-label', 'alt', 'title', 'class', 'style', 'hidden'] });
const tidy = t => String(t || '').replace(/\s+/g, ' ').trim();
/** «…/logos/AD_Sports-1HD.png?w=200» → «AD Sports 1 HD» */
const file = i => { let u = i.currentSrc || i.src || ''; if (!/^https?:/.test(u)) return ''; try { const q = /[?&]url=([^&]+)/.exec(u); if (q) u = decodeURIComponent(q[1]); u = decodeURIComponent(u.replace(/[?#].*$/, '').replace(/^.*\//, '')); } catch (e) { return ''; } return u.replace(/\.\w{3,4}$/, '').replace(/[_\-.+]+/g, ' ').replace(/([a-z])(\d)/gi, '$1 $2').replace(/(\d)([a-z])/gi, '$1 $2').trim().slice(0, 80); };
/** [its words, the element]: every short text on the page, and what its buttons, links and pictures are called */
function words() {
  if (!dirty) return said; dirty = 0; said = []; top0 = ''; if (!document.body) return said; const own = new Set();
  for (const e of all(HIT + ',img,[aria-label],[title]')) { let t = e.getAttribute('aria-label') || (e.tagName === 'IMG' ? '' : e.textContent); if (t && t.length > 400) continue; t = tidy(t || e.getAttribute('alt') || e.getAttribute('title')); if (t && t.length < 121) { said.push([t, e]); own.add(e); } if (e.tagName === 'IMG') { const f = file(e); if (f) said.push([f, e, 1]); } }
  const w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT); for (let q = w.nextNode(); q; q = w.nextNode()) { const v = q.nodeValue; if (v.length > 400 || !/\S/.test(v)) continue; let e = q.parentElement; if (!e || own.has(e) || /^(SCRIPT|STYLE|NOSCRIPT|TEMPLATE|OPTION)$/.test(e.tagName)) continue; own.add(e); let t = tidy(e.childElementCount ? (e.childElementCount < 4 && e.textContent.length < 200 ? e.textContent : v) : e.textContent); if (t && t.length < 121) said.push([t, e]); }
  return said;
}
/** the first words one reads on the page (and only those: reading them all lays the whole page out) */
function head() {
  words(); if (top0) return top0; const w = document.createTreeWalker(document.body || document.documentElement, NodeFilter.SHOW_TEXT); let o = '', k = 0;
  for (let q = w.nextNode(); q && o.length < 700 && k < 400; q = w.nextNode()) { if (!/\S/.test(q.nodeValue)) continue; const e = q.parentElement; if (!e || /^(SCRIPT|STYLE|NOSCRIPT|TEMPLATE)$/.test(e.tagName)) continue; k++; if (e.getClientRects().length) o += tidy(q.nodeValue) + ' '; }
  return top0 = o || ' ';
}
/** how much there is to read on it (an empty shell, or a page) */
const much = () => head().trim().length;
const deep = q => { const out = [], walk = r => { out.push(...r.querySelectorAll(q)); for (const e of r.querySelectorAll('*')) { const s = e.openOrClosedShadowRoot || e.shadowRoot; if (s) walk(s); } }; walk(document); return out; };
const videos = () => { const l = all('video'); return l.length || n % 3 ? l : deep('video'); };
const wide = e => { if (frame && frame !== e) frame.classList.remove('__dcv'); frame = e || null; if (e) { e.classList.add('__dcv'); lift(e); } };
const lift = e => { for (let p = e.parentElement; p && p !== document.documentElement; p = p.parentElement) p.classList.add('__dca'); };
const shape = v => { v.classList.toggle('__dcf1', fit === 1); v.classList.toggle('__dcf2', fit === 2); };   // the picture's size, as he chose it: whole, filling the screen, stretched
// while it plays the page's own buttons do not stand over the picture: a channel is watched, not a page. They are back the moment it stops, an advertisement comes, or he has the pointer
const clean = on => document.documentElement.classList.toggle('__dcon', !!on);
const big = on => {
  if (!on) clean(false);
  for (const v of all('video.__dcv')) if (!on || v !== x) { v.classList.remove('__dcv'); for (const p of all('.__dca')) p.classList.remove('__dca'); }
  if (on && x && !x.classList.contains('__dcv')) { x.classList.add('__dcv'); shape(x); lift(x); }
};
const press = e => (e.closest('a,button,[role=button],[role=tab],[role=link]') || e).click();
/** as a hand does it: brought into view, then the TV itself touches that very place (Main.tap), whatever the page is made with: a guide's channels are often not links nor buttons. Covered, or not heard: the element's own click */
const hits = (t, e) => !!t && (t === e || e.contains(t) || t.contains(e));
/** the very thing, not the whole list it stands in */
const tight = (t, e) => !!t && (t === e || e.contains(t) || (t.contains(e) && area(t) < area(e) * 6));
// 🎯 (1 Jan, match day: «يبحث عن دبي الرياضية 1 ويضغط دبي ريسنج 1») the TV touches a place, and a list may move under the finger: what would land on anything else than what was meant never reaches the page
for (const q of ['touchstart', 'pointerdown', 'mousedown', 'touchend', 'pointerup', 'mouseup', 'click']) addEventListener(q, e => {
  const k = C && C.mode === 'live' && C.mark, b = k && k.goal; if (!b || k.on || !e.isTrusted || performance.now() - k.t > 2500) return; if (e.composedPath().includes(b) || tight(e.target, b)) { k.on = 1; return; }   // (touched: what follows is that same touch, though the guide may have drawn itself anew under it)
  e.stopImmediatePropagation(); if (e.cancelable) e.preventDefault(); if (!k.off) { k.off = 1; say({ k: 'log', t: 'the list moved: that touch was stopped' }); }
}, { capture: true, passive: false });
function touch(e, k0) {
  const b = e.closest('a,button,[role=button],[role=tab],[role=link]') || e; let r = b.getBoundingClientRect(); const over = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2), cut = !over || (over !== b && !b.contains(over) && over.contains(b) && area(over) > area(b) * 6);   // (inside the window, yet below the edge of the guide's own list)
  if (cut || r.top < 0 || r.bottom > innerHeight || r.left < 0 || r.right > innerWidth) { b.scrollIntoView({ block: 'center', inline: 'center', behavior: 'instant' }); r = b.getBoundingClientRect(); }
  const at = [r.left, r.top, r.width].map(Math.round).join(), k = C.mark; if (k && k.e === e && !k.sent) { if (!b.isConnected) { if (k.step !== undefined) C.step = k.step; C.mark = null; return; } if (k.at !== at && (k0 || 0) < 14) { k.at = at; setTimeout(() => { if (C.mark === k) touch(e, (k0 || 0) + 1); }, 110); return; } k.sent = 1; k.t = performance.now(); k.goal = b; }   // (it has to have stood still)
  const q = e.getBoundingClientRect(), z = q.width * q.height > 16 && q.width <= r.width + 1 ? q : r, a = z.left + z.width / 2, c = z.top + z.height / 2, w = window.visualViewport || { offsetLeft: 0, offsetTop: 0, width: innerWidth };
  if (a > 0 && c > 0 && a < innerWidth && c < innerHeight && tight(document.elementFromPoint(a, c), b)) { if (C.mark) C.mark.tap = b; return say({ k: 'tap', x: (a - w.offsetLeft) / w.width, y: (c - w.offsetTop) / w.width }); } press(e);
}
const plays = v => !v.paused && v.readyState > 2 && v.currentTime > 0;
// no end, or an end that moves on: a live picture. A clip of a fixed length is a promo or an advertisement; a very long one is a match shown again
// ⚡ (1 Jan: «بطء في التحميل») many players give a live picture an end that moves on only with its next piece, four to ten seconds later, and so long the page itself was shown as if an advertisement played.
// Where it starts says it at once: a clip starts at its beginning, a live picture is joined near its end, or leaps there (known only of a video whose start was seen here)
const endless = v => { const d = v.duration; if (d === Infinity || d > 2e5) return true; if (d !== d) return false; if (v.__d0 === undefined) v.__d0 = d; if (d > v.__d0 + 1) return true; const t = v.currentTime; return v.__t0 !== undefined && v.__new === v.currentSrc && d - t < 240 && (v.__t0 > 4 || t - v.__t0 > (performance.now() - v.__n0) / 1000 + 5); };
for (const q of ['loadedmetadata', 'playing', 'durationchange']) document.addEventListener(q, e => {
  const v = e.target; if (v.tagName !== 'VIDEO') return; if (q === 'loadedmetadata') { v.__new = /^blob:/.test(v.currentSrc) ? v.currentSrc : ''; v.__t0 = v.__d0 = undefined; } else if (q === 'playing') { if (v.__new && v.__new === v.currentSrc && v.__t0 === undefined) { v.__t0 = v.currentTime; v.__n0 = performance.now(); } } else if (C && C.mode === 'live' && !begun && !done && plays(v)) setTimeout(look, 0);
}, true);

// 🎯 (1 Jan) not a word of it is heard either before it is known to be the one asked for: a picture that starts is silent from its first moment, until then. An advertisement keeps its sound (picture)
for (const q of ['play', 'loadstart', 'loadedmetadata', 'playing']) document.addEventListener(q, e => { const v = e.target; if (v.tagName === 'VIDEO' && C && C.mode === 'live' && !C.link && !begun && !C.hand1 && (C.must || C.list || C.hold1) && !v.muted) { v.muted = true; v.__hush = 1; } }, true);
// 🔊 (30 Dec: «يبدأ التشغيل صامت») a page starts its picture muted (a browser lets only a silent one start by itself) and puts its own setting back after each part of the programme: sound
// given once at the start was lost. While it plays here it has sound, at every look and the moment the page takes it away
const loud = v => { if (quiet) { v.muted = true; return; } if (v.muted) { v.muted = false; fixes++; } if (v.defaultMuted) v.defaultMuted = false; if (v.volume < 1) v.volume = 1; if (fixes === 4) { fixes++; clean(false); const b = find('^(unmute|turn sound on|إلغاء كتم الصوت|إلغاء الكتم|تشغيل الصوت)$'); if (b) press(b); } };
document.addEventListener('volumechange', e => { if (e.target === x && begun && !hold && (x.muted || x.volume < 1) && fixes < 60) loud(x); }, true);

/** what he pressed himself, so that it is known again: its words, its picture's file, its place among its like */
const like = e => { const p = e.parentElement; return p ? [...document.querySelectorAll(e.tagName + (typeof e.className === 'string' && e.className.trim() ? '.' + e.className.trim().split(/\s+/).slice(0, 2).map(CSS.escape).join('.') : ''))].filter(seen) : [e]; };
function sign(e) {
  const b = e.closest('a,button,[role=button],[role=tab],[role=link],li') || e, i = b.tagName === 'IMG' ? b : b.querySelector('img') || (e.tagName !== 'IMG' && e.parentElement && area(e.parentElement) < innerWidth * innerHeight * .15 ? e.parentElement.querySelector('img') : null), t = tidy(text(b)).slice(0, 60), l = like(b);
  return { t: t.length < 60 ? t : '', f: i ? (i.currentSrc || i.src || '').replace(/^https?:\/\/[^/]+|[?#].*$/g, '').slice(-90) : '', h: b.getAttribute('href') || '', d: b.id || b.getAttribute('data-testid') || '', g: b.tagName, n: l.indexOf(b), m: l.length };
}
/** of the places where one picture stands, the one in the guide's own line of channels */
function lined(c) {
  if (c.length < 2) return c[0] || null; const l = all('img').filter(seen), src = e => e.currentSrc || e.src, box = new Map(l.map(e => [e, e.getBoundingClientRect()]));
  const line = e => { const r = box.get(e); return new Set(l.filter(o => { const q = box.get(o); return Math.abs(q.width - r.width) < 4 && (Math.abs(q.left - r.left) < 4 || Math.abs(q.top - r.top) < 4); }).map(src)).size; }; return c.map(e => [line(e), area(e), e]).sort((p, q) => q[0] - p[0] || p[1] - q[1])[0][2];
}
function kept(j) {
  let k; try { k = JSON.parse(j); } catch (e) { return null; } if (C && C.names.length && (clash(k.t) || clash(fileOf(k.f)))) { if (!C.forgot) { C.forgot = 1; say({ k: 'forget' }); } return null; }   // (another channel was pressed for this one that time)
  const up = i => i.closest('a,button,[role=button],[role=tab],[role=link],li') || i;
  if (k.h && k.h.length > 1 && !/^(#|javascript)/.test(k.h)) { const e = all('a[href]').find(a => a.getAttribute('href') === k.h && seen(a)); if (e) return e; }
  if (k.f && k.f.length > 5) { const l = all('img').filter(i => (i.currentSrc || i.src || '').includes(k.f) && seen(i)), t = k.t ? l.filter(i => tidy(text(up(i))) === k.t) : [], e = t.length ? lined(t) : l.length < 3 || !k.t ? lined(l) : null; if (e && (k.t || new Set(l.map(i => tidy(text(up(i))))).size < 2)) return up(e); }   // (one picture for many of them says nothing)
  if (k.t) { const e = words().filter(w => w[0] === k.t && seen(w[1])).map(w => w[1]).sort((a, b) => (b.tagName === k.g) - (a.tagName === k.g) || area(a) - area(b))[0]; if (e) return e; }
  if (k.d) { const l = all('[data-testid]').filter(q => q.getAttribute('data-testid') === k.d && seen(q)), e = document.getElementById(k.d) || (l.length === 1 ? l[0] : null); if (e && seen(e)) return e; } return null;
}
/** the smallest thing on the page that says this: exactly first, then as a part of a short text. Channels are often pictures: their alt or title says it */
function find(re, ok, ch) {
  if (/^sig:/.test(re)) return kept(re.slice(4)); if (/^img:/.test(re)) {   // a channel known by its picture's file only. The same picture may stand elsewhere too (under the player, on its programmes): the one meant stands in a line of other channels' pictures
    const w = re.slice(4); return lined(all('img').filter(e => (e.currentSrc || e.src).includes(w) && seen(e)));
  }
  let R; try { R = new RegExp(re, 'i'); } catch (e) { return null; } let best = null, bs = 1e9;
  for (const [t, e, pic] of words()) {
    if (t.length > 70 || !R.test(t) || (ch && C.names.length && clash(t)) || !seen(e) || (ok && !ok(e)) || (C && C.picked && C.list && e.closest(C.list))) continue;
    const m = R.exec(t)[0], s = (pic ? 300 : 0) + (t.length - m.length) * 10 + e.getElementsByTagName('*').length + (e.closest('a,button,[role=button],[role=tab],[role=link]') ? 0 : 5); if (s < bs) { bs = s; best = e; }
  }
  return best;
}
// the cookies question: refused where the page offers it, else put out of sight — never accepted: that is the viewer's to give
function cookies() {
  const bs = words().filter(x => x[1].tagName === 'BUTTON' && x[0].length < 40), no = document.getElementById('onetrust-reject-all-handler') || (bs.find(b => /^(reject all( cookies)?|decline( all)?|رفض الكل|رفض الجميع)$/i.test(b[0])) || [])[1]; if (no && seen(no)) return no.click();
  for (const [t, b] of bs) if (/^(حسناً|حسنا|OK|Okay|موافق|قبول الكل|accept( all)?( cookies)?)$/i.test(t)) for (let p = b.parentElement; p && p !== document.body; p = p.parentElement) if (getComputedStyle(p).position === 'fixed' && /خصوصيتك|ملفات تعريف|الكوكيز|privacy|cookie/i.test(p.textContent) && !p.querySelector('video,input')) { p.style.setProperty('display', 'none', 'important'); return; }
}
// what a page asks before it lets one watch, answered «not now»; and an advertisement's own «skip», once it may be pressed
const LATER = /^(maybe later|not now|no,? thanks|continue in browser|continue on web|لاحق[اً]*|ربما لاحق[اً]*|ليس الآن|المتابعة في المتصفح|لا،? شكر[اً]*)$/i, SKIP = /^(skip( the)?( ads?)?|تخط[يّى]+( ال[إا]علان(ات)?)?)[\s»›>]*$/i;
const small = re => { for (const [t, e] of words()) if (t.length < 60 && e.childElementCount < 4 && re.test(t) && !/^(IMG|LI|H\d|P)$/.test(e.tagName) && seen(e)) return e; return null; };

const LOGIN = '^(log ?in|sign ?in|login|(log|sign) ?in ?/ ?(sign ?up|register)|تسجيل (ال)?دخول( ?/ ?إنشاء حساب)?|سج[ّ]?ل (ال)?دخول(ك)?|(ال)?دخول)$';
const OUT = '^((log|sign) ?out|تسجيل (ال)?خروج|سج[ّ]?ل خروج(ك)?|(ال)?خروج)$';   // said only to one who is signed in
const SIGN = /^(create an account or log ?in|(please )?(log|sign) ?in to (continue|watch|your)|please (log|sign) ?in|you need to (log|sign) ?in|سج[ّ]?ل(ي)? (الدخول|دخولك|دخول)|(يرجى|الرجاء) تسجيل الدخول|تسجيل الدخول (للمتابعة|للمشاهدة|إلى)|يجب تسجيل الدخول|أنشئ حساب|subscribe (now )?to watch|اشترك (الآن )?(للمشاهدة|لمشاهدة|لتشاهد))/i;
const field = e => /^(text|email|tel|password|number|)$/.test(e.getAttribute('type') || '') && e.type !== 'search' && !/search|بحث/i.test([e.name, e.id, e.placeholder, e.getAttribute('aria-label')].join(' ')) && seen(e);
const mid = e => { const r = e.getBoundingClientRect(), a = (r.left + r.right) / 2 / innerWidth, b = (r.top + r.bottom) / 2 / innerHeight; return a > .15 && a < .85 && b > .1 && b < .95; };
/** does the page ask who is watching? fields to fill, or its words in the middle of the screen; and when nothing plays for long, its «log in» button is enough */
const asks = head => all('input').some(e => (e.type === 'password' || e.type === 'email' || e.type === 'tel') && seen(e)) || words().some(([t, e]) => e.childElementCount < 3 && /^(H\d|P|SPAN|DIV|BUTTON)$/.test(e.tagName) && SIGN.test(t) && seen(e) && mid(e))
  || (head !== 0 && n > 20 && !C.free && !C.mine && !!find(LOGIN, shown) && !find(OUT));   // (C.mine: his account is linked here: a word in a corner is not enough)
/** his account is known, and what he has paid for does not hold this channel: the page offers it to him. That is no «sign in» */
const PLAN = /^(subscribe (now )?to (watch|this)|upgrade( now| your (plan|package))?$|get this channel|اشترك (الآن )?(للمشاهدة|لمشاهدة|لتشاهد|في هذه)|(قم ب)?ترقية (ال)?(باقة|باقتك|اشتراك)|(هذه|هذا) (ال)?(قناة|محتوى) (غير|ليس|ليست) (متاح|متاحة|مشمول|ضمن)|رقّ? ?باقتك)/i;
const sign0 = () => why(C.mine && !all('input').some(e => (e.type === 'password' || e.type === 'email' || e.type === 'tel') && seen(e)) && words().some(([t, e]) => PLAN.test(t) && seen(e) && mid(e)) ? 'plan' : 'sign');
/** what the page looks like when a channel was not found on it: its own words, for the log (never what is in a field) */
const looks = () => ({ path: location.host + location.pathname, title: document.title.slice(0, 90), words: (document.body ? document.body.innerText : '').replace(/\s+/g, ' ').slice(0, 400), buttons: [...new Set(all('a,button,[role=button],img[alt]').filter(seen).map(e => text(e).slice(0, 40)).filter(Boolean))].slice(0, 60), links: [...new Set(all('a[href]').map(a => { try { return new URL(a.href).pathname; } catch (e) { return ''; } }).filter(x => x.length > 1))].slice(0, 70), video: videos().map(v => [v.readyState, v.paused ? 1 : 0, Math.round(area(v) / 1000), v.error ? v.error.code : 0].join('/')) });   // (words, not a list in a list: the engine drops the whole message for one)
/** the page's own refusal of this network or country, in its words */
const REFUSED = /request could not be satisfied|^access denied|^40[13] |(^|· )403 |request (was )?blocked|403 forbidden|web page blocked|the url you requested has been blocked|access to the site has been (temporar(y|ily) )?blocked|not available in your (country|region|location|area)|غير متا[ححة]+ في (بلدك|منطقتك|دولتك)/i;
const why = (code, more) => { if (done) return; done = 1; say({ k: 'why', code, ...looks(), ...more }); };

// 📋 what is on now on the site itself: the page's own links to its live matches, by their words. The match asked for is the one that names its two sides
const flat = s => String(s || '').toLowerCase().normalize('NFKD').replace(/[\u0300-\u036f\u064b-\u0652\u0640]/g, '').normalize('NFC').replace(/[أإآ]/g, 'ا').replace(/ة/g, 'ه').replace(/ى/g, 'ي').replace(/[^a-z0-9\u0621-\u064a]+/g, ' ').replace(/(^| )ال/g, '$1').trim();
function links() {
  const m = new Map(); for (const a of all(C.list)) { const u = a.href; if (!u || !/^https?:/.test(u)) continue; let t = text(a), e = a; const al = [...a.querySelectorAll('img[alt]')].map(i => i.alt).filter(Boolean); for (let k = 0; k < 2 && t.length < 6 && e.parentElement; k++) { e = e.parentElement; t = text(e).slice(0, 120); }
    const s = [t, ...al].join(' · ').replace(/\s+/g, ' ').slice(0, 200), o = m.get(u); if (!o || o.t.length < s.length) m.set(u, { t: s, u, live: /مباشر|الآن|\blive\b|\bnow\b/i.test(s) ? 1 : 0 }); }
  return [...m.values()].slice(0, 120);
}
// the addresses of the matches the page lists (today's and the coming days'), told to DriveCast: the next one opens on its own page at once, without looking for it
const mapped = () => { if (!C.list) return; const l = links().map(o => ({ u: o.u, t: o.t.slice(0, 160) })), s = JSON.stringify(l.map(o => o.u)); if (l.length && s !== maps) { maps = s; say({ k: 'map', l }); } };
// a name's bones: its consonants, the same for «نوتنغهام», «نوتنجهام» and «Nottingham» (as the home page compares its channels)
const LAT = { ب: 'b', ت: 't', ث: 't', ج: 'j', ح: '', خ: 'k', د: 'd', ذ: 'd', ر: 'r', ز: 'z', س: 's', ش: 's', ص: 's', ض: 'd', ط: 't', ظ: 'z', غ: 'j', ف: 'f', ق: 'k', ك: 'k', ل: 'l', م: 'm', ن: 'n' };
const bone = w => { let o = ''; for (const c of w.replace(/تش/g, 'ش').replace(/c(?=[eiy])/g, 's')) o += c in LAT ? LAT[c] : /[a-z0-9]/.test(c) ? c : ''; return o.replace(/ph/g, 'f').replace(/[sc]h/g, 's').replace(/th/g, 't').replace(/kh/g, 'k').replace(/gh/g, 'j').replace(/p/g, 'b').replace(/c/g, 'k').replace(/q/g, 'k').replace(/g/g, 'j').replace(/v/g, 'f').replace(/x/g, 'ks').replace(/[aeiouyhw]/g, '').replace(/(.)\1+/g, '$1'); };
const COMMON = /^(fc|cf|sc|ac|afc|cd|club|city|united|real|town|sporting|athletic|vs|and|the|watch|live|ضد|نادي|سبورت|يونايتد|سيتي|تاون|ريال|اتلتيكو|سبورتينغ|سبورتينج|مباشر|مباراه|شاهد|تابع|سعودي|قطري|اماراتي|عماني|مصري|كويتي|بحريني|عراقي|اردني|saudi|qatar)$/;
const MON = 'jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec|يناير|فبراير|مارس|[أا]بريل|مايو|يونيو|يوليو|[أا]غسطس|سبتمبر|[أا]كتوبر|نوفمبر|ديسمبر'.split('|');
/** is this card's match on at the hour of the one asked for? «مباشر», or its own hour (and day, when it says one) */
const timely = o => { if (o.live) return true; if (!C.at) return false; const t = o.t, h = /(\d{1,2}):(\d\d)\s*(ص|م|am\b|pm\b)?/i.exec(t), a = new Date(C.at * 1000); if (!h) return false; if (h[3]) h[1] = +h[1] % 12 + (/م|pm/i.test(h[3]) ? 12 : 0); const d = /(\d{1,2})\s+([A-Za-z\u0621-\u064a]{3,})/.exec(t.replace(h[0], ' ')), k = d ? MON.findIndex(m => new RegExp('^' + m, 'i').test(d[2])) % 12 : -1; return Math.abs((+h[1] * 60 + +h[2]) - (a.getHours() * 60 + a.getMinutes())) < 16 && (k < 0 || (+d[1] === a.getDate() && k === a.getMonth())); };
// «مانشستر سيتي» is not «مانشستر يونايتد», nor «أتلتيكو مدريد» «ريال مدريد»: where a side is known by its sound only, the word beside it has to be its own too
const QUAL = [/^(city|سيتي)$/, /^(united|utd|يونايتد)$/, /^(real|ريال)$/, /^(atletico|athletic|اتلتيكو|اتلتيك)$/, /^(inter|انتر)$/], YOUNG = /(^| )(u ?\d\d|تحت \d\d|women|ladies|سيدات|نسائي|نسائيه|reserves?|رديف)( |$)/;
const beside = (s, b, l) => l.some((z, k) => { if (COMMON.test(z) || bone(z) !== b) return false; const q = [l[k - 1], l[k + 1]].map(y => y ? QUAL.findIndex(r => r.test(y)) : -1).filter(y => y >= 0); return !q.length || q.some(y => s.some(n => n.split(' ').some(w => QUAL[y].test(w)))); });
const ENDS = /(^| )(fc|sc|cf|afc|ac|cd|club|نادي)(?= |$)/g, sidesOf = () => (C.want || []).map(s => [...new Set(String(s).split('|').map(flat).flatMap(z => [z, z.replace(ENDS, '').trim()]))].filter(z => z.length > 2)).filter(s => s.length);
/** how the two sides of the match stand in these words: 2 written whole, 1.5 by the sound of a long name («نوتنجهام», «نوتينغهام»), 1 of a short one, 0 not there */
function sides(t) {
  const raw = flat(t), q = ' ' + raw + ' ', l = raw.split(' '), w = sidesOf(); if (YOUNG.test(raw) && !w.some(s => s.some(z => YOUNG.test(z)))) return w.map(() => 0);
  return w.map(s => s.some(z => q.includes(' ' + z + ' ') || (z.length > 5 && q.includes(' ' + z))) ? 2 : [...new Set(s.map(z => z.split(' ').filter(y => y.length > 2 && !COMMON.test(y)).map(bone).filter(y => y.length > 2).sort((a, b) => b.length - a.length)[0]).filter(Boolean))].reduce((o, b) => Math.max(o, beside(s, b, l) ? b.length > 3 ? 1.5 : 1 : 0), 0));
}
const sure2 = g => g.length > 1 && g.every(Boolean) && (g.includes(2) || g.every(z => z > 1)), both = t => sure2(sides(t)), PAIR = /\S\s+(x|×|vs?\.?|ضد)\s+\S/i;
/** a card of another day or hour, by its own words */
const late = o => { if (o.live || !C.at) return false; const h = /(\d{1,2}):(\d\d)/.test(o.t); return h && !timely(o) && Math.abs(Date.now() / 1000 - C.at) < 6 * 3600 && /(\d{1,2})\s+([A-Za-z\u0621-\u064a]{3,})/.test(o.t) && !timely({ ...o, t: (/(\d{1,2}:\d\d\s*(ص|م|am|pm)?)/i.exec(o.t) || [''])[0] }); };
/** the match asked for among the page's: each side is known by any of its names (Arabic, English), written whole, or by the bones of its own word. Two sides named, or one that no other match names; never another match by itself */
function pick(l) {
  const w = sidesOf(); if (!w.length) { const v = l.filter(o => o.live); return v.length === 1 ? v[0] : l.length === 1 ? l[0] : null; } if (w.length < 2) return null;
  const slug = u => { try { return decodeURIComponent(u.replace(/^https?:\/\/[^/]+|[?#].*$/g, '')); } catch (e) { return u; } };
  const r = l.filter(o => !/ملخص|[إا]عادة|[أا]هداف|المؤتمر|highlight|replay|full match|recap/i.test(o.t) && !late(o)).map(o => { const g = sides(o.t + ' ' + slug(o.u)); return [g[0] + g[1], g, o]; }).filter(z => sure2(z[1])).sort((a, b) => b[0] - a[0] || timely(b[2]) - timely(a[2]) || b[2].live - a[2].live);
  const a = r[0], b = r[1]; if (!a) return null;   // (1 Jan: never by one side only, nor by the sound of both: «الأهلي» plays in five countries)
  return !b || b[0] < a[0] || timely(b[2]) < timely(a[2]) || b[2].live < a[2].live || a[0] === 4 ? a[2] : null;   // (the same two sides twice on the page: the one at that hour, the live one, else the first)
}

/** to another place of an episode: by the page's own bar where it has one, as a mouse would do it. Its player then brings that place itself (with its advertisements between the parts); moved behind its back it may wait there for ever */
const BAR = () => all('input[type=range]').find(e => /seek|progress|timeline|scrub/i.test([e.getAttribute('data-testid'), e.getAttribute('aria-label'), e.className, e.name].join(' ')));
function move(t, slow) {
  const b = BAR(), d = x.duration, r = b && b.getBoundingClientRect(); if (!b || !(d > 0) || r.width < 50) { x.currentTime = t; return; } const lo = +b.min || 0, hi = +b.max || 100, k = Math.min(1, Math.max(0, t / d)), want = lo + (hi - lo) * k;
  // one after the other and at the place itself, as a hand does it: the page reads the place from where the pointer is, and it must have noted it before the hand lets go (a small box is slow to note anything)
  const at = { bubbles: true, cancelable: true, button: 0, clientX: r.left + r.width * (getComputedStyle(b).direction === 'rtl' ? 1 - k : k), clientY: r.top + r.height / 2 }, ev = (T, buttons, ...l) => l.forEach(q => b.dispatchEvent(new T(q, { ...at, buttons })));
  let held = -1, turn = 0; ev(PointerEvent, 0, 'pointerover', 'pointermove'); ev(MouseEvent, 0, 'mouseover', 'mousemove'); ev(PointerEvent, 1, 'pointerdown'); ev(MouseEvent, 1, 'mousedown');
  setTimeout(function hold() {
    if (held < 0 || Math.abs(+b.value - want) > (hi - lo) / 200) { b.value = String(want); ev(Event, 0, 'input', 'change'); ev(MouseEvent, 1, 'mousemove'); held = 0; } else held++;
    if (++turn < 16 && held < (slow ? 5 : 2)) return setTimeout(hold, slow ? 170 : 90); ev(PointerEvent, 0, 'pointerup'); ev(MouseEvent, 0, 'mouseup', 'click'); setTimeout(() => ev(MouseEvent, 0, 'mouseout'), 60);
  }, 60);
}
const goal = t => { C.goal = t; C.asked = n; C.tries = 1; C.dry = 0; move(t); };
/** the place asked for (by him, or where he had stopped the last time): reached, or asked again. A page that has just begun may start its player anew, so the first time waits until it really runs */
function reach() {
  if (!C.goal) return; if (C.tries && Math.abs(x.currentTime - C.goal) < 20) { if (C.tries > 1) say({ k: 'log', t: 'at ' + (C.goal | 0) + ' s after ' + C.tries + ' tries' }); C.goal = C.first = 0; return; }
  if (n - C.asked < 6 || x.currentTime < 1) return; if (C.tries) say({ k: 'log', t: 'asked for ' + (C.goal | 0) + ' s: at ' + (x.currentTime | 0) + (BAR() ? ' · bar ' + BAR().value : ' · no bar') }); if (C.tries > 4) { C.goal = C.first = 0; return; }
  C.asked = n; C.tries++; move(C.goal, C.tries > 1);
}
const VIP = /للاستمتاع بهذا المحتوى|مشترك مسبق[اًا]+|to enjoy this content|already (a |have a )?subscri/i;   // Shahid's own words over an episode it keeps for its subscribers
const VPN = /\bVPN\b|proxy service|شبكة افتراضية|بروكسي/i;   // the site takes this network for one that hides where it is
const ADS = () => all('iframe').some(f => /imasdk|doubleclick|googlesyndication/i.test(f.src) && seen(f) && area(f) > innerWidth * innerHeight * .3);
function vod() {
  cookies(); const l = videos(); x = l.find(v => v.duration > 300) || null; const s = small(SKIP); if (s) press(s);
  if (!begun && (n === 20 || n === 45)) { const o = looks(); say({ k: 'log', t: 'not begun at ' + n + ' s · video ' + (o.video.join(' ') || 'none') + ' · «' + o.words.slice(0, 200) + '»' }); }
  // not the episode's page any more: whatever plays there is not it. The site went on to the next one by itself (ours has ended), or sent us to its front page (it does not give it here)
  const away = !!C.id && !location.pathname.includes(C.id) && !(begun && x && Math.abs(x.duration - C.long) < 2); if (away) { x = null; big(false); if (begun) { if (!end) { end = 1; say({ t: C.long | 0, d: C.long | 0, end: true }); } return; } }
  if (!x && !begun && n > 2) { const t = words().map(q => q[0]).join(' · '), w = VIP.test(t) ? 'vip' : away || REFUSED.test(document.title + ' · ' + t.slice(0, 500)) ? 'geo' : ''; C.no = w && w === C.was ? (C.no || 0) + 1 : 0; C.was = w; if (C.no === 2) say({ k: w }); }   // the page's own «no», seen three times running: said at once, not after a minute
  if (away) return; if (!x && n > 5 && n % 5 === 0 && words().some(q => VPN.test(q[0]) && seen(q[1]))) return say({ k: 'vpn' });
  if (!x) return say({ ad: l.some(v => !v.paused && v.currentTime > 0 && v.duration > 0) });
  // an advertisement: another picture plays, or the page has stopped the episode for one. Stopped for nothing we can see, it is asked to go on; still so after a while, the page is shown as it is
  const other = l.some(v => v !== x && plays(v)), halt = !!begun && x.paused && !hold && !end && !x.ended; C.halt = halt && !other ? (C.halt || 0) + 1 : 0; if (C.halt === 6 || C.halt === 14) x.play().catch(() => {});
  const ad = other || (halt && (ADS() || C.halt > 20));
  if (!begun && !ad && plays(x)) { begun = 1; C.long = x.duration; if (C.from > 0 && C.from < x.duration - 60) { C.goal = C.from; C.asked = n - 3; C.tries = 0; C.first = 1; } }
  if (begun && !ad && !hold && !end) { reach(); if (!C.first) loud(x); }
  // shortcut: a page that never starts by itself is asked once at 25 s, unless something stands over it (an advertisement in a frame)
  if (!begun && n === 25 && x.paused && !all('iframe').some(f => f.getBoundingClientRect().width > innerWidth / 2)) x.play().catch(() => {});
  big(!!begun && !ad); clean(begun && !ad && !end); const went = x.currentTime - (C.at1 || 0); C.at1 = x.currentTime; C.dry = begun && !hold && !ad && !(went > .1 && went < 1.8 && x.readyState > 2) ? (C.dry || 0) + 1 : 0;   // seconds without a picture that moves
  if (begun && !end && (x.ended || x.duration - x.currentTime < 3 || (C.dry > 6 && x.duration - x.currentTime < 20))) { end = 1; x.pause(); return say({ t: x.duration | 0, d: x.duration | 0, end: true }); }   // (wound to its last seconds, a page may wait there for a piece that does not exist: that is its end)
  if (C.dry === 8 || C.dry === 17) {   // it stands still: asked again, a little further on; still so, the page is opened anew at that place (its player has lost its way: what one would do by hand)
    const b = x.buffered, r = []; for (let k = 0; k < b.length; k++) r.push(Math.round(b.start(k)) + '-' + Math.round(b.end(k))); say({ k: 'log', t: 'still at ' + Math.round(x.currentTime) + ' s · ready ' + x.readyState + (x.seeking ? ' · seeking' : '') + (x.paused ? ' · paused' : '') + ' · has ' + (r.join(' ') || 'nothing') });
    if (C.dry === 17) return say({ k: 'again', t: (C.goal || x.currentTime) | 0 }); move(x.currentTime + 2, 1); x.play().catch(() => {}); }
  if (C.first && !ad && n - C.asked < 12) return;   // (the poster stays until the place he had stopped at is on the screen)
  if (!end) say({ t: (C.goal || x.currentTime) | 0, d: x.duration | 0, p: !!hold && x.paused, ad, m: x.muted, h: x.videoHeight });
}

/** where the wait went, in seconds from the moment the page was asked for: the network, the page itself, its scripts, its stream. For his report («بطء في التحميل»): nothing of an address is said */
try { performance.setResourceTimingBufferSize(1500); } catch (e) { /* an old engine */ }
function spent() {
  const f = v => (v / 1000).toFixed(1), e = performance.getEntriesByType('navigation')[0], r = performance.getEntriesByType('resource'), js = r.filter(q => q.initiatorType === 'script' || /\.m?js(\?|$)/.test(q.name)), m = r.find(q => /\.(m3u8|mpd)(\?|$)/i.test(q.name)), g = r.find(q => m && q.startTime > m.startTime && /\.(ts|m4s|mp4|m4v|cmfv|aac)(\?|$)/i.test(q.name));
  return (e ? 'answered ' + f(e.responseStart) + ' · its page ' + f(e.domInteractive) : '') + ' · ours ' + f(C.t0) + ' · ' + js.length + ' scripts until ' + f(Math.max(0, ...js.map(q => q.responseEnd).filter(q => q < performance.now()))) + ' (' + Math.round(js.reduce((q, z) => q + (z.decodedBodySize || 0), 0) / 1024) + ' KB, ' + js.filter(q => q.decodedBodySize && !q.transferSize).length + ' kept here)' + (m ? ' · stream asked ' + f(m.startTime) + ', had ' + f(m.responseEnd) : '') + (g ? ' · its first part ' + f(g.startTime) + '–' + f(g.responseEnd) : '') + ' · picture ' + f(performance.now());
}
// 🎯 (1 Jan, match day: «لا أريد أي خطأ أو قناة في غير اسمها») ---- who is it that plays?
const W2N = { one: 1, two: 2, three: 3, four: 4, five: 5, six: 6, seven: 7, eight: 8, nine: 9, اولي: 1, ثانيه: 2, ثالثه: 3, رابعه: 4, خامسه: 5, سادسه: 6, سابعه: 7, ثامنه: 8 };
/** a channel's name, whatever way it is written: «AD_Sports-2 HD», «قناة أبوظبي الرياضية ٢» */
const cid = s => (' ' + flat(String(s || '').replace(/[٠-٩]/g, d => d.charCodeAt(0) - 0x660).replace(/\b(?:\d{3,4}p|\d{2,4} ?x ?\d{2,4}|4k|8k|u?f?hd|sd|hevc)\b/gi, ' ')).replace(/([a-z\u0621-\u064a])(\d)/g, '$1 $2').replace(/(\d)([a-z\u0621-\u064a])/g, '$1 $2') + ' ')
  .replace(/ (قناه|channel|ch|logo|icon|white|color|new|dsports)(?= )/g, (q, w) => w === 'dsports' ? ' dubai sport' : ' ').replace(/ ابو ظبي(?= )/g, ' ابوظبي').replace(/ (?:abu ?dhabi|adsports?)(?= )/g, q => /sport/.test(q) ? ' ad sport' : ' ad').replace(/ (?:sports|سبورتس?|رياضيه)(?= )/g, ' sport').replace(/ (?:be in|بي ان|بين)(?= )/g, ' bein').replace(/ (?:al kass|kass|كاس)(?= )/g, ' alkass').replace(/ ابوظبي(?= )/g, ' ad').replace(/ دبي(?= )/g, ' dubai').replace(/ شارقه(?= )/g, ' sharjah').replace(/ سما(?= )/g, ' sama').replace(/ (?:ريسنج|ريسينج)(?= )/g, ' racing').replace(/ ثمانيه(?= )/g, ' thmanyah').replace(/ تلفزيون dubai(?= )/g, ' dubai tv').replace(/ ماكس(?= )/g, ' max').replace(/ (?:انجليزي|انجليزيه)(?= )/g, ' english').replace(/ (bein|alkass) sport(?= )/g, ' $1').split(' ').map(w => W2N[w] || w).join(' ').replace(/\s+/g, ' ').trim();
const nid = t => cid(/^img:/.test(t) ? t.slice(4).replace(/[_\-.+]+/g, ' ').replace(/([a-z])(\d)/gi, '$1 $2') : t);   // (a channel known by its picture's file)
const VAR = /^(max|extra|xtra|premium|asia|english|en|french|fr|racing|news|plus|kids|ماكس|اكسترا|بريميوم|انجليزي|انجليزيه|فرنسي|فرنسيه|ريسنج|اخباريه|نيوز)$/;
/** is this name in those words: 1 it is, -1 it is a longer name (another channel: «… Premium», «… 2»), 0 no */
const says = (t, name) => { const q = ' ' + t + ' ', k = q.indexOf(' ' + name + ' '); if (k < 0) return 0; const next = q.slice(k + name.length + 2).split(' '); return VAR.test(next[0]) || (!/\d$/.test(name) && /^\d$/.test(next[0]) && !/^\d/.test(next[1] || '')) ? -1 : 1; };
/** 1 this names the channel asked for, -1 it names another one of theirs (or the same name with another number), 0 it says nothing of it */
function label(t) {
  t = cid(t); if (!t || !C || !C.names || !C.names.length) return 0; if (C.names.includes(t)) return 1; if (C.not.includes(t)) return -1; const v = C.names.map(q => says(t, q)); if (v.includes(1)) return C.not.some(q => says(t, q) === 1 && !C.names.some(z => z.includes(q))) ? 0 : 1; if (v.includes(-1) || C.not.some(q => says(t, q) === 1)) return -1;
  const bare = q => q.replace(/ ?\d+/g, ''), num = q => q.replace(/\D+/g, ' ').trim(); return C.names.some(q => num(q) && num(t) && num(q) !== num(t) && bare(t) === bare(q)) ? -1 : 0;
}
const clash = t => label(t) === -1;
const names = e => [e.getAttribute('aria-label'), e.getAttribute('title'), e.textContent && e.textContent.length < 120 ? e.textContent : '', ...[e, ...e.querySelectorAll('img')].filter(i => i.tagName === 'IMG').slice(0, 3).flatMap(i => [i.alt, file(i)])].filter(Boolean);
const word = e => { const l = names(e).map(label); return l.includes(1) ? 1 : l.includes(-1) ? -1 : 0; };
/** the channel's own place in the guide, and its like around it */
const tile = () => C.tile ? find(C.tile, null, 1) : null, onNow = () => { const e = tile(), r = e && row(e), l = r ? r.all.filter(isOn) : []; return l.length === 1 ? l[0] : null; };
function row(e) { for (let p = e, k = 0; p && p.parentElement && k < 8; p = p.parentElement, k++) { const l = [...p.parentElement.children].filter(c => c.tagName === p.tagName); if (l.length > 2 && l.filter(c => area(c) > 400).length > 2) return { me: p, all: l }; } return null; }
const ONW = /(^|[-_])(active|selected|current|playing|isactive|isselected|isplaying|nowplaying)([-_]|$)/i, OFFW = /in-?active|un-?selected|not-|no-/i;
const isOn = e => [e, ...[...e.querySelectorAll('*')].slice(0, 25)].some(q => q.getAttribute('aria-selected') === 'true' || q.getAttribute('aria-pressed') === 'true' || (q.hasAttribute('aria-current') && q.getAttribute('aria-current') !== 'false') || /^(true|active|selected|on|playing)$/.test(q.getAttribute('data-active') || q.getAttribute('data-selected') || q.getAttribute('data-state') || q.getAttribute('data-playing') || '') || (typeof q.className === 'string' && q.className.split(/\s+/).some(w => !w.includes(':') && ONW.test(w) && !OFFW.test(w))));
/** what the page itself says it shows: its title and its headings */
const heads = () => [document.title, (document.querySelector('meta[property="og:title"]') || {}).content, ...all('h1,h2,h3').filter(e => !(C.list && e.closest(C.list))).slice(0, 14).map(e => tidy(e.textContent))].filter(t => t && t.length < 160);
const path = u => { try { return new URL(u, location.href).pathname.replace(/\/$/, ''); } catch (e) { return ''; } };
const seg = u => { try { return new URL(u, location.href).pathname.replace(/\/$/, '').split('/').pop(); } catch (e) { return ''; } };
/** the page has put another channel in the address it was opened with */
const astray = () => { if (!C.url || (C.mark && C.mark.mine)) return false; try { const q = new URLSearchParams(location.search); for (const [k, v] of new URL(C.url).searchParams) if (q.get(k) !== null && q.get(k) !== v) return true; } catch (e) { /* no address */ } return false; };
/** the channels' pictures that stand by themselves (under the player, on its programmes), not in the guide's line of them: whose are they? */
function lone() {
  const l = all('img').filter(i => seen(i) && !i.closest('nav,header,footer')), at = new Map(l.map(e => [e, e.getBoundingClientRect()])), src = e => e.currentSrc || e.src, v = [];
  for (const e of l) { const k = label(file(e)) || label(e.alt); if (!k) continue; const r = at.get(e); if (new Set(l.filter(o => { const q = at.get(o); return Math.abs(q.width - r.width) < 4 && (Math.abs(q.left - r.left) < 4 || Math.abs(q.top - r.top) < 4); }).map(src)).size < 3) v.push(k); }
  return v.length && v.every(k => k === v[0]) ? v[0] : 0;
}
function who() {
  if (C.list) {
    if (sidesOf().length < 2) return 1; const t = [document.title, (document.querySelector('meta[property="og:title"]') || {}).content, ...all('h1').slice(0, 1).map(text)].filter(Boolean); let slug = location.pathname; try { slug = decodeURIComponent(slug); } catch (e) { /* as it is */ }
    return [...t, ...heads(), slug].some(both) ? 1 : t.some(q => q.length < 120 && PAIR.test(q) && sides(q).filter(Boolean).length < (C.direct ? 2 : 1)) ? -1 : 0;   // (one side only: a name of its own writing; the address says the rest)
  }
  if (!C.names.length) return 0; const e = tile(), r = e && row(e); let on = null; if (r) { const l = r.all.filter(isOn); if (l.length === 1) on = l[0]; }
  if (on && on === r.me) return 1; if (on && word(on) === 1) return 1; if (on && (word(on) === -1 || on !== C.on0)) return -1;   // (one of the guide's is marked as the one that is on)
  const h = heads().filter(t => !(r && tidy(e.textContent) === t)), old = new Set(C.head0 || []), v = h.map(label), k = v.includes(1) && !v.includes(-1) ? 1 : !v.includes(1) && h.some((t, q) => v[q] === -1 && !old.has(t)) ? label(document.title) === -1 && !old.has(document.title) ? -1 : -.5 : 0; if (k) return k;   // (both: that is the guide itself. A title that was there before the press speaks of the page, not of what is on)
  const o = lone(); return o > 0 ? 1 : astray() ? -1 : C.must ? o : o / 2;   // (-.5: something on the page speaks of another one: looked at again, but no proof)
}
/** may it be shown? Only when the page says it is the one asked for, or it was pressed by its very name and the picture is the one that came of it. Not sure: pressed once more, now that the page is at rest. Another one: pressed again, and if it stays, it is not shown */
function prove(m) {
  if (!TOP) { if (!C.hold1) return true; if (!C.fup) { C.fup = 1; say({ k: 'fup' }); } return false; } if (C.hand1) return true;
  const now = performance.now(), p = C.pr || (C.pr = { n: 0, t: 0, bad: 0 }), w = who(), k = C.mark; if (w === 1) { if (!p.said) { p.said = 1; say({ k: 'log', t: 'it is the one asked for: the page says so' }); } return true; }
  const came = C.came || (k && k.mine && path(location.href) !== C.path0 && now - k.t > 900 && now - load > 500);   // (the press in the guide led to a page of its own)
  if (w < 0) { if (w > -1 && (!C.must || came || (p.n > 1 && k && k.mine && k.moved && now - k.t > 2500))) return true; if (!p.bad) { p.bad = now; say({ k: 'log', t: 'another one plays: «' + other() + '»' }); } } else p.bad = 0;
  if (C.list) { if (w === 0 && (!C.place || C.watched || seg(location.href) === C.place)) return true; if (now - (p.lost || (p.lost = now)) > 4000) why('other'); return false; }
  if (w === 0) {
    if (!C.must || came || !C.names.length || (k && k.mine && k.moved && k.old)) return true;   // (an address of its own; or what played before gave way to it when it was pressed)
    if (p.n && k) return k.moved ? now - k.t > 700 && now - load > 400 : now - k.t > 2600 && now - load > 2600;
    const e = tile(); if (!e) { if (!p.no) p.no = now; return now - p.no > 2500 && !!(k && k.mine); } p.n = 1; p.t = now; say({ k: 'log', t: 'pressed once more, to be sure' }); again(e); return false;
  }
  if (came ? now - p.bad > 4500 : p.n > 2 ? now - p.t > 4500 : now - p.bad > 14000) { why('other'); return false; } if (!came && p.n < 3 && now - p.bad > 1200 && now - p.t > 3500) { const e = tile(); if (e) { p.n++; p.t = now; again(e, p.n === 3); } } return false;
}
const again = (e, how) => { act(e, names(e)[0] ? tidy(names(e)[0]).slice(0, 50) : '', how); if (C.mark) C.mark.again = 1; C.next = performance.now() + 1500; };   // (again: not clicked a third time while a slow box brings it)
const other = () => { if (C.list) return document.title.slice(0, 60); const e = tile(), r = e && row(e), on = r && r.all.find(isOn); return tidy((on && names(on)[0]) || document.title).slice(0, 60); };
/** a «watch» that stands on the card of another match */
function alien(e) { if (!C.list || (C.want || []).length < 2) return false; const a = e.closest('a[href]'); if (a && a.matches(C.list) && !both(text(a) + ' ' + a.href)) return true; for (let p = e.parentElement, k = 0; p && k < 6 && area(p) < innerWidth * innerHeight * .4; p = p.parentElement, k++) { const t = tidy(p.textContent); if (t.length > 160) return false; if (PAIR.test(t) || p.querySelectorAll('img[alt]').length > 1) return !both([t, ...[...p.querySelectorAll('img[alt]')].map(i => i.alt)].join(' ')) && sides(t).some(g => !g) && PAIR.test(t); } return false; }
const picture0 = () => begun || videos().some(plays);
/** the picture of a channel, in this document: found, played, given sound, made as big as the screen. true = it plays (or is held) */
function picture() {
  const vs = videos(), on = vs.filter(plays), m = on.filter(endless).sort((a, b) => area(b) - area(a))[0] || on.find(v => v.duration > 1200);
  if (m) {
    const k = C.mark; if (!begun && k && ((!k.sent && !k.how) || (k.tap && !k.heard) || (k.old === m && !k.moved && m.currentSrc === k.src && performance.now() - k.t < 10000))) return true;
    if (!begun && !prove(m)) { if (!m.muted) m.muted = true; return true; }   // 🎯 never shown, nor heard, before it is known to be the one asked for
    if (m !== x) { big(false); x = m; } if (!begun) { begun = 1; hold = 0; say({ k: 'up', w: m.videoWidth, s: Math.round((performance.now() - C.t0) / 100) / 10 }); if (!C.stay) try { say({ k: 'log', t: 'time: ' + spent() }); } catch (e) { /* not told */ } } clip = still = 0; loud(m); big(true); clean(true);
    say({ k: 'at', t: m.currentTime | 0, d: isFinite(m.duration) && !endless(m) ? m.duration | 0 : 0, p: false, m: m.muted, h: m.videoHeight }); return true;
  }
  if (begun && x && hold) { say({ k: 'at', t: x.currentTime | 0, d: 0, p: true, h: x.videoHeight }); return true; }
  if (on.length) { clip++; if (!begun && clip < 4 && on.every(v => v.__new) && !ADS()) return true; big(false); for (const v of on) if (v.__hush && !quiet) { v.__hush = 0; v.muted = false; } say({ ad: true }); if (!begun && clip > 150) why('promo'); return true; }   // an advertisement, or a promo that never ends
  if (begun) { if (++still > 2) clean(false); if (still === 4) say({ k: 'wait' }); if (still % 4 === 2 && x && x.isConnected && x.paused && !x.ended) x.play().catch(() => {}); if (still === 40) why('cut'); return true; }
  return false;
}
// a page that waits to be told «watch»: its own words for it, one after the other (and what sources.json adds for that site)
const WATCH = ['^[▶►⏵ ]*(شاهد|مشاهدة|تابع) (الآن|المباراة|البث|البث المباشر|مباشر|مباشرة|القناة)( الآن)?$', '^[▶►⏵ ]*(watch|play)( now| live| live now| match| channel)?$', '^[▶►⏵ ]*(شاهد|مشاهدة|تشغيل|ابدأ المشاهدة|(استمر في|أكمل|متابعة) المشاهدة|البث المباشر|start watching|resume)$'], WATCHES = new RegExp(WATCH.join('|'), 'i');
// ⚡ (1 Jan: «بطء في التحميل») until it plays: what is waited for is pressed as soon as it stands on the page (and has stood there a moment: a page is drawn before it listens), not at some second of a count
let load = -1e9; const busy = () => performance.now() - load < 5000 || videos().some(v => !v.paused && !v.ended && area(v) > 900);   // (one that stands there paused, ready or not, waits to be told)
/** on the page itself: not in its menus, nor a link that leads to another page of it (Alkass: «البث المباشر» at its top is no «watch» button) */
const here = e => { if (e.closest('nav,header,footer,[role=navigation],[role=menubar],[class*=navbar i],[class*=sidebar i],[class*=topbar i]')) return false; const a = e.closest('a[href]'); try { return !a || /^#/.test(a.getAttribute('href')) || new URL(a.href).href.replace(/#.*/, '') !== location.href.replace(/#.*/, ''); } catch (x) { return true; } }, stays = e => { const a = e.closest('a[href]'); try { return here(e) && (!a || new URL(a.href).pathname === location.pathname); } catch (x) { return false; } };
/** the big round «play» in the middle of a player that waits to be told (Dubai+). Its classes say nothing of what it is: it is known by its place */
function middle() {
  const W = innerWidth * innerHeight; for (const e of all('svg,button,[role=button],img')) {
    const r = e.getBoundingClientRect(), a = r.left + r.width / 2, c = r.top + r.height / 2; if (r.width < 34 || r.width > 230 || Math.abs(r.width - r.height) > r.width * .35 || a < 0 || c < 0 || a > innerWidth || c > innerHeight) continue; if (/spin|load|buffer/i.test(e.outerHTML.slice(0, 400)) || getComputedStyle(e).animationName !== 'none') continue;
    for (let p = e.parentElement, k = 0; p && k < 7; p = p.parentElement, k++) { const q = p.getBoundingClientRect(); if (q.width * q.height < W * .12) continue; if (q.width / q.height > 1.4 && q.width / q.height < 2.2 && Math.abs(q.left + q.width / 2 - a) < q.width * .06 && Math.abs(q.top + q.height / 2 - c) < q.height * .1 && hits(document.elementFromPoint(a, c), e.parentElement)) return e; break; }
  } return null;
}
/** the channel asked for is not among what the guide shows (it draws only what is near the screen): its sports tab once, then it is gone through a screen at a time, and round again */
function hunt() {
  if (!C.tab) { C.tab = 1; const e = find(C.tabs || '^((القنوات )?(ال)?رياض(ات|ة|ية|ي)|قنوات رياضية|sports?( channels)?)$', stays); if (e) { say({ k: 'log', t: 'its tab «' + text(e).slice(0, 30) + '»' }); return touch(e); } }
  if (!C.box || !C.box.isConnected) { C.box = null; let bs = 0; for (const e of all('div,ul,section,main,aside')) { if (e.scrollHeight - e.clientHeight < 60 || e.clientHeight < 150 || !/auto|scroll/.test(getComputedStyle(e).overflowY)) continue; const q = e.clientHeight * Math.min(e.clientWidth, 900); if (q > bs) { bs = q; C.box = e; } } }
  const b = C.box || document.scrollingElement; if (!C.shown && all('img').filter(i => { const r = i.getBoundingClientRect(); return r.width > 30 && r.height > 20 && r.height < 200; }).length > 5) C.shown = n; if (!b) return; if (b.scrollTop + b.clientHeight < b.scrollHeight - 4) { b.scrollTop += b.clientHeight * .75; return; } if (C.shown) C.rounds = (C.rounds || 0) + 1; b.scrollTop = 0;
}
/** how the guide is made, for the report: its pictures (file, words, place), and what one of them stands in. told = 1: it plays, and it is said once, so that the next channel can be pressed on the same page */
function guide(told) {
  if (told) clean(false); const l = all('img').filter(i => { const r = i.getBoundingClientRect(); return r.width > 30 && r.height > 16 && r.height < 200; }), up = e => { const o = []; for (let k = 0; e && k < 6; e = e.parentElement, k++) o.push(e.tagName.toLowerCase() + (e.dataset && e.dataset.testid ? '#' + e.dataset.testid : '') + '.' + String(e.className || '').slice(0, 26) + (getComputedStyle(e).cursor === 'pointer' ? '*' : '')); return o.join(' < '); };
  say({ k: 'log', raw: 1, t: 'guide: ' + l.slice(0, 40).map(i => { const r = i.getBoundingClientRect(); return (i.currentSrc || i.src).replace(/[?#].*$/, '').split('/').pop().slice(-26) + (i.alt ? '|' + i.alt.slice(0, 18) : '') + ' (' + Math.round(r.left) + ' ' + Math.round(r.top) + ')'; }).join(' ') }); if (l[3]) say({ k: 'log', raw: 1, t: 'one of them: ' + up(l[3]) }); if (told && C.same) { const e = find(C.same); if (e) say({ k: 'log', raw: 1, t: 'one of them: its name in ' + up(e) }); }
  say({ k: 'log', ...(told ? { told: 1 } : {}), t: 'its words: ' + words().filter(q => q[0].length < 26 && seen(q[1])).map(q => q[0]).filter((q, k, z) => z.indexOf(q) === k).slice(0, 90).join(' · ') }); if (told) clean(true);   // (while it plays the page's own buttons are put out of sight: here for a look only, nothing is drawn between)
}
/** pressed, and what follows is watched: another picture that starts (moved) is the one asked for; the one that played before is not */
/** «watch» was pressed on the match's own page: the page it leads to is that match's too, whatever its address */
const led = () => { if (C.list && C.picked && !C.watched && who() >= 0) { C.watched = 1; say({ k: 'watch' }); } };
function act(e, t, how) { led(); const old = videos().find(plays) || null; C.eye = 0; last = n; C.acts = (C.acts || 0) + 1; C.mark = { t: performance.now(), e, old, how, src: old ? old.currentSrc : '' }; if (!C.head0) { C.head0 = heads(); C.on0 = onNow(); } if (C.tile && e === tile()) C.mark.mine = 1; say({ k: 'log', t: (how ? 'clicked' : 'pressed') + ' «' + (t || file(e.tagName === 'IMG' ? e : e.querySelector('img') || e) || e.tagName).slice(0, 50) + '»' }); how ? press(e) : touch(e); }
for (const q of ['loadstart', 'emptied', 'playing']) document.addEventListener(q, e => { if (q === 'loadstart' && C && C.mark && area(e.target) > 900) load = performance.now(); if (C && C.mark && e.target.tagName === 'VIDEO' && (q !== 'playing' || e.target !== C.mark.old)) C.mark.moved = 1; }, true);
addEventListener('click', e => { if (C && C.mark && C.mark.tap && e.isTrusted && hits(e.target, C.mark.tap)) C.mark.heard = 1; }, true);
/** the page's «watch», for what was asked for: not one that stood on the guide before its channel was pressed (a film's) */
const watch = () => { for (const q of WATCH) { const e = find(q, z => here(z) && !(C.had && C.had.has(z)) && !alien(z)); if (e) return e; } return null; };
const stood = (e, ms) => { const now = performance.now(); if (C.eyed !== e || !C.eye) { C.eyed = e; C.eye = now; return false; } return now - C.eye >= ms; };
function quick() {
  if (!C || C.mode !== 'live' || C.link || done || begun || hold || (C.list && !C.picked) || !document.body) return; const now = performance.now(), m = C.mark; if (!C.full && (much() > 150 || (now - C.t0 > 1500 && document.readyState === 'complete' && much() > 8))) { C.full = now; say({ k: 'log', t: 'its words are here after ' + ((now - C.t0) / 1000).toFixed(1) + ' s' }); }
  if (C.fr && !C.frok && prove(null)) { C.frok = 1; return say({ k: 'sure' }); }
  if (m && !m.sent && !m.how) return;   // (not touched yet: it waits until it stands still)
  if (m && m.tap && !m.heard && now - m.t > 1300) { const b = m.tap; m.tap = null; m.t = now; if (b.isConnected && !m.off) { say({ k: 'log', t: 'that touch was not heard: its own click' }); return press(b); } if (!m.off) m.heard = 1; }   // (gone since: the guide drew itself anew under the finger, so it was heard)
  if (m && m.off && !m.heard && !m.moved && now - m.t > 260 && (C.offs || 0) < 6) { C.offs = (C.offs || 0) + 1; if (m.step !== undefined) C.step = m.step; C.mark = null; C.next = C.eye = 0; return; }   // (it was not where it stood, or is drawn anew: looked for again)
  if (now < (C.next || 0)) return;
  if (C.step < C.press.length) {   // what is asked for by name (a channel of the guide): «?…» is pressed when it is there, and passed by when it is not
    const bare = z => z[0] === '?' ? z.slice(1) : z, q = C.press[C.step], opt = q[0] === '?'; if (opt && find(bare(C.press[C.press.length - 1]), null, 1)) { C.step = C.press.length - 1; return; }   // (the channel itself is in sight: nothing need be pressed before it)
    const e = find(bare(q), null, !opt); if (e) { if (!stood(e, 350)) return; const t = text(e).slice(0, 50) || file(e.tagName === 'IMG' ? e : e.querySelector('img') || e); C.had = new Set(words().filter(w => WATCHES.test(w[0])).map(w => w[1])); act(e, t); if (C.mark) C.mark.step = C.step; C.step++; C.next = now + (opt ? 1800 : 1200); return say({ k: 'step', n: C.step, t }); }
    C.eye = 0; if (C.stay && (now - C.t0 > (C.brief ? 2600 : 7000) || (C.page && location.pathname.replace(/\/$/, '') !== C.page))) { done = 1; return say({ k: 'anew' }); } if (opt && C.full && now - Math.max(C.full, C.passed || 0) > 5000) { C.passed = now; C.step++; say({ k: 'step', n: C.step, t: '(not there)' }); } return;
  }
  if (m && !m.moved && C.had && now - m.t > 1800 && C.full && (C.acts || 0) < 8) { const e = watch(); if (e) { if (!stood(e, 500)) return; act(e, text(e).slice(0, 50)); C.next = now + 5000; return; } }   // (a channel pressed in the guide may open a sheet with «watch» on it)
  if (C.brief && m && !m.moved && now - m.t > 3800) { done = 1; return say({ k: 'anew', dumb: 1 }); }   // (it was only a word of the page: the channel has its own address)
  if (m && !m.moved && now - m.t < 3800) return; if (m && !m.moved && m.old && m.old.isConnected && plays(m.old)) { if (!m.again && now - m.t < 10000) { act(m.e, '', 1); C.mark.again = 1; } return; }   // (what played before still plays: that press was not heard)
  const w = videos().filter(v => v.paused && !v.ended && v.readyState > 1 && area(v) > 9000 && seen(v)).sort((a, b) => area(b) - area(a))[0]; if (w !== C.idle) { C.idle = w; C.idled = now; } else if (w && now - C.idled > 900 && (C.kicks || 0) < 4) { C.kicks = (C.kicks || 0) + 1; C.idled = now + 2500; w.play().catch(() => {}); }   // (its picture is there and waits for nothing but «play»)
  if (busy()) { C.eye = 0; return; } if ((C.acts || 0) > 7 || !C.full) return;
  if (m && !m.moved && !m.again && m.e.isConnected && seen(m.e) && C.step) { act(m.e, '', 1); C.mark.again = 1; C.next = now + 4000; return; }
  const p = middle(); if (p) { if (!stood(p, 700)) return; act(p, 'play', (C.mids = (C.mids || 0) + 1) % 2 === 0); C.next = now + 14000; return; }
  let e = null, k = 0; for (const q of C.nudge || []) if ((e = find(q))) { k = 1; break; } if (!e && (C.direct || C.picked || (C.step > 0 && C.step >= C.press.length && !m)) && n > 1) e = watch();   // (…or a page of its own)
  if (!e) { C.eye = 0; return; } if (!stood(e, k ? 2500 : 800)) return; C.at0 = 1; act(e, text(e).slice(0, 50), k && (C.nuds = (C.nuds || 0) + 1) % 2 === 0); C.next = now + (k ? 12000 : 7000);
}
/** does this page speak of the match asked for? */
const named = () => { const t = ' ' + flat(document.title + ' ' + all('h1,h2').map(text).join(' ')) + ' '; return (C.want || []).some(s => String(s).split('|').map(flat).some(q => q.length > 2 && t.includes(q))); };
function start() {   // asked to play, as a press on its play button would
  const v = videos().filter(seen).sort((a, b) => area(b) - area(a))[0]; if (v && v.paused && n % 3 === 0) v.play().catch(() => {});
  if (TOP && n > last + 7 && n > 12 && !busy()) { const k = (C.turn = (C.turn === undefined ? -1 : C.turn) + 1) % (WATCH.length + 1), e = k < WATCH.length ? find(WATCH[k], z => here(z) && !(C.had && C.had.has(z)) && !alien(z)) : null; if (e) { last = n; C.at0 = 1; led(); say({ k: 'log', t: 'asked it to play: «' + text(e).slice(0, 40) + '»' }); return press(e); } }
  if (n % 4 === 3 && n > last + 5 && !busy()) { const b = all('.vjs-big-play-button,.jw-icon-display,.plyr__control--overlaid,[class*=play-button],[class*=playButton],[class*=play_btn],[class*=PlayButton],button[aria-label*=play i],button[title*=play i],[aria-label="تشغيل"]').filter(e => area(e) > 300 && seen(e))[0]; if (b) { last = n; press(b); } }
}
// «who is watching?»: the first of his own profiles, as he would (never a new one, never the children's)
const WHO = /(^|[\s.·|])(من (الذي )?(يشاهد|سيشاهد)|اختر (ال)?ملف(ك)?( الشخصي)?|who[’']?s watching|(choose|select) (a |your )?profile)/i;
function profile() {
  if (!WHO.test(head())) return null;
  const good = e => seen(e) && area(e) > 2500 && area(e) < innerWidth * innerHeight * .2 && (e.querySelector('img,svg,picture') || e.tagName === 'IMG') && !/إضافة|أضف|جديد|إدارة|تعديل|أطفال|add|new|manage|edit|kids|sign ?out|خروج/i.test(text(e)), at = (a, b) => { const p = a.getBoundingClientRect(), q = b.getBoundingClientRect(); return Math.abs(p.top - q.top) > 40 ? p.top - q.top : document.documentElement.dir === 'rtl' ? q.right - p.right : p.left - q.left; };
  const l = all('a,button,[role=button]').filter(good); return (l.length ? l : all('li,[class*=profile i],[class*=avatar i]').filter(good)).sort(at)[0] || null;
}
function live() {
  if (done) return; const told = C.list && (n === 7 || n === 16 || n === 40 || (begun && n % 300 === 0)); if (begun && !still && n % 5 && !told && x && plays(x)) return void picture(); cookies(); if (told) { clean(false); mapped(); } const b = small(LATER) || small(SKIP); if (b && n > last + 1) { last = n; press(b); }
  const t = document.title + ' · ' + head(); if (/not-?allowed-?countr|geo-?(block|restrict)|unavailable-?(in-?)?(region|countr)/i.test(location.pathname)) return why('geo');
  if (REFUSED.test(t)) return why('geo');
  if (n > 4 && VPN.test(t)) return why('vpn'); if (/failed to verify your browser/i.test(t)) return why('check');
  if (n > 2 && n > last + 3 && !picture0()) { const p = profile(); if (p) { last = n; say({ k: 'log', t: 'chose the first profile' }); return press(p); } }
  if (/security checkpoint|just a moment\.\.\.|verifying (you are human|your browser)|checking your browser/i.test(t)) { if (n > 40) why('check'); return; }   // the page's own look at its visitor: left to finish by itself
  if (C.link) {   // 🔑 his account: does the site's own page know him? «Sign out» on it, or no «log in» on the screen for a while (a page may say «log in» until it has looked: it is given its time). Not sure: he is asked, who knows
    if (n % 4 === 3) mapped(); const form = n > 3 && asks(0), his = !form && !!find(OUT), word = !form && !his && !!find(LOGIN, shown); C.yes = !form && !word && much() > 120 ? (C.yes || 0) + 1 : 0;
    if (his && n > 3) return why('linked', { by: 'out' }); if (C.yes > 4 && n > (maps || !C.list ? 8 : 15)) return why('linked'); if (n > (form || much() > 120 ? 26 : 55)) why(form ? 'sign' : 'unsure', { by: form ? 'form' : word ? 'word' : 'empty' }); return;
  }
  if (C.list && !C.picked) {
    const l = links(), s = JSON.stringify(l); if (l.length && s !== sent) { sent = s; say({ k: 'list', l }); } const o = l.length && n > 3 ? pick(l) : null; if (o) { mapped(); C.picked = 1; done = 1; return say({ k: 'go', u: o.u, t: o.t }); }
    if (n > 8 && asks()) return why('sign'); if (n > (l.length ? 14 : 40)) why(l.length ? 'choose' : 'lost'); return;
  }
  if (C.step < C.press.length) {
    if (C.full && (C.fulls = (C.fulls || 0) + 1) > 3 && n % 2 === 0 && n > last + 2) hunt();
    if (n > last + 7 && asks()) return sign0(); if ((C.fulls || 0) > 27 || n > 85 || (C.rounds > 1 && n - C.shown > 11)) {   // (the whole guide was gone through, twice: said now, not after half a minute)
      guide(); why('lost'); } return;
  }
  if (begun && !still && x) {   // 🎯 the page goes on to another match by itself (its own has ended), and what comes then is not what was asked for
    const w = C.list && seg(location.href) !== C.place && !C.hand1 ? who() : 0; C.odd = w === -1 ? (C.odd || 0) + 1 : 0; if (C.odd === 2) { say({ k: 'log', t: 'another one plays now' }); big(false); x.muted = true; begun = 0; return why('other'); }
  }
  if (picture()) { if (begun && C.tell && !still && (C.held = (C.held || 0) + 1) > 1) { C.tell = 0; guide(1); } return; } if (n > 4 && asks()) return sign0();
  start(); const w = C.wait || 60; if (n > w) { guide(); return why('none'); }
  if (C.at0 === undefined && !videos().length) { if (C.direct && n > 20 && !named()) return why('lost'); if (n > 38) why('none'); }   // nothing to play and nothing it could press: an address that is no more this match's (it is looked for on the site), or a page to be shown once how
}

// 👆 the viewer's turn: he signs in, or presses the channel himself. Seen here only: the last thing he pressed (its words, never a field), and when he is through
// Many guides draw themselves anew under the finger, and then no click is ever told: the touch itself is enough. What he pressed is told to the app at once, since the page may go to another one
let down = null; const ours = e => C && C.mode === 'hand' && e.isTrusted && e.target.closest && !e.target.closest('input,textarea,select,form');
const mark = e => { const p = e.closest('a,button,[role=button],[role=tab],[role=link],li') || e, t = text(p) || (p.querySelector('img') || {}).alt || ''; return { t: t.length < 60 ? t : '', g: sign(e) }; };
const fileOf = f => String(f || '').replace(/^.*\//, '').replace(/\.\w{3,4}$/, '').replace(/[_\-.+]+/g, ' ').replace(/([a-z])(\d)/gi, '$1 $2'), alienTo = (t, f) => C.names && C.names.length && !C.link && !C.want ? [t, fileOf(f)].find(clash) || '' : '';
const took = d => { down = null; const w = alienTo(d.t, d.g.f); pressed = [...pressed, d.t].slice(-6); signs = [...signs, JSON.stringify(d.g)].slice(-4); C.pick = { t: performance.now(), pic: d.g.f || d.g.m < 3 ? 1 : 0 }; if (w) { C.told2 = w; return say({ k: 'notit', t: w }); } say({ k: 'hit', t: d.t, all: pressed.filter(Boolean), sg: signs }); };
addEventListener('pointerdown', e => { if (!ours(e)) return; const d = down = mark(e.target); setTimeout(() => { if (down === d) took(d); }, 900); }, true); addEventListener('pointercancel', () => { down = null; }, true);
addEventListener('click', e => { if (ours(e)) took(down || mark(e.target)); }, true);   // (one of several alike, with no picture: a tab, whose first channel plays by itself; anything else is the channel, or its play button)
addEventListener('focusin', e => { const f = e.target; if (C && C.mode === 'hand' && f && ((f.tagName === 'INPUT' && !/^(checkbox|radio|button|submit|range|file|color|image|reset|hidden)$/.test(f.type)) || f.tagName === 'TEXTAREA' || f.isContentEditable)) { const r = f.getBoundingClientRect(); say({ k: 'field', on: 1, pw: f.type === 'password', low: r.top + r.height / 2 > innerHeight * .5 }); } }, true);
addEventListener('focusout', () => { if (C && C.mode === 'hand') say({ k: 'field', on: 0 }); }, true);
const GATE = () => /(^|[\/_-])(sign-?in|log-?in|sign-?up|auth|otp|verify)([\/_-]|$)/i.test(location.pathname);
/** the list under the pointer goes up or down (a guide's own list, which the page's scrolling does not move): what scrolls there, else in that column, else the biggest one with room left, else the page */
function roll(r) {
  const X = Math.min(.99, Math.max(.01, r.x)) * innerWidth, dy = r.y2 * innerHeight, room = e => { const s = getComputedStyle(e), h = e.scrollHeight - e.clientHeight; return h > 8 && e.clientHeight > 60 && (e === document.scrollingElement || /auto|scroll|overlay/.test(s.overflowY)) && (dy > 0 ? e.scrollTop < h - 2 : e.scrollTop > 1); };
  let t = null; for (const y of [r.y, .5, .7, .3]) { for (let e = document.elementFromPoint(X, Math.min(.99, Math.max(.01, y)) * innerHeight); e && !t; e = e.parentElement) if (e !== document.scrollingElement && e !== document.body && room(e)) t = e; if (t) break; }
  if (!t) t = [...document.querySelectorAll('div,ul,ol,section,aside,main,nav')].filter(e => seen(e) && room(e)).sort((a, b) => area(b) - area(a))[0]; const d = document.scrollingElement; if (!t && d && room(d)) t = d;
  if (t) return t.scrollBy({ top: dy, behavior: Math.abs(r.y2) > .3 ? 'smooth' : 'auto' }); say({ k: 'rolled', dy: r.y2 });   // (nothing of this page: a frame's, or its end. The engine's own scrolling is tried)
}
function hand() {
  cookies(); const wrong = signs.length ? alienTo(pressed[pressed.length - 1], JSON.parse(signs[signs.length - 1]).f) : '';
  if (wrong && C.fin) { C.fin = 0; return say({ k: 'notit', t: wrong, fin: 1 }); } if (wrong) { up = 0; return; }   // (another channel: never kept under this one's name)
  const v = videos().filter(v => plays(v) && endless(v) && area(v) > innerWidth * innerHeight * .1)[0]; up = v ? up + 1 : 0; if (!C.link && v && (C.fin || (up >= 4 && signs.length && performance.now() - C.pick.t > (C.pick.pic ? 4000 : 14000)))) return say({ k: 'his', u: location.href, press: pressed[pressed.length - 1] || '', all: pressed.filter(Boolean), sg: signs });
  if (C.fin && !C.link && !C.sign && !GATE() && !asks()) { C.fin = 0; return say({ k: 'his', u: location.href, press: pressed[pressed.length - 1] || '', all: pressed.filter(Boolean), sg: signs, blind: videos().some(v => plays(v) && area(v) > 3e4) ? 0 : 1 }); } if (C.fin) { C.fin = 0; return say({ k: 'quit' }); }   // (he says it is through: what he pressed is kept also where its picture cannot be seen from here, in a frame)
  const open = all('input').some(field), here = !C.host || location.hostname === C.host || location.hostname.endsWith('.' + C.host), quiet = here && !document.hidden && document.readyState === 'complete' && !open && !GATE() && !asks();
  if (C.link && n > 3 && !open && much() < 600 && REFUSED.test(document.title + ' · ' + head())) return why('geo');
  if (C.link && !C.typed && here && !open) {   // he came to link his account: the page's own «log in» is pressed for him, once. A page with no such word, and nothing to fill, knows him already
    if (n > 2 && n < 40 && !C.led && !GATE()) { const e = find(LOGIN, shown) || find(LOGIN); if (e && !find(OUT)) { C.led = 1; idle = 0; say({ k: 'led' }); return press(e); } }
    idle = quiet && (WHO.test(head()) || ((!!find(OUT) || !find(LOGIN, shown)) && much() > 250)) ? idle + 1 : 0;   // («who is watching?» is asked of one who is signed in)
    if (idle === (C.led ? 14 : 8)) return say({ k: 'signed', was: 1 });
  }
  if (C.sign && C.typed && here) { /* on the site itself: a page of Google's that waits for his phone is not the end */ calm = quiet ? calm + 1 : 0; if (calm === 6) say({ k: 'signed' }); }
}

// a player that stands in another site's frame: the same picture, looked after inside that frame
function inside() {
  const s = small(SKIP); if (s) press(s); if (!all('video').some(v => area(v) > 3e4)) return; if (!port) return link();
  if (!C || C.mode !== 'live' || (C.step < C.press.length) || picture()) return; start();
}
if (TOP) link();
const look = () => { try { if (!TOP) return inside(); if (!C) return; C.mode === 'vod' ? vod() : C.mode === 'hand' ? hand() : live(); } catch (e) { say({ k: 'log', t: String(e) }); } };
setInterval(() => { n++; look(); }, 1000);
if (TOP) setInterval(() => { try { quick(); } catch (e) { say({ k: 'log', t: String(e) }); } }, 300);
// the moment a picture starts it is on the screen, not at the next look
document.addEventListener('playing', () => { if (begun || !C || C.mode === 'hand' || Date.now() - looked < 200) return; looked = Date.now(); setTimeout(look, 30); }, true);
