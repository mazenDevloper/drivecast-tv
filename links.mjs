// the official YouTube channels' «Live» tab, as the TV reads it (public pages)
import fs from 'fs'; fs.mkdirSync('out', { recursive: true });
const UA = { 'user-agent': 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36', 'accept-language': 'ar,en;q=0.8', cookie: 'CONSENT=YES+1; SOCS=CAI' };
for (const [n, h] of [['ad', 'channel/UCF8Fpc7bPHC8Jrflci-mUiQ'], ['alkass', '@AlkassTVSports'], ['dubai', 'channel/UCmJr9VRnC8Q1TCIrf2G8bcg']]) { const r = await fetch(`https://www.youtube.com/${h}/streams?hl=ar&t=1`, { headers: UA }), t = await r.text(); fs.writeFileSync(`out/${n}.html`, t); console.log(n, r.status, t.length); }
