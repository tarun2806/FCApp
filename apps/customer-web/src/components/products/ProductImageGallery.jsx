import { useState } from 'react';
import { motion } from 'motion/react';
import { ChevronLeft, ChevronRight, Info, X, ZoomIn } from 'lucide-react';
import CategoryFallbackIllustration from '../BotanicalArt.jsx';

export default function ProductImageGallery({
  gallery = [],
  product,
  quickBadges = [],
}) {
  const [imgIdx, setImgIdx] = useState(0);
  const [imgFailed, setImgFailed] = useState(false);
  const [showOverlay, setShowOverlay] = useState(false);
  const [zoomed, setZoomed] = useState(false);

  const activeImg = !imgFailed && gallery[imgIdx] ? gallery[imgIdx].src : null;
  const prev = () => { setImgFailed(false); setImgIdx((i) => (i - 1 + gallery.length) % gallery.length); };
  const next = () => { setImgFailed(false); setImgIdx((i) => (i + 1) % gallery.length); };

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-col-reverse gap-3 md:flex-row">
        {/* Desktop vertical thumbnail strip */}
        {gallery.length > 1 && (
          <div className="flex gap-2 overflow-x-auto pb-1 md:w-16 md:flex-col md:overflow-y-auto md:pb-0">
            {gallery.map((im, idx) => (
              <button
                key={im.id ?? idx}
                type="button"
                onClick={() => { setImgFailed(false); setImgIdx(idx); }}
                aria-label={`View image ${idx + 1}`}
                className={`h-14 w-14 shrink-0 overflow-hidden rounded-xl border bg-[#f8faf7] p-1 transition md:h-16 md:w-16 ${
                  idx === imgIdx ? 'border-brand ring-2 ring-brand/25' : 'border-stone-200 hover:border-brand/50'
                }`}
              >
                <img
                  src={im.src}
                  alt={im.altText || `${product?.name} ${idx + 1}`}
                  className="h-full w-full rounded-lg object-contain"
                  loading="lazy"
                />
              </button>
            ))}
          </div>
        )}

        {/* Main image frame */}
        <div className="relative flex-1 overflow-hidden rounded-2xl border border-stone-200/80 bg-[#f8faf7] shadow-xs">
          <motion.div
            key={activeImg || 'fallback'}
            initial={{ opacity: 0.7 }}
            animate={{ opacity: 1 }}
            transition={{ duration: 0.2 }}
            className="aspect-square w-full p-4 sm:p-6"
          >
            {activeImg ? (
              <img
                src={activeImg}
                alt={gallery[imgIdx]?.altText || product?.name}
                className="h-full w-full cursor-zoom-in rounded-xl object-contain"
                onClick={() => setZoomed(true)}
                onError={() => setImgFailed(true)}
              />
            ) : (
              <CategoryFallbackIllustration
                product={product}
                categorySlug={product?.category?.slug}
                categoryName={product?.category?.name}
                className="h-full w-full"
              />
            )}
          </motion.div>

          {activeImg && (
            <button
              type="button"
              onClick={() => setZoomed(true)}
              aria-label="Zoom product image"
              className="absolute right-3 top-3 flex h-8 w-8 items-center justify-center rounded-full border border-black/10 bg-white/90 text-ink-soft shadow-xs backdrop-blur-sm hover:bg-white hover:text-ink"
            >
              <ZoomIn size={15} />
            </button>
          )}

          {quickBadges.length > 0 && (
            <>
              <button
                type="button"
                onClick={() => setShowOverlay((v) => !v)}
                aria-label="Toggle product quick facts"
                className="absolute bottom-3 left-3 flex h-8 items-center gap-1.5 rounded-full border border-black/10 bg-white/90 px-2.5 text-xs font-semibold text-ink shadow-xs backdrop-blur-sm hover:bg-white"
              >
                {showOverlay ? <X size={13} /> : <Info size={13} className="text-brand" />}
                <span>{showOverlay ? 'Hide' : 'Quick info'}</span>
              </button>

              {showOverlay && (
                <div className="absolute bottom-13 left-3 right-3 max-w-xs rounded-xl bg-ink/85 p-3 text-white shadow-lg backdrop-blur-md">
                  <dl className="space-y-1.5 text-xs">
                    {quickBadges.map(([label, value]) => (
                      <div key={label}>
                        <dt className="text-[10px] uppercase tracking-wide text-white/70">{label}</dt>
                        <dd className="font-semibold text-white">{value}</dd>
                      </div>
                    ))}
                  </dl>
                </div>
              )}
            </>
          )}

          {gallery.length > 1 && (
            <>
              <button
                type="button"
                aria-label="Previous image"
                onClick={prev}
                className="absolute left-2.5 top-1/2 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-full border border-black/10 bg-white/90 text-ink shadow-xs hover:bg-white"
              >
                <ChevronLeft size={16} />
              </button>
              <button
                type="button"
                aria-label="Next image"
                onClick={next}
                className="absolute right-2.5 top-1/2 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-full border border-black/10 bg-white/90 text-ink shadow-xs hover:bg-white"
              >
                <ChevronRight size={16} />
              </button>
              <div className="absolute bottom-3 right-3 flex items-center gap-1 rounded-full bg-black/45 px-2 py-1">
                {gallery.map((_, idx) => (
                  <button
                    key={idx}
                    type="button"
                    aria-label={`Select image ${idx + 1}`}
                    onClick={() => { setImgFailed(false); setImgIdx(idx); }}
                    className={`h-1.5 rounded-full transition-all ${idx === imgIdx ? 'w-4 bg-white' : 'w-1.5 bg-white/50'}`}
                  />
                ))}
              </div>
            </>
          )}
        </div>
      </div>

      {/* Lightbox zoom modal */}
      {zoomed && activeImg && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 p-4 backdrop-blur-sm"
          onClick={() => setZoomed(false)}
          role="dialog"
          aria-modal="true"
          aria-label="Product image preview"
        >
          <button
            type="button"
            onClick={() => setZoomed(false)}
            aria-label="Close preview"
            className="absolute right-4 top-4 flex h-10 w-10 items-center justify-center rounded-full bg-white text-ink shadow-lg"
          >
            <X size={20} />
          </button>
          <img
            src={activeImg}
            alt={product?.name}
            className="max-h-[85vh] max-w-[90vw] rounded-2xl bg-white object-contain p-4 shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          />
        </div>
      )}
    </div>
  );
}
