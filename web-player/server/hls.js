// HLS channels (e.g. a free M3U source added to DPTVServer). The page plays them with hls.js, and every
// playlist, key and segment comes through this container: the browser needs no CORS from the provider and
// never sees an address, only a sealed token that this container made.
import crypto from 'node:crypto';
import { Readable } from 'node:stream';
import express from 'express';
import { config } from './config.js';
import { createSessions } from './session.js';
import { fetchStream, streamHeaders } from './streamHeaders.js';
import { liveStreamUrl } from './xc.js';

/** Long enough to watch one channel; the page asks for a new one when it reconnects. */
const TOKEN_MS = 6 * 60 * 60_000;
const TIMEOUT_MS = 20_000;
const MAX_PLAYLIST_BYTES = 4 * 1024 * 1024;

const isHttp = (url) => url.protocol === 'http:' || url.protocol === 'https:';

/**
 * A playlist with every address replaced by link(absoluteUrl, isPlaylist). Addresses that are not http(s)
 * (data: keys, DRM schemes) stay as they are.
 */
export function rewritePlaylist(text, base, link) {
  const swap = (ref, playlist) => {
    let url;
    try { url = new URL(ref, base); } catch { return ref; }
    return isHttp(url) ? link(url.href, playlist) : ref;
  };
  let variant = false; // the address after #EXT-X-STREAM-INF is a playlist, any other is a segment
  return text.split(/\r?\n/).map((line) => {
    const trimmed = line.trim();
    if (!trimmed) return line;
    if (trimmed.startsWith('#')) {
      if (trimmed.startsWith('#EXT-X-STREAM-INF')) variant = true;
      const playlist = /^#EXT-X-(MEDIA|I-FRAME-STREAM-INF|RENDITION-REPORT):/.test(trimmed);
      return line.replace(/URI="([^"]*)"/g, (all, ref) => `URI="${swap(ref, playlist)}"`);
    }
    const out = swap(trimmed, variant);
    variant = false;
    return out;
  }).join('\n');
}

export function hlsRouter(sessions, key) {
  const router = express.Router();
  // A key of its own, so that a stream's token can never pass for a session cookie or the reverse.
  const sealer = createSessions(crypto.createHmac('sha256', key).update('hls').digest());
  const owner = (login) => `${login.server}|${login.username}`;
  const link = (login, headers) => (url, playlist) =>
    `/api/live/hls?t=${sealer.seal({ url, playlist, headers, owner: owner(login), exp: Date.now() + TOKEN_MS })}`;

  router.use(sessions.required);

  /**
   * How to play a channel. DPTVServer only redirects, so its answer is read without following it to the
   * provider: nothing is opened on the line.
   */
  router.get('/:id/source', async (req, res) => {
    const ts = { type: 'ts', url: `/api/live/${encodeURIComponent(req.params.id)}/stream` };
    try {
      let url = new URL(liveStreamUrl(req.login, req.params.id, 'ts'));
      const { origin } = url;
      let extra = {};
      // Redirects on DPTVServer's own address (a reverse proxy's) are followed; the one away from it is read.
      for (let hop = 0; hop < 3 && url.origin === origin; hop += 1) {
        const controller = new AbortController();
        const answer = await fetch(url, {
          headers: { 'User-Agent': config.userAgent },
          redirect: 'manual',
          signal: AbortSignal.any([controller.signal, AbortSignal.timeout(TIMEOUT_MS)]),
        });
        controller.abort(); // only the headers matter
        extra = { ...extra, ...streamHeaders(answer) };
        const location = answer.headers.get('location');
        if (!location) break;
        url = new URL(location, url);
        if (isHttp(url) && url.pathname.toLowerCase().endsWith('.m3u8')) {
          return res.json({ type: 'hls', url: link(req.login, extra)(url.href, true) });
        }
      }
    } catch { /* the stream request reports what is wrong */ }
    res.json(ts);
  });

  router.get('/hls', async (req, res) => {
    const token = sealer.open(String(req.query.t || ''));
    if (!token || token.owner !== owner(req.login)) return res.status(403).json({ error: 'This stream link has expired' });
    const controller = new AbortController();
    res.on('close', () => controller.abort());
    const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);
    try {
      const headers = { 'User-Agent': config.userAgent, ...token.headers };
      if (req.headers.range) headers.Range = req.headers.range;
      const { answer: upstream, url: from } = await fetchStream(token.url, { headers, signal: controller.signal });
      if (!upstream.ok || !upstream.body) return res.status(upstream.status === 200 ? 502 : upstream.status).json({ error: `The provider answered ${upstream.status}` });
      res.setHeader('Cache-Control', 'no-store');
      const type = upstream.headers.get('content-type') || '';
      if (token.playlist || /mpegurl/i.test(type)) {
        const chunks = [];
        let size = 0;
        for await (const chunk of upstream.body) {
          size += chunk.length;
          if (size > MAX_PLAYLIST_BYTES) throw new Error('playlist too large');
          chunks.push(chunk);
        }
        const text = Buffer.concat(chunks).toString('utf8');
        if (!text.trimStart().startsWith('#EXTM3U')) return res.status(502).json({ error: 'The provider sent no playlist' });
        res.type('application/vnd.apple.mpegurl').send(rewritePlaylist(text, from, link(req.login, token.headers)));
        return;
      }
      clearTimeout(timer); // a segment may take as long as it takes; leaving the page ends it
      res.status(upstream.status);
      res.setHeader('Content-Type', type || 'video/mp2t');
      const range = upstream.headers.get('content-range');
      if (range) res.setHeader('Content-Range', range);
      const body = Readable.fromWeb(upstream.body);
      body.on('error', () => res.destroy());
      body.pipe(res);
    } catch (err) {
      if (!res.headersSent && !res.destroyed) res.status(502).json({ error: `The stream can't be opened (${err.name})` });
    } finally {
      clearTimeout(timer);
    }
  });

  return router;
}
