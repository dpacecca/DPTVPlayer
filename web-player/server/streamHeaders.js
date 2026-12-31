// The headers DPTVServer says a channel's stream must be fetched with (an M3U source's #EXTVLCOPT lines).
const ALLOWED = ['User-Agent', 'Referer', 'Origin'];

export function streamHeaders(response) {
  try {
    const sent = JSON.parse(response.headers.get('x-stream-headers') || '{}');
    return Object.fromEntries(ALLOWED.filter((name) => typeof sent[name] === 'string').map((name) => [name, sent[name]]));
  } catch {
    return {};
  }
}

/** fetch() that follows redirects itself, so the headers named on the way are sent to where it leads. */
export async function fetchStream(url, { headers, signal }) {
  let next = String(url);
  let sent = headers;
  for (let hop = 0; hop < 10; hop += 1) {
    const answer = await fetch(next, { headers: sent, redirect: 'manual', signal });
    const location = answer.headers.get('location');
    if (answer.status < 300 || answer.status >= 400 || !location) return { answer, url: next };
    sent = { ...sent, ...streamHeaders(answer) };
    next = new URL(location, next).href;
    await answer.body?.cancel();
  }
  throw new Error('too many redirects');
}
