#!/usr/bin/env python3
"""🎙 Who commentates today's and tomorrow's matches, and on which channel (asked 26 Dec): kooora.com's daily «جدول مباريات اليوم … القنوات الناقلة
والمعلقين» (out the afternoon before; its robots.txt leaves every page open), read every 4 hours by the Guide workflow.
   → {"t": made (s), "d": "yyyy-mm-dd" (Muscat), "m": [[home, away, channel, commentator]…]}   ("" = not named; the channels are the matches' carriers in the app)
Found in the site's «القنوات الناقلة» section, else in its news sitemap; read from its tables by their column heads (المباراة · القنوات · التعليق), not by the
page's classes.   Run: python3 tools/commentators.py out/comm.json"""
import json, re, sys, time, urllib.parse, urllib.request
from datetime import datetime, timedelta, timezone
from html.parser import HTMLParser

SITE = 'https://www.kooora.com'
FROM = [SITE + '/' + urllib.parse.quote('القنوات-الناقلة') + '/1g5ur1rolvxsy10zop276pqcmi', SITE + '/sitemap/google-news.xml']
MONTHS = ['يناير', 'فبراير', 'مارس', 'ابريل', 'مايو', 'يونيو', 'يوليو', 'اغسطس', 'سبتمبر', 'اكتوبر', 'نوفمبر', 'ديسمبر']


def get(u):
    r = urllib.request.Request(u, headers={'User-Agent': 'DriveCastTV-guide/1.0 (+https://github.com/mazenDevloper/drivecast-tv)', 'Accept-Language': 'ar'})
    return urllib.request.urlopen(r, timeout=30).read().decode('utf-8', 'replace')


def fold(s): return re.sub(r'[\u064b-\u0655\u0640]', '', s).replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')


def links(text, day):
    """the day's schedule among a page's links"""
    want = re.compile(rf'(?<!\d)0?{day.day}-{MONTHS[day.month - 1]}-{day.year}'); out = []
    for u in re.findall(r'(?:https?://(?:www\.)?kooora\.com)?/[^\s"\'<>\\]+?/blt[0-9a-f]{12,}', text):
        p = fold(urllib.parse.unquote(u))
        if 'جدول-مباريات' in p and want.search(p):
            path = urllib.parse.quote(urllib.parse.unquote(re.sub(r'^https?://[^/]+', '', u)))
            if SITE + path not in out: out.append(SITE + path)
    return out


class T(HTMLParser):
    def __init__(s): super().__init__(convert_charrefs=True); s.tables = []; s.row = None; s.cell = None
    def handle_starttag(s, t, a):
        if t == 'table': s.tables.append([])
        elif t == 'tr' and s.tables: s.row = []; s.tables[-1].append(s.row)
        elif t in ('td', 'th') and s.row is not None: s.cell = []
    def handle_endtag(s, t):
        if t in ('td', 'th') and s.cell is not None: s.row.append(re.sub(r'\s+', ' ', ' '.join(s.cell)).strip()); s.cell = None
        elif t == 'tr': s.row = None
    def handle_data(s, d):
        if s.cell is not None: s.cell.append(d)


def parse(html):
    p = T(); p.feed(html); out = []
    for t in p.tables:
        rows = [r for r in t if r]
        if len(rows) < 2: continue
        h = [fold(x) for x in rows[0]]; col = lambda *w: next((i for i, x in enumerate(h) if any(y in x for y in w)), None)
        m, c, w = col('المبارا'), col('القن', 'الناقل'), col('تعليق', 'المعلق')
        if m is None or (w is None and c is None): continue
        for r in rows[1:]:
            if len(r) <= m: continue
            ab = [x.strip() for x in re.split(r'\s+(?:-|–|—|×|x|X|ضد|vs\.?)\s+', r[m]) if x.strip()]; who = re.sub(r'^(?:المعلق|بتعليق|تعليق)\s*:?\s*', '', r[w] if w is not None and w < len(r) else '').strip(); ch = r[c].strip() if c is not None and c < len(r) else ''
            if not re.search(r'[\u0621-\u064a]{2,}', who) or re.search(r'يحدد|يعلن|غير|لم ', who): who = ''
            if not re.search(r'[\u0621-\u064aA-Za-z]{2,}', ch) or re.search(r'يحدد|يعلن|غير|لا (?:توجد|يوجد)|لم ', ch): ch = ''
            if len(ab) == 2 and (who or ch): out.append([ab[0], ab[1], ch, who])   # (a channel alone is kept too: it carries the match)
    return out


if __name__ == '__main__':
    now = datetime.now(timezone(timedelta(hours=4))); rows, seen, pages = [], set(), {}
    for day in (now, now + timedelta(days=1)):
        for src in FROM:
            if src not in pages:
                try: pages[src] = get(src)
                except Exception as e: print('::warning::', src, e); pages[src] = ''
            u = links(pages[src], day)
            if not u: continue
            for x in parse(get(u[0])):
                k = (x[0], x[1], x[2])
                if k not in seen: seen.add(k); rows.append(x)
            print(day.date(), urllib.parse.unquote(u[0])[-90:]); break
        else: print(day.date(), 'no schedule yet')
    assert any(x[3] for x in rows), 'no commentator read'
    json.dump({'t': int(time.time()), 'd': now.strftime('%Y-%m-%d'), 'm': rows}, open(sys.argv[1], 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    print(len(rows), 'matches,', sum(1 for x in rows if x[3]), 'with a commentator:', rows[:4])
