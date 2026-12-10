import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Link } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';
import { Bell, Heart, Minus, Plus, X } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useLoginModal } from '../lib/loginModal.jsx';
import { useToast } from '../lib/toast.jsx';
import { outletBlockedReason } from '../lib/storeStatus.js';

import { assetUrl, money, qty, variantLabel, ORDER_STATUS_LABELS } from '../lib/format.js';
import CategoryFallbackIllustration, { categoryKeyFor } from './BotanicalArt.jsx';
import { Stagger, StaggerItem } from './animate.jsx';

const STATUS_STYLES = {
  IN_STOCK: 'bg-success-soft text-success',
  LOW_STOCK: 'bg-warning-soft text-warning',
  OUT_OF_STOCK: 'bg-danger-soft text-danger',
  NOT_OFFERED: 'bg-neutral-soft text-neutral',
  INACTIVE: 'bg-neutral-soft text-neutral',
};

const STATUS_LABELS = {
  IN_STOCK: 'In Stock',
  LOW_STOCK: 'Low Stock',
  OUT_OF_STOCK: 'Out of Stock',
  NOT_OFFERED: 'Not offered at this outlet',
  INACTIVE: 'Unavailable',
};

export function AvailabilityBadge({ status, availableQty }) {
  const s = status || 'INACTIVE';
  const label = s === 'LOW_STOCK' && availableQty != null
    ? `Low Stock · Only ${qty(availableQty)} left`
    : STATUS_LABELS[s] || s;
  return (
    <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-[11px] font-medium ${STATUS_STYLES[s] || STATUS_STYLES.INACTIVE}`}>
      {label}
    </span>
  );
}

export function canAdd(status) {
  return status === 'IN_STOCK' || status === 'LOW_STOCK';
}

/* ---------- Wishlist ---------- */

// Shared wishlist id set — populated lazily once per session so every card
// heart renders the correct filled/outline state without N requests.
let wishlistPromise = null;
function wishlistIds() {
  if (!wishlistPromise) {
    wishlistPromise = api('/wishlist')
      .then((rows) => new Set((rows || []).map((i) => String(i.productId))))
      .catch(() => new Set());
  }
  return wishlistPromise;
}
function refreshWishlistCache() {
  wishlistPromise = null;
}

function useWishlist(productId) {
  const { isAuthed, ready } = useAuth();
  const { openLogin } = useLoginModal();
  const toast = useToast();
  const [wished, setWished] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!ready || !isAuthed || productId == null) return;
    let cancelled = false;
    wishlistIds().then((set) => { if (!cancelled) setWished(set.has(String(productId))); });
    return () => { cancelled = true; };
  }, [ready, isAuthed, productId]);

  const toggle = async (e) => {
    e?.preventDefault?.();
    e?.stopPropagation?.();
    if (!isAuthed) { openLogin(); return; }
    if (busy || productId == null) return;
    setBusy(true);
    const next = !wished;
    setWished(next); // optimistic
    try {
      if (next) {
        await api('/wishlist', { method: 'POST', body: { productId } });
        toast.toast('Saved to wishlist');
      } else {
        await api(`/wishlist/items/${productId}`, { method: 'DELETE' });
      }
      refreshWishlistCache();
    } catch (err) {
      setWished(!next);
      toast.error(err.message || 'Could not update wishlist');
    } finally {
      setBusy(false);
    }
  };

  return { wished, toggle, busy };
}

/* ---------- Product card ---------- */

function packLabel(v) {
  const name = (v?.name || '').trim();
  if (name) return name;
  const unit = (v?.unit || '').trim();
  return unit ? unit.toUpperCase() : 'Pack';
}

export function ProductCard({ product, onAdd, adding }) {
  const { cart, setQuantity } = useCart();
  const toast = useToast();
  const variants = product.variants?.length ? product.variants : [];
  const [sel, setSel] = useState(0);
  const first = variants[Math.min(sel, Math.max(0, variants.length - 1))] || variants[0] || {};
  const status = first?.availabilityStatus || 'INACTIVE';
  const price = first?.unitPrice;
  const mrp = first?.mrp;
  const discount = mrp && price && Number(mrp) > Number(price)
    ? Math.round((1 - Number(price) / Number(mrp)) * 100) : null;
  const out = !canAdd(status);
  const unitLabel = variantLabel(first?.name, first?.unit);
  const cartQty = cart?.items?.find((i) => String(i.variantId) === String(first?.variantId))?.quantity || 0;
  const [imgFailed, setImgFailed] = useState(false);
  const { wished, toggle: toggleWish, busy: wishBusy } = useWishlist(product.productId);
  const showVariants = variants.length > 1;

  const notifyMe = () => toast.info(`We'll let you know when ${product.name} is back in stock.`);

  return (
    <div className={`group flex h-full flex-col overflow-hidden rounded-xl border border-stone-200/80 bg-white shadow-xs transition-all duration-200 hover:border-brand/30 hover:shadow-md ${out ? 'opacity-75' : ''}`}>
      <Link to={`/p/${product.slug}?storeId=${product.storeId ?? ''}`} className="relative block aspect-[4/3] overflow-hidden bg-stone-50">
        {product.imageUrl && !imgFailed ? (
          <img src={assetUrl(product.imageUrl)} alt={product.name} className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]" loading="lazy" decoding="async"
            onError={() => setImgFailed(true)} />
        ) : (
          <CategoryFallbackIllustration product={product} className="h-full w-full" />
        )}
        {discount && <span className="absolute left-2 top-2 rounded-full bg-accent px-2 py-0.5 font-tabular text-[11px] font-bold text-white shadow-xs">{discount}% off</span>}
        {out && (
          <span className="absolute bottom-2 left-2">
            <AvailabilityBadge status={status} availableQty={first?.availableQty} />
          </span>
        )}
        <motion.button
          type="button"
          onClick={toggleWish}
          disabled={wishBusy}
          whileTap={{ scale: 0.85 }}
          whileHover={{ scale: 1.08 }}
          className="absolute right-2 top-2 flex h-8 w-8 items-center justify-center rounded-full border border-black/[0.06] bg-white/90 shadow-xs backdrop-blur-sm transition-colors hover:bg-white"
          aria-label={wished ? `Remove ${product.name} from wishlist` : `Save ${product.name} to wishlist`}
          aria-pressed={wished}
        >
          <Heart size={16} className={wished ? 'fill-danger text-danger' : 'text-ink-soft'} />
        </motion.button>
      </Link>
      <div className="flex flex-1 flex-col gap-1 p-2.5 sm:p-3">
        <Link to={`/p/${product.slug}?storeId=${product.storeId ?? ''}`} className="line-clamp-2 font-display text-sm font-semibold leading-snug text-ink hover:text-brand">
          {product.name}
        </Link>
        {product.nameKn && <p className="line-clamp-1 text-xs text-muted" lang="kn">{product.nameKn}</p>}
        <p className="text-xs text-muted">{unitLabel}</p>
        {showVariants && (
          <div className="mt-0.5 flex gap-1 overflow-x-auto pb-0.5 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden" role="group" aria-label="Pack sizes">
            {variants.slice(0, 5).map((v, i) => {
              const active = i === Math.min(sel, variants.length - 1);
              const vStatus = v.availabilityStatus || 'INACTIVE';
              return (
                <button
                  key={v.variantId ?? i}
                  type="button"
                  onClick={() => setSel(i)}
                  disabled={!canAdd(vStatus)}
                  className={`shrink-0 rounded-full border px-2 py-0.5 text-[11px] font-semibold transition-colors ${
                    active ? 'border-brand bg-brand text-white' : 'border-line bg-white text-ink-soft hover:border-brand/50'
                  } ${!canAdd(vStatus) ? 'opacity-40' : ''}`}
                  aria-pressed={active}
                >
                  {packLabel(v)}
                </button>
              );
            })}
          </div>
        )}
        <div className="mt-auto flex items-end justify-between gap-2 pt-1.5">
          <div>
            <span className="font-display font-tabular text-base font-bold tracking-tight">{money(price)}</span>
            {mrp && Number(mrp) > Number(price) && (
              <span className="ml-1 font-tabular text-xs text-muted line-through">{money(mrp)}</span>
            )}
          </div>
          <motion.div layout transition={{ type: 'spring', stiffness: 500, damping: 32 }} className="flex items-center">
            <AnimatePresence mode="popLayout" initial={false}>
              {out ? (
                <motion.button
                  key="notify"
                  type="button"
                  layout
                  initial={{ opacity: 0, scale: 0.85 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0, scale: 0.85 }}
                  onClick={notifyMe}
                  className="inline-flex min-h-[36px] items-center gap-1 rounded-full border border-line bg-white px-2.5 text-[11px] font-semibold text-ink-soft hover:border-brand hover:text-brand"
                  aria-label={`Notify me when ${product.name} is back in stock`}
                >
                  <Bell size={12} /> Notify Me
                </motion.button>
              ) : cartQty > 0 ? (
                <motion.div
                  key="stepper"
                  layout
                  initial={{ opacity: 0, scale: 0.85 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0, scale: 0.85 }}
                  className="flex items-center rounded-full border border-line bg-white shadow-xs"
                  onClick={(e) => e.preventDefault()}
                >
                  <button
                    onClick={() => setQuantity(first.variantId, cartQty - 1, { productId: product.productId, name: product.name })}
                    className="flex h-8 w-8 items-center justify-center rounded-l-full text-ink-soft hover:text-brand"
                    aria-label={`Decrease ${product.name} quantity`}><Minus size={14} /></button>
                  <span className="w-7 text-center font-tabular text-xs font-bold">{qty(cartQty)}</span>
                  <button
                    onClick={() => setQuantity(first.variantId, cartQty + 1, { productId: product.productId, name: product.name })}
                    className="flex h-8 w-8 items-center justify-center rounded-r-full text-ink-soft hover:text-brand"
                    aria-label={`Increase ${product.name} quantity`}><Plus size={14} /></button>
                </motion.div>
              ) : (
                <motion.button
                  key="add"
                  type="button"
                  layout
                  initial={{ opacity: 0, scale: 0.85 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0, scale: 0.85 }}
                  onClick={() => onAdd?.({ ...first, productId: product.productId, productName: product.name })}
                  disabled={adding}
                  whileTap={{ scale: 0.92 }}
                  className="inline-flex min-h-[36px] items-center gap-1 rounded-full bg-brand px-3.5 text-xs font-semibold text-white shadow-xs hover:bg-brand-dark disabled:opacity-50"
                  aria-label={`Add ${product.name} to cart`}
                >
                  <Plus size={14} /> {adding ? '…' : 'Add'}
                </motion.button>
              )}
            </AnimatePresence>
          </motion.div>
        </div>
      </div>
    </div>
  );
}

