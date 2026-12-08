import { useState } from 'react';
import { Link } from 'react-router-dom';

import { useCart } from '../lib/cart.jsx';
import { outletBlockedReason } from '../lib/storeStatus.js';

import { assetUrl, money, qty, variantLabel } from '../lib/format.js';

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

export function ProductCard({ product, onAdd, adding }) {
  const { cart, setQuantity } = useCart();
  const first = product.variants?.[0];
  const status = first?.availabilityStatus || 'INACTIVE';
  const price = first?.unitPrice;
  const mrp = first?.mrp;
  const discount = mrp && price && Number(mrp) > Number(price)
    ? Math.round((1 - Number(price) / Number(mrp)) * 100) : null;
  const out = !canAdd(status);
  const unitLabel = variantLabel(first?.name, first?.unit);
  const cartQty = cart?.items?.find((i) => String(i.variantId) === String(first?.variantId))?.quantity || 0;
  const [imgFailed, setImgFailed] = useState(false);

  return (
    <div className={`group flex flex-col overflow-hidden rounded-md border border-line bg-white shadow-card ${out ? 'opacity-80' : ''}`}>
      <Link to={`/p/${product.slug}?storeId=${product.storeId ?? ''}`} className="relative block aspect-square overflow-hidden bg-gradient-to-br from-brand-soft via-canvas to-brand-soft/60">
        {product.imageUrl && !imgFailed ? (
          <img src={assetUrl(product.imageUrl)} alt={product.name} className="h-full w-full object-cover" loading="lazy" decoding="async"
            onError={() => setImgFailed(true)} />
        ) : (
          <div className="flex h-full items-center justify-center text-6xl" aria-hidden>📦</div>
        )}
        {discount && <span className="absolute left-2 top-2 rounded-full bg-accent px-2 py-0.5 text-[11px] font-bold text-white">{discount}% off</span>}
      </Link>
      <div className="flex flex-1 flex-col gap-1 p-2.5 sm:p-3">
        <Link to={`/p/${product.slug}?storeId=${product.storeId ?? ''}`} className="line-clamp-2 text-sm font-semibold leading-snug hover:text-brand">
          {product.name}
        </Link>
        {product.nameKn && <p className="text-xs text-muted" lang="kn">{product.nameKn}</p>}
        <p className="text-xs text-muted">{unitLabel}</p>
        <div className="mt-auto flex items-end justify-between gap-2 pt-1">
          <div>
            <span className="font-tabular text-sm font-bold">{money(price)}</span>
            {mrp && Number(mrp) > Number(price) && (
              <span className="ml-1 text-xs text-muted line-through">{money(mrp)}</span>
            )}
          </div>
          {out ? (
            <AvailabilityBadge status={status} availableQty={first?.availableQty} />
          ) : cartQty > 0 ? (
            <div className="flex items-center gap-1" onClick={(e) => e.preventDefault()}>
              <button
                onClick={() => setQuantity(first.variantId, cartQty - 1, { productId: product.productId })}
                className="flex h-8 w-8 items-center justify-center rounded-l-md border border-line bg-white text-base font-bold text-ink-soft hover:text-brand"
                aria-label={`Decrease ${product.name} quantity`}>−</button>
              <span className="flex h-8 w-8 items-center justify-center border-y border-line bg-white font-tabular text-xs font-bold">{cartQty}</span>
              <button
                onClick={() => setQuantity(first.variantId, cartQty + 1, { productId: product.productId })}
                className="flex h-8 w-8 items-center justify-center rounded-r-md border border-line bg-white text-base font-bold text-ink-soft hover:text-brand"
                aria-label={`Increase ${product.name} quantity`}>+</button>
            </div>
          ) : (
            <button
              onClick={() => onAdd?.({ ...first, productId: product.productId, productName: product.name })}
              disabled={adding}
              className="min-h-[44px] rounded-md bg-brand px-3 text-xs font-semibold text-white hover:bg-brand-dark disabled:opacity-50"
              aria-label={`Add ${product.name} to cart`}
            >
              {adding ? '…' : 'Add'}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}

export function ProductGrid({ products, onAdd, addingId }) {
  if (!products?.length) return null;
  return (
    <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">
      {products.map((p) => (
        <ProductCard key={p.productId} product={{ ...p, storeId: p.storeId }} onAdd={onAdd} adding={addingId === p.variants?.[0]?.variantId} />
      ))}
    </div>
  );
}

export function Skeleton({ className = '' }) {
  return <div className={`animate-pulse rounded-md bg-line/60 ${className}`} />;
}

export function ProductGridSkeleton({ count = 10 }) {
  return (
    <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="overflow-hidden rounded-md border border-line bg-white">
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

export function EmptyState({ title, body, action }) {
  return (
    <div className="flex flex-col items-center gap-3 rounded-lg border border-dashed border-line bg-white px-6 py-14 text-center">
      <div className="text-4xl" aria-hidden>🧺</div>
      <h3 className="text-lg font-semibold">{title}</h3>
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

export function Stepper({ value, onChange, min = 0, max }) {
  const dec = () => onChange(Math.max(min, (Number(value) || 0) - 1));
  const inc = () => onChange(max == null ? (Number(value) || 0) + 1 : Math.min(max, (Number(value) || 0) + 1));
  return (
    <div className="inline-flex items-center rounded-md border border-line bg-white">
      <button type="button" onClick={dec} disabled={Number(value) <= min}
        className="flex h-9 w-9 items-center justify-center text-lg font-bold text-ink-soft hover:text-brand disabled:opacity-40"
        aria-label="Decrease quantity">−</button>
      <span className="w-10 text-center font-tabular text-sm font-semibold">{qty(value)}</span>
      <button type="button" onClick={inc} disabled={max != null && Number(value) >= max}
        className="flex h-9 w-9 items-center justify-center text-lg font-bold text-ink-soft hover:text-brand disabled:opacity-40"
        aria-label="Increase quantity">+</button>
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
