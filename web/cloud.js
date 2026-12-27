// ☁️ DriveCast TV's web version in the cloud (/w/): the TV's own pages (the same file as the site's front page), with no TV at all.
// One public space (asked 26 Dec): an M3U list, a Stremio addon or a favourite added in any browser shows in all of them. Each browser
// keeps its own look (edition, colours, places). Nothing here reaches the owner's TVs: his favourites are only read, and every write to
// DriveCast's server other than this space's is stopped. The light version for old TV browsers (/w/lite/, web/app) shares the space.
(function () {
  const HUB = 'https://studio.c-p.workers.dev', ID = 'dctv-wpublic1', KEY = 'ef3c8ac8819b1dc4e8df57b9db4da4d365bed4637f70c4196dd598383b05650f';   // public on purpose: sha256("<id>:public")
  const FAVBIN = /\/bin\/69a87b8bd0ea881f40eeec0c/, J = t => { try { return JSON.parse(t); } catch (e) { return null; } };
  // this version's own memory: the same site holds the TV's page, and neither must change the other
  const LS0 = window.localStorage, PX = 'w2:';
  try {
    const f = { getItem: k => LS0.getItem(PX + k), setItem: (k, v) => LS0.setItem(PX + k, v), removeItem: k => LS0.removeItem(PX + k), clear: () => keys().forEach(k => LS0.removeItem(PX + k)), key: i => keys()[i] ?? null };
    const keys = () => Object.keys(LS0).filter(k => k.startsWith(PX)).map(k => k.slice(PX.length));
    const p = new Proxy({}, {
      get: (_, k) => typeof k !== 'string' ? undefined : f[k] || (k === 'length' ? keys().length : f.getItem(k) ?? undefined),
      set: (_, k, v) => { f.setItem(k, String(v)); return true; }, deleteProperty: (_, k) => { f.removeItem(k); return true; },
      has: (_, k) => k in f || f.getItem(k) != null, ownKeys: () => keys(),
      getOwnPropertyDescriptor: (_, k) => { const v = typeof k === 'string' ? f.getItem(k) : null; return v == null ? undefined : { value: v, writable: true, enumerable: true, configurable: true }; } });
    Object.defineProperty(window, 'localStorage', { value: p, configurable: true });
  } catch (e) {}
  const ls = { get: k => { try { return localStorage.getItem(k); } catch (e) { return null; } }, set: (k, v) => { try { localStorage.setItem(k, v); } catch (e) {} } };
  // independent: no alert, bell or list of the owner's is ever written from here
  const fetch0 = window.fetch.bind(window);
  window.fetch = (u, o) => { const m = String((o && o.method) || 'GET').toUpperCase(), a = String(u && u.url || u); return m !== 'GET' && m !== 'HEAD' && a.startsWith(HUB) && !/\/hub\/(op|m3u)\b/.test(a) ? Promise.resolve(new Response('{"ok":true}', { status: 200 })) : fetch0(u, o); };

  const no = () => Promise.reject(new Error('offline')), L = window.DCTV = { cloud: 1, me: 'w', pin: '', tv: null, tvName: '', open: true, okd: false, ls, on: () => {}, paired: () => false, gate: async () => false, ready: async () => false, hubReady: async () => false, send: no, call: no, http: no, store: no, tvId: () => ID, key: async () => KEY, setPin: () => {} };

  // ---- the kept texts (IndexedDB, shared with the light version) and the lists' work (w.js: a Worker for the heavy part)
  let dbp = null; const db = () => dbp || (dbp = new Promise(r => { try { const q = indexedDB.open('dcw', 1); q.onupgradeneeded = () => q.result.createObjectStore('t'); q.onsuccess = () => r(q.result); q.onerror = () => r(null); } catch (e) { r(null); } }));
  const kget = async k => { const d = await db(); return d ? new Promise(r => { try { const q = d.transaction('t').objectStore('t').get(k); q.onsuccess = () => r(q.result || null); q.onerror = () => r(null); } catch (e) { r(null); } }) : null; };
  const kput = async (k, v) => { const d = await db(); if (d) try { const s = d.transaction('t', 'readwrite').objectStore('t'); v == null ? s.delete(k) : s.put(v, k); } catch (e) {} };
  const compact = t => new Promise((ok, bad) => { let w; const here = () => { try { ok(DCW_F.compact(t, 4900000)); } catch (e) { bad(e); } };
    try { w = new Worker('w.js?v=' + (window.DCV || 1)); } catch (e) { return here(); }
    w.onmessage = e => { w.terminate(); e.data.x ? bad(new Error(e.data.x)) : ok(e.data.r); }; w.onerror = () => { w.terminate(); here(); }; w.postMessage({ i: 1, f: 'compact', a: [t, 4900000] }); });

  // ---- a page from the Internet: straight, else through DriveCast's server
  const get = async (u, ms) => { const c = new AbortController(), t = setTimeout(() => c.abort(), ms || 12000); try { const r = await fetch0(u, { signal: c.signal }); if (!r.ok) throw new Error('HTTP ' + r.status); return await r.text(); } catch (e) { throw e && e.name === 'AbortError' ? new Error('timeout') : e; } finally { clearTimeout(t); } };
  const bare = t => typeof t === 'string' && t.includes('/tv?u=http') ? t.replace(/https:\/\/studio\.c-p\.workers\.dev\/tv\?u=(https?%3A[^\s"&]+)/gi, (m, x) => { try { return decodeURIComponent(x); } catch (e) { return m; } }) : t;   // (a list read through the relay: its links as they were)
  const wall = u => location.protocol === 'https:' && /^http:/i.test(u);
  async function net(u, ms) {
    if (u.startsWith(HUB)) return get(u, ms);
    let err = null; if (!wall(u)) try { return await get(u, ms); } catch (e) { err = e; }
    if (/\.json(\?|$)|\/manifest\.json/i.test(u)) try { const t = await get(HUB + '/x?u=' + encodeURIComponent(u), ms); if (/^\s*[[{]/.test(t) && !/^\{"ok":true,"endpoints"/.test(t)) return t; } catch (e) { err = e; }
    try { return bare(await get(HUB + '/tv?u=' + encodeURIComponent(u), Math.max(ms || 0, 60000))); } catch (e) { throw /^HTTP/.test(e.message) || !err ? e : err; }
  }

  // ---- the space: { lists: [{ id, sid, u, n, c, at }], sx: [{ u, n }], fav, cont, gone }
  const blank = () => ({ v: 1, lists: [], sx: [], fav: [], cont: [], gone: [] }), full = d => { const b = blank(); for (const k in b) if (!d[k]) d[k] = b[k]; return d; };
  const C = L.C = { doc: full(J(ls.get('doc') || 'null') || {}), at: 0, on: () => {}, say: () => {}, id: ID, key: KEY };
  const op = async o => { const r = J(await (await fetch0(HUB + '/hub/op', { method: 'POST', body: JSON.stringify({ ...o, tv: ID, key: KEY }) })).text()); if (!r || !r.ok) throw new Error((r && r.error) || 'cloud'); return r; };
  const listUrl = l => /^https?:/i.test(l.u) ? l.u : `${HUB}/hub/m3u?tv=${ID}&key=${KEY}&id=${l.sid}`;
  const sxUrl = a => a.u + '/manifest.json', baseOf = u => String(u).replace(/\/manifest\.json.*$/i, '');
  C.m3u = () => [...new Set([...C.doc.lists.map(listUrl), ...Object.keys(LOCAL)])].join('\n'); C.sx = () => C.doc.sx.map(sxUrl).join(' '); C.listUrl = listUrl;
  function take(d) {
    const was = C.doc; C.doc = full(d); ls.set('doc', JSON.stringify(C.doc));
    const a = was.lists.map(l => l.id + l.at).join(), b = C.doc.lists.map(l => l.id + l.at).join(), x = was.sx.map(s => s.u).join(), y = C.doc.sx.map(s => s.u).join(), f = JSON.stringify([was.fav, was.hide]) !== JSON.stringify([C.doc.fav, C.doc.hide]);
    for (const l of C.doc.lists) { const o = was.lists.find(q => q.id === l.id); if (o && o.at !== l.at) for (const k of ['m3ud7:', 'm3ui:']) try { localStorage.removeItem(k + listUrl(l)); } catch (e) {} }
    for (const l of was.lists) if (!C.doc.lists.some(q => q.id === l.id)) kput('l:' + l.id, null);
    const off = was.sx.filter(s => !C.doc.sx.some(q => q.u === s.u)).map(s => s.u); if (off.length) dropSx(off);
    if (a !== b || x !== y || f) C.on({ lists: a !== b, sx: x !== y, off, fav: f });
  }
  // an addon taken out elsewhere: out of this browser's own memory too, or it would be added again from there
  function dropSx(off) { const has = u => off.includes(baseOf(u)); try { localStorage.setItem('m3uvRecent', JSON.stringify((J(localStorage.getItem('m3uvRecent')) || []).filter(u => !has(u)))); localStorage.setItem('gsxr', JSON.stringify((J(localStorage.getItem('gsxr')) || []).map(r => ({ ...r, l: (r.l || []).filter(c => !(c.sx && off.includes(c.sx.base))) })).filter(r => r.l.length))); } catch (e) {} }
  C.pull = async () => { if (busy) return; const r = await op({ op: 'dctv-get' }); if (busy) return; if (r.at !== C.at) { C.at = r.at; take(r.data ? J(r.data) || {} : {}); } };
  // a change: here at once, then on the cloud's newest copy (another browser may have added meanwhile)
  let busy = 0, chain = Promise.resolve();
  C.change = fn => { busy++; const d0 = J(JSON.stringify(C.doc)); fn(d0); take(d0);
    return chain = chain.catch(() => {}).then(async () => { for (let k = 0; ; k++) try { const r = await op({ op: 'dctv-get' }), d = full(r.data ? J(r.data) || {} : {}); fn(d); const p = await op({ op: 'dctv-put', data: JSON.stringify(d) }); C.at = p.at; if (busy === 1) take(d); return true; } catch (e) { if (k > 3) return false; await new Promise(z => setTimeout(z, 1500 * (k + 1))); } }).finally(() => { busy--; }); };
  setInterval(() => { if (!document.hidden && !document.documentElement.classList.contains('wplay')) C.pull().catch(() => {}); }, 20e3);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) C.pull().catch(() => {}); });

  // ---- the lists: the cloud's small copy, opened here; a link not in the space (yet) is read from its own server
  const OPEN = {}, LOCAL = {}, PEND = {};   // id → the «at» it was opened at; link → its own id here; link → its adding
  const byUrl = u => C.doc.lists.find(l => listUrl(l) === u);
  async function openList(u) {   // → the id DCW_F knows it by
    if (PEND[u]) try { await PEND[u]; } catch (e) {}
    const l = byUrl(u);
    if (l) { if (OPEN[l.id] === l.at) return l.id; let o = await kget('l:' + l.id);
      if (!o || o.at !== l.at) try { const t = await get(`${HUB}/hub/m3u?tv=${ID}&key=${KEY}&id=${l.sid}`, 90000); if (!/^#EXTM3U/.test(t)) throw new Error('empty'); o = { at: l.at, t }; kput('l:' + l.id, o); } catch (e) { if (!o) throw e; }
      DCW_F.index(l.id, o.t); OPEN[l.id] = o.at; return l.id; }
    const id = 'x' + u; if (OPEN[id] && Date.now() - OPEN[id] < 864e5) return id;
    const r = await compact(await net(u, 60000)); if (r.hls || !r.total) throw new Error('empty'); DCW_F.index(id, r.t); OPEN[id] = Date.now(); return id;
  }
  const cl = s => String(s || '').replace(/["\n]/g, "'"), text1 = (g, x) => { let n = x[0]; if (g.k === 's' && /^\d+:\d+$/.test(n)) { const [s, e] = n.split(':'); n = `${g.n} S${s.padStart(2, '0')} E${e.padStart(2, '0')}`; } return `#EXTINF:-1 tvg-logo="${cl(x[1])}" group-title="${cl(g.n)}",${n}\n${x[2]}\n`; };
  const groupsOf = id => DCW_F.groups(id), SPORT = '\u0001sport', SPORTN = /sport|رياضي|رياضة|رياضه/i;
  const whole = (id, live, cap) => { let o = '#EXTM3U\n'; groupsOf(id).forEach((g, i) => { if (live && g.k !== 'l') return; const l = DCW_F.group(id, i); for (let k = 0; k < l.length && !(cap && k >= cap); k++) o += text1(g, l[k]); }); return o; };
  C.lists = {
    m3uBuild: (u, f, cb) => { openList(u).then(id => { let o = '', sp = 0; groupsOf(id).forEach((g, i) => { if (g.k !== 'l') return; const l = DCW_F.group(id, i), w = l.find(x => x[1]); for (const x of l) if (SPORTN.test(x[0])) sp++; o += `${g.c}\t${w ? w[1] : ''}\t${g.n}\n`; }); if (o) o += `${sp}\t\t${SPORT}\n`; window[cb] && window[cb](o, o ? '' : 'empty'); })
      .catch(e => window[cb] && window[cb]('', /^HTTP|timeout|empty/.test(e.message) ? e.message : 'host')); },
    m3uGroup: (u, name) => { const l = byUrl(u), id = l ? l.id : 'x' + u; if (!OPEN[id]) return ''; const G = groupsOf(id); if (!name) return whole(id, true, G.reduce((n, g) => n + (g.k === 'l' ? g.c : 0), 0) > 40000 ? 60 : 0);
      let o = '#EXTM3U\n'; G.forEach((g, i) => { if (g.k !== 'l' || (name !== SPORT && g.n !== name)) return; for (const x of DCW_F.group(id, i)) if (name !== SPORT || SPORTN.test(x[0])) o += text1(g, x); }); return o; },
    m3uFind: (u, re, max, cb) => { openList(u).then(id => { const r = new RegExp(re, 'i'); let o = '#EXTM3U\n', n = 0; groupsOf(id).forEach((g, i) => { if (g.k !== 'l' || n >= max) return; for (const x of DCW_F.group(id, i)) if (n < max && r.test(x[0])) { n++; o += text1(g, x); } }); return o; }).catch(() => '').then(t => window[cb] && window[cb](t)); },
  };

  // ---- adding and taking out
  const MSG = { empty: 'الرابط ما فيه قنوات', full: 'النسخة العامة فيها ٨ قوائم، احذف وحدة أول', timeout: 'سيرفر القائمة ما رد', big: 'القائمة كبيرة جداً' };
  C.why = e => MSG[e && e.message] || (/^HTTP (\d+)/.test((e && e.message) || '') ? 'سيرفر القائمة رفض (' + RegExp.$1 + ')' : 'ما قدرت أوصل للرابط. جرّب ترفع القائمة كملف');
  const nameOf = u => ((/^https?:\/\/([^/:]+)/.exec(u) || [])[1] || 'قائمتي').replace(/^www\./, '');
  async function putText(u, t, name, old) {
    const r = await compact(t); if (r.hls) { await C.change(d => { d.fav = [{ k: 'l', n: name || nameOf(u), u, i: '' }, ...d.fav.filter(y => y.u !== u)]; }); return { one: 1 }; }
    if (!r.total) throw new Error('empty'); if (!old && C.doc.lists.length >= 8) throw new Error('full');
    const id = old ? old.id : 'l' + Date.now().toString(36) + Math.random().toString(36).slice(2, 5), up = async () => J(await (await fetch0(`${HUB}/hub/m3u?tv=${ID}&key=${KEY}&name=${id}`, { method: 'POST', body: r.t })).text());
    let b = await up(); if (b && b.error === 'key') { await op({ op: 'dctv-put', data: JSON.stringify(C.doc) }); b = await up(); }   // the very first addition: the space is made first
    if (!b || !b.ok) throw new Error((b && b.error) || 'cloud');
    const l = { id, sid: b.id, u, n: name || nameOf(u), c: r.c, at: Date.now() }; await kput('l:' + id, { at: l.at, t: r.t }); DCW_F.index(id, r.t); OPEN[id] = l.at;
    const sent = await C.change(d => { d.gone = d.gone.filter(x => x !== u); const i = d.lists.findIndex(x => x.id === id || (/^http/.test(u) && x.u === u)); if (i >= 0) d.lists[i] = { ...d.lists[i], ...l }; else d.lists.push(l); }); return { l, sent };
  }
  C.addList = (u, name) => PEND[u] || (byUrl(u) ? Promise.resolve({ l: byUrl(u), sent: true }) : (LOCAL[u] = 1, PEND[u] = net(u, 60000).then(t => putText(u, t, name)).then(r => { delete LOCAL[u]; return r; }, e => { delete LOCAL[u]; C.on({ lists: true, fail: u }); throw e; }).finally(() => { delete PEND[u]; })));
  C.addFile = (name, t) => putText('ملف: ' + name, t, name.replace(/\.(m3u8?|txt)$/i, ''));
  C.addSx = async u => { const b = baseOf(u), m = J(await net(b + '/manifest.json', 15000)); if (!m || !m.id || !m.name) throw new Error('sx'); const x = { u: b, n: m.name, logo: m.logo || '', d: String(m.description || '').slice(0, 120) }; const sent = await C.change(d => { d.gone = d.gone.filter(y => y !== b); d.sx = [...d.sx.filter(y => y.u !== b), x]; }); return { x, m, sent }; };
  C.add = async u => { u = String(u || '').trim().replace(/^stremio:\/\//i, 'https://'); if (!/^https?:\/\/\S+\.\S+/i.test(u)) throw new Error('link'); if (/\/configure\/?$/i.test(u)) u = u.replace(/\/configure\/?$/i, '/manifest.json'); return /\/manifest\.json(\?|$)/i.test(u) ? C.addSx(u) : C.addList(u); };
  C.delList = l => { fetch0(`${HUB}/hub/m3u?tv=${ID}&key=${KEY}&del=${l.sid}`, { method: 'POST' }).catch(() => {}); return C.change(d => { d.lists = d.lists.filter(x => x.id !== l.id); }); };
  C.delSx = a => C.change(d => { d.sx = d.sx.filter(x => x.u !== a.u); d.gone = [a.u, ...d.gone.filter(x => x !== a.u)].slice(0, 60); });
  C.redo = async l => putText(l.u, await net(l.u, 60000), l.n, l);
  // the page's own settings changed «قوائمي» or its addons: the difference goes to the space
  C.prefs = (k, was, v) => {
    const a = String(was || '').split(/\s+/).filter(Boolean), b = String(v || '').split(/\s+/).filter(Boolean);
    if (k === 'm3u') { for (const u of a) if (!b.includes(u)) { const l = byUrl(u); if (l) C.delList(l); delete LOCAL[u]; } for (const u of b) if (!a.includes(u) && !byUrl(u)) C.addList(u).then(r => C.say(r.one ? '✓ قناة وحدة، حطيتها في المفضلة' : '☁️ انضافت، وتظهر لكل من يفتح الموقع'), e => C.say(C.why(e))); }
    else for (const u of b) { const x = baseOf(u); if (!C.doc.sx.some(s => s.u === x) && !C.doc.gone.includes(x) && !PEND[x]) { PEND[x] = 1; C.addSx(u).then(r => C.say('☁️ «' + r.x.n + '» انضافت، وتظهر لكل من يفتح الموقع'), () => {}).finally(() => { delete PEND[x]; }); } }
  };
  // a list older than a day is read again by a browser that nobody is touching (a computer or a phone: a weak TV is left alone)
  let touched = Date.now(); for (const k of ['keydown', 'pointerdown']) addEventListener(k, () => { touched = Date.now(); }, true);
  const TVB = /TV|Tizen|Web0S|webOS|VIDAA|BRAVIA|AFT[A-Z]/i.test(navigator.userAgent), tried = {};
  setInterval(() => { if (TVB || document.hidden || Date.now() - touched < 60e3 || document.documentElement.classList.contains('wplay')) return; const l = C.doc.lists.find(l => /^http/i.test(l.u) && Date.now() - l.at > 864e5 && Date.now() - (tried[l.id] || 0) > 36e5); if (l) { tried[l.id] = Date.now(); C.redo(l).catch(() => {}); } }, 60e3);

  // ---- the favourites: the owner's DriveCast ones are read, this space's own are added to them (his list is never written)
  let BASE = [], SHOWN = [];
  const fk = c => String(c && c.name || '').trim().toLowerCase();
  async function favText(u) { try { const j = J(await get(u, 12000)); BASE = (j && (j.iptv || j.channels || (Array.isArray(j) && j))) || BASE; } catch (e) {} const hide = new Set(C.doc.hide || []), mine = C.doc.fav.filter(f => f.k === 'l' && f.u).map(f => ({ name: f.n, stream_icon: f.i || '', url: f.u, type: 'iptv', group: f.g || '' })), seen = new Set(mine.map(fk)); SHOWN = [...BASE.filter(c => c && c.name && !hide.has(fk(c)) && !seen.has(fk(c))), ...mine]; return JSON.stringify({ iptv: SHOWN }); }
  C.saveFavs = body => { const l = (J(body) || {}).iptv || [], now = new Set(l.map(fk)), had = new Set(SHOWN.map(fk)), add = l.filter(c => !had.has(fk(c))), off = SHOWN.filter(c => !now.has(fk(c))).map(fk); SHOWN = l;
    return C.change(d => { d.fav = [...add.map(c => ({ k: 'l', n: c.name, u: c.url, i: c.stream_icon || c.logo || '', g: c.group || '' })), ...d.fav.filter(f => !(f.k === 'l' && (off.includes(fk({ name: f.n })) || add.some(c => fk(c) === fk({ name: f.n })))))].slice(0, 200); d.hide = [...(d.hide || []).filter(h => !add.some(c => fk(c) === h)), ...off].slice(-300); }).then(() => true); };
  /** a page the TV would fetch; null when it cannot be had */
  C.text = async u => { if (FAVBIN.test(u)) return favText(u); if (byUrl(u) || LOCAL[u] || /\/hub\/m3u\?.*&id=/.test(u)) try { const l = byUrl(u); if (l || LOCAL[u]) return whole(await openList(u), false); } catch (e) { return null; } try { return await net(u); } catch (e) { return null; } };
  C.start = () => Promise.race([C.pull().catch(() => {}), new Promise(r => setTimeout(r, 3000))]);

  // ---- a space of its own made with the first light version (a code): its additions can be moved here, only when asked
  C.old = () => { try { const c = LS0.getItem('dcw-code'); return /^\d{10}$/.test(c || '') ? c : ''; } catch (e) { return ''; } };
  const hex = async s => [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s)))].map(x => x.toString(16).padStart(2, '0')).join('');
  const other = async (tv, key) => { const r = J(await (await fetch0(HUB + '/hub/op', { method: 'POST', body: JSON.stringify({ op: 'dctv-get', tv, key }) })).text()); if (!r || !r.ok) throw new Error((r && r.error) || 'cloud'); return J(r.data || 'null') || {}; };
  // 📥 (asked 27 Dec) the Stremio addons added before: in this browser on the site's front page, on the TV this browser is paired with (its copy in
  // the cloud: the TV may be off) and in the space with a code. Looked for when the sheet opens; they join the public space only when its button is pressed
  const raw = k => { try { return LS0.getItem(k); } catch (e) { return null; } };
  { const m = /#pair=(dctv-[a-z0-9]+)\.(\d{6})/.exec(location.hash); if (m) { try { LS0.setItem('dctv-tv', m[1]); LS0.setItem('dctv-pin', m[2]); } catch (e) {} C.paired = 1; history.replaceState(null, '', location.pathname + location.search); } }
  C.before = async () => {
    const l = [], add = x => { for (const u of [].concat(x || [])) if (/^https?:\/\/\S+\/manifest\.json/i.test(u || '')) l.push(baseOf(u)); }, out = { l: [], tv: '' };
    add(J(raw('m3uvRecent'))); for (const g of J(raw('gsxr')) || []) for (const c of g.l || []) if (c.sx && c.sx.base) add(c.sx.base + '/manifest.json');
    const snap = J(raw('dctv-snap')) || {}; add(String((J(snap.prefs) || {}).sxadd || '').split(/\s+/));
    const tv = raw('dctv-tv'), pin = raw('dctv-pin'); if (tv && pin) try { const p = (await other(tv, await hex(tv + ':' + pin))).prefs || {}; add(String((typeof p === 'string' ? J(p) || {} : p).sxadd || '').split(/\s+/)); out.tv = 'ok'; } catch (e) { out.tv = e.message === 'key' ? 'key' : 'net'; }
    const code = C.old(); if (code) try { const id = 'dctv-w' + (await hex('dcw:' + code)).slice(0, 20); for (const a of (await other(id, await hex(id + ':' + code))).sx || []) add(a.u + '/manifest.json'); } catch (e) {}
    out.l = [...new Set(l)].filter(b => !C.doc.sx.some(s => s.u === b)); return out;
  };
  C.bring = async (l, say) => { const ok = [], bad = []; for (const b of l) { say('أجلب ' + (ok.length + bad.length + 1) + ' من ' + l.length + '…'); try { const r = await C.addSx(b + '/manifest.json'); (r.sent ? ok : bad).push(r.x.n); } catch (e) { bad.push((/^https?:\/\/([^/]+)/.exec(b) || [])[1] || b); } } return { ok, bad }; };
  C.moveOld = async say => {
    const code = C.old();
    try { const tv = 'dctv-w' + (await hex('dcw:' + code)).slice(0, 20), key = await hex(tv + ':' + code), d = full(await other(tv, key)); let n = 0, bad = 0;
      for (const l of d.lists) { say('أنقل «' + l.n + '»…'); if (C.doc.lists.some(x => x.u === l.u)) continue; try { const t = await get(`${HUB}/hub/m3u?tv=${tv}&key=${key}&id=${l.sid}`, 90000); DCW_F.index('mv', t); const all = whole('mv', false); DCW_F.drop('mv'); await putText(l.u, all, l.n); n++; } catch (e) { bad++; } }
      for (const a of d.sx) if (!C.doc.sx.some(x => x.u === a.u)) { await C.change(q => { q.sx = [...q.sx.filter(y => y.u !== a.u), a]; }); n++; }
      if (!bad) LS0.removeItem('dcw-code'); say(bad ? `انتقل ${n}، و${bad} ما انتقلت. جرّب مرة ثانية` : n ? `✓ انتقلت ${n} إضافة` : 'ما فيه شي ينتقل'); } catch (e) { say('السحابة ما ردت، جرّب مرة ثانية'); }
  };
})();