export function ProductGrid({ products, onAdd, addingId }) {
  if (!products?.length) return null;
  return (
    <Stagger className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">
      {products.map((p) => (
        <StaggerItem key={p.productId} className="h-full">
          <ProductCard product={{ ...p, storeId: p.storeId }} onAdd={onAdd} adding={addingId === p.variants?.[0]?.variantId} />
        </StaggerItem>
      ))}
    </Stagger>
  );
}

export function Skeleton({ className = '' }) {
  return <div className={`shimmer rounded-md ${className}`} />;
}

export function ProductGridSkeleton({ count = 10 }) {
  return (
    <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="overflow-hidden rounded-xl border border-black/[0.06] bg-white">
          <Skeleton className="aspect-square rounded-none" />
          <div className="space-y-2 p-3">
            <Skeleton className="h-3 w-3/4" />
            <Skeleton className="h-3 w-1/2" />
            <Skeleton className="h-4 w-1/3" />
          </div>
        </div>
      ))}
    </div>
  );
}

/** Horizontal category-chip row skeleton shown while categories load. */
export function CategoryRowSkeleton({ count = 6 }) {
  return (
    <div className="-mx-4 flex gap-3 overflow-hidden px-4 pb-2">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="flex min-w-[104px] flex-1 basis-[104px] flex-col items-center gap-2 rounded-md border border-line bg-white p-3 sm:min-w-[120px] sm:basis-[120px]">
          <Skeleton className="h-11 w-11 rounded-full" />
          <Skeleton className="h-3 w-3/4" />
        </div>
      ))}
    </div>
  );
}

