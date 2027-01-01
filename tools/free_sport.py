#!/usr/bin/env python3
"""⚽ (1 Jan 2027: «samsungtvplus_all… خاصة بالقنوات الرياضية فقط») the free sports channels of Samsung TV Plus, out of its public list of 5,000, as one short list for «قوائمي».
Each is opened once from here, slowly, and only what opens without a lock (DRM) is kept, by its broadcaster's own address (the list's go through a redirect that refuses a TV which checks many at once).
No account is in any of them. Result: branch «lists», sport.m3u"""
import re, sys, time, urllib.error, urllib.parse, urllib.request
SRC = 'https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/samsungtvplus_all.m3u'
UA = 'Mozilla/5.0 (Linux; Android 14; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36'
# group → the channels: «name in the list[/another writing] [> the name to show]». One whose name is another channel's too (FOX Sports 1, beIN Xtra 1, the UK's Premier Sports) is shown under a name of its own: a match is never opened on it
WANT = {
 '⚽ كرة قدم': 'FIFA+/FIFA +;FIFA+ Women;UEFA Champions League > UEFA Champions League FAST;CBS Sports Golazo Network;GFN Football;Sportitalia;Solocalcio;INTER 24/7;Real Madrid TV;Juventus Play;Bundesliga > Bundesliga FAST;Scottish Professional Football League;Sportdigital Free;Ligue 1 TV;DFB Play TV',
 '🎾 تنس وبادل': 'Tennis+;SuperTennis;Tennis TV;Tennis Channel;Padel Time TV;MyPadel TV',
 '🏎️ محركات': 'Red Bull TV;Red Bull TV Motorsport;MotorRacing/Motor Racing > Motor Racing;MAVTV Motorsports Network;NASCAR Channel',
 '🏅 منوعة': "WedoTV Sports/wedotv Sports;World of Freesports - WoF > World of Freesports;More than Sports TV;Trace Sports Stars/TRACE Sport Stars/Trace Sport Stars;Sportface;Women's Sports Network;Womens Sport Channel;Unbeaten Sports Channel;Team USA TV;Stadium;CBS Sports HQ;NBC Sports NOW;FOX Sports > FOX Sports USA FAST;beIN SPORTS XTRA > beIN XTRA USA FAST;talkSPORT;Sports Live;Premier Sports > Premier Sports PH 1;Premier Sports 2 > Premier Sports PH 2;Strongman Champions League",
 '🏀 أمريكية': 'The NBA Channel;NFL Channel;MLB Channel',
 '🥊 قتال': 'UFC;TNA Wrestling;WWE Superstar Central;One Championship TV',
 '🏉 رجبي وكريكت': 'RugbyPass TV;Rugby Challenge;Cricket Gold;Willow Sports',
 '⛳ جولف وخيل وبلياردو': 'Golf Network;Golf Life;GolfPass;Racing TV Play;Billiard TV',
}
NEAR = ['AE', 'SA', 'EG', 'United Kingdom', 'IE', 'Italy', 'Germany', 'NL', 'France', 'Spain', 'Sweden', 'India', 'Australia', 'United States']   # the country's edition nearest to Oman first

def get(u, n=400000):
    r = urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': UA}), timeout=15); return r.geturl(), r.read(n)

class Stay(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a): return None
STAY = urllib.request.build_opener(Stay)

def own(u):
    """where the list's address leads (one at a time, never hurried: 429 is waited out)"""
    for _ in range(3):
        time.sleep(3.2)
        try: STAY.open(urllib.request.Request(u, headers={'User-Agent': UA}), timeout=15); return ''
        except urllib.error.HTTPError as e:
            if e.code in (301, 302, 303, 307, 308): return e.headers.get('location', '')
            if e.code != 429: return ''
            a = e.headers.get('retry-after') or ''; time.sleep(min(60, int(a)) if a.isdigit() else 30)
        except Exception: return ''
    return ''

def opens(u):
    """'' when its picture comes: its list, one of its qualities and a piece of it, with no lock on them; else why not"""
    try:
        f, b = get(u); t = b.decode('utf8', 'ignore')
        if '#EXTM3U' not in t: return 'not a stream'
        if '#EXT-X-STREAM-INF' in t:
            f, b = get(urllib.parse.urljoin(f, next(l for l in t.splitlines() if l and not l.startswith('#')))); t += b.decode('utf8', 'ignore'); v = b.decode('utf8', 'ignore')
        else: v = t
        if re.search(r'SAMPLE-AES|widevine|KEYFORMAT="(?!identity)', t, re.I): return 'locked'
        seg = [l for l in v.splitlines() if l and not l.startswith('#')]; return '' if seg and len(get(urllib.parse.urljoin(f, seg[-1]), 60000)[1]) > 2000 else 'empty'
    except urllib.error.HTTPError as e: return 'HTTP %d' % e.code
    except Exception as e: return type(e).__name__

def main(out):
    L = get(SRC, 12000000)[1].decode('utf8', 'ignore').splitlines(); by = {}
    for i, l in enumerate(L[:-1]):
        if l.startswith('#EXTINF'):
            a = dict(re.findall(r'([\w-]+)="([^"]*)"', l)); by.setdefault(l.rsplit(',', 1)[-1].strip(), []).append((a.get('group-title', ''), a.get('tvg-logo', ''), L[i + 1].strip()))
    rows, n = ['#EXTM3U'], 0
    for g, names in WANT.items():
        for w in names.split(';'):
            src, _, show = (x.strip() for x in w.partition('>')); ways = [x.strip() for x in src.split('/')] if src not in by else [src]; show = show or ways[0]
            l = sorted((c for x in ways for c in by.get(x, [])), key=lambda c: NEAR.index(c[0]) if c[0] in NEAR else 99); said = [] if l else ['not in the list']
            for cc, logo, u in l[:3]:
                d = own(u); e = opens(d) if d.startswith('http') else 'no address'; said.append('%s %s' % (cc, e or 'OK'))
                if not e: rows += ['#EXTINF:-1 tvg-logo="%s" group-title="%s",%s' % (logo, g, show), d]; n += 1; break
            print('%s · %s: %s' % (g, show, ' | '.join(said)), flush=True)
    print('%d channels' % n)
    if n < 20: sys.exit('too few: the last list stays')
    open(out, 'w', encoding='utf8').write('\n'.join(rows) + '\n')

if __name__ == '__main__': main(sys.argv[1])
