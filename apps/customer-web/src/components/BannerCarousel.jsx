import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { assetUrl } from '../lib/format.js';

/** Horizontal promo banner carousel fed by GET /banners. Hidden when empty. */
export default function BannerCarousel() {
  const [banners, setBanners] = useState([]);
  const [idx, setIdx] = useState(0);
  const trackRef = useRef(null);

  useEffect(() => {
    let cancelled = false;
    api('/banners', { auth: false })
      .then((r) => {
        if (cancelled) return;
        const list = Array.isArray(r) ? r : (r?.content || []);
        setBanners(list.filter((b) => b && (b.title || b.imageUrl)));
      })
      .catch(() => {});
    return () => { cancelled = true; };
  }, []);

  const onScroll = useCallback(() => {
    const el = trackRef.current;
    if (!el || !el.clientWidth) return;
    setIdx(Math.round(el.scrollLeft / el.clientWidth));
  }, []);

  useEffect(() => {
    if (banners.length < 2) return;
    const el = trackRef.current;
    if (!el) return;
    const t = setInterval(() => {
      const next = (idx + 1) % banners.length;
      el.scrollTo({ left: next * el.clientWidth, behavior: 'smooth' });
    }, 5000);
    return () => clearInterval(t);
  }, [idx, banners.length]);

  if (!banners.length) return null;

  return (
    <section aria-label="Promotions" className="relative">
      <div
        ref={trackRef}
        onScroll={onScroll}
        className="flex snap-x snap-mandatory overflow-x-auto scroll-smooth rounded-md [-ms-overflow-style:none] [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
      >
        {banners.map((b, i) => {
          const inner = (
            <div className="relative aspect-[2.4/1] w-full shrink-0 snap-center overflow-hidden bg-brand">
              {b.imageUrl && (
                <img src={assetUrl(b.imageUrl)} alt={b.title || ''} loading={i === 0 ? 'eager' : 'lazy'}
                  className="absolute inset-0 h-full w-full object-cover" />
              )}
              <div className="absolute inset-0 bg-gradient-to-r from-black/55 via-black/20 to-transparent" />
              <div className="absolute inset-0 flex flex-col justify-center px-5 text-white">
                {b.title && <p className="text-base font-bold leading-tight sm:text-xl">{b.title}</p>}
                {b.subtitle && <p className="mt-1 line-clamp-2 text-xs text-white/85 sm:text-sm">{b.subtitle}</p>}
                {b.ctaText && <span className="mt-2 inline-flex w-fit rounded-full bg-white px-3 py-1 text-xs font-bold text-brand">{b.ctaText}</span>}
              </div>
            </div>
          );
          return b.linkUrl
            ? <Link key={b.id || i} to={b.linkUrl} className="block w-full shrink-0 snap-center">{inner}</Link>
            : <div key={b.id || i} className="w-full shrink-0 snap-center">{inner}</div>;
        })}
      </div>
      {banners.length > 1 && (
        <div className="mt-2 flex justify-center gap-1.5">
          {banners.map((b, i) => (
            <button key={b.id || i} onClick={() => trackRef.current?.scrollTo({ left: i * trackRef.current.clientWidth, behavior: 'smooth' })}
              className={`h-1.5 rounded-full transition-all ${i === idx ? 'w-4 bg-brand' : 'w-1.5 bg-line'}`}
              aria-label={`Banner ${i + 1}`} />
          ))}
        </div>
      )}
    </section>
  );
}
