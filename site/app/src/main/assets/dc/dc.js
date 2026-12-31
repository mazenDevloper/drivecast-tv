// DriveCast's hand on a broadcaster's own page. The player (Main.java) says what is wanted of it (conf.mode): «vod» an episode, «live» a channel or a match,
// «hand» nothing at all: the viewer himself has the pointer (signing in, once). The page plays with its own player, by its own rules and with the viewer's own
// account; what is done here is what he would do with a mouse: choose the channel, press play, turn the sound on, fill the screen. Advertisements are left as they are.
// Nothing the viewer types is read here, and a page's check of the visitor is left to the page and to him.
const TOP = window === window.top;
let port = null, C = null, x = null, n = 0, begun = 0, hold = 0, end = 0, last = 0, clip = 0, still = 0, fixes = 0, fit = 0, quiet = 0, looked = 0, done = 0, up = 0, calm = 0, idle = 0, sent = '', maps = '', pressed = [], frame = null;
const say = m => { try { if (port) port.postMessage(m); } catch (e) { port = null; } };
function link() {
  port = browser.runtime.connectNative('dc');
  port.onMessage.addListener(m => {
    if (m.conf) { C = { press: [], step: 0, ...m.conf }; if (C.host && C.mode !== 'vod' && browser.runtime.sendMessage) browser.runtime.sendMessage({ keep: C.host }).catch(() => {}); n = last = clip = still = done = up = calm = idle = begun = 0; sent = maps = ''; if (C.mode === 'hand') { big(false); wide(null); } return; }
    if (m.frame) return wide([...document.querySelectorAll('iframe')].sort((a, b) => (b.src === m.frame) - (a.src === m.frame) || area(b) - area(a))[0]);   // the player stands in another site's frame: that frame fills the screen
    if (m.ins) { const f = document.activeElement; if (f && C && C.mode === 'hand') document.execCommand('insertText', false, m.ins); return; }   // letters that have no key (Arabic), from his phone
    if ('fit' in m) { fit = m.fit; if (x && x.classList.contains('__dcv')) shape(x); }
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
const plays = v => !v.paused && v.readyState > 2 && v.currentTime > 0;
// no end, or an end that moves on: a live picture. A clip of a fixed length is a promo or an advertisement; a very long one is a match shown again
const endless = v => { const d = v.duration; if (d === Infinity || d > 2e5) return true; if (d !== d) return false; if (v.__d0 === undefined) v.__d0 = d; return d > v.__d0 + 1; };

// 🔊 (30 Dec: «يبدأ التشغيل صامت») a page starts its picture muted (a browser lets only a silent one start by itself) and puts its own setting back after each part of the programme: sound
// given once at the start was lost. While it plays here it has sound, at every look and the moment the page takes it away
const loud = v => { if (quiet) { v.muted = true; return; } if (v.muted) { v.muted = false; fixes++; } if (v.defaultMuted) v.defaultMuted = false; if (v.volume < 1) v.volume = 1; if (fixes === 4) { fixes++; clean(false); const b = find('^(unmute|turn sound on|إلغاء كتم الصوت|إلغاء الكتم|تشغيل الصوت)$'); if (b) press(b); } };
document.addEventListener('volumechange', e => { if (e.target === x && begun && !hold && (x.muted || x.volume < 1) && fixes < 60) loud(x); }, true);

/** the smallest thing on the page that says this: exactly first, then as a part of a short text. Channels are often pictures: their alt or title says it */
function find(re, ok) {
  if (/^img:/.test(re)) { const w = re.slice(4), i = all('img').filter(e => (e.currentSrc || e.src).includes(w) && seen(e)).sort((a, b) => area(a) - area(b))[0]; return i || null; }   // a channel known by its picture's file only
  let R; try { R = new RegExp(re, 'i'); } catch (e) { return null; } let best = null, bs = 1e9;
  for (const e of all('a,button,[role=button],[role=tab],[role=link],[role=menuitem],li,img,h1,h2,h3,h4,h5,p,span,div')) {
    const t = text(e); if (!t || t.length > 70 || !R.test(t) || !seen(e) || (ok && !ok(e)) || (C && C.picked && C.list && e.closest(C.list))) continue;
    const m = R.exec(t)[0], s = (t.length - m.length) * 10 + e.getElementsByTagName('*').length + (e.closest('a,button,[role=button],[role=tab],[role=link]') ? 0 : 5); if (s < bs) { bs = s; best = e; }
  }
  return best;
}
// the cookies question: refused where the page offers it, else put out of sight — never accepted: that is the viewer's to give
function cookies() {
  const no = document.getElementById('onetrust-reject-all-handler') || all('button').find(b => /^(reject all( cookies)?|decline( all)?|رفض الكل|رفض الجميع)$/i.test(text(b))); if (no && seen(no)) return no.click();
  for (const b of all('button')) if (/^(حسناً|حسنا|OK|Okay|موافق|قبول الكل|accept( all)?( cookies)?)$/i.test(text(b))) for (let p = b.parentElement; p && p !== document.body; p = p.parentElement) if (getComputedStyle(p).position === 'fixed' && /خصوصيتك|ملفات تعريف|الكوكيز|privacy|cookie/i.test(p.textContent) && !p.querySelector('video,input')) { p.style.setProperty('display', 'none', 'important'); return; }
}
// what a page asks before it lets one watch, answered «not now»; and an advertisement's own «skip», once it may be pressed
const LATER = /^(maybe later|not now|no,? thanks|continue in browser|continue on web|لاحق[اً]*|ربما لاحق[اً]*|ليس الآن|المتابعة في المتصفح|لا،? شكر[اً]*)$/i, SKIP = /^(skip( the)?( ads?)?|تخط[يّى]+( ال[إا]علان(ات)?)?)[\s»›>]*$/i;
const small = re => { for (const e of all('button,a,[role=button],div,span')) if (e.childElementCount < 4 && re.test(text(e)) && seen(e)) return e; return null; };

const LOGIN = '^(log ?in|sign ?in|login|(log|sign) ?in ?/ ?(sign ?up|register)|تسجيل (ال)?دخول( ?/ ?إنشاء حساب)?|سج[ّ]?ل (ال)?دخول(ك)?|(ال)?دخول)$';
const OUT = '^((log|sign) ?out|تسجيل (ال)?خروج|سج[ّ]?ل خروج(ك)?|(ال)?خروج)$';   // said only to one who is signed in
const SIGN = /^(create an account or log ?in|(please )?(log|sign) ?in to (continue|watch|your)|please (log|sign) ?in|you need to (log|sign) ?in|سج[ّ]?ل(ي)? (الدخول|دخولك|دخول)|(يرجى|الرجاء) تسجيل الدخول|تسجيل الدخول (للمتابعة|للمشاهدة|إلى)|يجب تسجيل الدخول|أنشئ حساب|subscribe (now )?to watch|اشترك (الآن )?(للمشاهدة|لمشاهدة|لتشاهد))/i;
const field = e => /^(text|email|tel|password|number|)$/.test(e.getAttribute('type') || '') && e.type !== 'search' && !/search|بحث/i.test([e.name, e.id, e.placeholder, e.getAttribute('aria-label')].join(' ')) && seen(e);
const mid = e => { const r = e.getBoundingClientRect(), a = (r.left + r.right) / 2 / innerWidth, b = (r.top + r.bottom) / 2 / innerHeight; return a > .15 && a < .85 && b > .1 && b < .95; };
/** does the page ask who is watching? fields to fill, or its words in the middle of the screen; and when nothing plays for long, its «log in» button is enough */
const asks = head => all('input').some(e => (e.type === 'password' || e.type === 'email' || e.type === 'tel') && seen(e)) || all('h1,h2,h3,h4,h5,p,span,div,button').some(e => e.childElementCount < 3 && SIGN.test(text(e)) && text(e).length < 120 && seen(e) && mid(e))
  || (head !== 0 && n > 20 && !C.free && !C.mine && !!find(LOGIN, shown) && !find(OUT));   // (C.mine: his account is linked here: a word in a corner is not enough)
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
/** the match asked for among the page's: each side is known by any of its names (Arabic, English), written whole, or by the bones of its own word. Two sides named, or one that no other match names; never another match by itself */
function pick(l) {
  const w = (C.want || []).map(s => String(s).split('|').map(flat).filter(t => t.length > 2)).filter(s => s.length); if (!w.length) { const v = l.filter(o => o.live); return v.length === 1 ? v[0] : l.length === 1 ? l[0] : null; }
  const own = w.map(s => [...new Set(s.flatMap(q => q.split(' ').filter(t => t.length > 2 && !COMMON.test(t)).map(bone).filter(b => b.length > 2).sort((a, b) => b.length - a.length).slice(0, 1)))]);
  const r = l.map(o => { const raw = flat(o.t + ' ' + decodeURIComponent(o.u.replace(/[?#].*$/, ''))), t = ' ' + raw + ' ', bs = new Set(raw.split(' ').filter(q => !COMMON.test(q)).map(bone));
    const g = w.map((s, k) => s.some(q => t.includes(' ' + q + ' ') || (q.length > 4 && t.includes(q))) ? 2 : own[k].some(b => bs.has(b)) ? 1 : 0); return [g.filter(Boolean).length * 10 + g.reduce((a, b) => a + b, 0), g, o]; }).sort((a, b) => b[0] - a[0] || b[2].live - a[2].live);
  const a = r[0], b = r[1]; if (!a || !a[0]) return null; if (a[1].every(Boolean)) return !b || b[0] < a[0] || b[2].live < a[2].live || a[1].every(g => g === 2) ? a[2] : null;   // (the same two sides twice on the page: the live one, else the first)
  return a[1].some(g => g === 2) && (!b || b[0] < a[0]) && timely(a[2]) ? a[2] : null;   // one side only: written whole, no other match with it, and at that hour (a team has another match another day)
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
  if (!x && !begun && n > 2) { const t = document.body ? document.body.innerText : '', w = VIP.test(t) ? 'vip' : away || REFUSED.test(document.title + ' · ' + t.slice(0, 500)) ? 'geo' : ''; C.no = w && w === C.was ? (C.no || 0) + 1 : 0; C.was = w; if (C.no === 2) say({ k: w }); }   // the page's own «no», seen three times running: said at once, not after a minute
  if (away) return; if (!x && n > 5 && n % 5 === 0 && VPN.test(document.body ? document.body.innerText : '')) return say({ k: 'vpn' });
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

const picture0 = () => begun || videos().some(plays);
/** the picture of a channel, in this document: found, played, given sound, made as big as the screen. true = it plays (or is held) */
function picture() {
  const vs = videos(), on = vs.filter(plays), m = on.filter(endless).sort((a, b) => area(b) - area(a))[0] || on.find(v => v.duration > 1200);
  if (m) {
    if (m !== x) { big(false); x = m; } if (!begun) { begun = 1; hold = 0; say({ k: 'up', w: m.videoWidth }); } clip = still = 0; loud(m); big(true); clean(true);
    say({ k: 'at', t: m.currentTime | 0, d: isFinite(m.duration) && !endless(m) ? m.duration | 0 : 0, p: false, m: m.muted, h: m.videoHeight }); return true;
  }
  if (begun && x && hold) { say({ k: 'at', t: x.currentTime | 0, d: 0, p: true, h: x.videoHeight }); return true; }
  if (on.length) { clip++; big(false); say({ ad: true }); if (!begun && clip > 150) why('promo'); return true; }   // an advertisement, or a promo that never ends
  if (begun) { if (++still > 2) clean(false); if (still === 4) say({ k: 'wait' }); if (still % 4 === 2 && x && x.isConnected && x.paused && !x.ended) x.play().catch(() => {}); if (still === 40) why('cut'); return true; }
  return false;
}
// a page that waits to be told «watch»: its own words for it, one after the other (and what sources.json adds for that site)
const WATCH = ['^[▶►⏵ ]*(شاهد|مشاهدة|تابع) (الآن|المباراة|البث|البث المباشر|مباشر|مباشرة|القناة)( الآن)?$', '^[▶►⏵ ]*(watch|play)( now| live| live now| match| channel)?$', '^[▶►⏵ ]*(شاهد|مشاهدة|تشغيل|ابدأ المشاهدة|(استمر في|أكمل|متابعة) المشاهدة|البث المباشر|start watching|resume)$'];
/** does this page speak of the match asked for? */
const named = () => { const t = ' ' + flat(document.title + ' ' + all('h1,h2').map(text).join(' ')) + ' '; return (C.want || []).some(s => String(s).split('|').map(flat).some(q => q.length > 2 && t.includes(q))); };
function start() {   // asked to play, as a press on its play button would
  const v = videos().filter(seen).sort((a, b) => area(b) - area(a))[0]; if (v && v.paused && n % 3 === 0) v.play().catch(() => {});
  if (n > last + 7 && n > 9) { const l = [...(C.nudge || []), ...WATCH], k = (C.turn = (C.turn === undefined ? -1 : C.turn) + 1) % (l.length + 1), e = k < l.length ? find(l[k]) : null; if (e) { last = n; C.at0 = 1; say({ k: 'log', t: 'asked it to play: «' + text(e).slice(0, 40) + '»' }); return press(e); } }
  if (n % 4 === 3) { const b = all('.vjs-big-play-button,.jw-icon-display,.plyr__control--overlaid,[class*=play-button],[class*=playButton],[class*=play_btn],[class*=PlayButton],button[aria-label*=play i],button[title*=play i],[aria-label="تشغيل"]').filter(e => area(e) > 300 && seen(e))[0]; if (b) press(b); }
}
// «who is watching?»: the first of his own profiles, as he would (never a new one, never the children's)
const WHO = /(^|[\s.·|])(من (الذي )?(يشاهد|سيشاهد)|اختر (ال)?ملف(ك)?( الشخصي)?|who[’']?s watching|(choose|select) (a |your )?profile)/i;
function profile() {
  if (!WHO.test(document.body ? document.body.innerText.slice(0, 700) : '')) return null;
  const good = e => seen(e) && area(e) > 2500 && area(e) < innerWidth * innerHeight * .2 && (e.querySelector('img,svg,picture') || e.tagName === 'IMG') && !/إضافة|أضف|جديد|إدارة|تعديل|أطفال|add|new|manage|edit|kids|sign ?out|خروج/i.test(text(e)), at = (a, b) => { const p = a.getBoundingClientRect(), q = b.getBoundingClientRect(); return Math.abs(p.top - q.top) > 40 ? p.top - q.top : document.documentElement.dir === 'rtl' ? q.right - p.right : p.left - q.left; };
  const l = all('a,button,[role=button]').filter(good); return (l.length ? l : all('li,[class*=profile i],[class*=avatar i]').filter(good)).sort(at)[0] || null;
}
function live() {
  if (done) return; cookies(); if (C.list && (n === 7 || n === 16 || n === 40 || (begun && n % 300 === 0))) { clean(false); mapped(); } const b = small(LATER) || small(SKIP); if (b && n > last + 1) { last = n; press(b); }
  const t = document.title + ' · ' + (document.body ? document.body.innerText.slice(0, 500) : ''); if (/not-?allowed-?countr|geo-?(block|restrict)|unavailable-?(in-?)?(region|countr)/i.test(location.pathname)) return why('geo');
  if (REFUSED.test(t)) return why('geo');
  if (n > 4 && VPN.test(t)) return why('vpn'); if (/failed to verify your browser/i.test(t)) return why('check');
  if (n > 2 && n > last + 3 && !picture0()) { const p = profile(); if (p) { last = n; say({ k: 'log', t: 'chose the first profile' }); return press(p); } }
  if (/security checkpoint|just a moment\.\.\.|verifying (you are human|your browser)|checking your browser/i.test(t)) { if (n > 40) why('check'); return; }   // the page's own look at its visitor: left to finish by itself
  if (C.link) {   // 🔑 his account: does the site's own page know him? «Sign out» on it, or no «log in» on the screen for a while (a page may say «log in» until it has looked: it is given its time). Not sure: he is asked, who knows
    if (n % 4 === 3) mapped(); const form = n > 3 && asks(0), his = !form && !!find(OUT), word = !form && !his && !!find(LOGIN, shown); C.yes = !form && !word && document.body.innerText.length > 120 ? (C.yes || 0) + 1 : 0;
    if (his && n > 3) return why('linked', { by: 'out' }); if (C.yes > 4 && n > (maps || !C.list ? 8 : 15)) return why('linked'); if (n > 26) why(form ? 'sign' : 'unsure', { by: form ? 'form' : word ? 'word' : 'empty' }); return;
  }
  if (C.list && !C.picked) {
    const l = links(), s = JSON.stringify(l); if (l.length && s !== sent) { sent = s; say({ k: 'list', l }); } const o = l.length && n > 3 ? pick(l) : null; if (o) { mapped(); C.picked = 1; done = 1; return say({ k: 'go', u: o.u, t: o.t }); }
    if (n > 8 && asks()) return why('sign'); if (n > (l.length ? 14 : 40)) why(l.length ? 'choose' : 'lost'); return;
  }
  if (C.step < C.press.length) {
    if (n > last + 1) { const e = find(C.press[C.step]); if (e) { C.step++; last = n; say({ k: 'step', n: C.step, t: text(e).slice(0, 60) }); return press(e); } }
    if (n > last + 7 && asks()) return why('sign'); if (n > last + 30) why('lost'); return;
  }
  if (picture()) return; if (n > 4 && asks()) return why('sign');
  start(); const w = C.wait || 60; if (n > w) return why('none');
  if (C.at0 === undefined && !videos().length) { if (C.direct && n > 20 && !named()) return why('lost'); if (n > 38) why('none'); }   // nothing to play and nothing it could press: an address that is no more this match's (it is looked for on the site), or a page to be shown once how
}

// 👆 the viewer's turn: he signs in, or presses the channel himself. Seen here only: the last thing he pressed (its words, never a field), and when he is through
addEventListener('click', e => { if (C && C.mode === 'hand' && e.isTrusted && e.target.closest && !e.target.closest('input,textarea,select,form')) { const p = e.target.closest('a,button,[role=button],[role=tab],[role=link],li') || e.target, t = text(p) || (p.querySelector('img') || {}).alt || ''; pressed = [...pressed, t.length < 60 ? t : ''].slice(-6); } }, true);
addEventListener('focusin', e => { const f = e.target; if (C && C.mode === 'hand' && f && ((f.tagName === 'INPUT' && !/^(checkbox|radio|button|submit|range|file|color|image|reset|hidden)$/.test(f.type)) || f.tagName === 'TEXTAREA' || f.isContentEditable)) { const r = f.getBoundingClientRect(); say({ k: 'field', on: 1, pw: f.type === 'password', low: r.top + r.height / 2 > innerHeight * .5 }); } }, true);
addEventListener('focusout', () => { if (C && C.mode === 'hand') say({ k: 'field', on: 0 }); }, true);
const GATE = () => /(^|[\/_-])(sign-?in|log-?in|sign-?up|auth|otp|verify)([\/_-]|$)/i.test(location.pathname);
function hand() {
  cookies(); const v = videos().filter(v => plays(v) && endless(v) && area(v) > innerWidth * innerHeight * .1)[0]; up = v ? up + 1 : 0; if (up === 4 && !C.link) return say({ k: 'his', u: location.href, press: pressed[pressed.length - 1] || '', all: pressed.filter(Boolean) });
  const open = all('input').some(field), here = !C.host || location.hostname === C.host || location.hostname.endsWith('.' + C.host), quiet = here && !document.hidden && document.readyState === 'complete' && !open && !GATE() && !asks();
  if (C.link && n > 3 && !open && document.body.innerText.length < 600 && REFUSED.test(document.title + ' · ' + document.body.innerText)) return why('geo');
  if (C.link && !C.typed && here && !open) {   // he came to link his account: the page's own «log in» is pressed for him, once. A page with no such word, and nothing to fill, knows him already
    if (n > 2 && n < 40 && !C.led && !GATE()) { const e = find(LOGIN, shown) || find(LOGIN); if (e && !find(OUT)) { C.led = 1; idle = 0; say({ k: 'led' }); return press(e); } }
    idle = quiet && (WHO.test(document.body.innerText.slice(0, 700)) || ((!!find(OUT) || !find(LOGIN, shown)) && document.body.innerText.length > 250)) ? idle + 1 : 0;   // («who is watching?» is asked of one who is signed in)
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
// the moment a picture starts it is on the screen, not at the next look
document.addEventListener('playing', () => { if (begun || !C || C.mode === 'hand' || Date.now() - looked < 200) return; looked = Date.now(); setTimeout(look, 30); }, true);