export function EmptyState({ title, body, action }) {
  return (
    <div className="flex flex-col items-center gap-3 rounded-xl border border-dashed border-line bg-white px-6 py-14 text-center">
      <div className="text-4xl" aria-hidden>🧺</div>
      <h3 className="font-display text-lg font-semibold">{title}</h3>
      {body && <p className="max-w-sm text-sm text-ink-soft">{body}</p>}
      {action}
    </div>
  );
}

export function ErrorCard({ error, onRetry }) {
  const fields = error?.details?.errors;
  return (
    <div className="flex flex-col items-center gap-3 rounded-lg border border-danger/30 bg-danger-soft px-6 py-10 text-center">
      <h3 className="font-semibold text-danger">Something went wrong</h3>
      <p className="text-sm text-ink-soft">{error?.message || 'Please try again.'}</p>
      {Array.isArray(fields) && fields.length > 0 && (
        <ul className="text-sm text-danger">
          {fields.map((f, i) => <li key={i}>{f.field}: {f.message}</li>)}
        </ul>
      )}
      {onRetry && (
        <button onClick={onRetry} className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white hover:bg-brand-dark">
          Try again
        </button>
      )}
    </div>
  );
}

/* ---------- Buttons & badges ---------- */

const BTN_VARIANTS = {
  primary: 'bg-brand text-white hover:bg-brand-dark shadow-xs',
  secondary: 'border border-line bg-white text-ink-soft hover:bg-neutral-soft',
  ghost: 'text-ink-soft hover:bg-neutral-soft',
  danger: 'bg-danger text-white hover:opacity-90',
  accent: 'bg-accent text-white hover:brightness-95',
};
const BTN_SIZES = {
  sm: 'h-8 px-3 text-xs',
  md: 'h-10 px-4 text-sm',
  lg: 'h-12 px-6 text-base',
};

