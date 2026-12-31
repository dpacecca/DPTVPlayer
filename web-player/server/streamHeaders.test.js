import test from 'node:test';
import assert from 'node:assert';
import http from 'node:http';
import { fetchStream } from './streamHeaders.js';

test('headers named on a redirect are sent to where it leads', async (t) => {
  let agent = null;
  const server = http.createServer((req, res) => {
    if (req.url === '/live') {
      res.writeHead(302, { Location: '/list.m3u8', 'X-Stream-Headers': JSON.stringify({ 'User-Agent': 'feed-agent', Cookie: 'no' }) });
      return res.end();
    }
    agent = req.headers['user-agent'];
    assert.equal(req.headers.cookie, undefined);
    res.end('#EXTM3U\n');
  });
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  t.after(() => server.close());
  const base = `http://127.0.0.1:${server.address().port}`;

  const { answer, url } = await fetchStream(`${base}/live`, { headers: { 'User-Agent': 'default' } });
  await answer.text();

  assert.equal(url, `${base}/list.m3u8`);
  assert.equal(agent, 'feed-agent');
});
