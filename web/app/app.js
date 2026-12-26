/* DriveCast web (asked 26 Dec): a light page of its own — its player, its Stremio addons and M3U lists, kept in the cloud so what one browser adds every
   browser of the same space shows. For weak TV browsers: no library, no blur or shadow, ES5, only the cards near the screen exist (their nodes are used
   again), an arrow never reads the layout, the lists are worked on in a Worker (w.js).
   The cloud is DriveCast's hub: dctv-put / dctv-get (one small document) and /hub/m3u (a list's small text). The space is a 10-digit code: its name and its key
   are made from it (sha-256), so nobody reads the lists without the code — it is never in this (public) page. */
(function () {
  'use strict';
  var HUB = 'https://studio.c-p.workers.dev', D = document, W = window, UA = navigator.userAgent, q = function (s, r) { return (r || D).querySelector(s); };
  var qs = {}; location.search.slice(1).split('&').forEach(function (p) { var k = p.split('='); if (k[0]) qs[k[0]] = decodeURIComponent(k[1] || ''); });
  if (qs.hub) HUB = qs.hub.indexOf('http://localhost') === 0 ? qs.hub : HUB;   // (tests)
  var TV = qs.tv ? qs.tv === '1' : /\bTV\b|Tizen|Web0S|webOS|SmartTV|SMART-TV|AFT[A-Z]|BRAVIA|MiTV|MIBOX|HbbTV|NetCast|VIDAA|CrKey|AndroidTV/i.test(UA) || (/Android/.test(UA) && !/Mobile/.test(UA) && !('ontouchstart' in W));
  var U = 16, VW = 0, VH = 0, PH = false, B = D.body;
  var ls = { g: function (k) { try { return localStorage.getItem('dcw-' + k); } catch (e) { return null; } }, s: function (k, v) { try { v == null ? localStorage.removeItem('dcw-' + k) : localStorage.setItem('dcw-' + k, v); } catch (e) {} } };
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; }); }
  function AR(n) { return String(n).replace(/\d/g, function (d) { return '٠١٢٣٤٥٦٧٨٩'[d]; }); }
  var tsT; function toast(t, ms) { var e = q('#ts'); e.textContent = t; e.style.display = 'block'; clearTimeout(tsT); tsT = setTimeout(function () { e.style.display = 'none'; }, ms || 2600); }
  function sha(s) {   // sha-256, hex (no crypto.subtle on the oldest TVs)
    var K = [], H = [], n = 2, i, j, w = [], b = unescape(encodeURIComponent(s)), l = b.length * 8, p = function (n) { for (var f = 2; f * f <= n; f++) if (n % f === 0) return 0; return 1; }, fr = function (x) { return ((x - Math.floor(x)) * 4294967296) | 0; };
    while (K.length < 64) { if (p(n)) { if (H.length < 8) H.push(fr(Math.pow(n, .5))); K.push(fr(Math.pow(n, 1 / 3))); } n++; }
    b += '\x80'; while (b.length % 64 !== 56) b += '\x00'; for (i = 0; i < b.length; i++) w[i >> 2] |= b.charCodeAt(i) << (24 - (i % 4) * 8); w.push(Math.floor(l / 4294967296)); w.push(l | 0);
    var r = function (x, n) { return (x >>> n) | (x << (32 - n)); };
    for (j = 0; j < w.length; j += 16) { var m = w.slice(j, j + 16), h = H.slice(); for (i = 0; i < 64; i++) { if (i > 15) { var a = m[i - 15], c = m[i - 2]; m[i] = (m[i - 16] + (r(a, 7) ^ r(a, 18) ^ (a >>> 3)) + m[i - 7] + (r(c, 17) ^ r(c, 19) ^ (c >>> 10))) | 0; }
      var t1 = (h[7] + (r(h[4], 6) ^ r(h[4], 11) ^ r(h[4], 25)) + ((h[4] & h[5]) ^ (~h[4] & h[6])) + K[i] + m[i]) | 0, t2 = ((r(h[0], 2) ^ r(h[0], 13) ^ r(h[0], 22)) + ((h[0] & h[1]) ^ (h[0] & h[2]) ^ (h[1] & h[2]))) | 0; h = [(t1 + t2) | 0, h[0], h[1], h[2], (h[3] + t1) | 0, h[4], h[5], h[6]]; }
      for (i = 0; i < 8; i++) H[i] = (H[i] + h[i]) | 0; }
    return H.map(function (x) { return ('0000000' + (x >>> 0).toString(16)).slice(-8); }).join('');
  }
  /** a request: cb(error, text) */
  function http(m, u, body, cb, ms) { var x = new XMLHttpRequest(), done = 0, end = function (e, t) { if (!done) { done = 1; cb(e, t, x.status); } }; try { x.open(m, u, true); } catch (e) { return end('url'); } x.timeout = ms || 25000;
    x.onload = function () { x.status >= 200 && x.status < 300 ? end(null, x.responseText) : end('HTTP ' + x.status, x.responseText); }; x.onerror = function () { end('net'); }; x.ontimeout = function () { end('time'); }; try { x.send(body || null); } catch (e) { end('net'); } return x; }
  function J(t) { try { return JSON.parse(t); } catch (e) { return null; } }
  var SEC = location.protocol === 'https:', via = function (u) { return HUB + '/tv?u=' + encodeURIComponent(u); };
  /** a page of the Internet: straight, else by DriveCast's relay (an http link, or a server that lets no browser in) */
  function text(u, cb, relay) { var r = function () { http('GET', relay || via(u), null, cb, 60000); }; if (SEC && /^http:/i.test(u)) return r(); http('GET', u, null, function (e, t) { e || !t ? r() : cb(null, t); }, 20000); }
  function json(u, cb) { text(u, function (e, t) { cb(t ? J(t) : null); }, HUB + '/x?u=' + encodeURIComponent(u)); }

  // ---- the Worker (or the page itself where a Worker cannot start)
  var wk = null, wn = 0, ww = {}; try { wk = new Worker('w.js?v=' + (W.VER || 1)); wk.onmessage = function (e) { var f = ww[e.data.i]; delete ww[e.data.i]; if (f) f(e.data.r, e.data.x); }; wk.onerror = function () { wk = null; inPage(function () { for (var k in ww) { var f = ww[k]; delete ww[k]; if (f.re) job.apply(null, f.re.concat([f])); } }); }; } catch (e) { inPage(function () {}); }
  function inPage(cb) { var s = D.createElement('script'); s.src = 'w.js'; s.onload = cb; D.head.appendChild(s); }
  function job(f, a, cb) { if (wk) { var i = ++wn; ww[i] = cb; cb.re = [f, a]; wk.postMessage({ i: i, f: f, a: a }); return; } if (!W.DCW_F) return setTimeout(function () { job(f, a, cb); }, 80); setTimeout(function () { var r, x; try { r = W.DCW_F[f].apply(null, a); } catch (e) { x = String(e); } cb(r, x); }, 0); }

  // ---- kept on this device too: the page opens on what it had, before the cloud answers
  var db = null; function idb(cb) { if (db) return cb(db); try { var r = indexedDB.open('dcw', 1); r.onupgradeneeded = function () { r.result.createObjectStore('t'); }; r.onsuccess = function () { cb(db = r.result); }; r.onerror = function () { cb(null); }; } catch (e) { cb(null); } }
  function kget(k, cb) { idb(function (d) { if (!d) return cb(null); try { var r = d.transaction('t').objectStore('t').get(k); r.onsuccess = function () { cb(r.result || null); }; r.onerror = function () { cb(null); }; } catch (e) { cb(null); } }); }
  function kput(k, v) { idb(function (d) { if (d) try { var s = d.transaction('t', 'readwrite').objectStore('t'); v == null ? s['delete'](k) : s.put(v, k); } catch (e) {} }); }

  // ---- the space
  var S = null, DOC = blank(), IX = {}, NOTE = {};   // IX: list id → its groups [[name, kind, count]]
  function blank() { return { v: 1, lists: [], sx: [], fav: [], cont: [] }; }
  function space(code) { code = String(code).replace(/\D/g, ''); var id = 'dctv-w' + sha('dcw:' + code).slice(0, 20); return { code: code, id: id, key: sha(id + ':' + code) }; }
  function op(o, cb) { o.tv = S.id; o.key = S.key; http('POST', HUB + '/hub/op', JSON.stringify(o), function (e, t) { var r = J(t); cb(r && r.ok ? r : null, r ? r.error : e); }); }
  var at = 0;
  function pull(cb) { op({ op: 'dctv-get' }, function (r, er) { if (!r) return cb && cb(false, er); var d = r.data ? J(r.data) : null; if (r.at !== at || !at) { at = r.at; if (d) take(d); } cb && cb(true, null, !!d); }); }
  function take(d) { var b = blank(); for (var k in b) if (!d[k]) d[k] = b[k]; DOC = d; ls.s('doc', JSON.stringify(DOC)); lists(); redraw(); }
  // a change: made here at once, then on the newest copy of the cloud (another browser may have added meanwhile)
  var mq = [], mb = 0;
  function change(fn, cb) { fn(DOC); ls.s('doc', JSON.stringify(DOC)); mq.push([fn, cb]); if (!mb) flush(); }
  function flush() { if (!mq.length) return; mb = 1; var l = mq; mq = []; op({ op: 'dctv-get' }, function (r) { var d = r && r.data ? J(r.data) : r ? blank() : null; if (!d) { mb = 0; mq = l.concat(mq); setTimeout(function () { if (!mb) flush(); }, 8000); return; }
    var b = blank(); for (var k in b) if (!d[k]) d[k] = b[k]; l.forEach(function (x) { x[0](d); }); op({ op: 'dctv-put', data: JSON.stringify(d) }, function (p) { mb = 0; if (p) { at = p.at; DOC = d; ls.s('doc', JSON.stringify(d)); } l.forEach(function (x) { if (x[1]) x[1](!!p); }); if (mq.length) flush(); }); }); }
  // another browser changed the space: told at once by the hub's socket (and asked every 5 minutes where there is no socket)
  var ME = ls.g('me') || 'dcw-' + Math.random().toString(36).slice(2, 10); ls.s('me', ME);
  function sock() { var w; try { w = new WebSocket(HUB.replace(/^http/, 'ws') + '/hub/ws?id=' + ME + '&name=' + encodeURIComponent('DriveCast ويب') + '&kind=web&app=dcw'); } catch (e) { return; }
    w.onmessage = function (e) { var d = J(e.data); if (!d) return; if (d.type === 'dctv-changed' && S && d.tv === S.id && d.at !== at) pull(); if (d.type === 'msg' && d.msg && d.msg.type === 'dcw-join' && !S && /^\d{10}$/.test(d.msg.code || '')) enter(d.msg.code); };
    var p = setInterval(function () { try { w.send('{"op":"ping"}'); } catch (e) {} }, 45000); w.onclose = function () { clearInterval(p); setTimeout(sock, 6000); }; }
  setInterval(function () { if (S && !D.hidden && !P.on) pull(); }, 300000);

  /** the lists of the space: from this device at once, from the cloud when newer */
  function lists() {
    var want = {}; DOC.lists.forEach(function (l) { want[l.id] = 1; if (l.got === l.at && IX[l.id]) return;
      if (NOTE[l.id] === l.at) return; NOTE[l.id] = l.at;
      kget('l:' + l.id, function (o) { if (o && o.t) idx(l.id, o.t); if (o && o.at === l.at) return;
        http('GET', HUB + '/hub/m3u?tv=' + S.id + '&key=' + S.key + '&id=' + l.sid, null, function (e, t) { if (e || !t) { NOTE[l.id] = 0; return; } kput('l:' + l.id, { at: l.at, t: t }); idx(l.id, t); }, 90000); }); });
    for (var k in IX) if (!want[k]) { delete IX[k]; job('drop', [k], function () {}); kput('l:' + k, null); GR = {}; }
  }
  function idx(id, t) { job('index', [id, t], function (g) { if (!g) return; IX[id] = g; for (var k in GR) if (k.indexOf(id + ':') === 0) delete GR[k]; redraw(); }); }
  var GR = {}; function grp(id, gi, cb) { var k = id + ':' + gi, g = GR[k]; if (g && g.l) return cb && cb(g.l); if (!g) { g = GR[k] = { w: [] }; job('group', [id, gi], function (l) { g.l = l || []; g.w.forEach(function (f) { f(g.l); }); g.w = []; }); } if (cb) g.w.push(cb); }

  // ---- adding: a Stremio addon, an M3U link or file
  function addLink(u, say) {
    u = String(u || '').trim().replace(/^stremio:\/\//i, 'https://'); if (!/^https?:\/\/[^\s]+\.[^\s]+/i.test(u)) return say('الرابط ناقص. لازم يبدأ بـ http أو stremio');
    if (/\/manifest\.json(\?|$)/i.test(u) || /\/configure\/?$/i.test(u)) return addSx(u.replace(/\/configure\/?$/i, '/manifest.json'), say);
    say('أجيب القائمة… قد تأخذ دقيقة لو كبيرة'); text(u, function (e, t) { if (t && /^\s*\{/.test(t) && J(t) && J(t).catalogs) return addSx(u, say); if (e || !t) return say('السيرفر ما رد' + (e && e.indexOf('HTTP') === 0 ? ' (' + e + ')' : '') + '. جرّب ترفع القائمة كملف من جهازك'); addText(u, t, '', say); });
  }
  function addSx(u, say) { say('أقرأ الإضافة…'); json(u, function (m) { if (!m || !m.id || !m.name) return say('هالرابط مو إضافة Stremio، أو الإضافة ما ردت'); var b = u.replace(/\/manifest\.json.*$/i, ''), x = { u: b, n: m.name, logo: m.logo || '', d: String(m.description || '').slice(0, 120) };
    change(function (d) { d.sx = d.sx.filter(function (y) { return y.u !== b; }).concat([x]); }, function (ok) { say(ok ? '✓ «' + m.name + '» انضافت لكل متصفحاتك' : 'انضافت هنا، وتوصل للسحابة لما يرجع الاتصال'); }); MAN[b] = m; redraw(); }); }
  function addText(u, t, name, say, id) {
    job('compact', [t, 4900000], function (r, x) { if (!r) return say('ما قدرت أقرأ القائمة' + (x ? ' (' + x + ')' : ''));
      if (r.hls) { change(function (d) { d.fav.unshift({ k: 'l', n: name || u.split('/').slice(-2)[0] || 'قناة', u: u, i: '' }); }, function () { say('✓ هذا رابط قناة وحدة، حطيتها في المفضلة'); redraw(); }); return; }
      if (!r.total) return say('الملف ما فيه قنوات'); if (!id && DOC.lists.length >= 8) return say('المساحة فيها ٨ قوائم، احذف وحدة أول');
      say('أحفظها في السحابة…'); id = id || 'l' + Date.now().toString(36); var put = function () { http('POST', HUB + '/hub/m3u?tv=' + S.id + '&key=' + S.key + '&name=' + id, r.t, function (e, b) { b = J(b); if (!b || !b.ok) return say(b && b.error === 'full' ? 'السحابة ممتلئة: ٨ قوائم كحد أقصى' : 'ما انحفظت في السحابة، جرّب مرة ثانية');
          var o = { id: id, sid: b.id, u: u, n: name || nameOf(u), c: r.c, at: Date.now() }; kput('l:' + id, { at: o.at, t: r.t }); NOTE[id] = o.at; idx(id, r.t);
          change(function (d) { var was = d.lists.filter(function (y) { return y.id === id; })[0]; if (was) { was.sid = o.sid; was.c = o.c; was.at = o.at; } else d.lists.push(o); }, function (ok) { say(ok ? '✓ ' + cnt(r.c) + '، ظهرت في كل متصفحاتك' : 'محفوظة هنا وتوصل للسحابة لما يرجع الاتصال'); }); if (TAB === 'add') form(); }, 120000); };
      at ? put() : op({ op: 'dctv-put', data: JSON.stringify(DOC) }, function (p) { if (p) at = p.at; put(); }); }); }
  function nameOf(u) { var m = /^https?:\/\/([^\/:]+)/.exec(u); return m ? m[1].replace(/^www\./, '') : 'قائمتي'; }
  function cnt(c) { var a = []; if (c.l) a.push(AR(c.l) + ' قناة'); if (c.m) a.push(AR(c.m) + ' فيلم'); if (c.s) a.push(AR(c.s) + ' مسلسل'); return a.join(' · '); }
  // a list older than a day is read again, by one browser that is able to, while nobody touches it
  setInterval(function () { if (!S || TV || P.on || D.hidden || Date.now() - KEYT < 60000) return; var l = DOC.lists.filter(function (l) { return /^http/.test(l.u) && Date.now() - l.at > 864e5 && Date.now() - (l.try || 0) > 36e5; })[0]; if (!l) return; l.try = Date.now(); text(l.u, function (e, t) { if (!e && t) addText(l.u, t, l.n, function () {}, l.id); }); }, 60000);

  // ---- Stremio
  var MAN = {}, CAT = {};
  function man(b, cb) { if (MAN[b]) return cb(MAN[b]); var k = J(ls.g('m:' + b)); if (k) { MAN[b] = k; cb(k); cb = function () {}; } json(b + '/manifest.json', function (m) { if (m && m.id) { MAN[b] = m; ls.s('m:' + b, JSON.stringify(m)); } cb(m); }); }
  function cats(kind) { var r = []; DOC.sx.forEach(function (a) { var m = MAN[a.u]; if (!m) { if (m !== 0) { MAN[a.u] = 0; delete MAN[a.u]; man(a.u, function (x) { if (x && !a.seen) { a.seen = 1; redraw(); } }); } return; }
    (m.catalogs || []).forEach(function (c) { var ex = c.extra || (c.extraRequired || []).map(function (n) { return { name: n, isRequired: true }; }); if (ex.some(function (e) { return e.isRequired; })) return; if (kind === 'vod' && !/movie|series|anime/i.test(c.type)) return; if (kind === 'ch' && !/tv|channel|sport|event/i.test(c.type)) return;
      r.push({ a: a, c: c, k: a.u + '|' + c.type + '|' + c.id, more: ex.some(function (e) { return e.name === 'skip'; }) || (c.extraSupported || []).indexOf('skip') >= 0 }); }); }); return r; }
  function meta(a, m) { return { k: 'x', a: a.u, t: m.type, id: m.id, n: m.name || '', i: m.poster || m.logo || m.background || '', sq: m.posterShape === 'square' || m.posterShape === 'landscape' }; }

  // ---- the rows on the screen: { t: title, n: how many, l: items | ask: function(cb) }
  var TAB = 'home', PG = {}, R = [], Y = 0, X = [], TOP = 0, ZONE = 'tabs', KEYT = 0, HOLD = 0;
  function rows(tab) {
    var r = [], add = function (o) { r.push(o); };
    if (tab === 'home') { if (DOC.cont.length) add({ id: 'cont', t: 'كمّل المشاهدة', l: DOC.cont }); if (DOC.fav.length) add({ id: 'fav', t: 'المفضلة', l: DOC.fav }); }
    if (tab !== 'find') { cats(tab).slice(0, tab === 'home' ? 12 : 60).forEach(function (c) { var h = CAT[c.k] = CAT[c.k] || { l: null, c: c }; add({ id: c.k, t: c.c.name || c.c.id, s: c.a.n, po: 1, h: h, ask: catAsk }); }); }
    if (tab === 'home' || tab === 'ch' || tab === 'vod') { var ser = []; DOC.lists.forEach(function (l) { var g = IX[l.id]; if (!g) return; var n = 0; g.forEach(function (x, gi) { if (x[1] === 's') { if (tab === 'vod') ser.push({ k: 's', id: l.id, g: gi, n: x[0], c: x[2], i: '' }); return; } if (tab === 'vod' ? x[1] !== 'm' : x[1] !== 'l') return; if (tab === 'home' && n >= 12) return; n++; add({ id: l.id + ':' + gi, t: x[0], s: DOC.lists.length > 1 ? l.n : '', n: x[2], po: x[1] === 'm', li: l.id, gi: gi, ask: grpAsk }); }); });
      if (ser.length) r.splice(tab === 'vod' ? cats('vod').length : r.length, 0, { id: 'ser', t: 'المسلسلات', l: ser }); }
    if (tab === 'find' && FIND.rows) FIND.rows.forEach(add);
    return r;
  }
  function grpAsk(o) { if (o.l || o.w) return; o.w = 1; grp(o.li, o.gi, function (l) { o.w = 0; o.l = l; dirty(); }); }
  function catAsk(o) { var h = o.h; if (h.l && !h.need) { o.l = h.l; return; } if (h.w) return; h.w = 1; var c = h.c, sk = h.need && h.l ? h.l.length : 0; h.need = 0;
    json(c.a.u + '/catalog/' + c.c.type + '/' + encodeURIComponent(c.c.id) + (sk ? '/skip=' + sk : '') + '.json', function (d) { h.w = 0; var l = (d && d.metas || []).map(function (m) { return meta(c.a, m); }); if (sk) { if (!l.length) h.end = 1; else h.l = h.l.concat(l); } else { h.l = l; if (!d) h.bad = 1; } o.l = h.l; dirty(); }); }
  function len(o) { return o.l ? o.l.length : o.n || 6; }
  function at_(o, i) { var x = o.l && o.l[i]; if (!x) return null; return x.k ? x : { k: o.po ? 'm' : 'l', n: x[0], i: x[1], u: x[2] }; }

  // sizes: one unit from the screen's width, everything a multiple of it (no measuring while moving)
  function size() { VW = W.innerWidth; VH = W.innerHeight; PH = VW < 700; U = Math.max(12, Math.min(40, PH ? 16 : VW / 80)); D.documentElement.style.fontSize = U + 'px'; B.className = (TV ? 'tv' : 'nat') + (PH ? ' ph' : ''); }
  function cw(o) { return Math.round((o.po ? (PH ? 7 : 9.4) : PH ? 9 : 12) * U); } function ch(o) { return Math.round((o.po ? (PH ? 11.6 : 15.4) : PH ? 6 : 7.4) * U); }
  var GAP = .9;
  var pool = { row: [], c: [], po: [] }, LIVE = {};   // LIVE: row index → { el, trk, h2, cs: { i: card } }
  function redraw() { clearTimeout(redraw.t); redraw.t = setTimeout(function () { if (TAB === 'add') return; var foc = R[Y] && R[Y].id, was = {}; R.forEach(function (o, i) { was[o.id] = [o, X[i] || 0]; }); var n = rows(TAB); X = []; n.forEach(function (o, i) { var w = was[o.id]; if (w) { X[i] = w[1]; if (!o.l && w[0].l && w[0].n === o.n && !o.h) o.l = w[0].l; } if (o.id === foc) Y = i; }); R = n; if (Y >= R.length) Y = Math.max(0, R.length - 1); if (!R.length && ZONE === 'rows') ZONE = 'tabs'; clear(); lay(); show(); }, 60); }
  function clear() { for (var i in LIVE) freeRow(i); }
  function freeRow(i) { var r = LIVE[i]; for (var k in r.cs) { pool[r.po].push(r.cs[k]); r.cs[k].parentNode.removeChild(r.cs[k]); } r.el.parentNode.removeChild(r.el); r.cs = {}; pool.row.push(r); delete LIVE[i]; }
  function lay() { var y = .4 * U; R.forEach(function (o) { o.y = y; o.w = o.w || 0; y += 2.5 * U + ch(o) + 1.5 * U; }); PGH = y + 2 * U; q('#page').style.height = PGH + 'px'; var s = q('#say'); if (s) s.parentNode.removeChild(s); if (!R.length) say0(); }
  var PGH = 0;
  function say0() { var d = D.createElement('div'); d.id = 'say'; d.className = 'say'; var no = !DOC.lists.length && !DOC.sx.length; d.innerHTML = TAB === 'find' ? (FIND.q ? 'ما لقيت «' + esc(FIND.q) + '»' : '') : no ? 'المساحة فاضية. أضف قائمة m3u أو إضافة Stremio من «الإضافات»، وتظهر هنا وفي كل متصفح دخل بنفس الرمز.' : loading() ? 'أحمّل قوائمك…' : TAB === 'vod' ? 'قوائمك ما فيها أفلام أو مسلسلات. أضف إضافة Stremio فيها أفلام من «الإضافات».' : 'ما فيه شي هنا بعد.'; q('#page').appendChild(d); }
  function loading() { return DOC.lists.some(function (l) { return !IX[l.id]; }) || DOC.sx.some(function (a) { return !MAN[a.u]; }); }
  function xf(el, s) { el.style.webkitTransform = s; el.style.transform = s; }
  function show() {   // the rows near the screen, and in each the cards near it
    var a = TOP - VH * .35, z = TOP + VH * 1.25, i, o; for (i in LIVE) { o = R[i]; if (!o || o.y > z || o.y + ch(o) + 4 * U < a) freeRow(i); }
    for (i = 0; i < R.length; i++) { o = R[i]; if (o.y > z) break; if (o.y + ch(o) + 4 * U < a) continue; if (!LIVE[i]) mkRow(i); cards(i); }
  }
  function mkRow(i) {
    var o = R[i], r = pool.row.pop(); if (!r) { r = { el: D.createElement('div') }; r.el.className = 'row'; r.el.innerHTML = '<h2></h2><div class="rail"><div class="trk"></div></div>'; r.h2 = r.el.firstChild; r.rail = r.el.lastChild; r.trk = r.rail.firstChild; r.rail.onscroll = function () { if (r.i == null || TV) return; r.sx = Math.abs(r.rail.scrollLeft); raf(function () { if (LIVE[r.i] === r) cards(r.i); }); }; }
    r.i = i; r.cs = {}; r.po = o.po ? 'po' : 'c'; r.h2.innerHTML = '<bdi>' + esc(o.t) + '</bdi>' + (o.s || o.n ? '<small>' + esc(o.s || '') + (o.n ? (o.s ? ' · ' : '') + AR(o.n) : '') + '</small>' : ''); r.rail.style.height = ch(o) + .5 * U + 'px'; r.el.style.top = o.y + 'px'; r.trk.style.width = padx() * 2 + len(o) * (cw(o) + GAP * U) + 'px'; r.len = len(o);
    q('#page').appendChild(r.el); LIVE[i] = r; r.sx = off(i); if (TV) xf(r.trk, 'translate3d(' + r.sx + 'px,0,0)'); else r.rail.scrollLeft = -r.sx;
    if (!o.l) o.ask && o.ask(o);
  }
  function padx() { return (PH ? 1 : 2.4) * U; }
  function off(i) { var o = R[i], w = cw(o) + GAP * U, x = (X[i] || 0) * w, mx = Math.max(0, padx() * 2 + len(o) * w - VW); return Math.max(0, Math.min(mx, x - VW * .3)); }
  function cards(i) {
    var o = R[i], r = LIVE[i], w = cw(o) + GAP * U, n = len(o), a = Math.max(0, Math.floor((r.sx - padx()) / w) - 1), z = Math.min(n - 1, Math.ceil((r.sx + VW) / w) + 1), k;
    if (r.len !== n) { r.len = n; r.trk.style.width = padx() * 2 + n * w + 'px'; }
    for (k in r.cs) if (k < a || k > z) { var e = r.cs[k]; delete r.cs[k]; pool[r.po].push(e); r.trk.removeChild(e); }
    for (k = a; k <= z; k++) { var c = r.cs[k]; if (!c) { c = r.cs[k] = pool[r.po].pop() || mkCard(r.po); c.__i = k; c.__r = r; c.style.width = cw(o) + 'px'; c.style.height = ch(o) + 'px'; c.style.right = padx() + k * w + 'px'; c.__x = undefined; r.trk.appendChild(c); } fill(c, at_(o, k), ZONE === 'rows' && i == Y && k === (X[i] || 0)); }
    if (o.h && o.l && o.h.c.more && !o.h.end && z > n - 8 && !o.h.w && n > 15) { o.h.need = 1; catAsk(o); }
  }
  function mkCard(t) { var c = D.createElement('button'); c.className = t === 'po' ? 'c po' : 'c'; c.tabIndex = -1; c.innerHTML = '<em></em><img alt=""><span></span><u></u>'; c.em = c.childNodes[0]; c.im = c.childNodes[1]; c.sp = c.childNodes[2]; c.u = c.childNodes[3]; c.po = t === 'po';
    c.im.onerror = function () { var o = this.getAttribute('data-o'); if (o && this.src !== o && !(SEC && /^http:/.test(o))) { this.removeAttribute('data-o'); this.src = o; } else { this.style.display = 'none'; c.em.style.display = ''; } }; c.im.onload = function () { c.em.style.display = 'none'; }; return c; }
  var WEBP = (function () { try { return D.createElement('canvas').toDataURL('image/webp').indexOf('data:image/webp') === 0; } catch (e) { return false; } })();
  function pic(u, w, h) { return /^https?:/.test(u || '') ? 'https://wsrv.nl/?url=' + encodeURIComponent(u) + '&w=' + w + (h ? '&h=' + h + '&fit=cover' : '') + '&q=70&output=' + (WEBP ? 'webp' : h ? 'jpg' : 'png') : ''; }
  var imgs = [], imT = 0;
  function fill(c, x, on) {
    if (c.__on !== on) { c.__on = on; c.className = (c.po ? 'c po' : 'c') + (on ? ' on' : ''); } if (c.__x === x && x) return; c.__x = x;
    c.im.style.display = 'none'; c.im.removeAttribute('src'); c.em.style.display = ''; c.u.style.width = x && x.p && x.d ? Math.min(100, 100 * x.p / x.d) + '%' : '0';
    if (!x) { c.sp.textContent = ''; c.em.textContent = ''; return; } c.sp.textContent = x.n; c.em.textContent = (x.n || '').replace(/^ال/, '').slice(0, 2);
    if (x.i) { imgs.push([c, x]); if (!imT) imT = setTimeout(pics, HOLD ? 160 : 30); }
  }
  function pics() { imT = 0; if (HOLD && Date.now() - KEYT < 140) { imT = setTimeout(pics, 150); return; } var l = imgs.splice(0, 8); l.forEach(function (p) { var c = p[0], x = p[1]; if (c.__x !== x || !c.parentNode) return; c.im.setAttribute('data-o', x.i); c.im.style.display = ''; c.im.src = pic(x.i, c.po ? 220 : 180, c.po ? 310 : 0) || x.i; }); if (imgs.length) imT = setTimeout(pics, 40); }   // eight at a time, never while an arrow is held
  function raf(f) { (W.requestAnimationFrame || W.webkitRequestAnimationFrame || function (g) { setTimeout(g, 16); })(f); }
  var dT = 0; function dirty() { if (!dT) dT = setTimeout(function () { dT = 0; show(); }, 40); }
  function setTop(v, fast) { TOP = Math.max(0, Math.min(Math.max(0, PGH - (VH - 4.4 * U)), v)); if (TV) { q('#page').style.webkitTransition = q('#page').style.transition = fast ? 'none' : 'transform .14s'; xf(q('#page'), 'translate3d(0,' + -TOP + 'px,0)'); } else q('#view').scrollTop = TOP; }
  q('#view').onscroll = function () { if (TV) return; TOP = this.scrollTop; raf(show); };
  function mark(i, k, on) { var r = LIVE[i], c = r && r.cs[k]; if (c && c.__on !== on) { c.__on = on; c.className = (c.po ? 'c po' : 'c') + (on ? ' on' : ''); } }
  function goRow(y) { mark(Y, X[Y] || 0, false); Y = y; ZONE = 'rows'; tabs(); setTop(R[Y].y - (VH - 4.4 * U - ch(R[Y])) * .32, HOLD); show(); mark(Y, X[Y] || 0, true); }
  function goCol(d) { var o = R[Y], n = o.l ? o.l.length : 0, x = (X[Y] || 0) + d; if (x < 0 || x >= n) return; mark(Y, X[Y] || 0, false); X[Y] = x; var r = LIVE[Y]; if (r) { r.sx = off(Y); if (TV) { r.trk.style.webkitTransition = r.trk.style.transition = HOLD ? 'none' : 'transform .12s'; xf(r.trk, 'translate3d(' + r.sx + 'px,0,0)'); } else r.rail.scrollLeft = -r.sx; cards(Y); mark(Y, x, true); } }

  // ---- tabs
  var TB = [].slice.call(D.querySelectorAll('.tab')), TI = 0;
  function tabs() { TB.forEach(function (b, i) { b.className = 'tab' + (b.getAttribute('data-t') === TAB ? ' sel' : '') + (ZONE === 'tabs' && i === TI && (TV || HOLDKEY) ? ' on' : ''); }); }
  var HOLDKEY = false;
  function open(t, z) { PG[TAB] = [Y, X, TOP]; TAB = t; TB.forEach(function (b, i) { if (b.getAttribute('data-t') === t) TI = i; }); clear(); R = []; var f = t === 'add' || t === 'find'; q('#form').style.display = t === 'add' ? 'block' : 'none'; q('#view').style.display = t === 'add' ? 'none' : 'block'; q('#view').style.top = t === 'find' ? '9.2rem' : '';
    var fi = q('#findbar'); if (t === 'find') { if (!fi) findbar(); else fi.style.display = 'block'; } else if (fi) fi.style.display = 'none';
    ZONE = z || 'tabs'; if (t === 'add') form(); else { R = rows(t); var p = PG[t] || [0, [], 0]; Y = Math.min(p[0], Math.max(0, R.length - 1)); X = p[1]; lay(); setTop(p[2], 1); show(); } tabs(); if (f && !TV && t === 'find') q('#findq').focus(); }
  TB.forEach(function (b, i) { b.onclick = function () { TI = i; open(b.getAttribute('data-t')); }; });

  // ---- search: the lists (in the Worker) and the addons that can
  var FIND = {};
  function findbar() { var d = D.createElement('div'); d.id = 'findbar'; d.style.cssText = 'position:absolute;top:4.6rem;left:' + padx() + 'px;right:' + padx() + 'px;z-index:4;max-width:46rem'; d.innerHTML = '<input class="in" id="findq" type="search" enterkeyhint="search" placeholder="اسم قناة أو فيلم أو مسلسل" autocomplete="off">'; B.appendChild(d); var i = q('#findq'), t; i.oninput = function () { clearTimeout(t); t = setTimeout(function () { find(i.value); }, 450); }; i.onkeydown = function (e) { if (e.keyCode === 13) { find(i.value); i.blur(); } }; i.onfocus = function () { ZONE = 'find'; mark(Y, X[Y] || 0, false); tabs(); }; }
  function find(s) { s = s.trim(); if (FIND.q === s) return; FIND = { q: s, rows: [] }; Y = 0; X = []; if (s.length < 2) return redraw(); var me = FIND;
    job('find', [s, 80], function (r) { if (me !== FIND || !r) return; if (r.v.length) me.rows.unshift({ id: 'fv', t: 'في قوائمك: أفلام ومسلسلات', l: r.v.map(function (x) { return x.s ? { k: 's', id: x.id, g: x.g, n: x.n, c: x.c } : { k: 'm', n: x[0], i: x[1], u: x[2] }; }) }); if (r.l.length) me.rows.unshift({ id: 'fl', t: 'القنوات', l: r.l }); redraw(); });
    DOC.sx.forEach(function (a) { man(a.u, function (m) { (m && m.catalogs || []).forEach(function (c) { var can = (c.extra || []).some(function (e) { return e.name === 'search'; }) || (c.extraSupported || []).indexOf('search') >= 0; if (!can || me !== FIND) return; json(a.u + '/catalog/' + c.type + '/' + encodeURIComponent(c.id) + '/search=' + encodeURIComponent(s) + '.json', function (d) { var l = (d && d.metas || []).map(function (x) { return meta(a, x); }); if (me !== FIND || !l.length) return; var id = 'fs' + a.u + c.type + c.id; if (me.rows.some(function (r) { return r.id === id; })) return; me.rows.push({ id: id, t: c.name || c.id, s: a.n, po: 1, l: l }); redraw(); }); }); }); }); }

  // ---- the additions' page
  var FI = 0, SAY = '';
  function form() {
    var h = '<section><h2>أضف رابط</h2><p>الصق رابط قائمة m3u أو رابط إضافة Stremio (ينتهي بـ manifest.json). يظهر في كل متصفح داخل بنفس الرمز.</p><input class="in" id="nu" dir="ltr" inputmode="url" autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="https://…"><div><button class="b hi" data-a="add">أضف</button><button class="b" data-a="file">ارفع ملف m3u</button><input type="file" id="nf" accept=".m3u,.m3u8,.txt,audio/x-mpegurl" style="display:none"></div><p id="say1">' + esc(SAY) + '</p></section>';
    h += '<section><h2>القوائم والإضافات</h2>' + (DOC.lists.length + DOC.sx.length ? '' : '<p>ما فيه شي بعد.</p>') + DOC.lists.map(function (l, i) { return '<div class="src"><div><b>' + esc(l.n) + '</b><small>قائمة · ' + (cnt(l.c || {}) || '…') + ' · تحدّثت ' + new Date(l.at).toLocaleDateString('ar') + '</small></div>' + (/^http/.test(l.u) ? '<button class="b" data-a="re' + i + '">حدّث</button>' : '') + '<button class="b" data-a="dl' + i + '">احذف</button></div>'; }).join('') + DOC.sx.map(function (a, i) { return '<div class="src"><div><b>' + esc(a.n) + '</b><small>إضافة Stremio' + (a.d ? ' · ' + esc(a.d) : '') + '</small></div><button class="b" data-a="dx' + i + '">احذف</button></div>'; }).join('') + '</section>';
    h += '<section><h2>افتحها على شاشة ثانية</h2><p>افتح نفس الموقع هناك واكتب هالرمز مرة وحدة، أو وجّه كاميرا هالجوال على المربّع اللي يطلع في التلفزيون. لا تعطي الرمز إلا لأهل بيتك: فيه قوائمك.</p><span id="code">' + S.code.replace(/(\d{3})(\d{3})(\d{4})/, '$1 $2 $3') + '</span><div><button class="b" data-a="copy">انسخ رابط الدخول</button><button class="b" data-a="out">اخرج من هالجهاز</button></div></section>';
    var v = q('#nu') ? q('#nu').value : ''; q('#form').innerHTML = h; q('#nu').value = v; FI = Math.min(FI, fo().length - 1); if (ZONE === 'form') fmark();
    q('#nf').onchange = function (e) { var f = e.target.files[0]; if (!f) return; var r = new FileReader(); r.onload = function () { addText('ملف: ' + f.name, r.result, f.name.replace(/\.\w+$/, ''), say1); }; r.readAsText(f); };
    q('#nu').onkeydown = function (e) { if (e.keyCode === 13) { act('add'); this.blur(); } };
  }
  function say1(t) { SAY = t; var e = q('#say1'); if (e) e.textContent = t; if (/^✓/.test(t)) { var n = q('#nu'); if (n) n.value = ''; form(); } else if (P.on || TAB !== 'add') toast(t); }
  function fo() { return [].slice.call(D.querySelectorAll('#form .in,#form .b')).filter(function (e) { return e.type !== 'file'; }); }
  function fmark() { var l = fo(); l.forEach(function (e, i) { e.className = e.className.replace(/ on\b/, '') + (i === FI && ZONE === 'form' ? ' on' : ''); }); var e = l[FI]; if (e && ZONE === 'form' && e.scrollIntoView) { var f = q('#form'), y = e.offsetTop; f.scrollTop = Math.max(0, y - VH * .4); } }
  function act(a) {
    if (a === 'add') return addLink(q('#nu').value, say1); if (a === 'file') return q('#nf').click();
    if (a === 'copy') { var u = location.href.split('#')[0] + '#c=' + S.code, t = D.createElement('textarea'); t.value = u; B.appendChild(t); t.select(); try { D.execCommand('copy'); toast('انتسخ. أرسله لنفسك أو لأهل بيتك فقط'); } catch (e) { toast(u, 9000); } B.removeChild(t); return; }
    if (a === 'out') { if (!act.sure) { act.sure = 1; setTimeout(function () { act.sure = 0; }, 4000); return toast('اضغط مرة ثانية للخروج. قوائمك تبقى في السحابة، واحفظ الرمز قبل'); } ls.s('code', null); ls.s('doc', null); DOC.lists.forEach(function (l) { kput('l:' + l.id, null); }); return location.replace(location.pathname + location.search); }
    var i = +a.slice(2), k = a.slice(0, 2);
    if (k === 're') { var l = DOC.lists[i]; say1('أحدّث «' + l.n + '»…'); return text(l.u, function (e, t) { e || !t ? say1('السيرفر ما رد، القائمة القديمة باقية') : addText(l.u, t, l.n, say1, l.id); }); }
    if (act.del !== a) { act.del = a; setTimeout(function () { act.del = ''; }, 4000); return toast('اضغط «احذف» مرة ثانية للتأكيد. ينحذف من كل المتصفحات'); }
    if (k === 'dl') { var d = DOC.lists[i]; http('POST', HUB + '/hub/m3u?tv=' + S.id + '&key=' + S.key + '&del=' + d.sid, ' ', function () {}); change(function (x) { x.lists = x.lists.filter(function (y) { return y.id !== d.id; }); }); lists(); }
    if (k === 'dx') { var s = DOC.sx[i]; change(function (x) { x.sx = x.sx.filter(function (y) { return y.u !== s.u; }); }); }
    act.del = ''; SAY = 'انحذف'; form();
  }
  q('#form').onclick = function (e) { var b = e.target; while (b && b !== this && !b.getAttribute('data-a')) b = b.parentNode; if (b && b !== this) act(b.getAttribute('data-a')); };

  // ---- a card opened
  function favKey(x) { return x.k === 'x' ? x.a + x.t + x.id : x.k === 's' ? x.n : x.u; }
  function isFav(x) { var k = favKey(x); return DOC.fav.some(function (y) { return favKey(y) === k; }); }
  function fav(x) { var k = favKey(x), on = !isFav(x), o = {}; ['k', 'n', 'i', 'u', 'a', 't', 'id', 'g', 'c'].forEach(function (f) { if (x[f] !== undefined) o[f] = x[f]; }); change(function (d) { d.fav = d.fav.filter(function (y) { return favKey(y) !== k; }); if (on) d.fav.unshift(o); d.fav = d.fav.slice(0, 200); }); toast(on ? '★ في المفضلة' : 'انشالت من المفضلة'); if (!P.on) redraw(); return on; }
  function pick(i, k) { var o = R[i], x = at_(o, k); if (!x) return; Y = i; X[i] = k; if (x.k === 'l') { var l = [], n = 0; for (var j = 0; j < o.l.length; j++) { var y = at_(o, j); if (y.k !== 'l') continue; if (j === k) n = l.length; l.push(y); } return P.play(l, n); } openX(x); }
  function openX(x) { if (x.k === 'l') return P.play([x], 0); if (x.k === 'm') return P.play([{ k: 'm', n: x.n, i: x.i, u: x.u, p: x.p, x: x }], 0); if (x.k === 's') return ser(x); if (x.k === 'e') return x.sx ? strm(x.sx, x) : P.play([x], 0); stre(x); }
  function ser(x) { grp(x.id, x.g, function (l) { l = l.filter(function (e) { return e[2]; }); if (!l.length) return toast('المسلسل ما عاد موجود في القائمة'); var many = l.some(function (e) { return e[0].split(':')[0] !== l[0][0].split(':')[0]; }), eps = l.map(function (e) { var s = e[0].split(':'); return { k: 'e', n: x.n + ' · ' + (many ? 'م' + AR(s[0]) + ' ' : '') + 'ح' + AR(s[1]), i: e[1] || x.i || '', u: e[2], sr: x.n }; });
    var c = DOC.cont.filter(function (y) { return y.sr === x.n; })[0], n = c ? Math.max(0, eps.map(function (e) { return e.u; }).indexOf(c.u)) : 0; sheet(x.n, AR(eps.length) + ' حلقة', eps.map(function (e) { return { t: e.n.slice(x.n.length + 3), s: c && c.u === e.u ? 'وقفت هنا' : '' }; }), function (j) { if (c && c.u === eps[j].u) eps[j].p = c.p; P.play(eps, j); }, n, x); }); }
  function stre(x) {
    if (!/series/i.test(x.t)) return strm({ t: x.t, id: x.id }, x); toast('…', 900);
    var as = [x.a].concat(DOC.sx.map(function (a) { return a.u; }).filter(function (u) { return u !== x.a; })), n = 0; (function next() { if (n >= as.length) return toast('ما لقيت حلقات «' + x.n + '»'); json(as[n++] + '/meta/' + x.t + '/' + encodeURIComponent(x.id) + '.json', function (d) { var m = d && d.meta, v = (m && m.videos || []).filter(function (e) { return e && e.id && e.season !== 0; }).sort(function (a, b) { return (a.season || 0) - (b.season || 0) || (a.episode || a.number || 0) - (b.episode || b.number || 0); }); if (!v.length) return next();
      var c = DOC.cont.filter(function (y) { return y.sr === x.n && y.sx; })[0], at = c ? v.map(function (e) { return e.id; }).indexOf(c.sx.id) : 0;
      sheet(x.n, m.description || AR(v.length) + ' حلقة', v.map(function (e) { return { t: (e.season ? 'م' + AR(e.season) + ' · ' : '') + 'ح' + AR(e.episode || e.number || '') + (e.title || e.name ? ' · ' + (e.title || e.name) : ''), s: c && c.sx.id === e.id ? 'وقفت هنا' : '' }; }), function (j) { var e = v[j]; strm({ t: x.t, id: e.id }, { k: 'x', n: x.n + ' · ح' + AR(e.episode || e.number || ''), i: x.i, sr: x.n, p: c && c.sx.id === e.id ? c.p : 0 }); }, Math.max(0, at), x); }); })();
  }
  /** the links the addons give for it: the ones a browser can play first; one alone (or a live channel) plays at once */
  function strm(sx, x) { toast('أجيب الروابط…', 4000); var l = [], left = 0, shown = 0, as = DOC.sx.slice(); var done = function (last) { if (shown) return; if (!last) return; shown = 1; q('#ts').style.display = 'none'; if (!l.length) return toast('ما فيه رابط يشتغل في المتصفح لـ «' + x.n + '»', 4000);
      var live = /tv|channel|sport|event/i.test(sx.t), go = function (j) { var ord = [l[j]].concat(l.filter(function (_, k) { return k !== j; })); P.play([{ k: live ? 'l' : 'e', n: x.n, i: x.i, u: ord[0].u, yt: ord[0].yt, alts: ord.slice(1, 7).filter(function (y) { return y.u; }).map(function (y) { return y.u; }), sx: sx, sr: x.sr, p: x.p, x: x.k === 'x' && x.a ? x : null }], 0); };
      if (l.length === 1 || live) return go(0); sheet(x.n, 'اختر الجودة أو المصدر', l.map(function (y) { return { t: y.n, s: y.d }; }), go, 0, x.a ? x : null); };
    as.forEach(function (a) { man(a.u, function (m) { if (!m || !(m.resources || []).some(function (r) { return r === 'stream' || r && r.name === 'stream'; })) return; if (a.u !== x.a && m.idPrefixes && !m.idPrefixes.some(function (p) { return sx.id.indexOf(p) === 0; })) return; left++; json(a.u + '/stream/' + sx.t + '/' + encodeURIComponent(sx.id) + '.json', function (d) { (d && d.streams || []).forEach(function (s) { if (/^https?:/.test(s.url || '')) l.push({ u: s.url, n: s.name || a.n, d: String(s.title || s.description || '').replace(/\n/g, ' · ').slice(0, 140) }); else if (s.ytId) l.push({ yt: s.ytId, n: s.name || 'يوتيوب', d: s.title || '' }); }); if (!--left) done(1); }); }); });
    setTimeout(function () { if (!left || l.length) done(1); }, 6000); setTimeout(function () { done(1); }, 15000); }

  // ---- a sheet: a title and a list (episodes, links); its lines are made as it is walked
  var SH = null;
  function sheet(t, s, l, cb, at, x) { SH = { l: l, cb: cb, i: at || 0, n: 0, x: x, z: ZONE }; ZONE = 'sheet'; var e = q('#sheet'); e.innerHTML = '<h1></h1><p></p><div id="sl"></div>'; e.firstChild.textContent = t; e.childNodes[1].textContent = s || ''; e.style.display = 'block'; if (x && x.k) l.unshift({ t: isFav(x) ? '★ في المفضلة' : '☆ أضف للمفضلة', f: 1 }), SH.i++; more(SH.i + 14); smark(); hist('sheet'); q('#sl').onscroll = function () { if (this.scrollTop + this.clientHeight > this.scrollHeight - 300) more(SH.n + 20); }; }
  function more(to) { var b = q('#sl'), f = D.createDocumentFragment(); for (; SH.n < Math.min(SH.l.length, to); SH.n++) { (function (i) { var o = SH.l[i], e = D.createElement('button'); e.className = 'li'; e.tabIndex = -1; e.innerHTML = esc(o.t) + (o.s ? '<small>' + esc(o.s) + '</small>' : ''); e.onclick = function () { SH.i = i; sgo(); }; f.appendChild(e); })(SH.n); } b.appendChild(f); }
  function smark() { var k = q('#sl').childNodes, i, e; for (i = 0; i < k.length; i++) { e = 'li' + (i === SH.i && (TV || HOLDKEY) ? ' on' : ''); if (k[i].className !== e) k[i].className = e; } e = k[SH.i]; if (e) q('#sl').scrollTop = Math.max(0, e.offsetTop - VH * .3); }
  function sgo() { var o = SH.l[SH.i]; if (o.f) { var on = fav(SH.x); o.t = on ? '★ في المفضلة' : '☆ أضف للمفضلة'; q('#sl').firstChild.textContent = o.t; return; } SH.cb(SH.i - (SH.l[0].f ? 1 : 0)); }
  function unsheet() { if (!SH) return; q('#sheet').style.display = 'none'; q('#sheet').innerHTML = ''; ZONE = SH.z; SH = null; }

  // ---- the player
  var P = { on: false }, V = q('#v');
  function lib(n, g, cb) { if (W[g]) return cb(W[g]); var s = D.createElement('script'); s.src = n; s.onload = function () { cb(W[g]); }; s.onerror = function () { cb(null); }; D.head.appendChild(s); }
  /** the ways to play a link, the lightest first */
  function ways(u) { var r = [], t = /\.m3u8(\?|$)|\/m3u8|output=m3u8|format=m3u8/i.test(u) ? 'h' : /\.(mp4|m4v|webm|mov|mp3|aac|m4a)(\?|$)/i.test(u) ? 'f' : /\.(ts|flv)(\?|$)/i.test(u) ? 't' : /\.(mkv|avi)(\?|$)/i.test(u) ? 'f' : '?', add = function (k, u) { if (!(SEC && /^http:/i.test(u))) r.push([k, u]); if (/^https?:\/\/(?!localhost)/.test(u) || !SEC) r.push([k, via(u)]); };
    if (t === '?') { add('h', u); add('t', u); } else add(t, u); if (t === 'h' && /\/live\/[^\/]+\/[^\/]+\/\d+\.m3u8/.test(u)) add('t', u.replace(/\.m3u8/, '.ts')); return r; }
  P.play = function (l, i) { if (!P.on) { P.on = true; P.z = ZONE; ZONE = 'play'; q('#pl').style.display = 'block'; hist('play'); } P.l = l; P.i = i; P.start(); };
  P.start = function () { var x = P.x = P.l[P.i]; P.live = x.k === 'l'; P.tok = (P.tok || 0) + 1; P.w = []; P.asked = 0; P.tries = 0; P.seek = x.p || 0; P.stop(); osd(); clearTimeout(P.zt); q('#ld').style.display = 'block'; if (x.yt) return ytube(x.yt); P.w = ways(x.u); (x.alts || []).forEach(function (u) { P.w = P.w.concat(ways(u)); }); P.zt = setTimeout(P.next, P.hot ? 260 : 0); P.hot = 1; };   // zapping: a link is opened once the arrow rests
  P.stop = function () { clearTimeout(P.st); if (P.h) { try { P.h.destroy(); } catch (e) {} P.h = null; } if (P.t) { try { P.t.destroy(); } catch (e) {} P.t = null; } var f = q('#pl iframe'); if (f) f.parentNode.removeChild(f); V.onerror = null; try { V.pause(); V.removeAttribute('src'); V.load(); } catch (e) {} };
  P.next = function () {
    var w = P.w.shift(), my = P.tok, ok = function () { return my === P.tok && P.on; };
    if (!w) { if (P.live && !P.asked) { P.asked = 1; return job('same', [P.x.n, P.x.u], function (l) { if (!ok()) return; (l || []).forEach(function (u) { P.w = P.w.concat(ways(u)); }); P.w.length ? P.next() : P.dead(); }); } return P.dead(); }
    P.stop(); P.cur = w; q('#ld').style.display = 'block'; var gone = 0, bad = function () { if (!ok() || gone) return; gone = 1; P.next(); }, run = function () { if (P.seek && !P.live) { var s = P.seek; P.seek = 0; V.addEventListener('loadedmetadata', function f() { V.removeEventListener('loadedmetadata', f); try { V.currentTime = s; } catch (e) {} }); } var p = V.play(); if (p && p['catch']) p['catch'](function (e) { if (e && e.name === 'NotAllowedError' && ok()) { q('#ld').style.display = 'none'; osd('اضغط للتشغيل', 1); } }); };
    P.st = setTimeout(function () { if (ok() && !(V.currentTime > 0 && V.readyState > 2)) bad(); }, 14000); P.bad = bad;
    if (w[0] === 'h') { var nat = V.canPlayType('application/vnd.apple.mpegurl'); if (nat && (/Tizen|Web0S|webOS|VIDAA/i.test(UA) || !(W.MediaSource || W.ManagedMediaSource) || /^((?!chrome|android).)*safari/i.test(UA))) { V.onerror = bad; V.src = w[1]; return run(); }
      return lib('hls.min.js', 'Hls', function (H) { if (!ok()) return; if (!H || !H.isSupported()) { V.onerror = bad; V.src = w[1]; return run(); }
        var h = P.h = new H({ enableWorker: true, lowLatencyMode: false, maxBufferLength: TV ? 24 : 40, maxMaxBufferLength: TV ? 40 : 90, maxBufferSize: (TV ? 24 : 60) * 1e6, backBufferLength: TV ? 4 : 20, capLevelToPlayerSize: true, liveSyncDurationCount: 4, liveMaxLatencyDurationCount: 14, manifestLoadingTimeOut: 10000, manifestLoadingMaxRetry: 1, fragLoadingMaxRetry: 5, abrBandWidthFactor: .8 }), rec = 0;
        h.on(H.Events.ERROR, function (e, d) { if (!d.fatal || P.h !== h) return; if (d.type === 'mediaError' && rec < 2) { rec++; return h.recoverMediaError(); } if (d.type === 'networkError' && V.currentTime > 5 && rec < 4) { rec++; setTimeout(function () { if (P.h === h) h.startLoad(); }, 1200 * rec); return; } bad(); });
        h.on(H.Events.FRAG_BUFFERED, function () { if (V.currentTime > 30) rec = 0; }); h.loadSource(w[1]); h.attachMedia(V); run(); }); }
    if (w[0] === 't') return lib('mpegts.min.js', 'mpegts', function (M) { if (!ok()) return; if (!M || !M.isSupported()) return bad(); var t = P.t = M.createPlayer({ type: /\.flv/i.test(w[1]) ? 'flv' : 'mpegts', isLive: P.live, url: w[1] }, { enableWorker: true, liveBufferLatencyChasing: false, autoCleanupSourceBuffer: true, autoCleanupMaxBackwardDuration: 20, autoCleanupMinBackwardDuration: 8, stashInitialSize: 384 * 1024 }); t.on(M.Events.ERROR, bad); t.attachMediaElement(V); t.load(); run(); });
    V.onerror = bad; V.src = w[1]; run();
  };
  P.dead = function () { P.stop(); q('#ld').style.display = 'none'; osd(P.live ? 'القناة ما اشتغلت من هالمتصفح. جرّب ▲▼ قناة ثانية' : 'الرابط ما اشتغل في المتصفح. جرّب مصدر ثاني', 1); };
  function ytube(id) { q('#ld').style.display = 'none'; var f = D.createElement('iframe'); f.allow = 'autoplay; fullscreen; encrypted-media'; f.src = 'https://www.youtube-nocookie.com/embed/' + encodeURIComponent(id) + '?autoplay=1&playsinline=1'; q('#pl').insertBefore(f, q('#ld')); }
  V.addEventListener('playing', function () { q('#ld').style.display = 'none'; clearTimeout(P.st); P.tries = 0; P.good = P.cur; });
  // a picture that stands still for 10 s: the same link again (at the live point), twice, then the next way or source
  var lt = 0, ls0 = 0; setInterval(function () { if (!P.on || V.paused || !P.cur || P.x && P.x.yt) { ls0 = 0; return; } if (V.currentTime !== lt) { lt = V.currentTime; ls0 = 0; if (OS) bar(); if (!P.live) saveAt(); return; } if (V.readyState > 2 && !V.ended) q('#ld').style.display = 'none'; else q('#ld').style.display = 'block'; if (++ls0 >= 10 && !V.ended) { ls0 = 0; if (!P.good) return; if (P.tries++ < 2) { if (!P.live) P.seek = V.currentTime; P.w.unshift(P.cur); } P.next(); } }, 1000);
  V.addEventListener('ended', function () { if (P.live) { P.w.unshift(P.cur); return setTimeout(P.next, 800); } saveAt(1); if (P.i + 1 < P.l.length) { P.i++; P.start(); } else back(); });
  var svT = 0; function saveAt(done) { var x = P.x; if (!x || P.live || !(V.duration > 60)) return; if (!done && Date.now() - svT < 60000) return; svT = Date.now(); put1(x, V.currentTime, V.duration, done); }
  function put1(x, p, d, done) { if (p < 20 && !done) return; if (p > d * .94) done = 1; var nx = done && P.l && P.l[P.i + 1], k = x.sr || x.n, o = { k: 'e', n: x.n, i: x.i || '', p: Math.round(p), d: Math.round(d), at: Date.now() }; if (x.u && !x.sx) o.u = x.u; if (x.sx) o.sx = x.sx; if (x.sr) o.sr = x.sr; if (nx) { o.n = nx.n; o.u = nx.u; o.p = 0; o.d = 0; } change(function (c) { c.cont = c.cont.filter(function (y) { return (y.sr || y.n) !== k; }); if (!done || nx) c.cont.unshift(o); c.cont = c.cont.slice(0, 30); }); }
  P.exit = function () { if (!P.on) return; svT = 0; saveAt(); P.tok++; P.on = false; P.hot = 0; P.stop(); P.good = null; clearTimeout(P.zt); q('#pl').style.display = 'none'; ZONE = P.z; if (D.fullscreenElement && D.exitFullscreen) D.exitFullscreen(); if (TAB === 'home') redraw(); };
  P.zap = function (d) { if (P.l.length < 2) return osd(); P.prev = P.i; P.i = (P.i + d + P.l.length) % P.l.length; P.good = null; P.start(); };
  P.wind = function (s) { if (P.live || !V.duration) return osd(); var t = Math.max(0, Math.min(V.duration - 3, (P.wt != null ? P.wt : V.currentTime) + s)); P.wt = t; osd(); bar(t); clearTimeout(P.wd); P.wd = setTimeout(function () { V.currentTime = P.wt; P.wt = null; }, 350); };   // (the arrows add up, then one jump)
  P.pp = function () { if (V.paused) { V.play(); osd(); } else { V.pause(); osd('متوقف', 1); } };
  var OS = 0, osT; function mm(t) { t = Math.floor(t || 0); var h = Math.floor(t / 3600), m = Math.floor(t / 60) % 60, s = t % 60; return (h ? h + ':' + (m < 10 ? '0' : '') : '') + m + ':' + (s < 10 ? '0' : '') + s; }
  function osd(t, stay) { var e = q('#osd'), x = P.x || {}; q('b', e).textContent = (isFav(x.x || x) ? '★ ' : '') + x.n; P.msg = t || ''; OS = 1; bar(); e.className = 'up'; clearTimeout(osT); if (!stay) osT = setTimeout(function () { OS = 0; e.className = ''; }, 4500); }
  function bar(t) { var s = q('#osd small'), vod = !P.live && V.duration > 0 && isFinite(V.duration); q('#sk').style.display = vod ? 'block' : 'none'; if (vod) { if (t == null) t = P.wt != null ? P.wt : V.currentTime; q('#sk i').style.width = 100 * t / V.duration + '%'; } s.textContent = P.msg || (vod ? mm(t) + ' / ' + mm(V.duration) + (TV ? '   ·   ◀▶ تقديم  ·  OK إيقاف' : '') : P.live ? (P.l.length > 1 ? AR(P.i + 1) + ' من ' + AR(P.l.length) + (TV ? '   ·   ▲▼ القنوات  ·  ◀ مفضلة  ·  ▶ القناة السابقة' : '') : '') + (V.videoHeight ? '   ·   ' + V.videoHeight + 'p' : '') : ''); }
  q('#pl').onclick = function (e) { var a = e.target.getAttribute && e.target.getAttribute('data-p'); if (a) return a === 'x' ? back() : a === 'pp' ? P.pp() : a === 'fav' ? (fav(P.x.x || P.x), osd()) : a === 'fs' ? full() : P.live ? P.zap(a === 'next' ? 1 : -1) : P.wind(a === 'next' ? 30 : -10); var k = q('#sk'), t = e.target; if (t === k || t.parentNode === k) { var r = k.getBoundingClientRect(); V.currentTime = V.duration * (e.clientX - r.left) / r.width; return osd(); } if (V.paused && P.cur) return P.pp(); if (OS) { clearTimeout(osT); OS = 0; q('#osd').className = ''; } else osd(); };
  function full() { var p = q('#pl'); if (D.fullscreenElement) D.exitFullscreen(); else if (p.requestFullscreen) p.requestFullscreen(); else if (p.webkitRequestFullscreen) p.webkitRequestFullscreen(); else if (V.webkitEnterFullscreen) V.webkitEnterFullscreen(); }

  // ---- back: the browser's own (a remote's Back is that on Android TV), so a player or a sheet closes instead of leaving the page
  var HS = 0; function hist(k) { HS++; try { history.pushState({ k: k }, ''); } catch (e) {} }
  W.onpopstate = function () { if (HS > 0) HS--; close1(); };
  function close1() { if (P.on) P.exit(); else if (SH) unsheet(); else if (ZONE !== 'tabs') { mark(Y, X[Y] || 0, false); ZONE = 'tabs'; if (TAB === 'add') fmark(); setTop(0); show(); tabs(); } }
  function back() { if (P.on || SH) { if (HS > 0) history.back(); else close1(); } else close1(); }

  // ---- the keys
  var CODES = { 461: 27, 10009: 27, 166: 27, 8: 27, 415: 'pl', 19: 'pa', 10252: 'pp', 179: 'pp', 413: 27, 417: 'ff', 412: 'rw', 427: 'up', 428: 'dn', 33: 'up', 34: 'dn' };
  D.addEventListener('keydown', function (e) {
    var k = e.keyCode, c = CODES[k] || k, inp = D.activeElement && D.activeElement.tagName === 'INPUT'; if (e.ctrlKey || e.metaKey || e.altKey) return;
    if (q('#go').style.display === 'block') return goKey(e, c, inp);
    if (inp && (k === 8 || k === 37 || k === 39 || k === 32)) return; if (c === 27 && inp) { D.activeElement.blur(); e.preventDefault(); return; }
    HOLD = Date.now() - KEYT < 180 ? HOLD + 1 : 0; KEYT = Date.now(); if (HOLD > 0 && HOLD < 2 && !e.repeat) HOLD = 0; HOLDKEY = true; if (typeof c === 'string' || [27, 13, 37, 38, 39, 40].indexOf(c) >= 0) e.preventDefault(); else if (k === 32 && P.on) { e.preventDefault(); return P.pp(); } else return;
    if (c === 27) return back();
    if (P.on) { if (c === 13) return V.paused && P.cur ? P.pp() : P.live ? osd() : P.pp(); if (c === 'pp') return P.pp(); if (c === 'pl') return V.play(); if (c === 'pa') return V.pause(); if (c === 'up' || c === 38) return P.live ? P.zap(1) : osd(); if (c === 'dn' || c === 40) return P.live ? P.zap(-1) : osd(); var st = 10 * (HOLD > 12 ? 6 : HOLD > 4 ? 3 : 1); if (c === 'ff') return P.wind(30); if (c === 'rw') return P.wind(-30); if (c === 39) return P.live ? (P.prev != null && P.l[P.prev] ? P.zap(P.prev - P.i) : osd()) : P.wind(st); if (c === 37) return P.live ? (HOLD ? 0 : (fav(P.x.x || P.x), osd())) : P.wind(-st); return; }
    if (SH) { if (c === 38 || c === 40) { var n = SH.i + (c === 40 ? 1 : -1); if (n < 0 || n >= SH.l.length) return; SH.i = n; if (n > SH.n - 6) more(SH.n + 14); return smark(); } if (c === 13 && !HOLD) return sgo(); return; }
    if (ZONE === 'tabs') { if (c === 37 || c === 39) { TI = Math.max(0, Math.min(TB.length - 1, TI + (c === 37 ? 1 : -1))); tabs(); clearTimeout(tabs.t); tabs.t = setTimeout(function () { if (ZONE === 'tabs' && TB[TI].getAttribute('data-t') !== TAB) open(TB[TI].getAttribute('data-t')); }, 220); return; }
      if (c === 40 || c === 13) { var t = TB[TI].getAttribute('data-t'); if (t !== TAB) open(t); if (TAB === 'add') { ZONE = 'form'; FI = 0; tabs(); return fmark(); } if (TAB === 'find') { ZONE = 'find'; tabs(); return q('#findq').focus(); } if (R.length) goRow(Y); } return; }
    if (ZONE === 'form') { var l = fo(); if (c === 38 || c === 40 || c === 37 || c === 39) { if (inp) D.activeElement.blur(); FI += c === 40 || c === 37 ? 1 : -1; if (FI < 0) { FI = 0; ZONE = 'tabs'; tabs(); return fmark(); } FI = Math.min(FI, l.length - 1); return fmark(); } if (c === 13) { if (l[FI].tagName === 'INPUT') return l[FI].focus(); return act(l[FI].getAttribute('data-a')); } return; }
    if (ZONE === 'find') { if (c === 38) { q('#findq').blur(); ZONE = 'tabs'; return tabs(); } if (c === 40 && R.length) { q('#findq').blur(); goRow(0); } return; }
    if (c === 38) { if (Y > 0) return goRow(Y - 1); mark(Y, X[Y] || 0, false); if (TAB === 'find') { ZONE = 'find'; return q('#findq').focus(); } ZONE = 'tabs'; setTop(0); show(); return tabs(); }
    if (c === 40) { if (Y < R.length - 1) goRow(Y + 1); return; } if (c === 'dn') return goRow(Math.min(R.length - 1, Y + 5)); if (c === 'up') return goRow(Math.max(0, Y - 5));
    if (c === 37) return goCol(1); if (c === 39) return goCol(-1); if (c === 13 && !e.repeat) pick(Y, X[Y] || 0);
  }, true);
  q('#page').addEventListener('click', function (e) { var c = e.target; while (c && c !== this && !c.sp) c = c.parentNode; if (!c || !c.sp || c.__r == null) return; mark(Y, X[Y] || 0, false); ZONE = 'rows'; pick(c.__r.i, c.__i); });
  q('#page').addEventListener('contextmenu', function (e) { var c = e.target; while (c && c !== this && !c.sp) c = c.parentNode; if (c && c.sp && c.__x) { e.preventDefault(); fav(c.__x); } });
  W.addEventListener('resize', function () { if (W.innerWidth === VW && PH) { VH = W.innerHeight; return; } size(); clear(); lay(); setTop(TOP, 1); show(); });

  // ---- the first time: the space's code, a new space, or (on a TV) a square for the phone's camera
  function go() {
    var g = q('#go'); g.innerHTML = '<div id="qr"></div><h1>DriveCast ويب</h1><p>قوائمك وإضافات Stremio في مكان واحد، تضيفها مرة من أي متصفح وتظهر في كل شاشاتك.</p>' + (TV ? '<p>وجّه كاميرا جوالك على المربّع، وتدخل هالشاشة لحالها. رقمها: <b>' + ME.slice(-4).toUpperCase() + '</b></p>' : '') + '<div><button class="b hi" data-g="new">ابدأ مساحة جديدة</button></div><p style="margin-top:1.6rem">عندك مساحة؟ اكتب رمزها (١٠ أرقام، تلقاه في صفحة «الإضافات»):</p><input class="in" id="gc" dir="ltr" inputmode="numeric" maxlength="14" placeholder="000 000 0000"><div><button class="b" data-g="in">ادخل</button></div><p id="gs"></p>'; g.style.display = 'block';
    if (TV) lib('qr.js', 'qrcode', function (Q) { if (!Q) return; var c = Q(0, 'M'); c.addData(location.href.split('#')[0].split('?')[0] + '#join=' + ME); c.make(); q('#qr').innerHTML = c.createSvgTag({ cellSize: 6, margin: 2, scalable: true }); }); else q('#qr').style.display = 'none';
    g.onclick = function (e) { var a = e.target.getAttribute('data-g'); if (a === 'new') fresh(); if (a === 'in') tryIn(q('#gc').value); }; GI = 0; gmark();
  }
  var GI = 0; function gmark() { [].forEach.call(D.querySelectorAll('#go .b,#go .in'), function (e, i) { e.className = e.className.replace(/ on\b/, '') + (i === GI && (TV || HOLDKEY) ? ' on' : ''); }); }
  function goKey(e, c, inp) { var l = D.querySelectorAll('#go .b,#go .in'); HOLDKEY = true; if (c === 38 || c === 40) { e.preventDefault(); if (inp) D.activeElement.blur(); GI = Math.max(0, Math.min(l.length - 1, GI + (c === 40 ? 1 : -1))); gmark(); } else if (c === 13) { e.preventDefault(); if (l[GI].tagName === 'INPUT') { if (inp) { D.activeElement.blur(); tryIn(l[GI].value); } else l[GI].focus(); } else l[GI].click(); } }
  function rnd() { var a = [], i, s = ''; try { a = new Uint32Array(10); (W.crypto || W.msCrypto).getRandomValues(a); } catch (e) { for (i = 0; i < 10; i++) a[i] = Math.floor(Math.random() * 1e9); } for (i = 0; i < 10; i++) s += a[i] % 10; return s; }
  function fresh(cb) { var c = rnd(); S = space(c); var d = blank(); op({ op: 'dctv-put', data: JSON.stringify(d) }, function (r) { if (!r) { S = null; q('#gs').textContent = 'السحابة ما ردت. تأكد من الإنترنت وجرّب مرة ثانية'; return; } at = r.at; enter(c); open('add'); cb && cb(); }); }
  function tryIn(v) { v = String(v).replace(/[٠-٩]/g, function (d) { return '٠١٢٣٤٥٦٧٨٩'.indexOf(d); }).replace(/\D/g, ''); var s = q('#gs'); if (v.length !== 10) return s.textContent = 'الرمز ١٠ أرقام'; s.textContent = 'أدخل…'; S = space(v); at = 0; pull(function (ok, er, has) { if (!ok || !has) { S = null; s.textContent = ok ? 'ما فيه مساحة بهالرمز. راجع الأرقام' : 'السحابة ما ردت، جرّب مرة ثانية'; return; } enter(v); }); }
  function enter(code) { S = space(code); ls.s('code', code); q('#go').style.display = 'none'; open('home'); pull(function (ok) { if (!ok) toast('أعرض آخر نسخة محفوظة، السحابة ما ردت'); }); if (enter.cb) { enter.cb(); enter.cb = null; } }
  /** this phone was pointed at a TV's square: the code goes to that screen, once its owner says so */
  function join(id) { sheet('توصيل شاشة', 'الشاشة رقم ' + id.slice(-4).toUpperCase() + ' تطلب الدخول لمساحتك. تأكد إن نفس الرقم ظاهر في التلفزيون.', [{ t: 'نعم، وصّلها' }, { t: 'لا' }], function (i) { back(); if (i) return; http('POST', HUB + '/hub/op', JSON.stringify({ op: 'send', to: id, msg: { type: 'dcw-join', code: S.code } }), function (e, t) { var r = J(t); toast(r && r.ok ? '✓ دخلت الشاشة' : 'الشاشة ما ردت. خلّ الصفحة مفتوحة فيها وجرّب', 4000); }); }, 0); }

  function clock() { var d = new Date(), h = d.getHours() % 12 || 12, m = d.getMinutes(); q('#clk').textContent = h + ':' + (m < 10 ? '0' : '') + m; } clock(); setInterval(clock, 20000);
  size(); var hc = /#c=(\d{10})/.exec(location.hash), hj = /#join=(dcw-[a-z0-9]+)/.exec(location.hash); if (hc || hj) try { history.replaceState(null, '', location.pathname + location.search); } catch (e) {}
  var code = hc ? hc[1] : ls.g('code'); if (hj) enter.cb = function () { setTimeout(function () { join(hj[1]); }, 300); };
  if (code) { S = space(code); if (!hc) { var kd = J(ls.g('doc')); if (kd) { DOC = kd; lists(); } } enter(code); } else go();
  sock(); W.DCW = { P: P, st: function () { return { tab: TAB, y: Y, x: X[Y] || 0, rows: R.length, zone: ZONE, nodes: D.getElementsByTagName('*').length, doc: DOC, ix: IX }; }, ways: ways, sha: sha };
})();
