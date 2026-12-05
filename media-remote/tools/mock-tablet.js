// Stand-in for the tablet app, for working on the remote page without an Android device.
// Usage: node tools/mock-tablet.js [port]   then open http://localhost:8765/#pin=123456
const http = require('http');
const fs = require('fs');
const path = require('path');

const PORT = Number(process.argv[2]) || 8765;
const PIN = '123456';
const page = path.join(__dirname, '../android/app/src/main/assets/remote/index.html');
const s = {
  access: true, session: true, app: 'YouTube', title: 'Module 3: Data governance in practice',
  artist: 'Executive AI Leadership', playing: true, position: 83000, duration: 754000,
  canSeek: true, volume: 9, maxVolume: 15, muted: false, artKey: 'a1',
};
let at = Date.now();
const pos = () => Math.min(s.duration, s.position + (s.playing ? Date.now() - at : 0));
const snap = () => { s.position = pos(); at = Date.now(); };
const art = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><defs><linearGradient id="g" x2="1" y2="1"><stop stop-color="#1f6feb"/><stop offset="1" stop-color="#8957e5"/></linearGradient></defs><rect width="10" height="10" fill="url(#g)"/></svg>`;

http.createServer((req, res) => {
  const u = new URL(req.url, 'http://x');
  if (u.pathname === '/') { res.setHeader('Content-Type', 'text/html'); return res.end(fs.readFileSync(page)); }
  if (u.pathname.startsWith('/api/')) {
    if ((req.headers['x-pin'] || u.searchParams.get('pin')) !== PIN) { res.statusCode = 401; return res.end('{"error":"pin"}'); }
    if (u.pathname === '/api/art') { res.setHeader('Content-Type', 'image/svg+xml'); return res.end(art); }
    if (u.pathname === '/api/cmd') {
      snap();
      const a = u.searchParams.get('action'), v = Number(u.searchParams.get('value'));
      if (a === 'toggle') s.playing = !s.playing;
      if (a === 'seek') s.position = v;
      if (a === 'skip') s.position = Math.max(0, Math.min(s.duration, s.position + v));
      if (a === 'volup') s.volume = Math.min(s.maxVolume, s.volume + 1);
      if (a === 'voldown') s.volume = Math.max(0, s.volume - 1);
      if (a === 'volset') { s.volume = v; s.muted = false; }
      if (a === 'mute') s.muted = !s.muted;
      if (a === 'next' || a === 'prev') { s.position = 0; s.title = a === 'next' ? 'Module 4: Change management' : 'Module 2: AI readiness'; s.artKey = String(Date.now()); }
    }
    res.setHeader('Content-Type', 'application/json');
    return res.end(JSON.stringify({ ...s, position: pos(), ok: true }));
  }
  res.statusCode = 404; res.end();
}).listen(PORT, () => console.log(`Mock tablet on http://localhost:${PORT}/#pin=${PIN}`));
