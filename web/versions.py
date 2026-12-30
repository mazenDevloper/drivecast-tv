#!/usr/bin/env python3
"""🔢 (30 Dec: «أضف رابط ورقم النسخة للتنقل بين النسخ مثلا 466») the web edition's earlier versions, each at its own link: _site/v/466/ …
Each is built from its own commit by its own web/build.py; web/v.js puts the number in the bar and moves between them. Run after web/build.py (the Web workflow does)."""
import json, os, pathlib, shutil, subprocess, tempfile
from datetime import datetime, timedelta

root = pathlib.Path(__file__).resolve().parent.parent
site = root / '_site'; REPO = os.environ.get('GITHUB_REPOSITORY', 'mazenDevloper/drivecast-tv'); FIRST, LAST = 466, 40   # 466 and everything after it (the newest forty, then 466 alone)
sh = lambda *a, **k: subprocess.run(a, capture_output=True, text=True, **k)
r = sh('gh', 'run', 'list', '-R', REPO, '-w', 'APK', '-b', 'main', '-L', '80', '--json', 'number,headSha,conclusion,createdAt')
runs = [x for x in (json.loads(r.stdout) if r.returncode == 0 and r.stdout.strip() else []) if x['conclusion'] == 'success' and x['number'] >= FIRST]
runs.sort(key=lambda x: -x['number']); pick = runs[:LAST] + [x for x in runs[LAST:] if x['number'] == FIRST]
v = site / 'v'; v.mkdir(exist_ok=True); shutil.copy(root / 'web/v.js', v / 'v.js'); out = []
TAG = '<head>\n<script src="../%sv.js"></script>'
for x in pick:
    n, tmp = x['number'], pathlib.Path(tempfile.mkdtemp()) / 't'
    try:
        if sh('git', 'worktree', 'add', '--detach', str(tmp), x['headSha'], cwd=root).returncode: raise RuntimeError('no such commit')
        if (root / 'vendor').exists() and not (tmp / 'vendor').exists(): (tmp / 'vendor').symlink_to(root / 'vendor')
        b = sh('python3', 'web/build.py', cwd=tmp); w = tmp / '_site/w'
        if b.returncode or not (w / 'index.html').exists(): raise RuntimeError(b.stderr[-200:])
        h = (w / 'index.html').read_text(encoding='utf-8'); (w / 'index.html').write_text(h.replace('<head>', TAG % '', 1), encoding='utf-8'); shutil.copytree(w, v / str(n))
        out.append({'n': n, 's': x['headSha'][:7], 'd': (datetime.strptime(x['createdAt'], '%Y-%m-%dT%H:%M:%SZ') + timedelta(hours=4)).strftime('%Y-%m-%d %H:%M')})
    except Exception as e: print('version', n, 'left out:', e)
    finally: sh('git', 'worktree', 'remove', '--force', str(tmp), cwd=root)
(v / 'versions.json').write_text(json.dumps(out), encoding='utf-8')
i = site / 'w/index.html'; h = i.read_text(encoding='utf-8')
if 'v/v.js' not in h: i.write_text(h.replace('<head>', TAG % 'v/', 1), encoding='utf-8')
print('versions:', ' '.join(str(x['n']) for x in out) or 'none')
