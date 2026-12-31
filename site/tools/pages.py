#!/usr/bin/env python3
"""an episode Shahid gives free (episode.txt), and the first ones of three series with their posters, as DriveCast TV hands them (episodes.json; the third of the list is one kept for subscribers), for the tests on the emulator (asked of its public catalogue)"""
import json, urllib.parse, urllib.request
UA = {'User-Agent': 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131.0 Safari/537.36'}
def get(u):
    try: return json.load(urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=20))
    except Exception as e: print('no', u[:90], e); return {}
C = 'US'   # (the test's own country: what is free there is what can be played there)
q = lambda o: urllib.parse.quote(json.dumps(o)); ep = ''; many = []; vip = []
free = lambda y: any(p.get('type') == 'AVOD' for p in (y.get('pricingPlans') or [])); u = lambda y: 'https://shahid.mbc.net/ar/player/episodes/x/id-' + str(y.get('id'))
for pg in range(4):
    d = get('https://api3.shahid.net/proxy/v2.1/product/filter?filter=' + q({'pageNumber': pg, 'pageSize': 50, 'productType': 'SHOW', 'productSubType': 'SERIES', 'sorts': [{'order': 'DESC', 'type': 'SORTDATE'}]}) + '&language=ar&country=' + C)
    for x in ((d.get('productList') or {}).get('products') or []):
        pl = next((str(p.get('id')) for p in ((x.get('season') or {}).get('playlists') or []) if p.get('type') == 'EPISODE'), '')
        if not pl: continue
        e = get('https://api3.shahid.net/proxy/v2.1/product/playlist?request=' + q({'playListId': pl, 'pageNumber': 0, 'pageSize': 5, 'sorts': [{'order': 'ASC', 'type': 'SORTDATE'}]}) + '&language=ar&country=' + C)
        l = (e.get('productList') or {}).get('products') or []
        if not l or not free(l[0]): continue
        if not ep: ep = u(l[0])
        im = str((x.get('image') or {}).get('posterImage') or x.get('thumbnailImage') or '').replace('{height}', '900').replace('{width}', '600').replace('{croppingPoint}', '').replace('{type}', 'avif'); t = str(x.get('title')).replace("'", ' ').replace('"', ' '); it = lambda y: {'url': u(y) + '#dcsite', 'name': t + ' · ح' + str(y.get('number')), 'logo': im, 'vod': 1, 'group': t, 'st': 0}
        if not vip: vip = [it(y) for y in l[1:] if not free(y)][:1]
        many.append(it(l[0])); print('series:', t, 'free' , sum(map(free, l)), 'of', len(l), u(l[0]))
        if len(many) == 3: break
    if len(many) == 3: break
open('episode.txt', 'w').write(ep); print('episode:', ep); open('episodes.json', 'w', encoding='utf-8').write(json.dumps(many[:2] + vip + many[2:], ensure_ascii=False))
