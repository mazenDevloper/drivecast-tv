// «Stay signed in», on this TV: some sites remember their visitor only until the browser is closed, and a TV closes its apps whenever it needs their memory, so he would have to sign in again every
// evening (1 Jan: «ربطت 4 حسابات»). What the sites he links keep so is kept here for half a year, in the engine's own store and nowhere else. The page says which site it is; nothing is read for anything else
const kept = new Set(), YEAR = 180 * 86400;
const mine = d => { d = String(d || '').replace(/^\./, ''); for (const h of kept) if (d === h || d.endsWith('.' + h)) return true; return false; };
const stay = c => { if (!c.session || !mine(c.domain)) return; const o = { url: 'http' + (c.secure ? 's' : '') + '://' + c.domain.replace(/^\./, '') + (c.path || '/'), name: c.name, value: c.value, path: c.path, secure: c.secure, httpOnly: c.httpOnly, sameSite: c.sameSite, storeId: c.storeId, expirationDate: Math.floor(Date.now() / 1000) + YEAR };
  if (!c.hostOnly) o.domain = c.domain; if (c.partitionKey) o.partitionKey = c.partitionKey; if (c.firstPartyDomain) o.firstPartyDomain = c.firstPartyDomain; browser.cookies.set(o).catch(() => {}); };
browser.cookies.onChanged.addListener(e => { if (!e.removed) stay(e.cookie); });
browser.runtime.onMessage.addListener(async m => { const h = m && m.keep; if (!h || !/^[a-z0-9.-]+$/i.test(h)) return; kept.add(h); for (const c of await browser.cookies.getAll({ domain: h }).catch(() => [])) stay(c); });
