import { useEffect, useRef, useState } from 'react';
import Hls from 'hls.js';
import mpegts from 'mpegts.js';
import { absolute, LiveSource } from './api';
import { formatProblem } from './codecs';
import { SkipPrompt } from './SkipPrompt';
import {
  BUFFER_EVENT, BufferMode, bufferPreset, loadBufferMode, MAX_RECONNECTS, RateMeter, reconnectDelayMs,
  StreamFacts, streamChips,
} from './playback';

export type Source =
  | { kind: 'live'; url: string; title?: string }
  | { kind: 'file'; url: string; type: 'ts' | 'mkv' | 'mp4'; title?: string };

/** This browser's Buffer setting, following a change made in Settings while a channel plays. */
function useBufferMode(): BufferMode {
  const [mode, setMode] = useState<BufferMode>(loadBufferMode);
  useEffect(() => {
    const changed = () => setMode(loadBufferMode());
    window.addEventListener(BUFFER_EVENT, changed);
    return () => window.removeEventListener(BUFFER_EVENT, changed);
  }, []);
  return mode;
}

/**
 * Plays a live channel or a recording from DPTV-Recorder. A live channel is one continuous MPEG-TS stream
 * relayed by this container, or an HLS playlist through it (hls.js). MPEG-TS goes through mpegts.js (Media Source Extensions: Chrome, Edge, Firefox; not Safari,
 * not HEVC); .mkv / .mp4 recordings play in the browser's own player.
 *
 * A live channel follows this browser's Buffer setting: it gathers that many seconds before it starts, may
 * fall that much further behind live before it jumps forward, and is reconnected by itself when the
 * connection drops (a mobile network does). The stream's details sit over the picture as on the TV.
 */
