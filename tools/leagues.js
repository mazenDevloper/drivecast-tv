#!/usr/bin/env node
// 📜 leagues.json guard: every league has at least one channel, valid kinds, regexes that compile, a clause that can match.
const fs = require('fs'), path = require('path');
const J = JSON.parse(fs.readFileSync(path.join(__dirname, '../app/src/main/assets/home/leagues.json'), 'utf8'));
const errs = [], KINDS = ['rights', 'network', 'foreign'], FIELDS = ['slug', 'name', 'notName', 'country', 'countryOpt'];
for (const r of J.leagues) {
  const w = `${r.id || '?'} (${r.label})`;
  if (!r.label) errs.push(w + ': no label');
  if (!KINDS.includes(r.kind)) errs.push(w + ': kind must be ' + KINDS.join('|'));
  if (!Array.isArray(r.channels) || !r.channels.length) errs.push(w + ': a league without a channel');
  if (!Array.isArray(r.match) || !r.match.length) errs.push(w + ': no match clause');
  for (const c of r.match || []) for (const [k, v] of Object.entries(c)) {
    if (!FIELDS.includes(k)) errs.push(w + ': unknown field ' + k);
    else if (k !== 'slug') try { new RegExp(v, 'i'); } catch (e) { errs.push(w + ': bad regex in ' + k + ': ' + v); }
  }
}
// no two entries with the same id
const seen = new Set(); for (const r of J.leagues) { if (seen.has(r.id)) errs.push('duplicate id ' + r.id); seen.add(r.id); }
if (errs.length) { console.error(errs.join('\n')); process.exit(1); }
console.log('leagues.json ok: ' + J.leagues.length + ' leagues, every one with a channel');
// 🌐 sources.json guard: addresses that are addresses, patterns that compile
{ const S = JSON.parse(fs.readFileSync(path.join(__dirname, '../app/src/main/assets/home/sources.json'), 'utf8')), bad = [], url = u => /^https?:\/\/[^\s"'<>]+$/.test(u) || bad.push('not an address: ' + u);
  [S.index, ...S.lists, ...S.moved.flat(), ...Object.values(S.direct).flat(), ...S.world.flatMap(x => x.slice(2))].forEach(url); for (const [n, re] of S.names) try { new RegExp(re, 'i'); } catch (e) { bad.push('bad pattern of ' + n); }
  if (!/^\d+(,\d+)*$/.test(S.teams)) bad.push('teams'); if (!/^\d{4}-\d\d-\d\d/.test(S.updated) || !/^\d{4}-\d\d-\d\d/.test(J.updated)) bad.push('updated');
  if (bad.length) { console.error(bad.join('\n')); process.exit(1); } console.log('sources.json ok: ' + S.lists.length + ' lists, ' + Object.keys(S.direct).length + ' channels with direct links'); }
