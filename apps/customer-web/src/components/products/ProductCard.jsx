import { useState } from 'react';
import { Link } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';
import { Bell, Heart, Minus, Plus } from 'lucide-react';

import { useCart } from '../../lib/cart.jsx';
import { useToast } from '../../lib/toast.jsx';
import { assetUrl, money, qty, variantLabel } from '../../lib/format.js';
import CategoryFallbackIllustration from '../BotanicalArt.jsx';

function packLabel(v) {
  const name = (v?.name || '').trim();
  if (name) return name;
  const unit = (v?.unit || '').trim();
  return unit ? unit.toUpperCase() : 'Pack';
}

export default function ProductCard({
  product,
  onAdd,
  adding,
  canAdd,
  AvailabilityBadge,
  useWishlist,
}) {
  const { cart, setQuantity } = useCart();
  const toast = useToast();
  const variants = product.variants?.length ? product.variants : [];
  const [sel, setSel] = useState(0);
  const first = variants[Math.min(sel, Math.max(0, variants.length - 1))] || variants[0] || {};
  const status = first?.availabilityStatus || 'INACTIVE';
  const price = first?.unitPrice;
  const mrp = first?.mrp;
  const savings = mrp && price && Number(mrp) > Number(price)
    ? Math.round(Number(mrp) - Number(price))
    : null;
  const discountPct = mrp && price && Number(mrp) > Number(price)
    ? Math.round((1 - Number(price) / Number(mrp)) * 100)
    : null;
  const out = !canAdd(status);
  const unitLabel = variantLabel(first?.name, first?.unit);
  const cartQty = cart?.items?.find((i) => String(i.variantId) === String(first?.variantId))?.quantity || 0;
  const [imgFailed, setImgFailed] = useState(false);
  const { wished, toggle: toggleWish, busy: wishBusy } = useWishlist(product.productId);
  const showVariants = variants.length > 1;
  const badge = product.badgeText || (discountPct ? `${discountPct}% OFF` : null);

  const notifyMe = () => toast.info(`We'll let you know when ${product.name} is back in stock.`);
  const detailUrl = `/p/${product.slug}${product.storeId ? `?storeId=${product.storeId}` : ''}`;

  return (
    <div
      className={`group flex h-full flex-col overflow-hidden rounded-2xl border border-line bg-surface shadow-xs transition-all duration-200 hover:border-brand/40 hover:shadow-md ${
        out ? 'opacity-80' : ''
      }`}
    >
      {/* Image container with corner Add/Stepper & Wishlist heart */}
      <div className="relative aspect-square w-full overflow-hidden bg-brand-soft/35 p-2">
        <Link to={detailUrl} className="block h-full w-full">
          {product.imageUrl && !imgFailed ? (
            <img
              src={assetUrl(product.imageUrl)}
              alt={product.name}
              className="h-full w-full rounded-xl object-contain transition-transform duration-300 group-hover:scale-[1.03]"
              loading="lazy"
              decoding="async"
              onError={() => setImgFailed(true)}
            />
          ) : (
            <CategoryFallbackIllustration product={product} className="h-full w-full rounded-xl" />
          )}
        </Link>

        {badge && (
          <span className="pointer-events-none absolute left-2 top-2 rounded-full bg-brand-dark/90 px-2 py-0.5 font-tabular text-[10px] font-bold tracking-wide text-white shadow-xs">
            {badge}
          </span>
        )}

        <motion.button
          type="button"
          onClick={toggleWish}
          disabled={wishBusy}
          whileTap={{ scale: 0.85 }}
          whileHover={{ scale: 1.08 }}
          className="absolute right-2 top-2 flex h-7 w-7 items-center justify-center rounded-full border border-black/[0.06] bg-white/95 shadow-xs backdrop-blur-sm transition-colors hover:bg-white sm:h-8 sm:w-8"
          aria-label={wished ? `Remove ${product.name} from wishlist` : `Save ${product.name} to wishlist`}
          aria-pressed={wished}
        >
          <Heart size={15} className={wished ? 'fill-danger text-danger' : 'text-ink-soft'} />
        </motion.button>

        {out ? (
          <span className="pointer-events-none absolute bottom-2 left-2">
            <AvailabilityBadge status={status} availableQty={first?.availableQty} />
          </span>
        ) : (
          <div className="absolute bottom-2 right-2">
            <AnimatePresence mode="popLayout" initial={false}>
              {cartQty > 0 ? (
                <motion.div
                  key="stepper"
                  layout
                  initial={{ opacity: 0, scale: 0.85 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.85 }}
                  className="flex items-center rounded-lg border border-brand bg-brand text-white shadow-sm"
                  onClick={(e) => e.preventDefault()}
                >
                  <button
                    type="button"
                    disabled={adding}
                    onClick={() => setQuantity(first.variantId, cartQty - 1, { productId: product.productId, name: product.name })}
                    className="flex h-7 w-7 items-center justify-center rounded-l-lg hover:bg-brand-dark disabled:opacity-50 sm:h-8 sm:w-8"
                    aria-label={`Decrease ${product.name} quantity`}
                  >
                    <Minus size={13} />
                  </button>
                  <span className="w-6 text-center font-tabular text-xs font-bold">{qty(cartQty)}</span>
                  <button
                    type="button"
                    disabled={adding}
                    onClick={() => setQuantity(first.variantId, cartQty + 1, { productId: product.productId, name: product.name })}
                    className="flex h-7 w-7 items-center justify-center rounded-r-lg hover:bg-brand-dark disabled:opacity-50 sm:h-8 sm:w-8"
                    aria-label={`Increase ${product.name} quantity`}
                  >
                    <Plus size={13} />
                  </button>
                </motion.div>
              ) : (
                <motion.button
                  key="add"
                  type="button"
                  layout
                  initial={{ opacity: 0, scale: 0.85 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.85 }}
                  onClick={() => onAdd?.({ ...first, productId: product.productId, productName: product.name })}
                  disabled={adding}
                  whileTap={{ scale: 0.92 }}
                  className="inline-flex h-7 min-w-[58px] items-center justify-center gap-1 rounded-lg border border-brand/40 bg-white px-2.5 text-xs font-bold uppercase tracking-wide text-brand shadow-sm transition hover:bg-brand hover:text-white disabled:opacity-50 sm:h-8"
                  aria-label={`Add ${product.name} to cart`}
                >
                  {adding ? '…' : 'ADD'}
                </motion.button>
              )}
            </AnimatePresence>
          </div>
        )}
      </div>

      {/* Pricing & Details */}
      <div className="flex flex-1 flex-col gap-1 p-2.5 sm:p-3">
        <div className="flex flex-wrap items-center gap-1.5">
          {price != null ? (
            <span className="inline-flex items-center rounded-md bg-brand px-1.5 py-0.5 font-display font-tabular text-xs font-bold text-white sm:text-sm">
              {money(price)}
            </span>
          ) : (
            <span className="text-xs font-semibold text-muted">—</span>
          )}
          {mrp && Number(mrp) > Number(price) && (
            <span className="font-tabular text-xs text-muted line-through">{money(mrp)}</span>
          )}
        </div>
        {savings > 0 && (
          <p className="font-tabular text-[11px] font-bold text-success">
            ₹{savings} OFF
          </p>
        )}

        <Link
          to={detailUrl}
          className="line-clamp-2 font-display text-[13px] font-semibold leading-snug text-ink hover:text-brand sm:text-sm"
        >
          {product.name}
        </Link>
        {product.nameKn && (
          <p className="line-clamp-1 text-[11px] text-muted" lang="kn">
            {product.nameKn}
          </p>
        )}
        <p className="text-[11px] font-medium text-muted">{unitLabel}</p>

        {showVariants && (
          <div
            className="mt-1 flex gap-1 overflow-x-auto pb-0.5 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
            role="group"
            aria-label="Pack sizes"
          >
            {variants.slice(0, 4).map((v, i) => {
              const active = i === Math.min(sel, variants.length - 1);
              const vStatus = v.availabilityStatus || 'INACTIVE';
              return (
                <button
                  key={v.variantId ?? i}
                  type="button"
                  onClick={() => setSel(i)}
                  disabled={!canAdd(vStatus)}
                  className={`shrink-0 rounded-full border px-2 py-0.5 text-[10px] font-semibold transition-colors ${
                    active ? 'border-brand bg-brand-soft text-brand-dark' : 'border-line bg-white text-ink-soft hover:border-brand/50'
                  } ${!canAdd(vStatus) ? 'opacity-40' : ''}`}
                  aria-pressed={active}
                >
                  {packLabel(v)}
                </button>
              );
            })}
          </div>
        )}

        {out && (
          <button
            type="button"
            onClick={notifyMe}
            className="mt-auto inline-flex min-h-[36px] w-full items-center justify-center gap-1 rounded-lg border border-line bg-canvas px-2 text-[11px] font-semibold text-ink-soft hover:border-brand hover:text-brand"
            aria-label={`Notify me when ${product.name} is back in stock`}
          >
            <Bell size={12} /> Notify Me
          </button>
        )}
      </div>
    </div>
  );
}
