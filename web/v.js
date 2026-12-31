// 🔢 the version's number in the web edition's bar, and the way between versions: /w/ is the newest, /v/466/ and the others are as they were that day (web/versions.py)
(function () {
  var m = /\/v\/(\d+)\//.exec(location.pathname), N = m ? +m[1] : 0, base = location.pathname.replace(/\/(?:w|v\/\d+)\/.*$/, '/'), L = [], q = location.search;
  // 🪑 one person, one connection: the versions before 471 asked the account's channels by themselves (the daily check). Here that check stays off in all of them
  if (N && N < 471) { var T; Object.defineProperty(window, 'TV', { configurable: true, get: function () { return T; }, set: function (v) { if (v) { v.scanStart = function () { return false; }; v.kick = function (j, cb) { setTimeout(function () { window[cb] && window[cb]({}); }, 50); }; } T = v; } }); }
  var link = function (n) { return n ? base + 'v/' + n + '/' + q : base + 'w/' + q; }, day = function (d) { var x = new Date(d.replace(' ', 'T')), t = isNaN(x) ? d : x.toLocaleDateString('ar', { day: 'numeric', month: 'long' }) + ' ' + d.slice(11); return t; };
  function list() {
    var o = document.getElementById('wVers'); if (o) return o.remove(); o = document.createElement('div'); o.id = 'wVers'; o.dir = 'rtl';
    o.style.cssText = 'position:fixed;left:14px;bottom:70px;z-index:2147482001;width:330px;max-width:calc(100vw - 28px);max-height:60vh;overflow:auto;padding:12px;border-radius:22px;background:#10161c;border:1px solid rgba(255,255,255,.16);font:600 15px system-ui,-apple-system,Tahoma,sans-serif;color:#f4f1ea;box-shadow:0 14px 40px rgba(0,0,0,.5)';
    o.innerHTML = '<div style="padding:4px 6px 10px;font-size:17px">نسخ الموقع</div>'; var row = function (n, t, s) {
      var on = n === N, d = document.createElement('div'); d.style.cssText = 'display:flex;gap:6px;margin:4px 0'; var a = document.createElement('a'); a.href = link(n); a.style.cssText = 'flex:1;padding:11px 14px;border-radius:14px;text-decoration:none;color:' + (on ? '#06281b' : 'inherit') + ';background:' + (on ? '#3ddc97' : 'rgba(255,255,255,.07)'); a.innerHTML = t + '<small style="display:block;opacity:.7;font-weight:400">' + s + '</small>';
      var c = document.createElement('button'); c.textContent = '🔗'; c.title = 'انسخ الرابط'; c.style.cssText = 'border:0;border-radius:14px;padding:0 13px;background:rgba(255,255,255,.07);color:inherit;font:inherit;cursor:pointer'; c.onclick = function () { var u = location.origin + link(n).split('?')[0]; (navigator.clipboard ? navigator.clipboard.writeText(u) : Promise.reject()).then(function () { c.textContent = '✅'; }, function () { prompt('الرابط', u); }); }; d.appendChild(a); d.appendChild(c); o.appendChild(d); };
    row(0, 'الأحدث' + (L[0] ? ' · ' + L[0].n : ''), 'تتحدث من نفسها'); L.forEach(function (x) { row(x.n, 'النسخة ' + x.n, day(x.d)); }); document.documentElement.appendChild(o);
    setTimeout(function () { document.addEventListener('click', function f(e) { if (!o.contains(e.target)) { o.remove(); document.removeEventListener('click', f, true); } }, true); }, 0);
  }
  function put() {
    var a = document.getElementById('wAdd'); if (!a) return setTimeout(put, 400); if (document.getElementById('wVer')) return; var cur = L.filter(function (x) { return x.s === (window.DCV || ''); })[0] || L[0], b = document.createElement('button'); b.id = 'wVer'; b.style.cssText = a.style.cssText; b.style.background = N ? '#ffb020' : 'rgba(255,255,255,.08)'; b.style.color = N ? '#2b1a00' : 'inherit'; b.textContent = '🔢 ' + (N ? 'نسخة ' + N : 'نسخة ' + (cur ? cur.n : 'الأحدث')); b.onclick = function (e) { e.stopPropagation(); list(); }; a.parentNode.appendChild(b);
  }
  fetch(base + 'v/versions.json?t=' + Date.now(), { cache: 'no-store' }).then(function (r) { return r.ok ? r.json() : []; }).then(function (l) { L = l || []; }, function () {}).then(put);
})();
