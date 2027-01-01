import subprocess, os, concurrent.futures as cf, datetime as D
os.makedirs('out', exist_ok=True); UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Safari/537.36'
L = [('varzish', 'http://185.121.1.163:8083/VarzishTV/index.m3u8'), ('futbol', 'http://185.121.1.163:8083/FootballHD/index.m3u8'), ('futbol-2', 'https://live.teleradiocom.tj/8/3m.m3u8')]
def one(a):
    n, u = a; ok = []
    for k, ss in enumerate((3, 45)):
        try: subprocess.run(['ffmpeg', '-v', 'error', '-y', '-user_agent', UA, '-rw_timeout', '15000000', '-i', u, '-ss', str(ss), '-frames:v', '1', '-vf', 'scale=640:360', f'out/{n}-{k}.jpg'], capture_output=True, timeout=110)
        except Exception: pass
        ok.append(os.path.exists(f'out/{n}-{k}.jpg'))
    return n, ok
with cf.ThreadPoolExecutor(5) as ex: R = list(ex.map(one, L))
open('out/report.md', 'w').write('\n'.join(f'- {n} {ok}' for n, ok in R) + '\n' + str(D.datetime.utcnow()) + ' UTC\n')