export function Button({ variant = 'primary', size = 'md', className = '', type = 'button', ...rest }) {
  return (
    <button
      type={type}
      className={`inline-flex items-center justify-center gap-1.5 rounded-md font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-50 ${BTN_VARIANTS[variant] || BTN_VARIANTS.primary} ${BTN_SIZES[size] || BTN_SIZES.md} ${className}`}
      {...rest}
    />
  );
}

export function IconButton({ label, className = '', children, ...rest }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      className={`inline-flex h-9 w-9 items-center justify-center rounded-md text-ink-soft transition-colors hover:bg-neutral-soft hover:text-ink disabled:cursor-not-allowed disabled:opacity-40 ${className}`}
      {...rest}
    >
      {children}
    </button>
  );
}

const BADGE_TONES = {
  green: 'bg-success-soft text-success',
  red: 'bg-danger-soft text-danger',
  amber: 'bg-warning-soft text-warning',
  blue: 'bg-info-soft text-info',
  gray: 'bg-neutral-soft text-neutral',
  brand: 'bg-brand-soft text-brand',
};

export function Badge({ tone = 'gray', children, className = '' }) {
  return (
    <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-[11px] font-semibold ${BADGE_TONES[tone] || BADGE_TONES.gray} ${className}`}>
      {children}
    </span>
  );
}

const ORDER_STATUS_TONES = {
  PLACED: 'blue', CONFIRMED: 'brand', PICKING: 'brand', PACKED: 'brand',
  READY_FOR_DISPATCH: 'amber', OUT_FOR_DELIVERY: 'amber',
  DELIVERED: 'green', CANCELLED: 'red', FAILED: 'red',
};

/** Semantic-toned badge for order statuses. */
export function OrderStatusBadge({ status, className = '' }) {
  const label = ORDER_STATUS_LABELS[status] || (status || '').replace(/_/g, ' ');
  return <Badge tone={ORDER_STATUS_TONES[status] || 'gray'} className={className}>{label}</Badge>;
}

/* ---------- Modal ---------- */

export function Modal({ open, onClose, title, children, wide }) {
  const panelRef = useRef(null);
  const previouslyFocused = useRef(null);

  useEffect(() => {
    if (!open) return;
    previouslyFocused.current = document.activeElement;
    const onKey = (e) => {
      if (e.key === 'Escape') { onClose?.(); return; }
      if (e.key === 'Tab' && panelRef.current) {
        const focusables = panelRef.current.querySelectorAll(
          'button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])',
        );
        if (focusables.length === 0) { e.preventDefault(); return; }
        const first = focusables[0];
        const last = focusables[focusables.length - 1];
        if (e.shiftKey && document.activeElement === first) {
          e.preventDefault(); last.focus();
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault(); first.focus();
        }
      }
    };
    window.addEventListener('keydown', onKey);
    // Move focus into the dialog after it mounts.
    const t = setTimeout(() => {
      const first = panelRef.current?.querySelector(
        'button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])',
      );
      (first || panelRef.current)?.focus?.();
    }, 30);
    return () => {
      window.removeEventListener('keydown', onKey);
      clearTimeout(t);
      previouslyFocused.current?.focus?.();
    };
  }, [open, onClose]);

  return createPortal(
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-[95] flex items-center justify-center p-4">
          <motion.div
            className="absolute inset-0 bg-ink/40 backdrop-blur-[2px]"
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            onClick={onClose} aria-hidden
          />
          <motion.div
            ref={panelRef}
            tabIndex={-1}
            role="dialog" aria-modal="true" aria-label={title}
            className={`relative max-h-[90vh] w-full overflow-y-auto rounded-xl border border-line bg-white p-5 shadow-lg ${wide ? 'max-w-3xl' : 'max-w-lg'}`}
            initial={{ opacity: 0, scale: 0.96, y: 12 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.97, y: 8 }}
            transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
          >
            <div className="mb-4 flex items-center justify-between gap-3">
              <h2 className="font-display text-base font-semibold">{title}</h2>
              <IconButton label="Close" onClick={onClose} className="shrink-0"><X size={18} /></IconButton>
            </div>
            {children}
          </motion.div>
        </div>
      )}
    </AnimatePresence>,
    document.body,
  );
}

export function Stepper({ value, onChange, min = 0, max }) {
  const dec = () => onChange(Math.max(min, (Number(value) || 0) - 1));
  const inc = () => onChange(max == null ? (Number(value) || 0) + 1 : Math.min(max, (Number(value) || 0) + 1));
  return (
    <div className="inline-flex items-center rounded-full border border-line bg-white shadow-xs">
      <button type="button" onClick={dec} disabled={Number(value) <= min}
        className="flex h-9 w-9 items-center justify-center text-lg font-bold text-ink-soft hover:text-brand disabled:opacity-40"
        aria-label="Decrease quantity"><Minus size={15} /></button>
      <span className="w-10 text-center font-tabular text-sm font-semibold">{qty(value)}</span>
      <button type="button" onClick={inc} disabled={max != null && Number(value) >= max}
        className="flex h-9 w-9 items-center justify-center text-lg font-bold text-ink-soft hover:text-brand disabled:opacity-40"
        aria-label="Increase quantity"><Plus size={15} /></button>
    </div>
  );
}

export function Field({ label, error, hint, children, required }) {
  return (
    <label className="block">
      <span className="mb-1 block text-sm font-medium">
        {label}{required && <span className="text-danger"> *</span>}
      </span>
      {children}
      {error ? <span className="mt-1 block text-xs text-danger">{error}</span>
        : hint ? <span className="mt-1 block text-xs text-muted">{hint}</span> : null}
    </label>
  );
}

export const inputCls = 'h-11 w-full rounded-sm border border-line bg-white px-3 text-base outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft';

/** Outlet operating-status banner: browsing stays available while the outlet
 *  is offline/paused/closed, but ordering is blocked downstream. */
export function OutletStatusNotice({ store, storeName, showChangeLocation }) {
  const reason = outletBlockedReason(store);
  if (!reason) return null;
  return (
    <div className="rounded-md border border-warning/40 bg-warning-soft px-4 py-3 text-sm text-warning" role="alert">
      <strong>{storeName || store?.name || 'This outlet'} is temporarily unavailable.</strong>{' '}
      {reason}
      {showChangeLocation && (
        <> <Link to="/location" className="font-semibold underline">Check another location</Link></>
      )}
    </div>
  );
}

export { categoryKeyFor };
