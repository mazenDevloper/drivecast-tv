// DriveCast TV on the web: the TV's own home page (the same file), its bridge `TV` answered by the TV box through the hub.
// What it shows is the TV's: its board, its phrase, its settings, its city, its apps, its font. Changes made here are saved on
// the TV, and changes made on the TV show here at once. Playing (a channel, a surah, YouTube, an app) happens on the TV —
// or, with «هنا», in this browser.
(async function () {
  const L = window.DCTV, ls = L.ls, C = L.C || null;   // C: the cloud version (/w/, cloud.js) — this same page with no TV
  const $ = s => document.querySelector(s);
  // 🧭 every open without an edition in the link: pick one of the three (the link then carries it, so a reload keeps it)
  if (!/[?&]lite=/.test(location.search)) {
    const go = q => { const u = new URLSearchParams(location.search); for (const [k, v] of Object.entries(q)) u.set(k, v); location.replace(location.pathname + '?' + u + location.hash); };
    const pk = document.createElement('div'); pk.setAttribute('dir', 'rtl');
    pk.style.cssText = 'position:fixed;inset:0;z-index:2147483000;display:grid;place-content:center;gap:18px;background:#0a0e13;color:#f4f1ea;font:600 22px system-ui,"SF Arabic",Tahoma,sans-serif;text-align:center';
    const b = 'display:block;min-width:min(86vw,420px);padding:22px 26px;border:1px solid rgba(255,255,255,.16);border-radius:22px;background:rgba(255,255,255,.07);color:inherit;font:inherit;cursor:pointer';
    pk.innerHTML = `<div style="font-size:28px">DriveCast TV — أي نسخة؟</div><button style="${b}" data-q="lite=1&gtv=0">📺 Lite الكلاسيكي</button><button style="${b}" data-q="lite=0">🏠 النسخة الكاملة</button><button style="${b}" data-q="lite=1&gtv=1">🟦 Lite بشكل Google TV</button>${C ? `<a style="${b};text-decoration:none;box-sizing:border-box" href="lite/">⚡ الخفيفة (للتلفزيونات القديمة)</a>` : `<a style="${b};text-decoration:none;box-sizing:border-box" href="w/">☁️ النسخة السحابية (بدون تلفزيون)</a>`}`;
    pk.onclick = e => { const q = e.target.closest('button')?.dataset.q; if (q) go(Object.fromEntries(new URLSearchParams(q))); };
    // a remote's or a keyboard's arrows
    addEventListener('keydown', e => { const d = { ArrowDown: 1, ArrowUp: -1 }[e.key]; if (!d) return; e.preventDefault(); const l = [...pk.querySelectorAll('button,a')], i = l.indexOf(document.activeElement); l[Math.max(0, Math.min(l.length - 1, i + d))].focus(); });
    pk.addEventListener('focusin', e => { for (const x of pk.querySelectorAll('button,a')) x.style.outline = x === e.target ? '3px solid #3ddc97' : 'none'; });
    document.documentElement.appendChild(pk); pk.querySelector('button').focus(); return;
  }

  // the page is drawn for a 1920×1080 screen: scaled to the window
  // the phone's keyboard makes the window shorter while typing: the page keeps its size (it does not shrink to a corner)
  let fw = 0, fh = 0;
  const fit = () => {
    const w = innerWidth, h = innerHeight, typing = /INPUT|TEXTAREA/.test(document.activeElement?.tagName || '');
    if (fw && h < fh && typing && Math.abs(w - fw) < 40) return;
    fw = w; fh = h; const z = Math.min(w / 1920, h / 1080); document.body.style.zoom = z;
    // 📺 the TV's own screen (Hisense 70U: 3840×2160, 16:9 — the page is drawn at 1920×1080 as on the TV), centred, black around it
    document.documentElement.style.background = '#000'; document.body.style.width = '1920px'; document.body.style.height = '1080px'; document.body.style.overflow = 'hidden'; document.body.style.transform = 'translateZ(0)';   // its fixed layers (the scene, the wall) stay inside the screen
    document.body.style.marginLeft = Math.max(0, (w / z - 1920) / 2) + 'px'; document.body.style.marginTop = Math.max(0, (h / z - 1080) / 2) + 'px';
  };
  fit(); addEventListener('resize', fit);

  function fontDb() { return new Promise((res, rej) => { try { const q = indexedDB.open('dctv', 1); q.onupgradeneeded = () => q.result.createObjectStore('kv'); q.onsuccess = () => res(q.result); q.onerror = rej; } catch (e) { rej(e); } }); }
  async function fontGet(k = 'font') { try { const db = await fontDb(); return await new Promise(r => { const t = db.transaction('kv').objectStore('kv').get(k); t.onsuccess = () => r(t.result || ''); t.onerror = () => r(''); }); } catch (e) { return ''; } }
  async function fontPut(v, k = 'font') { try { const db = await fontDb(); db.transaction('kv', 'readwrite').objectStore('kv').put(v, k); } catch (e) {} }
  // ---- the bar: the TV's state, where things play, the remote
  const bar = document.createElement('div');
  bar.setAttribute('dir', 'rtl');
  bar.style.cssText = 'position:fixed;left:14px;bottom:14px;z-index:2147482000;display:flex;gap:8px;align-items:center;padding:8px;border-radius:999px;background:rgba(12,17,22,.78);border:1px solid rgba(255,255,255,.14);backdrop-filter:blur(18px);-webkit-backdrop-filter:blur(18px);font:600 14px system-ui,-apple-system,"SF Arabic",Tahoma,sans-serif;color:#f4f1ea;box-shadow:0 10px 30px rgba(0,0,0,.35)';
  const pill = 'border:0;border-radius:999px;padding:8px 14px;font:inherit;cursor:pointer;background:rgba(255,255,255,.08);color:inherit';
  bar.innerHTML = `<span id="wState" style="padding:0 8px">…</span>
    <span style="display:flex;background:rgba(255,255,255,.06);border-radius:999px;padding:3px">
      <button id="wTv" style="${pill}">📺 على التلفزيون</button><button id="wHere" style="${pill}">💻 هنا</button></span>
    <a id="wRemote" href="remote/" style="${pill};text-decoration:none">🎮 الريموت</a>
    <button id="wPin" style="${pill}" title="رمز التلفزيون">🔑</button>
    <label style="${pill}" title="خط ثمانية للعناوين — اختر ملف الخط من جهازك">🅰️ الخط<input type="file" id="wFont" accept=".ttf,.otf,.woff,.woff2" hidden></label>`;
  if (C) bar.innerHTML = `<button id="wAdd" style="${pill};background:#3ddc97;color:#06281b">➕ أضف رابط</button><a href="lite/#vod" style="${pill};text-decoration:none">🎬 أفلام ومسلسلات</a>
    <label style="${pill}" title="خط ثمانية للعناوين — اختر ملف الخط من جهازك">🅰️ الخط<input type="file" id="wFont" accept=".ttf,.otf,.woff,.woff2" hidden></label>`;
  document.documentElement.appendChild(bar);
  bar.querySelector('#wFont').onchange = e => {
    const f = e.target.files[0]; if (!f) return;
    const title = /serif|display/i.test(f.name);   // Thmanyah Serif Display → the titles; Thmanyah Sans → the text
    const r = new FileReader(); r.onload = () => { if (title) { S.titleFont = r.result; fontPut(r.result, 'tfont'); } else { S.font = r.result; fontPut(r.result); } window.loadFont && loadFont(); toast(title ? '🅰️ صار خط العناوين (ss01)' : '🅰️ صار خط النصوص'); }; r.readAsDataURL(f);
  };
  let MODE = C ? 'here' : ls.get('dctv-mode') || (L.paired() ? 'tv' : 'here'), CLOUD = false;
  const paint = () => {
    if (C) return;
    const live = L.open && L.tv && L.okd;
    bar.querySelector('#wState').textContent = !L.paired() ? '💻 بدون تلفزيون' : live ? '🟢 ' + (L.tvName || 'التلفزيون') : L.open ? (CLOUD ? '☁️ من السحابة · التلفزيون مطفّي' : '⚪ التلفزيون مو متصل') : '⚪ يتصل…';
    bar.querySelector('#wPin').textContent = L.paired() && !L.bad ? '🔗' : '🔗 اربط بالتلفزيون';
    bar.querySelector('#wTv').style.background = MODE === 'tv' ? '#3ddc97' : 'transparent';
    bar.querySelector('#wTv').style.color = MODE === 'tv' ? '#06281b' : 'inherit';
    bar.querySelector('#wHere').style.background = MODE === 'here' ? '#3ddc97' : 'transparent';
    bar.querySelector('#wHere').style.color = MODE === 'here' ? '#06281b' : 'inherit';
  };
  if (!C) {
  bar.querySelector('#wTv').onclick = () => { MODE = 'tv'; ls.set('dctv-mode', MODE); paint(); };
  bar.querySelector('#wHere').onclick = () => { MODE = 'here'; ls.set('dctv-mode', MODE); paint(); };
  bar.querySelector('#wPin').onclick = async () => {
    await L.pair();   // goes to the TV and comes back paired (or was cancelled)
  };
  }
  L.on('state', paint); paint();

  const toast = t => {
    const d = document.createElement('div'); d.textContent = t; d.setAttribute('dir', 'rtl');
    d.style.cssText = 'position:fixed;left:50%;bottom:80px;transform:translateX(-50%);z-index:2147482500;padding:12px 22px;border-radius:999px;background:rgba(12,17,22,.9);color:#fff;font:600 16px system-ui,"SF Arabic",Tahoma,sans-serif;border:1px solid rgba(255,255,255,.14)';
    document.documentElement.appendChild(d); setTimeout(() => d.remove(), 2600);
  };

  // ---- what the TV knows, in one answer (kept for the next visit, so the page shows even when the TV is off)
  const cover = document.createElement('div');
  cover.style.cssText = 'position:fixed;inset:0;z-index:2147481000;display:grid;place-items:center;background:#0a0e13;color:#cfd8d2;font:600 20px system-ui,"SF Arabic",Tahoma,sans-serif';
  cover.textContent = C ? 'DriveCast TV · يفتح…' : 'DriveCast TV · يتصل بالتلفزيون…';
  document.documentElement.appendChild(cover);
  let S = null;
  try { S = JSON.parse(ls.get('dctv-snap') || 'null'); } catch (e) {}
  // the TV's copy in the cloud: when the TV is off, the page works from it and saves to it
  async function cloudLoad() {
    if (!L.paired() || !(await L.hubReady())) return null;
    let r; try { r = await L.store('dctv-get'); } catch (e) { return null; }
    if (!r.ok) return null;   // a changed code: «🔗 اربط» again when the TV is on
    try { return r.data ? Object.assign(JSON.parse(r.data), { at: r.at }) : null; } catch (e) { return null; }
  }
  if (await L.gate()) {
    try {
      S = await L.call('snapshot', [], 30000);
      try { ls.set('dctv-snap', JSON.stringify(Object.assign({}, S, { font: '' }))); } catch (e) {}
    } catch (e) { toast('التلفزيون ما ردّ — أعرض آخر نسخة'); }
  } else {
    const c = await cloudLoad();
    if (c) { S = Object.assign(S || {}, { board: c.board, phrase: c.phrase, prefs: JSON.stringify(c.prefs || {}), prayers: c.prayers || (S && S.prayers), apps: c.apps || (S && S.apps) }); CLOUD = true; toast('☁️ التلفزيون مطفّي — تشتغل من السحابة، وتعديلاتك توصله لما يشتغل'); }
    else if (S && L.paired()) toast('التلفزيون مو متصل — أعرض آخر نسخة');
  }
  // ☁️ the lists and the addons come from the public space; the rest of the settings are this browser's
  const cloudPrefs = () => { let p = {}; try { p = JSON.parse((S && S.prefs) || '{}') || {}; } catch (e) {} p.m3u = C.m3u(); p.sxadd = C.sx(); delete p.favs; S = Object.assign(S || {}, { prefs: JSON.stringify(p) }); };
  if (C) { await C.start(); cloudPrefs(); }
  S = Object.assign({ apps: '[]', prayers: '', prefs: '{}', board: '', phrase: '', font: '', mouse: '{}', canOverlay: false }, S || {});
  // 🅰️ Thmanyah on the web too: the TV's font kept in this browser (IndexedDB — too big for the snapshot), or one picked here
  if (S.font) fontPut(S.font); else S.font = await fontGet();
  if (S.titleFont) fontPut(S.titleFont, 'tfont'); else S.titleFont = await fontGet('tfont');
  paint();
  if (ls.get('dctv-justpaired')) { ls.set('dctv-justpaired', ''); toast(L.okd ? '✅ انربط بالتلفزيون' : '✅ انربط — يتصل بالتلفزيون…'); }
  if (L.bad) toast('الربط القديم ما عاد يشتغل — اضغط «🔗 اربط بالتلفزيون» وأنت في البيت');
  // no TV and no copy yet: today's prayer times from the Internet (Salalah, or the city in the saved settings)
  if (!S.prayers || S.prayers === '{}') {
    try {
      const d = new Date(), f = x => `${String(x.getDate()).padStart(2, '0')}-${String(x.getMonth() + 1).padStart(2, '0')}-${x.getFullYear()}`, t = new Date(d.getTime() + 864e5);
      const get = async x => { const j = await (await fetch(`https://api.aladhan.com/v1/timings/${f(x)}?latitude=17.0158&longitude=54.0885&method=8`)).json(); const m = j.data.timings; return ['Fajr', 'Dhuhr', 'Asr', 'Maghrib', 'Isha'].map(k => m[k].slice(0, 5)); };
      S.prayers = JSON.stringify({ today: await get(d), tomorrow: await get(t), city: 'صلالة', lat: 17.0158, lon: 54.0885, method: 8 });
    } catch (e) {}
  }
  // 🕌 Salalah: the user's own table, then the Ministry of Awqaf's calendar (mara.json, the Guide workflow) — over Aladhan or an old TV copy
  try {
    let P = {}; try { P = JSON.parse(S.prayers || '{}') || {}; } catch (e) {}
    if (!P.lat || Math.abs(P.lat - 17.02) < .2 && Math.abs(P.lon - 54.09) < .2) {
      const j = u => fetch(u, { cache: 'no-store' }).then(r => r.json()).catch(() => null);
      const [bin, mara] = await Promise.all([j('https://studio.c-p.workers.dev/bin/69a00f6eae596e708f4b7291'), j('https://raw.githubusercontent.com/mazenDevloper/drivecast-tv/epg/mara.json')]);
      const ymd = x => `${x.getFullYear()}-${String(x.getMonth() + 1).padStart(2, '0')}-${String(x.getDate()).padStart(2, '0')}`;
      const day = x => { const r = Array.isArray(bin) && bin.find(r => r && r.date === ymd(x)); return r ? [r.fajr, r.sunrise, r.dhuhr, r.asr, r.maghrib, r.isha].map(v => String(v).slice(0, 5)) : mara && mara[ymd(x)]; };
      const a = day(new Date()), b = day(new Date(Date.now() + 864e5)), five = x => [x[0], x[2], x[3], x[4], x[5]];
      if (a) { P.today = five(a); P.sunrise = a[1]; if (b) P.tomorrow = five(b); P.city = P.city || 'صلالة'; S.prayers = JSON.stringify(P); }
    }
  } catch (e) {}
  const keep = () => { try { ls.set('dctv-snap', JSON.stringify(Object.assign({}, S, { font: '' }))); } catch (e) {} };

  const onTv = () => MODE === 'tv' && L.open && L.tv && L.okd;
  // with the TV off, a change goes to the cloud copy (the TV takes it when it is back)
  let putT = 0;
  const cloudSave = () => {
    keep(); if (C) return;
    if (L.tv && L.okd || !L.paired()) return;   // the TV saves its own; not paired: this browser only   // the TV is on: it saves its own copy
    clearTimeout(putT);
    putT = setTimeout(() => {
      let prefs = {}; try { prefs = JSON.parse(S.prefs || '{}'); } catch (e) {}
      L.store('dctv-put', { data: JSON.stringify({ board: S.board, phrase: S.phrase, prefs, prayers: S.prayers, apps: S.apps }) })
        .then(r => toast(r.ok ? '☁️ انحفظ — يوصل التلفزيون لما يشتغل' : 'ما انحفظ')).catch(() => toast('ما انحفظ'));
    }, 1200);
  };
  const send = (name, args, note) => L.call(name, args || []).then(v => { if (note) toast(note); return v; }).catch(e => toast(e.message === 'offline' ? 'التلفزيون مو متصل' : 'ما وصل للتلفزيون'));

  // ---- the browser's own players («هنا»)
  let player = null;
  const DESK = /[?&]desk=1/.test(location.search) || /Electron/.test(navigator.userAgent);
  function overlay(inner) {
    closePlayer();
    player = document.createElement('div');
    player.style.cssText = 'position:fixed;inset:0;z-index:2147481500;background:#000;display:grid;place-items:center';
    player.innerHTML = inner + '<button id="wClose" style="position:absolute;top:16px;left:16px;border:0;border-radius:999px;padding:10px 16px;background:rgba(255,255,255,.14);color:#fff;font:600 16px system-ui;cursor:pointer">✕</button><div id="wName" dir="rtl" style="position:absolute;top:18px;right:20px;color:#fff;font:700 20px system-ui,\'SF Arabic\',Tahoma;text-shadow:0 2px 8px #000"></div>';
    player.querySelector('#wClose').onclick = closePlayer;
    document.documentElement.appendChild(player);
    return player;
  }
  function closePlayer() { if (!player) return; if (player.save) player.save(); clearInterval(player.iv); clearTimeout(player.zt); player.n = -1; document.documentElement.classList.remove('wplay'); bar.style.visibility = ''; if (player.zap && window.onTvPlaying) window.onTvPlaying(false); if (player.mvOff) player.mvOff(); if (player.drop) player.drop(); const v = player.querySelector('video'); if (v) { v.pause(); v.removeAttribute('src'); v.load(); } if (player.hls) player.hls.destroy(); player.remove(); player = null; }
  const lib = (g, src) => window[g] ? Promise.resolve() : new Promise((ok, no) => { const t = document.createElement('script'); t.src = src; t.onload = ok; t.onerror = no; document.head.appendChild(t); });
  const hlsReady = () => lib('Hls', C ? 'hls.min.js' : 'https://cdnjs.cloudflare.com/ajax/libs/hls.js/1.5.15/hls.min.js'), tsReady = () => lib('mpegts', C ? 'mpegts.min.js' : 'w/mpegts.min.js');
  const TVB = /TV|Tizen|Web0S|webOS|VIDAA|BRAVIA|AFT[A-Z]/i.test(navigator.userAgent);
  // a browser refuses http streams on this https page, and streams that carry no CORS header: those come through DriveCast's
  // server (studio…/tv). Tried straight first (lighter), then through the server, before saying it did not work.
  const VIA = x => 'https://studio.c-p.workers.dev/tv?u=' + encodeURIComponent(x);
  /** the ways to play a link, the lightest first: [h hls | t mpeg-ts | f a file, the link] */
  const ways = u => {
    const out = [], k = /\.m3u8?(\?|$)|output=m3u8|format=m3u8/i.test(u) ? 'h' : /\.(mp4|m4v|webm|mov|mp3|aac|m4a|mkv|avi)(\?|$)/i.test(u) ? 'f' : /\.(ts|flv)(\?|$)/i.test(u) ? 't' : '?';
    const add = (k, u) => { if (DESK || !(location.protocol === 'https:' && /^http:/i.test(u))) out.push([k, u]); if (!DESK) out.push([k, VIA(u)]); };
    if (k === '?') { add('h', u); add('t', u); } else add(k, u);
    if (k === 'h' && /\/live\/[^/]+\/[^/]+\/\d+\.m3u8/.test(u)) add('t', u.replace(/\.m3u8/, '.ts'));
    return out;
  };
  /** items (optional): what the page sends the TV's player — other sources, the match of a live-matches ring, a film's or an episode's place */
  async function playHere(urls, names, i, items) {
    const p = overlay('<video autoplay playsinline style="width:100%;height:100%;background:#000"></video>'), it = () => (p.items && p.items[p.i]) || {}, v = p.querySelector('video');
    p.urls = urls; p.names = names; p.i = i; p.items = items; document.documentElement.classList.add('wplay'); window.onTvPlaying && window.onTvPlaying(true); bar.style.visibility = 'hidden';
    const AR = n => String(n).replace(/\d/g, d => '٠١٢٣٤٥٦٧٨٩'[d]), mm = t => { t = Math.floor(t || 0); const h = Math.floor(t / 3600), m = Math.floor(t / 60) % 60, x = String(t % 60).padStart(2, '0'); return h ? `${h}:${String(m).padStart(2, '0')}:${x}` : `${m}:${x}`; };
    const vod = () => !!it().vod || /\.(mp4|m4v|webm|mov|mkv|avi)(\?|$)/i.test(p.urls[p.i]), ring = items && items[i] && items[i].ring ? items.map((x, k) => x.mk ? k : -1).filter(k => k >= 0) : null;
    const spin = document.createElement('div'); spin.style.cssText = 'position:absolute;top:50%;left:50%;width:58px;height:58px;margin:-29px;border:5px solid #ffffff30;border-top-color:#3ddc97;border-radius:50%'; try { spin.animate([{ transform: 'rotate(0)' }, { transform: 'rotate(360deg)' }], { duration: 1000, iterations: Infinity }); } catch (e) {} p.appendChild(spin);
    const wait = on => { spin.style.display = on ? '' : 'none'; };
    p.drop = () => { clearTimeout(p.wd); if (p.hls) { try { p.hls.destroy(); } catch (e) {} p.hls = null; } if (p.ts) { try { p.ts.destroy(); } catch (e) {} p.ts = null; } const f = p.querySelector('iframe'); if (f) f.remove(); v.onerror = null; try { v.pause(); v.removeAttribute('src'); v.load(); } catch (e) {} };
    // the film's or the episode's place: the page keeps it, as it does for the TV's player (milliseconds)
    p.save = () => { if (vod() && v.duration > 60 && isFinite(v.duration) && window.vodPos) try { window.vodPos(p.urls[p.i], Math.round(v.currentTime * 1000), Math.round(v.duration * 1000)); } catch (e) {} };
    const attempt = () => {
      const w = p.q.shift(), my = p.n, mine = () => my === p.n && player === p;
      if (!w) {   // every link of it failed: the same channel in the other lists, once
        if (!p.asked && !vod()) { p.asked = 1; let a = []; try { a = (window.altsFor ? window.altsFor(p.names[p.i], p.urls[p.i]) : []).filter(u => /^https?:/.test(u) && !p.seen.has(u)).slice(0, 6); } catch (e) {} if (a.length) { a.forEach(u => { p.seen.add(u); p.q.push(...ways(u).map(x => [...x, u])); }); return attempt(); } }
        p.drop(); wait(false); return toast(vod() ? 'ما اشتغل في هالمتصفح. جرّب حلقة أو مصدر ثاني' : 'القناة ما اشتغلت من هالمتصفح. جرّب ▲▼ قناة ثانية');
      }
      p.drop(); p.cur = w; wait(true); let gone = 0; const bad = () => { if (!mine() || gone) return; gone = 1; attempt(); };
      p.wd = setTimeout(() => { if (mine() && !(v.currentTime > 0 && v.readyState > 2)) bad(); }, 14000);
      const run = () => { if (p.seek) { const s = p.seek; v.addEventListener('loadedmetadata', () => { if (!mine()) return; p.seek = 0; try { v.currentTime = s; } catch (e) {} }, { once: true }); } const q = v.play(); if (q && q.catch) q.catch(e => { if (e && e.name === 'NotAllowedError' && mine()) { wait(false); toast('اضغط على الشاشة للتشغيل'); } }); };
      const file = () => { v.onerror = bad; v.src = w[1]; run(); };
      if (w[0] === 'f') return file();
      if (w[0] === 't') return tsReady().then(() => { if (!mine()) return; if (!mpegts.isSupported()) return bad(); const t = p.ts = mpegts.createPlayer({ type: /\.flv/i.test(w[1]) ? 'flv' : 'mpegts', isLive: !vod(), url: w[1] }, { enableWorker: true, liveBufferLatencyChasing: false, autoCleanupSourceBuffer: true, autoCleanupMaxBackwardDuration: 20, autoCleanupMinBackwardDuration: 8 }); t.on(mpegts.Events.ERROR, bad); t.attachMediaElement(v); t.load(); run(); }, bad);
      if (v.canPlayType('application/vnd.apple.mpegurl') && (TVB || !(window.MediaSource || window.ManagedMediaSource) || /^((?!chrome|android).)*safari/i.test(navigator.userAgent))) return file();
      hlsReady().then(() => {
        if (!mine()) return; if (!Hls.isSupported()) return file();
        // 🎞️ smooth and sharp: a deep buffer, a live point further back, the top quality first; down only on a weak line
        // (the TV's setting «pq» = max: the top quality always). A TV's browser: a small buffer, no picture larger than the screen
        const pqMax = !TVB && (prefs().pq || 'smart') === 'max', h = p.hls = new Hls({ manifestLoadingTimeOut: 12000, manifestLoadingMaxRetry: 1, fragLoadingTimeOut: 20000, maxBufferLength: TVB ? 24 : 45, maxMaxBufferLength: TVB ? 40 : 90, maxBufferSize: (TVB ? 24 : 60) * 1e6, backBufferLength: TVB ? 4 : 20,
          liveSyncDurationCount: 5, liveMaxLatencyDurationCount: 14, abrEwmaDefaultEstimate: TVB ? 6e6 : 25e6, abrBandWidthFactor: 0.85, abrBandWidthUpFactor: 0.75, capLevelToPlayerSize: TVB, startFragPrefetch: true });
        let rec = 0;
        h.on(Hls.Events.MANIFEST_PARSED, () => { const top = h.levels.length - 1; if (top < 0 || TVB) return; h.startLevel = top; if (pqMax) { h.autoLevelCapping = -1; h.currentLevel = top; } });
        h.on(Hls.Events.ERROR, (e, d) => { if (!d.fatal || p.hls !== h) return; if (d.type === 'mediaError' && rec < 2) { rec++; return h.recoverMediaError(); } if (d.type === 'networkError' && v.currentTime > 5 && rec < 4) { rec++; return void setTimeout(() => { if (p.hls === h) h.startLoad(); }, 1200 * rec); } bad(); });
        h.loadSource(w[1]); h.attachMedia(v); run();
      }, file);
    };
    const go = () => {
      if (/#dcsite/.test(p.urls[p.i])) { open(p.urls[p.i].split('#')[0], '_blank'); p.drop(); wait(false); return toast('🌐 موقع القناة الرسمي انفتح في صفحة جديدة'); }
      const u = p.urls[p.i]; p.n = (p.n || 0) + 1; p.asked = 0; p.good = 0; p.tries = 0; p.seek = (it().st || 0) / 1000; p.drop(); wait(true); p.showBar();
      const id = (/(?:youtu\.be\/|[?&]v=|\/live\/|\/embed\/)([\w-]{11})/.exec(/youtu/.test(u) ? u : '') || [])[1]; if (id) { wait(false); const f = document.createElement('iframe'); f.allow = 'autoplay; fullscreen; encrypted-media'; f.style.cssText = 'position:absolute;inset:0;width:100%;height:100%;border:0'; f.src = `https://www.youtube.com/embed/${id}?autoplay=1`; p.insertBefore(f, spin); return; }
      p.seen = new Set([u, ...(it().alts || [])]); p.q = [...p.seen].flatMap(x => ways(x).map(y => [...y, x]));
      clearTimeout(p.zt); p.zt = setTimeout(attempt, p.hot ? 260 : 0); p.hot = 1;   // zapping: a link is opened once the arrow rests
    };
    v.addEventListener('playing', () => { wait(false); clearTimeout(p.wd); if (!p.good && p.cur) { p.good = 1; p.tries = 0; const u = p.cur[2]; if (!vod() && u !== p.urls[p.i]) { p.urls[p.i] = u; try { window.srcWorked && window.srcWorked(p.names[p.i], u); } catch (e) {} } } p.info(); });
    v.addEventListener('ended', () => { if (!vod()) { p.q.unshift(p.cur); return void setTimeout(attempt, 800); } p.save(); if (p.i + 1 < p.urls.length) { p.i++; go(); } else closePlayer(); });
    // a picture that stands still for 10 s: the same link again (at the live point), twice, then the next way or source
    let lt = 0, still = 0, sv = 0; p.iv = setInterval(() => { if (v.paused || !p.good || p.mv) { still = 0; return; } if (v.currentTime !== lt) { lt = v.currentTime; still = 0; if (vod()) { p.info(); if (++sv % 30 === 0) p.save(); } return; } if (v.readyState < 3) wait(true); if (++still >= 10 && !v.ended) { still = 0; if (p.tries++ < 2) { if (vod()) p.seek = v.currentTime; p.q.unshift(p.cur); } attempt(); } }, 1000);
    // the bar: the name, the match or the programme now, the place in a film, and the channels near this one
    const cb = document.createElement('div'); cb.dir = 'rtl';
    cb.style.cssText = 'position:absolute;left:0;right:0;bottom:0;padding:60px 26px 26px;background:linear-gradient(transparent,rgba(0,0,0,.88));transition:opacity .25s;color:#fff;font:600 clamp(16px,1.35vw,40px) system-ui,"SF Arabic",Tahoma,sans-serif';
    cb.innerHTML = `<div data-t style="font-size:1.4em;font-weight:700"></div><div data-s style="opacity:.78;margin-top:6px;min-height:1.4em"></div><div data-k dir="ltr" style="display:none;height:26px;margin-top:8px;cursor:pointer;position:relative"><i style="position:absolute;left:0;right:0;top:10px;height:6px;border-radius:6px;background:#ffffff38"></i><i data-w style="position:absolute;left:0;top:10px;height:6px;border-radius:6px;background:#3ddc97"></i></div>
      <div data-l style="display:flex;gap:10px;overflow-x:auto;margin-top:14px;scrollbar-width:none"></div>`;
    const el = k => cb.querySelector(`[data-${k}]`), mkA = k => (items && items[k] && items[k].mk) || '', blk = () => ring && ring.includes(p.i) ? ring.filter(k => mkA(k) === mkA(p.i)) : null, heads = () => ring.filter((k, j) => !j || mkA(k) !== mkA(ring[j - 1])), pl = () => ring ? (blk() || ring) : p.urls.map((_, k) => k);
    p.info = () => { const x = it(), now = Date.now() / 1000, e = (x.epg || []).find(r => r[0] <= now && r[1] > now), d = v.duration, f = vod() && d > 0 && isFinite(d);
      el('t').textContent = x.mt ? `${x.mt} · ${p.names[p.i]}` : p.names[p.i] || ''; const bk = blk(), hs = ring ? heads() : [], r = bk ? [bk.length > 1 ? `◀▶ ناقل ${AR(bk.indexOf(p.i) + 1)} من ${AR(bk.length)}` : '', hs.length > 1 ? `▲▼ مباراة ${AR(hs.indexOf(bk[0]) + 1)} من ${AR(hs.length)}` : ''].filter(Boolean).join('  ·  ') : '';
      el('s').textContent = f ? `${mm(p.wt ?? v.currentTime)} / ${mm(d)}` : [x.cm ? '🎙 ' + x.cm : '', e ? e[2] : '', r, v.videoHeight ? v.videoHeight + 'p' : ''].filter(Boolean).join('  ·  ');
      el('k').style.display = f ? '' : 'none'; if (f) el('w').style.width = 100 * (p.wt ?? v.currentTime) / d + '%'; };
    el('k').onclick = e => { const r = el('k').getBoundingClientRect(); v.currentTime = v.duration * (e.clientX - r.left) / r.width; p.showBar(); };
    el('l').onclick = e => { const b = e.target.closest('button'); if (b) { p.save(); p.i = +b.dataset.i; go(); } };
    let hideT = 0, drawn = -1; p.showBar = () => {
      cb.style.opacity = 1; cb.style.pointerEvents = 'auto'; p.querySelector('#wName').textContent = ''; p.info();
      if (drawn !== p.i) { drawn = p.i; const L0 = pl(), at = L0.indexOf(p.i), near = L0.slice(Math.max(0, at - 12), at + 13);   // (a list may hold thousands: the ones near this one)
        el('l').innerHTML = near.length < 2 ? '' : near.map(k => `<button data-i="${k}" style="flex:none;border:0;border-radius:14px;padding:12px 18px;background:${k === p.i ? '#3ddc97' : 'rgba(255,255,255,.12)'};color:${k === p.i ? '#06281b' : '#fff'};font:600 .9em system-ui,'SF Arabic',Tahoma;cursor:pointer">${String(p.names[k] || '').replace(/[<&]/g, '')}</button>`).join('');
        const on = el('l').querySelector(`[data-i="${p.i}"]`); if (on) on.scrollIntoView({ inline: 'center', block: 'nearest' }); }
      clearTimeout(hideT); hideT = setTimeout(() => { if (v.paused && p.good) return; cb.style.opacity = 0; cb.style.pointerEvents = 'none'; }, 4500);
    };
    p.insertBefore(cb, p.querySelector('#wClose'));
    p.addEventListener('mousemove', p.showBar); p.addEventListener('touchstart', p.showBar, { passive: true });
    v.onclick = () => { if (v.paused) v.play().catch(() => {}); else if (matchMedia('(hover:hover)').matches) v.pause(); p.showBar(); };
    p.lr = d => { const l = blk(); if (!l) return false; if (l.length < 2) { p.showBar(); return true; } p.save(); p.i = l[(l.indexOf(p.i) + d + l.length) % l.length]; go(); return true; };   // ⚽ ◀ ▶: the match's channels
    p.zap = d => { const bk = d && blk(), hs = bk ? heads() : []; if (hs.length > 1) { p.save(); p.i = hs[(hs.indexOf(bk[0]) + d + hs.length) % hs.length]; return go(); } const l = pl(); if (l.length < 2) return p.showBar(); p.save(); p.i = l[(l.indexOf(p.i) + d + l.length) % l.length]; go(); };
    p.wind = s => { if (!vod() || !v.duration) return p.showBar(); p.wt = Math.max(0, Math.min(v.duration - 3, (p.wt ?? v.currentTime) + s)); p.showBar(); clearTimeout(p.wtT); p.wtT = setTimeout(() => { v.currentTime = p.wt; p.wt = null; }, 350); };   // (the arrows add up, then one jump)
    p.vod = vod; p.go = go;
    // ⊞ two or four channels at once (asked 15 Dec; the computer's screen and processor are big enough): the list's next ones, each
    // in its own tile; one tile is heard (a click moves the sound), a double click opens that one alone. G or the ⊞ button: 1 → 2 → 4
    const mvPlay = async (v, u) => {
      const blocked = !DESK && location.protocol === 'https:' && u.startsWith('http:');
      const one = async (src, last) => {
        if (v.hls) { v.hls.destroy(); v.hls = null; }
        const next = () => { if (!last) one(VIA(u), true); };
        v.onerror = next;
        if (!v.canPlayType('application/vnd.apple.mpegurl') && !/\.(mp4|webm|mp3|aac|mpd)(\?|$)/i.test(u)) {
          try { await hlsReady(); const h = v.hls = new Hls({ maxBufferLength: 20, backBufferLength: 10, capLevelToPlayerSize: true, startFragPrefetch: true });
            h.loadSource(src); h.attachMedia(v); h.on(Hls.Events.ERROR, (e, d) => { if (d.fatal && v.hls === h) { h.destroy(); v.hls = null; next(); } }); } catch (e) { v.src = src; }
        } else v.src = src;
        v.play().catch(() => {});
      };
      one(blocked ? VIA(u) : u, blocked);
    };
    p.mvOff = () => { if (!p.mv) return; for (const v of p.mv.querySelectorAll('video')) { if (v.hls) v.hls.destroy(); v.pause(); v.removeAttribute('src'); v.load(); } p.mv.remove(); p.mv = null; };
    p.grid = n => {
      p.mvOff(); const main = v;
      if (n < 2 || p.urls.length < 2) { main.style.display = ''; go(); return; }
      p.n++; p.drop(); wait(false); main.style.display = 'none';
      const js = []; for (let k = 0, one = false; k < p.urls.length && js.length < n; k++) { const j = (p.i + k) % p.urls.length; if (seat(p.urls[j])) { if (one) continue; one = true; } js.push(j); }   // one of the account's channels at most
      if (js.length < 2) { p.gridN = 1; main.style.display = ''; toast('🔒 اشتراكك لشاشة وحدة: ما أفتح قناتين منه مع بعض'); go(); return; }
      n = js.length;
      const g = p.mv = document.createElement('div');
      g.style.cssText = `position:absolute;inset:0;display:grid;gap:4px;background:#000;grid-template-columns:repeat(2,1fr);grid-template-rows:repeat(${n > 2 ? 2 : 1},1fr)`;
      for (let k = 0; k < n; k++) {
        const j = js[k], t = document.createElement('div');
        t.style.cssText = 'position:relative;outline:3px solid transparent;outline-offset:-3px;cursor:pointer';
        t.innerHTML = `<video autoplay playsinline ${k ? 'muted' : ''} style="width:100%;height:100%;background:#000;object-fit:contain"></video><span style="position:absolute;top:8px;right:10px;padding:4px 10px;border-radius:999px;background:rgba(0,0,0,.6);color:#fff;font:600 14px system-ui,'SF Arabic',Tahoma">${j + 1} · ${String(p.names[j] || '').replace(/[&<>]/g, '')}</span>`;
        const v = t.querySelector('video'); t.dataset.j = j;
        t.onclick = () => { for (const x of g.children) { x.querySelector('video').muted = x !== t; x.style.outlineColor = x === t ? '#3ddc97' : 'transparent'; } };
        t.ondblclick = () => { p.i = +t.dataset.j; p.grid(1); };
        g.appendChild(t); mvPlay(v, p.urls[j]);
      }
      g.firstChild.style.outlineColor = '#3ddc97';
      p.insertBefore(g, p.firstChild.nextSibling);
    };
    p.gridN = 1;
    const gb = document.createElement('button'); gb.textContent = '⊞'; gb.title = 'شاشتين / أربع شاشات (G)';
    gb.style.cssText = 'position:absolute;top:16px;left:70px;border:0;border-radius:999px;padding:10px 16px;background:rgba(255,255,255,.14);color:#fff;font:600 16px system-ui;cursor:pointer;z-index:3';
    gb.onclick = () => { p.gridN = p.gridN === 1 ? 2 : p.gridN === 2 ? 4 : 1; p.grid(p.gridN); };
    if (!TVB && urls.length > 1 && !vod()) { p.appendChild(gb); p.gridB = gb; }
    go();
  }
  function playYt(id) { overlay(`<iframe src="https://www.youtube.com/embed/${encodeURIComponent(id)}?autoplay=1" allow="autoplay; fullscreen; encrypted-media" allowfullscreen style="width:100%;height:100%;border:0"></iframe>`); }
  addEventListener('keydown', e => {
    if (!player) return;
    // ⌨️ the computer's keys: ↑↓ channels, M sound, F full screen, Space pause, 1–9 the list's channel, G 1 → 2 → 4 at once
    const v = player.querySelector('video'), k = String(e.key || '').toLowerCase(), wd = { ArrowRight: 10, ArrowLeft: -10, MediaFastForward: 30, MediaRewind: -30 }[e.key];
    if (player.vod && player.vod() && !player.mv && wd) player.wind(wd * (e.repeat ? 2 : 1));
    else if (player.zap && player.vod() && (e.key === 'ArrowUp' || e.key === 'ArrowDown')) player.showBar();
    else if (e.key === 'Enter' && v && player.zap && !player.mv) { if (player.vod() || v.paused) { if (v.paused) v.play().catch(() => {}); else v.pause(); } player.showBar(); }
    else if (e.key === 'MediaPlayPause' && v) { if (v.paused) v.play(); else v.pause(); }
    else if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') { if (!player.mv && player.lr && player.lr(e.key === 'ArrowRight' ? 1 : -1)) { /* the match's next channel */ } else if (player.showBar) player.showBar(); }
    else if (e.key === 'Escape' || e.key === 'GoBack' || e.key === 'BrowserBack' || e.key === 'Backspace') { if (document.fullscreenElement) return; closePlayer(); }
    else if (player.zap && !player.mv && (e.key === 'ArrowUp' || e.key === 'ArrowDown' || e.key === 'ChannelUp' || e.key === 'ChannelDown')) player.zap(/Up$/.test(e.key) ? 1 : -1);
    else if (k === 'm' && v) { if (player.mv) for (const x of player.mv.querySelectorAll('video')) x.muted = true; else v.muted = !v.muted; toast(v.muted ? '🔇' : '🔊'); }
    else if (k === 'f') { if (document.fullscreenElement) document.exitFullscreen(); else player.requestFullscreen().catch(() => {}); }
    else if (e.key === ' ' && v && !player.mv) { if (v.paused) v.play(); else v.pause(); }
    else if (/^[1-9]$/.test(e.key) && player.urls && +e.key <= player.urls.length) { player.i = +e.key - 1; if (player.mv) player.grid(player.gridN); else player.zap(0); }
    else if (k === 'g' && player.gridB) player.gridB.click();
    else return;
    e.preventDefault(); e.stopImmediatePropagation();
  }, true);

  // a page from the Internet: straight from here when the site allows it, else fetched by the TV
  async function getAny(url) {
    if (C) return C.text(url);
    try {
      const c = new AbortController(), t = setTimeout(() => c.abort(), 9000);
      const r = await fetch(url, { signal: c.signal }); clearTimeout(t);
      if (r.ok) return await r.text();
    } catch (e) {}
    try { return await L.call('fetch', [url], 45000); } catch (e) { return null; }
  }

  // ---- the channel scan in the browser (the TV has its own): every channel opened once — through DriveCast's server, as the
  // browser cannot read most streams itself — works → green, not → red, and what the stream offers (quality, codec, bit depth,
  // HDR, fps, Mbps) from its master list. One full scan; after it, only channels not seen before. Kept in this browser.
  const SCN = { r: {}, t: 0, running: false, done: 0, total: 0 };
  try { const o = JSON.parse(ls.get('dctv-scan') || 'null'); if (o) { SCN.r = o.r || {}; SCN.t = o.t || 0; } } catch (e) {}
  const scanSave = () => { try { ls.set('dctv-scan', JSON.stringify({ r: SCN.r, t: SCN.t })); } catch (e) {} };
  function hlsInfo(t) {
    const o = {}; let best = null, bh = -1, bb = -1;
    for (const l of t.split(/\r?\n/)) {
      if (!l.startsWith('#EXT-X-STREAM-INF')) continue;
      const h = +((/RESOLUTION=\d+x(\d+)/.exec(l) || [])[1] || 0), bw = +((/[^-]BANDWIDTH=(\d+)/.exec(l) || [])[1] || 0);
      if (h > bh || (h === bh && bw > bb)) { bh = h; bb = bw; best = l; }
    }
    if (!best) return o;
    if (bh > 0) o.h = bh; if (bb > 0) o.m = Math.round(bb / 1e5) / 10;
    const fr = /FRAME-RATE=([\d.]+)/.exec(best); if (fr) o.f = Math.round(+fr[1]);
    let range = ((/VIDEO-RANGE=(\w+)/.exec(best) || [])[1] || 'SDR').toUpperCase();
    const cs = ((/CODECS="([^"]*)"/.exec(best) || [])[1] || '').toLowerCase();
    let c = '', b = 8;
    if (/hvc1|hev1/.test(cs)) { c = 'hevc'; if (/(hvc1|hev1)\.2\./.test(cs)) b = 10; }
    else if (/avc1|avc3/.test(cs)) { c = 'avc'; if (/avc1\.(6e|7a|f4)/.test(cs)) b = 10; }
    else if (/av01/.test(cs)) { c = 'av1'; if (/\.10\./.test(cs)) b = 10; }
    else if (/vp09|vp9/.test(cs)) { c = 'vp9'; if (/vp09\.02/.test(cs)) b = 10; }
    if (/dvh1|dvhe/.test(cs)) { range = 'DV'; b = 10; }
    if (c) { o.c = c; o.b = b; }
    o.r = range === 'PQ' ? 'HDR10' : range;
    return o;
  }
  async function scanOne(u) {
    const c = new AbortController(), to = setTimeout(() => c.abort(), 12000);
    try {
      const r = await fetch('https://studio.c-p.workers.dev/tv?u=' + encodeURIComponent(u), { signal: c.signal });
      if (r.status === 403) return null;   // the relay turned this page away (another address than the web version's): not known, not dead
      if (!r.ok) return 0;
      if (/mpegurl/i.test(r.headers.get('content-type') || '')) { const t = await r.text(); return t.trimStart().startsWith('#EXTM3U') ? Object.assign(hlsInfo(t), { ok: 1 }) : 0; }
      c.abort(); return { ok: 1 };   // a video / audio stream answered: it works (not downloaded)
    } catch (e) { return 0; } finally { clearTimeout(to); }
  }
  // 🪑 (29 Dec, the owner's red line) one person, one connection: an account's address is never scanned, and never on two screens at once
  const seat = u => /^https?:\/\/[^/]+\/(?:(?:live|movie|series)\/)?[^/]+\/[^/]+\/\d+(?:\.\w+)?(?:\?.*)?$/.test(u || '') || /[?&](username|user|password|pass|mac|token)=/i.test(u || '');
  function scanStart(urlsJson, force) {
    if (SCN.running) return false;
    let urls = []; try { urls = (JSON.parse(urlsJson) || []).filter(u => !seat(u)); } catch (e) {}
    const todo = force ? [...new Set(urls)] : urls.filter(u => !(u in SCN.r));   // the full scan once; then only the new ones (🩺 the manual scan: all again)
    if (!todo.length) return false;
    SCN.running = true; SCN.done = 0; SCN.total = todo.length;
    // 🤝 gentle on each server: one of each server in turn, at most 2 at a time and 0.8 s apart; 6 failures in a row → that
    // server is left for the next scan (never asked thousands of times in a row)
    const hostOf = u => { try { return new URL(u).host; } catch (e) { return ''; } }, byHost = new Map();
    for (const u of todo) { const h = hostOf(u); if (!byHost.has(h)) byHost.set(h, []); byHost.get(h).push(u); }
    const order = []; for (let any = true; any; ) { any = false; for (const q of byHost.values()) if (q.length) { order.push(q.shift()); any = true; } }
    const busy = {}, last = {}, miss = {}, nap = ms => new Promise(r => setTimeout(r, ms));
    let k = 0;
    const worker = async () => {
      while (k < order.length) {
        const u = order[k++], h = hostOf(u);
        if ((miss[h] || 0) < 6) {
          while ((busy[h] || 0) >= 2) await nap(200);
          busy[h] = (busy[h] || 0) + 1;
          const at = Math.max(Date.now(), (last[h] || 0) + 800); last[h] = at; if (at > Date.now()) await nap(at - Date.now());
          try {
            if ((miss[h] || 0) < 6) { const v = await scanOne(u); if (v !== null) SCN.r[u] = v; else delete SCN.r[u]; miss[h] = v && v.ok ? 0 : (miss[h] || 0) + 1; }
          } finally { busy[h]--; }
        }
        if (++SCN.done % 20 === 0) scanSave();
      }
    };
    Promise.all(Array.from({ length: 6 }, worker)).then(() => { SCN.running = false; SCN.t = Date.now(); scanSave(); });
    return true;
  }

  // ---- the bridge
  const prefs = () => { try { return JSON.parse(S.prefs || '{}'); } catch (e) { return {}; } };
  window.TV = {
    apps: () => S.apps || '[]',
    open: pkg => { if (!onTv() && /youtube/i.test(pkg)) { open('https://www.youtube.com', '_blank'); return true; } send('open', [pkg], '📺 يفتح على التلفزيون'); return true; },
    youtube: id => onTv() ? send('youtube', [id], '📺 يشتغل على التلفزيون') : playYt(id),
    link: url => onTv() ? send('link', [url], '📺 على التلفزيون') : open(url, '_blank'),
    channel: id => onTv() ? send('channel', [id], '📺 على التلفزيون') : open('https://www.youtube.com/channel/' + id, '_blank'),
    watchFull: (j, i) => { const a = JSON.parse(j); return onTv() ? send('watchFull', [j, i], '📺 يشتغل على التلفزيون') : playHere(a.map(x => x.url), a.map(x => x.name), i, a); },
    watch: (u, n, i) => onTv() ? send('watch', [u, n, i], '📺 يشتغل على التلفزيون') : playHere(JSON.parse(u), JSON.parse(n), i),
    external: url => open(url, '_blank'),
    // 🏛️ the broadcasters' own sources here: YouTube in the page's player, their site in a tab of its own (where he is signed in already) — or on the TV's site player, when the TV is the target
    webYt: 1, siteVer: () => 99, siteOpen: (j, i) => onTv() ? send('siteOpen', [j, i, 0], '📺 ينفتح على التلفزيون') : open(JSON.parse(j)[i].url.replace(/#dcsite.*/, ''), '_blank'),
    prayers: () => S.prayers || '',
    setCity: (a, b, c, d) => send('setCity', [a, b, c, d]).then(() => setTimeout(async () => { try { S.prayers = await L.call('prayers'); window.loadPrayers && loadPrayers(); } catch (e) {} }, 1500)),
    phoneUrl: () => C ? location.href.split(/[?#]/)[0] : new URL('remote/', location.href).href,
    canOverlay: () => !!S.canOverlay,
    settings: () => send('settings', [], '📺 فتحت إعدادات التلفزيون'),
    board: () => S.board || '',
    saveBoard: j => { S.board = j; if (L.tv && L.okd) send('saveBoard', [j]); else cloudSave(); },
    phrase: () => S.phrase || '',
    font: () => S.font || '',
    titleFont: () => S.titleFont || '',
    fetch: (url, cb) => { getAny(url).then(t => { const f = window[cb]; if (f) f(t); }); },
    prefs: () => S.prefs || '{}',
    setPref: (k, v) => { const p = prefs(), was = p[k]; if (C && (k === 'm3u' || k === 'sxadd')) C.prefs(k, was, v); p[k] = v; S.prefs = JSON.stringify(p); if (L.tv && L.okd) send('setPref', [k, String(v)]); else cloudSave(); },
    mouse: () => S.mouse || '{}',
    mouseOn: () => { send('mouseOn', [], 'يشغّل الماوس على التلفزيون'); return true; },
    accessSettings: () => send('accessSettings', [], '📺 فتحت تسهيل الوصول'),
    tryAdhan: w => send('tryAdhan', [w], w === 'stop' ? '⏹' : '🕌 يشتغل على التلفزيون'),
    tryAdhanFor: (w, i) => onTv() ? send('tryAdhanFor', [w, i], '🕌 يشتغل على التلفزيون') : toast(w === 'iqama' ? '🔔 حان وقت الإقامة (محاكاة)' : '🕌 حان وقت الأذان (محاكاة)'),
    webInfo: () => JSON.stringify({ pin: L.pin, online: !!(L.open && L.tv && L.okd), url: location.href.split('?')[0].split('#')[0] }),
    webNewPin: () => { send('webNewPin', [], 'فكّيت ربط كل المتصفحات — اربط من جديد من البيت'); return ''; },
    lastProblem: () => '',
    scanStart: (j, force) => scanStart(j, force),
    scanState: () => JSON.stringify({ t: SCN.t, running: SCN.running, done: SCN.done, total: SCN.total, r: SCN.r }),
  };

  if (C) Object.assign(window.TV, C.lists, {
    saveFavs: (j, cb) => { C.saveFavs(j).then(ok => window[cb] && window[cb](ok)); },
    settings: () => toast('هذي نسخة الويب، ما فيها إعدادات تلفزيون'), accessSettings: () => {}, mouseOn: () => false, tryAdhan: () => {}, setCity: () => {},
    webInfo: () => JSON.stringify({ pin: '', online: true, url: location.href.split(/[?#]/)[0] }), webNewPin: () => '',
    open: pkg => { if (/youtube/i.test(pkg)) open('https://www.youtube.com', '_blank'); else toast('التطبيقات تنفتح من التلفزيون، وهذي نسخة الويب'); return true; },
  });

  // ---- the TV changed something: show it here too
  L.on('ev', async what => {
    try {
      if (what === 'board') { S.board = await L.call('board'); window.loadBoard && loadBoard(); }
      else if (what === 'phrase') { S.phrase = await L.call('phrase'); window.loadPhrase && loadPhrase(); }
      else if (what === 'prefs') { S.prefs = await L.call('prefs'); window.loadSet && loadSet(); window.homeLayout && homeLayout(); window.applyWall && applyWall(); }
      else if (what === 'city') { S.prayers = await L.call('prayers'); window.loadPrayers && loadPrayers(); }
      else if (what === 'cloud' && !(L.tv && L.okd)) { const c = await cloudLoad(); if (c) { S.board = c.board; S.phrase = c.phrase; S.prefs = JSON.stringify(c.prefs || {}); window.loadBoard && loadBoard(); window.loadPhrase && loadPhrase(); window.loadSet && loadSet(); window.homeLayout && homeLayout(); } }
    } catch (e) {}
  });
  // back online after a drop: everything again
  let wasLive = !!L.okd;
  L.on('state', async () => {
    const live = !!(L.open && L.tv);
    if (live && !wasLive) { L.okd = false; if (await L.gate()) { try { Object.assign(S, await L.call('snapshot', [], 30000)); window.loadBoard && loadBoard(); window.loadPhrase && loadPhrase(); window.loadPrayers && loadPrayers(); } catch (e) {} } paint(); }
    wasLive = live;
  });

  // ---- now the page itself
  for (const old of document.querySelectorAll('script[type="text/dctv"]')) {
    const s = document.createElement('script'); s.textContent = old.textContent; document.body.appendChild(s);
  }
  cover.remove();
  if (C) cloudPage();

  // ---- ☁️ the cloud version's own: what another browser added comes in, the add sheet, a TV browser's Back key
  function cloudPage() {
    const pg = f => { try { f(); } catch (e) { console.error(e); } };
    const names = () => pg(() => { for (const l of C.doc.lists) M3UNAME[C.listUrl(l)] = l.n; });
    names(); pg(() => { m3uJoin = () => 0; m3uUpload = f => f && addFile(f); });   // (a list only opened to look at never joins the public ones by itself)
    pg(() => setPref('news', NEWS));   // (what is new in the TV's app says nothing to this page's visitors)
    C.say = t => toast(t);
    C.on = w => { cloudPrefs(); keep(); names(); pg(loadSet); pg(m3uUi); sheet.draw && sheet.draw();
      if (w.lists) pg(() => { listsAt = 0; loadLists(); }); else if (w.fav) pg(() => pullFavs());
      if (w.off && w.off.length) pg(() => { GSXR = GSXR.map(r => ({ ...r, l: r.l.filter(c => !(c.sx && w.off.includes(c.sx.base))) })).filter(r => r.l.length); });
      if (w.sx) pg(() => { gsxAt = 0; gsxLoad(); if (GTVH) { GTVSIG = ''; gtvUi(); } else sxFbUi(); }); };
    pg(() => { const n = document.createElement('div'); n.className = 'empty'; n.style.cssText = 'width:100%;margin:6px'; n.textContent = WARN; document.querySelector('#s-m3u').before(n); });
    bar.querySelector('#wAdd').onclick = sheet; if (C.paired) setTimeout(sheet, 600);   // (back from the TV: what it holds is shown)
    // the bar steps aside while a remote or a keyboard moves on the page, and comes back with the mouse or a touch
    const show = on => { bar.style.opacity = on ? 1 : 0; bar.style.pointerEvents = on ? 'auto' : 'none'; }; bar.style.transition = 'opacity .2s';
    addEventListener('keydown', e => { if (/^Arrow|Enter/.test(e.key) && !SHT) show(false); }, true); for (const k of ['pointermove', 'pointerdown', 'touchstart']) addEventListener(k, () => show(true), { passive: true });
    // Back: webOS 461, Tizen 10009; on an Android TV browser it is the browser's own, so one step is kept in its history while something is open
    const esc = () => document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }));
    addEventListener('keydown', e => { if (e.keyCode === 461 || e.keyCode === 10009) { e.preventDefault(); e.stopImmediatePropagation(); if (SHT) SHT.close(); else if (player) closePlayer(); else esc(); } }, true);
    const root = () => !player && !SHT && document.querySelector('#p-home').classList.contains('on') && !document.querySelector('#panel.on,#serV.on,#ytp.on');
    history.pushState({ w: 1 }, ''); addEventListener('popstate', () => { if (root()) return history.back(); if (SHT) SHT.close(); else if (player) closePlayer(); else esc(); history.pushState({ w: 1 }, ''); });
  }
  const WARN = 'النسخة عامة: أي أحد يفتح الموقع يقدر يستخدم الرابط اللي تضيفه هنا، ولو فيه اشتراكك ينحسب عليك.';
  function addFile(f) { const r = new FileReader(); say('أحفظ «' + f.name + '»…'); r.onload = () => C.addFile(f.name, r.result).then(done, e => say(C.why(e))); r.readAsText(f); }
  let SHT = null, SAY = '';
  function say(t) { SAY = t; const e = SHT && SHT.querySelector('[data-say]'); if (e) e.textContent = t; else toast(t); }
  function done(r) { const c = r.l && r.l.c, n = c ? [[c.l, 'قناة'], [c.m, 'فيلم'], [c.s, 'مسلسل']].filter(x => x[0]).map(x => x.join(' ')).join(' · ') : ''; say(!r.sent && !r.one ? 'محفوظ هنا، والسحابة ما ردت. جرّب مرة ثانية' : r.one ? '✓ هذا رابط قناة وحدة، حطيتها في المفضلة' : `✓ «${(r.x || r.l).n}» انضافت${n ? ' (' + n + ')' : ''}، وتظهر لكل من يفتح الموقع`); const i = SHT && SHT.querySelector('input[type=url]'); if (i) i.value = ''; }
  function sheet() {
    if (SHT) return; const h = x => String(x || '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c])), b = 'min-height:48px;padding:0 20px;border:3px solid transparent;border-radius:999px;font:inherit;cursor:pointer;color:inherit;background:rgba(255,255,255,.1)';
    const o = SHT = document.createElement('div'); o.setAttribute('dir', 'rtl'); o.style.cssText = 'position:fixed;inset:0;z-index:2147483000;display:grid;place-items:center;background:rgba(4,8,12,.8);font:500 17px/1.6 system-ui,"SF Arabic",Tahoma,sans-serif;color:#f4f1ea';
    o.innerHTML = `<style>.wsh button:focus,.wsh input:focus{outline:0;border-color:#3ddc97!important}</style><div class="wsh" style="width:min(94vw,640px);max-height:90vh;overflow:auto;background:#141b22;border-radius:26px;padding:26px;box-sizing:border-box">
      <div style="font-size:23px;font-weight:700">أضف رابط</div><p style="margin:6px 0 14px;opacity:.8">قائمة m3u، أو إضافة Stremio (رابطها ينتهي بـ manifest.json).</p>
      <input type="url" dir="ltr" autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="https://…" style="width:100%;box-sizing:border-box;height:54px;border-radius:16px;border:3px solid #2c3640;background:#0b1116;color:#fff;font:inherit;padding:0 16px">
      <p style="margin:10px 0;opacity:.8;font-size:15px">${WARN}</p>
      <div style="display:flex;flex-wrap:wrap;gap:10px"><button data-a="add" style="${b};background:#3ddc97;color:#06281b;font-weight:700">أضف</button><button data-a="file" style="${b}">ارفع ملف m3u</button>${C.old() ? `<button data-a="old" style="${b}">انقل إضافاتي من المساحة السابقة</button>` : ''}<button data-a="x" style="${b}">إغلاق</button></div>
      <input type="file" accept=".m3u,.m3u8,.txt" hidden><p data-say style="min-height:1.6em;margin:12px 0"></p><div data-before></div><div data-list></div></div>`;
    const inp = o.querySelector('input[type=url]'), file = o.querySelector('input[type=file]'), list = o.querySelector('[data-list]');
    inp.dataset.typing = '1'; inp._opening = 1;   // (the page locks its own fields for a TV's remote: this one writes at once)
    sheet.draw = () => { if (SHT !== o) return; const row = (n, s, a) => `<div style="display:flex;gap:10px;align-items:center;padding:10px 0;border-top:1px solid #ffffff14"><div style="flex:1;min-width:0"><b style="display:block;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${h(n)}</b><small style="opacity:.65">${s}</small></div>${a}</div>`, bt = (a, t) => `<button data-a="${a}" style="${b}">${t}</button>`;
      list.innerHTML = C.doc.lists.map((l, i) => row(l.n, 'قائمة' + (l.c && l.c.l ? ' · ' + l.c.l + ' قناة' : ''), (/^http/i.test(l.u) ? bt('re' + i, 'حدّث') : '') + bt('dl' + i, 'احذف'))).join('') + C.doc.sx.map((a, i) => row(a.n, 'إضافة Stremio', bt('dx' + i, 'احذف'))).join(''); };
    o.close = () => { o.remove(); SHT = null; sheet.draw = null; SAY = ''; };
    file.onchange = () => { const f = file.files[0]; file.value = ''; if (f) addFile(f); };
    // 📥 the Stremio addons added before (this browser, its TV, the old space): one button, with their names said first
    const bef = o.querySelector('[data-before]'), host = u => (/^https?:\/\/([^/]+)/.exec(u) || [])[1] || u; let B = { l: [], tv: '' };
    const look = () => C.before().then(r => { if (SHT !== o) return; B = r; bef.innerHTML = `<div style="border-top:1px solid #ffffff14;padding:14px 0">` + (r.l.length
      ? `<b>لقيت ${r.l.length} من إضافات Stremio السابقة</b><small dir="ltr" style="display:block;opacity:.65;margin:4px 0 10px;text-align:right">${r.l.map(u => h(host(u))).join(' · ')}</small><button data-a="bring" style="${b};background:#3ddc97;color:#06281b;font-weight:700">📥 اجلبها</button>`
      : `<b>إضافات Stremio السابقة</b><small style="display:block;opacity:.75;margin:4px 0 10px">${r.tv === 'ok' ? 'ما فيه إضافات غير الموجودة هنا.' : r.tv === 'net' ? 'سحابة التلفزيون ما ردت. جرّب بعد شوي.' : 'ما لقيتها في هذا المتصفح. لو كانت على التلفزيون: اكتب عنوانه في الخانة فوق (مثل 192.168.1.20) وأنت على واي فاي البيت، واضغط الزر.'}</small>${r.tv === 'ok' ? '' : r.tv === 'net' ? `<button data-a="look" style="${b}">جرّب مرة ثانية</button>` : `<button data-a="ftv" style="${b}">📺 اجلبها من التلفزيون</button>`}`) + '</div>'; }).catch(() => {});
    let sure = '';
    const act = a => {
      if (a === 'look') return look();
      if (a === 'ftv') { const ip = inp.value.trim().replace(/^https?:\/\//, '').replace(/[/:].*$/, ''); if (!/^\d{1,3}(\.\d{1,3}){3}$/.test(ip)) { inp.focus(); return say('اكتب عنوان التلفزيون في الخانة فوق. تلقاه في التلفزيون: الإعدادات ← الويب'); } location.href = `http://${ip}:8080/pair?back=${encodeURIComponent(location.href.split('#')[0])}`; return; }
      if (a === 'bring') { if (sure !== a) { sure = a; setTimeout(() => { sure = ''; }, 6000); return say('تصير عامة لكل من يفتح الموقع. اضغط «اجلبها» مرة ثانية للتأكيد'); } sure = ''; return C.bring(B.l, say).then(r => { say((r.ok.length ? '✓ انضافت: ' + r.ok.join('، ') : '') + (r.bad.length ? (r.ok.length ? ' · ' : '') + 'ما ردت: ' + r.bad.join('، ') : '')); look(); }); }
      if (a === 'x') return o.close(); if (a === 'file') return file.click();
      if (a === 'add') { const u = inp.value.trim(); say('أقرأ الرابط… القائمة الكبيرة تأخذ دقيقة'); return C.add(u).then(done, e => say(e.message === 'link' ? 'الرابط ناقص. لازم يبدأ بـ http' : e.message === 'sx' ? 'هالرابط مو إضافة Stremio، أو الإضافة ما ردت' : C.why(e))); }
      if (sure !== a && !/^re/.test(a)) { sure = a; setTimeout(() => { sure = ''; }, 5000); return say(a === 'old' ? 'قوائمك السابقة تصير عامة لكل من يفتح الموقع. اضغط مرة ثانية للتأكيد' : 'ينحذف عند الكل. اضغط «احذف» مرة ثانية للتأكيد'); } sure = '';
      if (a === 'old') return C.moveOld(say); const i = +a.slice(2), l = C.doc.lists[i];
      if (a.startsWith('re')) { say('أحدّث «' + l.n + '»…'); return C.redo(l).then(done, e => say(C.why(e) + '. القائمة القديمة باقية')); }
      say('انحذف'); return a.startsWith('dl') ? C.delList(l) : C.delSx(C.doc.sx[i]);
    };
    o.onclick = e => { if (e.target === o) return o.close(); const x = e.target.closest('[data-a]'); if (x) act(x.dataset.a); };
    // the page's own keys rest while the sheet is open; the arrows go from one button to the next
    o.addEventListener('keydown', e => { const it = [...o.querySelectorAll('input[type=url],button')], i = it.indexOf(document.activeElement), typing = document.activeElement === inp; e.stopPropagation();
      if (e.key === 'Escape' || e.key === 'GoBack') { e.preventDefault(); return o.close(); } if (typing && e.key === 'Enter') { e.preventDefault(); return act('add'); }
      const d = { ArrowDown: 1, ArrowUp: -1, ArrowLeft: typing ? 0 : 1, ArrowRight: typing ? 0 : -1 }[e.key]; if (d) { e.preventDefault(); const n = it[Math.max(0, Math.min(it.length - 1, i + d))]; n.focus(); n.scrollIntoView({ block: 'nearest' }); } });
    for (const k of ['keyup', 'keypress']) o.addEventListener(k, e => e.stopPropagation());
    document.documentElement.appendChild(o); sheet.draw(); look(); if (SAY) say(SAY); if (!TVB) inp.focus(); else o.querySelector('button').focus();
  }
})();
