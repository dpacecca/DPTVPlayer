import { RefObject, useEffect, useState } from 'react';
import { api, SkipSegment } from './api';

const LABEL = { ad: 'Skip ads', pregame: 'Skip pre-game', halftime: 'Skip half-time' } as const;

/** Offers to skip the ad, pre-game or half time a recording is in. S takes it too. */
export function SkipPrompt({ id, video }: { id: number; video: RefObject<HTMLVideoElement> }) {
  const [segments, setSegments] = useState<SkipSegment[]>([]);
  const [current, setCurrent] = useState<SkipSegment | null>(null);
  const [dismissed, setDismissed] = useState<SkipSegment[]>([]);

  // Asked again every minute while the recorder is still looking.
  useEffect(() => {
    let timer = 0;
    let gone = false;
    const ask = () => api.skipSegments(id).then((found) => {
      if (gone) return;
      setSegments(found.segments);
      if (found.status === 'pending' || found.status === 'processing') timer = window.setTimeout(ask, 60_000);
    }).catch(() => undefined);
    ask();
    return () => { gone = true; window.clearTimeout(timer); };
  }, [id]);

  useEffect(() => {
    const t = window.setInterval(() => {
      const el = video.current;
      if (!el) return;
      const ms = el.currentTime * 1000;
      setCurrent(segments.find((s) => ms >= s.startMs && ms < s.endMs - 5_000) ?? null);
    }, 500);
    return () => window.clearInterval(t);
  }, [segments, video]);

  const offer = current && !dismissed.includes(current) ? current : null;
  useEffect(() => {
    if (!offer) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 's' && video.current) video.current.currentTime = offer.endMs / 1000;
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [offer, video]);

  if (!offer) return null;
  return (
    <div className="skip-prompt" onDoubleClick={(e) => e.stopPropagation()}>
      <button className="btn primary" onClick={() => { if (video.current) video.current.currentTime = offer.endMs / 1000; }}>
        {LABEL[offer.type]} ⏭
      </button>
      <button className="btn ghost" onClick={() => setDismissed((d) => [...d, offer])}>Keep watching</button>
    </div>
  );
}
