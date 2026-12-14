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
      className={`group flex h-full flex-col overflow-hidden rounded-[14px] border border-line bg-surface shadow-xs transition-all duration-200 hover:-translate-y-0.5 hover:border-brand/35 hover:shadow-card ${
        out ? 'opacity-80' : ''
      }`}
    >
      {/* Image container with corner Add/Stepper & Wishlist heart */}
      <div className="relative aspect-[4/3] w-full overflow-hidden bg-brand-soft/25 p-1.5">
        <Link to={detailUrl} className="block h-full w-full">
          {product.imageUrl && !imgFailed ? (
            <img
              src={assetUrl(product.imageUrl)}
              alt={product.name}
              className="h-full w-full rounded-lg object-contain transition-transform duration-300 group-hover:scale-[1.03]"
              loading="lazy"
              decoding="async"
              onError={() => setImgFailed(true)}
            />
          ) : (
            <CategoryFallbackIllustration product={product} className="h-full w-full rounded-lg" />
          )}
        </Link>

        {badge && (
          <span className="pointer-events-none absolute left-1.5 top-1.5 rounded-md bg-brand-dark/90 px-1.5 py-0.5 font-tabular text-[10px] font-bold tracking-wide text-white shadow-xs">
            {badge}
          </span>
        )}

        <motion.button
          type="button"
          onClick={toggleWish}
          disabled={wishBusy}
          whileTap={{ scale: 0.85 }}
          whileHover={{ scale: 1.08 }}
          className="absolute right-1.5 top-1.5 flex h-6 w-6 items-center justify-center rounded-full border border-black/[0.06] bg-white/95 shadow-xs backdrop-blur-sm transition-colors hover:bg-white sm:h-7 sm:w-7"
          aria-label={wished ? `Remove ${product.name} from wishlist` : `Save ${product.name} to wishlist`}
          aria-pressed={wished}
        >
          <Heart size={13} className={wished ? 'fill-danger text-danger' : 'text-ink-soft'} />
        </motion.button>

        {out && (
          <span className="pointer-events-none absolute bottom-1.5 left-1.5">
            <AvailabilityBadge status={status} availableQty={first?.availableQty} />
          </span>
        )}
      </div>

      {/* Pricing & Details */}
      <div className="flex flex-1 flex-col gap-0.5 p-2 sm:p-2.5">
        <div className="flex flex-wrap items-baseline gap-1.5">
          {price != null ? (
            <span className="font-display font-tabular text-[13px] font-bold text-ink sm:text-sm">
              {money(price)}
            </span>
          ) : (
            <span className="text-xs font-semibold text-muted">—</span>
          )}
          {mrp && Number(mrp) > Number(price) && (
            <span className="font-tabular text-[11px] text-muted line-through">{money(mrp)}</span>
          )}
          {savings > 0 && (
            <span className="font-tabular text-[10px] font-bold text-success">
              ₹{savings} OFF
            </span>
          )}
        </div>

        <Link
          to={detailUrl}
          className="line-clamp-2 font-display text-[12px] font-semibold leading-snug text-ink hover:text-brand sm:text-[13px]"
        >
          {product.name}
        </Link>
        {product.nameKn && (
          <p className="line-clamp-1 text-[10px] text-muted" lang="kn">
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
                  className={`shrink-0 rounded-md border px-1.5 py-0.5 text-[10px] font-semibold transition-colors ${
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

        <div className="mt-auto pt-2">
          {out ? (
            <button
              type="button"
              onClick={notifyMe}
              className="inline-flex h-8 w-full items-center justify-center gap-1.5 rounded-lg border border-line bg-canvas px-2 text-xs font-semibold text-ink-soft transition hover:border-brand hover:text-brand"
              aria-label={`Notify me when ${product.name} is back in stock`}
            >
              <Bell size={12} /> Notify Me
            </button>
          ) : (
            <AnimatePresence mode="popLayout" initial={false}>
              {cartQty > 0 ? (
                <motion.div
                  key="stepper"
                  layout
                  initial={{ opacity: 0, scale: 0.95 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.95 }}
                  className="flex h-8 w-full items-center justify-between rounded-lg bg-purple px-1 text-white shadow-xs"
                  onClick={(e) => e.preventDefault()}
                >
                  <button
                    type="button"
                    disabled={adding}
                    onClick={() => setQuantity(first.variantId, cartQty - 1, { productId: product.productId, name: product.name })}
                    className="flex h-7 w-7 items-center justify-center rounded-md hover:bg-purple-hover disabled:opacity-50"
                    aria-label={`Decrease ${product.name} quantity`}
                  >
                    <Minus size={13} />
                  </button>
                  <span className="font-tabular text-xs font-bold">{qty(cartQty)}</span>
                  <button
                    type="button"
                    disabled={adding}
                    onClick={() => setQuantity(first.variantId, cartQty + 1, { productId: product.productId, name: product.name })}
                    className="flex h-7 w-7 items-center justify-center rounded-md hover:bg-purple-hover disabled:opacity-50"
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
                  initial={{ opacity: 0, scale: 0.95 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.95 }}
                  onClick={() => onAdd?.({ ...first, productId: product.productId, productName: product.name })}
                  disabled={adding}
                  whileTap={{ scale: 0.97 }}
                  className="inline-flex h-8 w-full items-center justify-center gap-1 rounded-lg bg-brand px-3 text-xs font-bold tracking-wide text-white shadow-xs transition hover:bg-purple disabled:opacity-50"
                  aria-label={`Add ${product.name} to cart`}
                >
                  {adding ? 'Adding…' : '+ Add to Cart'}
                </motion.button>
              )}
            </AnimatePresence>
          )}
        </div>
      </div>
    </div>
  );
}
