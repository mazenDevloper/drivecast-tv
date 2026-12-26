#!/usr/bin/env python3
"""🎙 Who commentates today's matches, and on which channel (asked 26 Dec): btolat.com's page of the day, read every 4 hours by the Guide workflow.
   → {"t": made (s), "d": "yyyy-mm-dd" (Cairo), "m": [[home, away, channel, commentator]…]}   (only the matches that name one)
The page puts them in its text, in order: logo (alt «لوجو X»), X, the state and time or score, logo, Y, channel, commentator. Read by that order, not by
the page's classes, so a new look of the page does not break it.   Run: python3 tools/commentators.py out/comm.json"""
import json, re, sys, time, urllib.request
from datetime import datetime, timedelta, timezone
from html.parser import HTMLParser

URL = 'https://www.btolat.com/match-score'
CH = re.compile(r'sport|bein|\bon\b|\btv\b|\bhd\b|\bssc\b|max|alkass|رياضي|سبورت|قناة|تلفزيون|الكأس|الكاس|ثمانية|شاهد|السادسة|الأولى|سريانية|أون|بي ?إ?ن', re.I)
TIME = re.compile(r'\d{1,2}\s*:\s*\d{2}|^\s*\d{1,2}\s*(-\s*\d{1,2})?\s*$|انتهت|لم تبدأ|تأجلت|استراحة|الشوط|جارية|مباشر')
NOT = re.compile(r'الدوري|دوري|كأس|كاس|بطول|أخبار|اخبار|فيديو|ترتيب|مواعيد|مباريات|الكل|انتهت|لم تبدأ|جارية|المزيد|تفاصيل|ودية|تصفيات|سوبر|\d')
NAME = re.compile(r'^[\u0621-\u064a\u0640\u064b-\u0652]+( [\u0621-\u064a\u0640\u064b-\u0652]+){1,4}$')


class P(HTMLParser):
    def __init__(s): super().__init__(convert_charrefs=True); s.t = []; s.skip = 0
    def handle_starttag(s, tag, at):
        if tag in ('script', 'style'): s.skip += 1
        if tag == 'img':
            alt = (dict(at).get('alt') or '').strip()
            if alt.startswith('لوجو'): s.t.append(('L', re.sub(r'\s+', ' ', alt[4:]).strip()))
    def handle_endtag(s, tag):
        if tag in ('script', 'style') and s.skip: s.skip -= 1
    def handle_data(s, d):
        d = re.sub(r'\s+', ' ', d).strip()
        if d and not s.skip: s.t.append(('T', d))


def split(texts):
    """the texts after the away side's name → (channel, commentator)"""
    ch = who = ''
    for x in texts[:4]:
        if not ch:
            if not CH.search(x): return '', ''
            m = re.match(r'^(.*?(?:sports?|max|hd|premium|xtra|tv|الرياضية|سبورت|السادسة|ماكس)(?:\s*\d+)?(?:\s*(?:max|hd|4k))?)\s+([\u0621-\u064a]+(?: [\u0621-\u064a]+){1,3})$', x, re.I)
            if m and not CH.search(m.group(2)) and not NOT.search(m.group(2)): return m.group(1).strip(), m.group(2)   # both in one piece
            ch = x; continue
        if NAME.match(x) and not CH.search(x) and not NOT.search(x): who = x
        break
    return ch, who


def parse(html):
    p = P(); p.feed(html); t = p.t; out = []; k = 0
    logos = [i for i, x in enumerate(t) if x[0] == 'L']
    while k < len(logos) - 1:
        a, b = logos[k], logos[k + 1]; mid = [x[1] for x in t[a + 1:b]]
        if not any(TIME.search(x) for x in mid) or t[a][1] == t[b][1]: k += 1; continue
        end = logos[k + 2] if k + 2 < len(logos) else min(len(t), b + 12)
        rest = [x[1] for x in t[b + 1:end]]
        if rest and (rest[0] == t[b][1] or t[b][1] in rest[0] or rest[0] in t[b][1]): rest = rest[1:]
        ch, who = split(rest)
        if ch and who: out.append([t[a][1], t[b][1], ch, who])
        k += 2
    return out


if __name__ == '__main__':
    html = urllib.request.urlopen(urllib.request.Request(URL, headers={'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/126 Safari/537.36', 'Accept-Language': 'ar'}), timeout=30).read().decode('utf-8', 'replace')
    rows = parse(html)
    assert rows, 'no commentator read (the page changed, or no match today)'
    json.dump({'t': int(time.time()), 'd': datetime.now(timezone(timedelta(hours=2))).strftime('%Y-%m-%d'), 'm': rows}, open(sys.argv[1], 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    print(len(rows), 'matches:', rows[:3])
