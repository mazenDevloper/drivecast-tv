// a made-up release for tools/get-test.sh: one file, given in parts when asked («Range»), the line cut once in the middle; node tools/get-serve.mjs file port
import http from 'http'; import fs from 'fs';
const [, , f, port] = process.argv, n = fs.statSync(f).size; let cut = 1, off = false;
http.createServer((q, r) => {
  if (q.url === '/off') { off = true; return r.end('off'); } if (q.url === '/on') { off = false; cut = 1; return r.end('on'); } if (q.url === '/old') { cut = 0; return r.end('ok'); }
  const m = /bytes=(\d+)-/.exec(q.headers.range || ''), a = m ? +m[1] : 0; console.log(new Date().toISOString().slice(11, 19), q.method, q.url.slice(0, 30), q.headers.range || 'whole', q.headers['if-range'] || '', off ? 'OFF' : ''); if (off) return q.socket.destroy();
  r.writeHead(m ? 206 : 200, { 'content-type': 'application/vnd.android.package-archive', 'content-length': n - a, etag: '"one"', ...(m ? { 'content-range': `bytes ${a}-${n - 1}/${n}` } : {}) });
  const s = fs.createReadStream(f, { start: a, highWaterMark: 256 << 10 }); let got = a; s.on('data', d => { got += d.length; if (cut && got > n * .4) { cut = 0; console.log('cut at', got); s.destroy(); q.socket.destroy(); return; } if (!r.write(d)) { s.pause(); r.once('drain', () => s.resume()); } else { s.pause(); setTimeout(() => s.resume(), 6); } }); s.on('end', () => r.end()); r.on('close', () => s.destroy());
}).listen(+port, '0.0.0.0', () => console.log('serving', f, n));
