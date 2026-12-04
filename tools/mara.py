#!/usr/bin/env python3
"""Salalah's prayer times from the Ministry of Awqaf's calendar (mara.gov.om, CityID 56): this month and the next two.
   → {"yyyy-mm-dd": [fajr, sunrise, dhuhr, asr, maghrib, isha]} in 24-hour "HH:MM", for the web version (the TV reads the site itself).
Run: python3 tools/mara.py out/mara.json   (the Guide workflow, every 4 hours)"""
import datetime, json, re, sys, urllib.parse, urllib.request

URL = 'https://www.mara.gov.om/arabic/calendar_page2.asp'
ROW = re.compile(r'(\d{1,2})/(\d{1,2})/(\d{4})((?:\s+\d{1,2}:\d\d){6})')


def parse(html):
    out = {}
    for d, m, y, ts in ROW.findall(re.sub(r'<[^>]*>', ' ', html)):
        t = ts.split()
        for i in range(3, 6):   # the page writes asr, maghrib and isha in 12-hour time
            h, mm = t[i].split(':')
            if int(h) < 12: t[i] = f'{int(h) + 12:02d}:{mm}'
        out[f'{y}-{int(m):02d}-{int(d):02d}'] = [x.zfill(5) for x in t]
    return out


def month(y, m):
    body = urllib.parse.urlencode({'year': y, 'month': m, 'CityID': 56}).encode()
    return urllib.request.urlopen(urllib.request.Request(URL, body, {'User-Agent': 'Mozilla/5.0'}), timeout=30).read().decode('utf-8', 'replace')


if __name__ == '__main__':
    t = datetime.date.today()
    days = {}
    for k in range(3):
        y, m = t.year + (t.month - 1 + k) // 12, (t.month - 1 + k) % 12 + 1
        rows = parse(month(y, m))
        assert len(rows) >= 28, f'{y}-{m}: {len(rows)} days'
        days.update(rows)
    json.dump(days, open(sys.argv[1], 'w'), separators=(',', ':'))
    print(len(days), 'days')