export function Player({ source, onDoubleClick, autoFocus, recordingId }: {
  source: Source | null;
  onDoubleClick?: () => void;
  autoFocus?: boolean;
  /** A finished recording: ads, pre-game and half time are offered to be skipped. */
  recordingId?: number;
}) {
  const video = useRef<HTMLVideoElement>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [reconnecting, setReconnecting] = useState(0);
  // Bumped to open the same live channel again after a drop.
  const [attempt, setAttempt] = useState(0);
  const [facts, setFacts] = useState<StreamFacts>({});
  const bufferMode = useBufferMode();
  const supported = mpegts.isSupported();
  const key = source ? `${source.kind}|${source.url}` : '';
  // How the live channel plays, asked again on every reconnect (an HLS link expires).
  const wanted = source?.kind === 'live' ? `${key}|${attempt}` : '';
  const [live, setLive] = useState<(LiveSource & { wanted: string }) | null>(null);

  useEffect(() => {
    if (!wanted || !source) return;
    let gone = false;
    const answer = (found: LiveSource) => { if (!gone) setLive({ ...found, wanted }); };
    fetch(source.url.replace(/\/stream$/, '/source'), { credentials: 'same-origin' })
      .then((res) => (res.ok ? res.json() as Promise<LiveSource> : Promise.reject(new Error())))
      // The stream request says what is wrong better than this one can.
      .then(answer, () => answer({ type: 'ts', url: source.url }));
    return () => { gone = true; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [wanted]);
  const found = live && live.wanted === wanted ? live : null;

  // A new channel (or recording) starts its reconnect count afresh.
  useEffect(() => { setAttempt(0); setReconnecting(0); }, [key]);

  useEffect(() => {
    setError(null);
    setFacts({});
    const el = video.current;
    if (!source || !el) return;
    setLoading(true);
    const timers: number[] = [];
    let playingSince = 0;
    const playing = () => {
      setLoading(false);
      playingSince = Date.now();
      // Ten steady seconds after a reconnect: the next drop gets the quick retries again.
      timers.push(window.setTimeout(() => { if (playingSince) { setReconnecting(0); } }, 10_000));
    };
    const failed = () => { setLoading(false); setError('This recording can\'t be played in the browser.'); };
    const frameSize = () => setFacts((f) => ({ ...f, width: el.videoWidth || f.width, height: el.videoHeight || f.height }));
    el.addEventListener('playing', playing);
    el.addEventListener('canplay', playing);
    el.addEventListener('loadedmetadata', frameSize);
    el.addEventListener('resize', frameSize);
    const detach = () => {
      timers.forEach((t) => window.clearTimeout(t));
      el.removeEventListener('playing', playing);
      el.removeEventListener('canplay', playing);
      el.removeEventListener('loadedmetadata', frameSize);
      el.removeEventListener('resize', frameSize);
    };

    if (source.kind === 'file' && source.type !== 'ts') {
      el.addEventListener('error', failed);
      el.src = source.url;
      Promise.resolve(el.play()).catch(() => undefined);
      return () => {
        detach();
        el.removeEventListener('error', failed);
        el.pause();
        el.removeAttribute('src');
        el.load();
      };
    }

    const live = source.kind === 'live';
    if (live && !found) return detach; // still asking how this channel plays
    const preset = bufferPreset(bufferMode);

    // A live channel whose connection dropped (4G/5G hand-over, Wi-Fi blip): open it again, backing off.
    let dead = false;
    const reconnect = () => {
      if (dead || reconnecting >= MAX_RECONNECTS) return false;
      dead = true;
      const next = reconnecting + 1;
      setReconnecting(next);
      setLoading(true);
      timers.push(window.setTimeout(() => setAttempt((a) => a + 1), reconnectDelayMs(next)));
      return true;
    };
    // Gather the setting's seconds first, so a slow connection starts with something in hand.
    const start = (play: () => unknown) => {
      const go = () => { Promise.resolve(play()).catch(() => { /* autoplay with sound refused: the controls start it */ }); };
      if (!live || preset.startSec <= 2) { go(); return; }
      const started = Date.now();
      const poll = window.setInterval(() => {
        const ahead = el.buffered.length ? el.buffered.end(el.buffered.length - 1) - el.currentTime : 0;
        // Never wait forever on a stream slower than real time: play after twice the target at most.
        if (ahead >= preset.startSec || Date.now() - started > preset.startSec * 2_000) {
          window.clearInterval(poll);
          go();
        }
      }, 250);
      timers.push(poll);
    };

    if (found?.type === 'hls') {
      const stop = () => {
        dead = true;
        detach();
        timers.forEach((t) => window.clearInterval(t));
      };
      if (!Hls.isSupported()) {
        // Safari without Media Source Extensions plays HLS itself.
        const refused = () => { setLoading(false); setError('The channel can\'t be played in this browser.'); };
        el.addEventListener('error', refused);
        el.src = found.url;
        start(() => el.play());
        return () => {
          stop();
          el.removeEventListener('error', refused);
          el.pause();
          el.removeAttribute('src');
          el.load();
        };
      }
      const hls = new Hls({ maxBufferLength: Math.max(30, preset.maxLatencySec), backBufferLength: 30 });
      let recovered = false;
      // The best quality from the first second, as the TVs and VLC show it. A connection that can't keep up
      // (the picture stalls three times within a minute) is handed back to hls.js to choose.
      let stalls: number[] = [];
      hls.on(Hls.Events.MANIFEST_PARSED, () => { hls.currentLevel = hls.levels.length - 1; });
      hls.on(Hls.Events.LEVEL_SWITCHED, (_event, data) => {
        const level = hls.levels[data.level];
        if (level) setFacts((f) => ({ ...f, fps: level.frameRate || f.fps, bitsPerSecond: level.bitrate || f.bitsPerSecond }));
      });
      hls.on(Hls.Events.ERROR, (_event, data) => {
        if (data.details === Hls.ErrorDetails.BUFFER_STALLED_ERROR && !hls.autoLevelEnabled) {
          stalls = [...stalls.filter((at) => Date.now() - at < 60_000), Date.now()];
          if (stalls.length >= 3) hls.loadLevel = -1;
        }
        if (dead || !data.fatal) return;
        if (data.type === Hls.ErrorTypes.MEDIA_ERROR) {
          if (!recovered) { recovered = true; hls.recoverMediaError(); return; }
          setLoading(false);
          setError(formatProblem());
          return;
        }
        const code = data.response?.code;
        if (code === 401) { setLoading(false); setError('Signed out. Reload the page and sign in again.'); return; }
        if (reconnect()) return;
        setLoading(false);
        setError(code && code >= 400 ? `The stream was refused (${code}).` : `The channel can't be played (${data.details}).`);
      });
      hls.loadSource(absolute(found.url));
      hls.attachMedia(el);
      start(() => el.play());
      return () => {
        stop();
        el.pause();
        hls.destroy();
      };
    }

    if (!supported) { setLoading(false); detach(); return () => undefined; }
    const player = mpegts.createPlayer(
      { type: 'mpegts', isLive: live, url: absolute(found?.url ?? source.url) },
      {
        // The loader runs on the page: it keeps the same-origin cookie and resolves every URL as the page does.
        enableWorker: false,
        lazyLoad: !live,
        enableStashBuffer: true,
        stashInitialSize: live ? preset.stashBytes : undefined,
        liveBufferLatencyChasing: live,
        liveBufferLatencyChasingOnPaused: false,
        liveBufferLatencyMaxLatency: preset.maxLatencySec,
        liveBufferLatencyMinRemain: preset.startSec,
        autoCleanupSourceBuffer: true,
        // Keep at least the buffer the setting asks for (mpegts.js trims what lies behind the playhead).
        autoCleanupMaxBackwardDuration: Math.max(30, preset.maxLatencySec * 2),
        autoCleanupMinBackwardDuration: Math.max(15, preset.maxLatencySec),
        seekType: 'range',
      },
    );

    // Stream details: the frame and audio from the stream's own headers, the rate measured as it arrives.
    const meter = new RateMeter(Date.now());
    player.on(mpegts.Events.MEDIA_INFO, (info: mpegts.MSEPlayerMediaInfo) => {
      setFacts((f) => ({
        ...f,
        width: info.width || f.width,
        height: info.height || f.height,
        sarNum: typeof info.sarNum === 'number' ? info.sarNum : f.sarNum,
        sarDen: typeof info.sarDen === 'number' ? info.sarDen : f.sarDen,
        fps: info.fps || f.fps,
        audioChannels: typeof info.audioChannelCount === 'number' ? info.audioChannelCount : f.audioChannels,
      }));
    });
    player.on(mpegts.Events.STATISTICS_INFO, (stats: mpegts.MSEPlayerStatisticsInfo) => {
      if (typeof stats.speed !== 'number') return;
      meter.add(Date.now(), stats.speed);
      const bps = meter.bitsPerSecond();
      if (bps) setFacts((f) => (f.bitsPerSecond && Math.abs(f.bitsPerSecond - bps) < 50_000 ? f : { ...f, bitsPerSecond: bps }));
    });

    player.on(mpegts.Events.ERROR, (type: string, detail: string, info: { code?: number; msg?: string }) => {
      if (dead) return;
      setLoading(false);
      // A refusal is an answer, not a dropped connection: say it rather than retry into it.
      if (info?.code === 511 || info?.code === 458) { setError('The provider refused another stream: the line\'s connections are all in use.'); return; }
      if (info?.code === 401) { setError('Signed out. Reload the page and sign in again.'); return; }
      if (type === mpegts.ErrorTypes.MEDIA_ERROR) { setError(formatProblem()); return; }
      if (info?.code && info.code >= 400) { setError(`The stream was refused (${info.code}).`); return; }
      if (live && type === mpegts.ErrorTypes.NETWORK_ERROR && reconnect()) return;
      setError(`The ${live ? 'channel' : 'recording'} can't be played (${detail}${info?.msg ? `: ${info.msg}` : ''}).`);
    });
    // The end of a live stream is a drop too: the relay closed it, the channel did not stop airing.
    player.on(mpegts.Events.LOADING_COMPLETE, () => {
      if (live) reconnect();
    });

    player.attachMediaElement(el);
    player.load();
    start(() => player.play());
    return () => {
      dead = true;
      detach();
      timers.forEach((t) => window.clearInterval(t));
      try {
        player.pause();
        player.unload();
        player.detachMediaElement();
        player.destroy();
      } catch { /* already torn down */ }
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, supported, bufferMode, attempt, found]);

  useEffect(() => { if (autoFocus) video.current?.focus(); }, [autoFocus]);

  const needsMse = source && (source.kind === 'live' ? found?.type === 'ts' : source.type === 'ts');
  const { ultraHd, chips } = streamChips(facts);
  const tuning = reconnecting > 0 ? 'Reconnecting' : bufferPreset(bufferMode).startSec > 2 && source?.kind === 'live' ? 'Buffering' : 'Tuning';
  return (
    <div className="player" onDoubleClick={onDoubleClick}>
      <video ref={video} controls playsInline />
      {recordingId != null && !error && <SkipPrompt key={recordingId} id={recordingId} video={video} />}
      {source && !error && (ultraHd || chips.length > 0) && (
        <div className="stream-chips" aria-label="Stream details">
          {ultraHd && <span className="badge-4k">4K</span>}
          {chips.map((c) => <span key={c} className="spec-chip">{c}</span>)}
        </div>
      )}
      {!source && <div className="player-note"><span className="muted">Pick a channel to watch</span></div>}
      {needsMse && !supported && <div className="player-note error">This browser can't play MPEG-TS streams. Use Chrome, Edge or Firefox.</div>}
      {loading && !error && <div className="player-note"><span className="spinner" />{source?.title ? <span>{tuning} {source.title}</span> : null}</div>}
      {error && <div className="player-note error">{error}</div>}
    </div>
  );
}
