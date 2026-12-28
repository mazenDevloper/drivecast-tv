// one line of script run in the app's page through its DevTools (adb forward tcp:9333 …)
const l = await (await fetch('http://127.0.0.1:9333/json')).json(), w = new WebSocket(l.find(x => /index\.html/.test(x.url)).webSocketDebuggerUrl);
w.onopen = () => w.send(JSON.stringify({ id: 1, method: 'Runtime.evaluate', params: { expression: process.argv[2], awaitPromise: true, returnByValue: true } }));
w.onmessage = m => { console.log(String(m.data).slice(0, 400)); process.exit(0); }; setTimeout(() => process.exit(1), 8000);
