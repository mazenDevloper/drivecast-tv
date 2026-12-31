/* DriveCast web — the lists' work, off the page's thread (a Web Worker; run in the page itself where there is none).
   An M3U of any size becomes a small text: "#EXTM3U DCW1", its links' common starts (P), its groups (\u0001 name, kind, count), then a line a channel:
   name TAB logo TAB start TAB rest. The page asks for a group when it comes near the screen, never for the whole list. ES5: old TV browsers read it. */
(function (root) {
  var L = {};   // list id → { t: text, g: [{ n, k, c, a, z }], p: [] }
  var VOD = /\.(mp4|mkv|avi|mov|m4v|wmv|flv)(\?|$)|\/(movie|movies|series|vod)\//i;
  function clean(s) { return String(s || '').replace(/[\t\r\n]+/g, ' ').trim(); }
  function ar2n(s) { return s.replace(/[٠-٩]/g, function (d) { return '٠١٢٣٤٥٦٧٨٩'.indexOf(d); }); }
  function ep(name) {
    var n = ar2n(name).replace(/[_.]+/g, ' ').replace(/\s+/g, ' ').trim(), m, t, e, s = 1, x;
    if ((m = /^(.*?)[\s\-:|]*\bS(\d{1,2}) ?E(\d{1,4})\b/i.exec(n))) { t = m[1]; s = +m[2]; e = +m[3]; }
    else if ((m = /^(.*?)[\s\-:|]*(?:الحلقة|الحلقه|حلقة|حلقه|episode|ep)\s*(\d+)/i.exec(n))) { t = m[1]; e = +m[2]; }
    else return null;
    if ((x = /(?:الموسم|موسم|الجزء|جزء|season)\s*(\d+)/i.exec(n))) { s = +x[1]; t = t.replace(/(?:الموسم|موسم|الجزء|جزء|season)\s*\d+/i, ''); }
    t = t.replace(/^\s*مسلسل\s+/, '').replace(/\b(hd|fhd|uhd|4k|1080p?|720p?)\b/ig, '').replace(/[\s\-:|،,]+$/, '').trim();
    return t.length > 1 && e ? { t: t, s: s, e: e } : null;
  }
  function norm(s) { return ar2n(String(s || '').toLowerCase()).replace(/[\u064b-\u0655\u0640]/g, '').replace(/[أإآ]/g, 'ا').replace(/ى/g, 'ي').replace(/ة/g, 'ه').replace(/\b(fhd|uhd|hd|sd|4k|hevc|h265|raw|vip)\b/g, ' ').replace(/([a-z])(\d)/g, '$1 $2').replace(/[^a-z0-9\u0621-\u064a]+/g, ' ').trim(); }
  /** M3U text → the small text (live first, then films, then series; cut at `max` characters) */
  function compact(text, max) {
    var i = 0, z = text.length, inf = null, gx = {}, gs = [], ps = [], px = {}, total = 0, m, l, e, grp = '';
    function group(n, k) { var q = k + n, g = gx[q]; if (!g) { g = gx[q] = { n: n, k: k, l: [], z: 0 }; gs.push(g); } return g; }
    if (/^\s*#EXTM3U/.test(text) && /#EXT-X-(STREAM-INF|TARGETDURATION|MEDIA-SEQUENCE)/.test(text.slice(0, 6000))) return { hls: 1 };
    while (i < z) {
      e = text.indexOf('\n', i); if (e < 0) e = z; l = text.slice(i, e).trim(); i = e + 1; if (!l) continue;
      if (l.charAt(0) === '#') { if (l.slice(0, 7) === '#EXTINF') inf = l; else if (l.slice(0, 8) === '#EXTGRP:') grp = clean(l.slice(8)); continue; }
      if ((m = /\/tv\?u=(https?%3A[^&\s]+)/i.exec(l))) try { l = decodeURIComponent(m[1]); } catch (x) {}   // (a list read through the relay: its links as they were)
      if (!/^https?:\/\//i.test(l)) { inf = null; continue; }
      var q = inf || '', name = clean(q.slice(q.lastIndexOf(',') + 1)) || clean(l.split('/').pop()), g0 = (m = /group-title="([^"]*)"/.exec(q)) && clean(m[1]) || grp || 'قنوات', logo = (m = /tvg-logo="([^"]*)"/.exec(q)) ? clean(m[1]) : '';
      inf = null; grp = '';
      l = l.replace(/(\/live\/[^\/\s]+\/[^\/\s]+\/\d+)\.ts$/, '$1.m3u8');
      var k = 'l', it = VOD.test(l) ? ep(name) : null; if (VOD.test(l)) k = it || /\/series\//i.test(l) ? 's' : 'm';
      var cut = l.lastIndexOf('/') + 1, p = l.slice(0, cut), pi = px[p]; if (pi === undefined) { if (ps.length < 4000) { pi = px[p] = ps.length; ps.push(p); } else { pi = -1; } }
      var g = group(k === 's' && it ? it.t : g0, k), line = (k === 's' && it ? it.s + ':' + it.e : name) + '\t' + logo + '\t' + (pi < 0 ? '' : pi) + '\t' + (pi < 0 ? l : l.slice(cut));
      g.l.push([line, k === 's' && it ? it.s * 1e4 + it.e : 0]); g.z += line.length + 1; total++;
    }
    var out = ['#EXTM3U DCW1'], size = 20, cnt = { l: 0, m: 0, s: 0 }, body = [];
    for (i = 0; i < ps.length; i++) size += ps[i].length + 3;
    ['l', 'm', 's'].forEach(function (k) { gs.forEach(function (g) {
      if (g.k !== k || size + g.z + g.n.length + 40 > max) return; size += g.z + g.n.length + 40; if (k === 's') g.l.sort(function (a, b) { return a[1] - b[1]; });
      var t = g.l.map(function (x) { return x[0]; }).join('\n') + '\n'; body.push('\u0001\t' + g.n + '\t' + k + '\t' + g.l.length + '\n' + t); cnt[k] += k === 's' ? 1 : g.l.length; }); });
    return { t: out.join('') + '\nP\t' + ps.join('\nP\t') + '\n' + body.join(''), c: cnt, total: total };
  }
  function index(id, t) {
    var o = { t: t, g: [], p: [] }, i = t.indexOf('\n') + 1, e, l, f;
    while (i < t.length) {
      e = t.indexOf('\n', i); if (e < 0) break; l = t.slice(i, e);
      if (l.charAt(0) === 'P') { o.p.push(l.slice(2)); i = e + 1; continue; }
      if (l.charAt(0) !== '\u0001') { i = e + 1; continue; } f = l.split('\t'); var z = t.indexOf('\n\u0001\t', e); z = z < 0 ? t.length : z + 1; o.g.push({ n: f[1], k: f[2], c: +f[3], a: e + 1, z: z - e - 1 }); i = z;
    }
    L[id] = o; return o.g.map(function (g) { return [g.n, g.k, g.c]; });
  }
  function item(o, line) { var f = line.split('\t'); return [f[0], f[1], f[2] === '' ? f[3] : o.p[+f[2]] + f[3]]; }
  function group(id, gi) { var o = L[id], g = o && o.g[gi]; if (!g) return []; var a = o.t.substr(g.a, g.z).split('\n'), r = []; for (var i = 0; i < a.length; i++) if (a[i]) r.push(item(o, a[i])); return r; }
  /** names with every word asked for: live channels, then films and series (a series once) */
  function find(q, max) {
    var w = norm(q).split(' ').filter(Boolean), live = [], vod = []; if (!w.length) return { l: live, v: vod };
    function hit(n) { n = norm(n); for (var j = 0; j < w.length; j++) if (n.indexOf(w[j]) < 0) return false; return true; }
    for (var id in L) { var o = L[id]; for (var gi = 0; gi < o.g.length; gi++) { var g = o.g[gi];
      if (g.k === 's') { if (vod.length < max && hit(g.n)) vod.push({ s: 1, id: id, g: gi, n: g.n, c: g.c }); continue; }
      var to = g.k === 'l' ? live : vod; if (to.length >= max) continue; var i = g.a, z = g.a + g.z, e;
      while (i < z && to.length < max) { e = o.t.indexOf('\n', i); if (e < 0 || e > z) e = z; var tb = o.t.indexOf('\t', i); if (tb > 0 && tb < e && hit(o.t.slice(i, tb))) to.push(item(o, o.t.slice(i, e))); i = e + 1; } } }
    return { l: live, v: vod };
  }
  /** the same channel in every list, by its name (the quality words aside): its spare sources */
  function same(name, not) {
    var k = norm(name), r = []; if (!k) return r;
    for (var id in L) { var o = L[id]; for (var gi = 0; gi < o.g.length && r.length < 8; gi++) { var g = o.g[gi]; if (g.k !== 'l') continue; var i = g.a, z = g.a + g.z, e;
      while (i < z && r.length < 8) { e = o.t.indexOf('\n', i); if (e < 0 || e > z) e = z; var tb = o.t.indexOf('\t', i), n = o.t.slice(i, tb); if (Math.abs(n.length - name.length) < 14 && norm(n) === k) { var u = item(o, o.t.slice(i, e))[2]; if (u !== not && r.indexOf(u) < 0) r.push(u); } i = e + 1; } } }
    return r;
  }
  var F = { groups: function (id) { return L[id] ? L[id].g : []; }, compact: compact, index: index, group: group, find: find, same: same, drop: function (id) { delete L[id]; return 1; } };
  if (typeof document === 'undefined') root.onmessage = function (e) { var d = e.data, r, x; try { r = F[d.f].apply(null, d.a); } catch (er) { x = String(er && er.message || er); } root.postMessage({ i: d.i, r: r, x: x }); };
  else root.DCW_F = F;
})(this);
