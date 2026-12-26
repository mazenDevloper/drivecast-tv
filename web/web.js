// DriveCast TV on the web: the TV's own home page (the same file), its bridge `TV` answered by the TV box through the hub.
// What it shows is the TV's: its board, its phrase, its settings, its city, its apps, its font. Changes made here are saved on
// the TV, and changes made on the TV show here at once. Playing (a channel, a surah, YouTube, an app) happens on the TV —
// or, with «هنا», in this browser.
(async function () {
  const L = window.DCTV, ls = L.ls;
  const $ = s => document.querySelector(s);
  // 🧭 every open without an edition in the link: pick one of the three (the link then carries it, so a reload keeps it)
  if (!/[?&]lite=/.test(location.search)) {
    const go = q => { const u = new URLSearchParams(location.search); for (const [k, v] of Object.entries(q)) u.set(k, v); location.replace(location.pathname + '?' + u + location.hash); };
    const pk = document.createElement('div'); pk.setAttribute('dir', 'rtl');
    pk.style.cssText = 'position:fixed;inset:0;z-index:2147483000;display:grid;place-content:center;gap:18px;background:#0a0e13;color:#f4f1ea;font:600 22px system-ui,"SF Arabic",Tahoma,sans-serif;text-align:center';
    const b = 'display:block;min-width:min(86vw,420px);padding:22px 26px;border:1px solid rgba(255,255,255,.16);border-radius:22px;background:rgba(255,255,255,.07);color:inherit;font:inherit;cursor:pointer';
    pk.innerHTML = `<div style="font-size:28px">DriveCast TV — أي نسخة؟</div><button style="${b}" data-q="lite=1&gtv=0">📺 Lite الكلاسيكي</button><button style="${b}" data-q="lite=0">🏠 النسخة الكاملة</button><button style="${b}" data-q="lite=1&gtv=1">🟦 Lite بشكل Google TV</button><a style="${b};text-decoration:none;box-sizing:border-box" href="w/">☁️ الويب الخفيف: قوائمك و Stremio في السحابة</a>`;
    pk.onclick = e => { const q = e.target.closest('button')?.dataset.q; if (q) go(Object.fromEntries(new URLSearchParams(q))); };
    document.documentElement.appendChild(pk); return;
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
  document.documentElement.appendChild(bar);
  bar.querySelector('#wFont').onchange = e => {
    const f = e.target.files[0]; if (!f) return;
    const title = /serif|display/i.test(f.name);   // Thmanyah Serif Display → the titles; Thmanyah Sans → the text
    const r = new FileReader(); r.onload = () => { if (title) { S.titleFont = r.result; fontPut(r.result, 'tfont'); } else { S.font = r.result; fontPut(r.result); } window.loadFont && loadFont(); toast(title ? '🅰️ صار خط العناوين (ss01)' : '🅰️ صار خط النصوص'); }; r.readAsDataURL(f);
  };
  let MODE = ls.get('dctv-mode') || (L.paired() ? 'tv' : 'here'), CLOUD = false;
  const paint = () => {
    const live = L.open && L.tv && L.okd;
    bar.querySelector('#wState').textContent = !L.paired() ? '💻 بدون تلفزيون' : live ? '🟢 ' + (L.tvName || 'التلفزيون') : L.open ? (CLOUD ? '☁️ من السحابة · التلفزيون مطفّي' : '⚪ التلفزيون مو متصل') : '⚪ يتصل…';
    bar.querySelector('#wPin').textContent = L.paired() && !L.bad ? '🔗' : '🔗 اربط بالتلفزيون';
    bar.querySelector('#wTv').style.background = MODE === 'tv' ? '#3ddc97' : 'transparent';
    bar.querySelector('#wTv').style.color = MODE === 'tv' ? '#06281b' : 'inherit';
    bar.querySelector('#wHere').style.background = MODE === 'here' ? '#3ddc97' : 'transparent';
    bar.querySelector('#wHere').style.color = MODE === 'here' ? '#06281b' : 'inherit';
  };
  bar.querySelector('#wTv').onclick = () => { MODE = 'tv'; ls.set('dctv-mode', MODE); paint(); };
  bar.querySelector('#wHere').onclick = () => { MODE = 'here'; ls.set('dctv-mode', MODE); paint(); };
  bar.querySelector('#wPin').onclick = async () => {
    await L.pair();   // goes to the TV and comes back paired (or was cancelled)
  };
  L.on('state', paint); paint();

  const toast = t => {
    const d = document.createElement('div'); d.textContent = t; d.setAttribute('dir', 'rtl');
    d.style.cssText = 'position:fixed;left:50%;bottom:80px;transform:translateX(-50%);z-index:2147482500;padding:12px 22px;border-radius:999px;background:rgba(12,17,22,.9);color:#fff;font:600 16px system-ui,"SF Arabic",Tahoma,sans-serif;border:1px solid rgba(255,255,255,.14)';
    document.documentElement.appendChild(d); setTimeout(() => d.remove(), 2600);
  };

  // ---- what the TV knows, in one answer (kept for the next visit, so the page shows even when the TV is off)
  const cover = document.createElement('div');
  cover.style.cssText = 'position:fixed;inset:0;z-index:2147481000;display:grid;place-items:center;background:#0a0e13;color:#cfd8d2;font:600 20px system-ui,"SF Arabic",Tahoma,sans-serif';
  cover.textContent = 'DriveCast TV · يتصل بالتلفزيون…';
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
    keep();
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
  function closePlayer() { if (!player) return; if (player.mvOff) player.mvOff(); const v = player.querySelector('video'); if (v) { v.pause(); v.removeAttribute('src'); v.load(); } if (player.hls) player.hls.destroy(); player.remove(); player = null; }
  const hlsReady = () => window.Hls ? Promise.resolve() : new Promise((ok, no) => { const s = document.createElement('script'); s.src = 'https://cdnjs.cloudflare.com/ajax/libs/hls.js/1.5.15/hls.min.js'; s.onload = ok; s.onerror = no; document.head.appendChild(s); });
  async function playHere(urls, names, i) {
    const p = overlay('<video controls autoplay playsinline style="width:100%;height:100%;background:#000"></video>');
    p.urls = urls; p.names = names; p.i = i;
    // a browser refuses http streams on this https page, and streams that carry no CORS header: those come through DriveCast's
    // server (studio…/tv). Tried straight first (lighter), then through the server, before saying it did not work.
    const VIA = x => 'https://studio.c-p.workers.dev/tv?u=' + encodeURIComponent(x);
    let go = async () => {
      const u = p.urls[p.i], v = p.querySelector('video'), my = p.n = (p.n || 0) + 1;
      p.querySelector('#wName').textContent = (p.i + 1) + ' · ' + (p.names[p.i] || '');
      if (p.hls) { p.hls.destroy(); p.hls = null; }
      const blocked = !DESK && location.protocol === 'https:' && u.startsWith('http:');   // the Windows app has no such wall
      const fail = () => { if (my === p.n) toast('القناة ما اشتغلت — يمكن بثها واقف الحين، جرّب غيرها'); };
      const start = async (src, last) => {
        if (my !== p.n) return;
        if (p.hls) { p.hls.destroy(); p.hls = null; }
        const next = () => last ? fail() : start(VIA(u), true);
        v.onerror = next;
        const isHls = /\.m3u8?(\?|$)/i.test(u) || !/\.(mp4|webm|mp3|aac|ts|mpd)(\?|$)/i.test(u);
        if (isHls && !v.canPlayType('application/vnd.apple.mpegurl')) {
          try {
            await hlsReady(); if (my !== p.n) return;
            // 🎞️ smooth and sharp: a deep buffer, a live point further back, the top quality first; down only on a weak line
            // (the TV's setting «pq» = max: the top quality always)
            const pqMax = (prefs().pq || 'smart') === 'max';
            const h = p.hls = new Hls({ manifestLoadingTimeOut: 12000, fragLoadingTimeOut: 20000, maxBufferLength: 45, maxMaxBufferLength: 90, backBufferLength: 20,
              liveSyncDurationCount: 5, liveMaxLatencyDurationCount: 12, abrEwmaDefaultEstimate: 25e6, abrBandWidthFactor: 0.85, abrBandWidthUpFactor: 0.75, capLevelToPlayerSize: false, startFragPrefetch: true });
            h.on(Hls.Events.MANIFEST_PARSED, () => { const top = h.levels.length - 1; if (top < 0) return; h.startLevel = top; if (pqMax) { h.autoLevelCapping = -1; h.currentLevel = top; } });
            h.loadSource(src); h.attachMedia(v);
            h.on(Hls.Events.ERROR, (e, d) => { if (!d.fatal || p.hls !== h) return; if (d.type === Hls.ErrorTypes.MEDIA_ERROR && !h.rec) { h.rec = 1; return h.recoverMediaError(); } h.destroy(); p.hls = null; next(); });
          } catch (e) { v.src = src; }
        } else v.src = src;
        v.play().catch(() => {});
      };
      start(blocked ? VIA(u) : u, blocked);
    };
    const cb = document.createElement('div'); cb.dir = 'rtl';
    cb.style.cssText = 'position:absolute;left:0;right:0;bottom:0;display:flex;gap:10px;overflow-x:auto;padding:18px 22px 26px;background:linear-gradient(transparent,rgba(0,0,0,.85));transition:opacity .3s;scrollbar-width:none';
    cb.innerHTML = p.names.map((n, k) => `<button data-i="${k}" style="flex:none;border:2px solid transparent;border-radius:14px;padding:12px 18px;background:rgba(255,255,255,.1);color:#fff;font:600 17px system-ui,'SF Arabic',Tahoma;cursor:pointer">${k + 1} · ${String(n || '').replace(/[<&]/g, '')}</button>`).join('');
    cb.onclick = e => { const b = e.target.closest('button'); if (b) { p.i = +b.dataset.i; go(); } };
    p.appendChild(cb);
    let hideT = 0; p.showBar = () => {
      cb.style.opacity = 1; cb.style.pointerEvents = 'auto';
      for (const b of cb.children) { const on = +b.dataset.i === p.i; b.style.background = on ? '#3ddc97' : 'rgba(255,255,255,.1)'; b.style.color = on ? '#06281b' : '#fff'; if (on) b.scrollIntoView({ inline: 'center', block: 'nearest' }); }
      clearTimeout(hideT); hideT = setTimeout(() => { cb.style.opacity = 0; cb.style.pointerEvents = 'none'; }, 4000);
    };
    p.addEventListener('mousemove', p.showBar);
    p.zap = d => { p.i = (p.i + d + p.urls.length) % p.urls.length; go(); };
    const go0 = go; go = async () => { p.showBar(); return go0(); };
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
      p.mvOff(); const main = p.querySelector('video');
      if (n < 2 || p.urls.length < 2) { main.style.display = ''; if (main.paused) go(); return; }
      main.pause(); if (p.hls) { p.hls.destroy(); p.hls = null; } main.style.display = 'none';
      n = Math.min(n, p.urls.length);
      const g = p.mv = document.createElement('div');
      g.style.cssText = `position:absolute;inset:0;display:grid;gap:4px;background:#000;grid-template-columns:repeat(2,1fr);grid-template-rows:repeat(${n > 2 ? 2 : 1},1fr)`;
      for (let k = 0; k < n; k++) {
        const j = (p.i + k) % p.urls.length, t = document.createElement('div');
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
    p.appendChild(gb); p.gridB = gb;
    go();
  }
  function playYt(id) { overlay(`<iframe src="https://www.youtube.com/embed/${encodeURIComponent(id)}?autoplay=1" allow="autoplay; fullscreen; encrypted-media" allowfullscreen style="width:100%;height:100%;border:0"></iframe>`); }
  addEventListener('keydown', e => {
    if (!player) return;
    // ⌨️ the computer's keys: ↑↓ channels, M sound, F full screen, Space pause, 1–9 the list's channel, G 1 → 2 → 4 at once
    const v = player.querySelector('video'), k = e.key.toLowerCase();
    if (e.key === 'Escape') { if (document.fullscreenElement) return; closePlayer(); }
    else if (player.zap && !player.mv && (e.key === 'ArrowUp' || e.key === 'ArrowDown')) player.zap(e.key === 'ArrowUp' ? 1 : -1);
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
  function scanStart(urlsJson, force) {
    if (SCN.running) return false;
    let urls = []; try { urls = JSON.parse(urlsJson) || []; } catch (e) {}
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
    watchFull: (j, i) => { const a = JSON.parse(j); return onTv() ? send('watchFull', [j, i], '📺 يشتغل على التلفزيون') : playHere(a.map(x => x.url), a.map(x => x.name), i); },
    watch: (u, n, i) => onTv() ? send('watch', [u, n, i], '📺 يشتغل على التلفزيون') : playHere(JSON.parse(u), JSON.parse(n), i),
    external: url => open(url, '_blank'),
    prayers: () => S.prayers || '',
    setCity: (a, b, c, d) => send('setCity', [a, b, c, d]).then(() => setTimeout(async () => { try { S.prayers = await L.call('prayers'); window.loadPrayers && loadPrayers(); } catch (e) {} }, 1500)),
    phoneUrl: () => new URL('remote/', location.href).href,
    canOverlay: () => !!S.canOverlay,
    settings: () => send('settings', [], '📺 فتحت إعدادات التلفزيون'),
    board: () => S.board || '',
    saveBoard: j => { S.board = j; if (L.tv && L.okd) send('saveBoard', [j]); else cloudSave(); },
    phrase: () => S.phrase || '',
    font: () => S.font || '',
    titleFont: () => S.titleFont || '',
    fetch: (url, cb) => { getAny(url).then(t => { const f = window[cb]; if (f) f(t); }); },
    prefs: () => S.prefs || '{}',
    setPref: (k, v) => { const p = prefs(); p[k] = v; S.prefs = JSON.stringify(p); if (L.tv && L.okd) send('setPref', [k, String(v)]); else cloudSave(); },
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
})();
