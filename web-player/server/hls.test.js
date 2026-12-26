import assert from 'node:assert/strict';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { after, before, test } from 'node:test';

process.env.DATA_DIR = path.join(os.tmpdir(), `dptv-web-hls-test-${process.pid}`);
const { rewritePlaylist } = await import('./hls.js');
const { createApp } = await import('./index.js');

test('every address in a playlist is replaced, variants and renditions as playlists', () => {
  const out = rewritePlaylist([
    '#EXTM3U',
    '#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",URI="audio.m3u8"',
    '#EXT-X-STREAM-INF:BANDWIDTH=1',
    'hi/index.m3u8',
    '#EXT-X-KEY:METHOD=AES-128,URI="/key"',
    '#EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://drm"',
    '#EXTINF:6,',
    'seg1.ts',
  ].join('\n'), 'http://p.example/live/master.m3u8', (url, playlist) => `${playlist ? 'P' : 'S'}(${url})`);
  assert.deepEqual(out.split('\n'), [
    '#EXTM3U',
    '#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",URI="P(http://p.example/live/audio.m3u8)"',
    '#EXT-X-STREAM-INF:BANDWIDTH=1',
    'P(http://p.example/live/hi/index.m3u8)',
    '#EXT-X-KEY:METHOD=AES-128,URI="S(http://p.example/key)"',
    '#EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://drm"',
    '#EXTINF:6,',
    'S(http://p.example/live/seg1.ts)',
  ]);
});

let fake;
let app;
let base;
let providerHits = 0;

before(async () => {
  fake = http.createServer((req, res) => {
    const url = new URL(req.url, 'http://fake');
    if (url.pathname === '/player_api.php') {
      res.setHeader('Content-Type', 'application/json');
      return res.end(JSON.stringify({ user_info: { auth: 1, status: 'Active', username: 'u' } }));
    }
    // DPTV-Server sends channel 1 to HLS on another host, channel 2 to TS.
    const port = fake.address().port;
    if (url.pathname === '/live/u/pw/1.ts') { res.writeHead(302, { Location: `http://localhost:${port}/tv/one.m3u8` }); return res.end(); }
    if (url.pathname === '/live/u/pw/2.ts') { res.writeHead(302, { Location: `http://localhost:${port}/tv/two.ts` }); return res.end(); }
    providerHits += 1;
    if (url.pathname === '/tv/one.m3u8') { res.writeHead(302, { Location: '/cdn/list' }); return res.end(); }
    if (url.pathname === '/cdn/list') { res.writeHead(200, { 'Content-Type': 'text/plain' }); return res.end('#EXTM3U\n#EXTINF:6,\nseg1.ts\n'); }
    if (url.pathname === '/cdn/seg1.ts') { res.writeHead(200, { 'Content-Type': 'video/mp2t' }); return res.end(Buffer.alloc(376, 0x47)); }
    res.writeHead(404); res.end();
  });
  await new Promise((r) => fake.listen(0, r));
  app = createApp().listen(0);
  await new Promise((r) => app.once('listening', r));
  base = `http://127.0.0.1:${app.address().port}`;
});

after(() => { fake.close(); app.close(); });

test('an HLS channel plays through the container, a TS channel as before', async () => {
  const signedIn = await fetch(`${base}/api/login`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ server: `127.0.0.1:${fake.address().port}`, username: 'u', password: 'pw' }),
  });
  const cookie = signedIn.headers.get('set-cookie').split(';')[0];
  const get = (p) => fetch(`${base}${p}`, { headers: { cookie } });

  assert.deepEqual(await (await get('/api/live/2/source')).json(), { type: 'ts', url: '/api/live/2/stream' });
  const source = await (await get('/api/live/1/source')).json();
  assert.equal(source.type, 'hls');
  assert.equal(providerHits, 0, 'asking how a channel plays opens nothing at the provider');
  assert.ok(!source.url.includes('one.m3u8'), 'the address is sealed');

  const playlist = await get(source.url);
  assert.equal(playlist.headers.get('content-type').split(';')[0], 'application/vnd.apple.mpegurl');
  const segment = (await playlist.text()).split('\n')[2];
  assert.match(segment, /^\/api\/live\/hls\?t=/);
  assert.equal((await (await get(segment)).arrayBuffer()).byteLength, 376);

  assert.equal((await get('/api/live/hls?t=made-up')).status, 403);
  assert.equal((await fetch(`${base}${source.url}`)).status, 401);
  const token = new URL(source.url, base).searchParams.get('t');
  assert.equal((await fetch(`${base}/api/live/channels`, { headers: { cookie: `dptv_session=${token}` } })).status, 401);
});
