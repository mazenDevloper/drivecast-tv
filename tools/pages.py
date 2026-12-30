#!/usr/bin/env python3
"""an episode Shahid gives free, for the test on the emulator (asked of its public catalogue)"""
import json, urllib.parse, urllib.request
UA = {'User-Agent': 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131.0 Safari/537.36'}
def get(u):
    try: return json.load(urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=20))
    except Exception as e: print('no', u[:90], e); return {}
q = lambda o: urllib.parse.quote(json.dumps(o)); ep = ''
for pg in range(3):
    d = get('https://api3.shahid.net/proxy/v2.1/product/filter?filter=' + q({'pageNumber': pg, 'pageSize': 50, 'productType': 'SHOW', 'productSubType': 'SERIES', 'sorts': [{'order': 'DESC', 'type': 'SORTDATE'}]}) + '&language=ar&country=OM')
    for x in ((d.get('productList') or {}).get('products') or []):
        pl = next((str(p.get('id')) for p in ((x.get('season') or {}).get('playlists') or []) if p.get('type') == 'EPISODE'), '')
        if not pl: continue
        e = get('https://api3.shahid.net/proxy/v2.1/product/playlist?request=' + q({'playListId': pl, 'pageNumber': 0, 'pageSize': 5, 'sorts': [{'order': 'ASC', 'type': 'SORTDATE'}]}) + '&language=ar&country=OM')
        for y in ((e.get('productList') or {}).get('products') or []):
            if any(p.get('type') == 'AVOD' for p in (y.get('pricingPlans') or [])): ep = 'https://shahid.mbc.net/ar/player/episodes/x/id-' + str(y.get('id')); print('free:', x.get('title'), y.get('number'), ep); break
        if ep: break
    if ep: break
open('episode.txt', 'w').write(ep); print('episode:', ep)
