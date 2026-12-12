import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';
import { ArrowRight, CheckCircle2, MapPin, ShoppingBag, Tag, Trash2, Truck } from 'lucide-react';

import { api } from '../lib/api.js';
import { getGuestToken } from '../lib/guestCart.js';
import { outletBlockedReason, useFreeDelivery, useStoreStatus } from '../lib/storeStatus.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, Stepper, inputCls } from '../components/ui.jsx';
import CategoryFallbackIllustration from '../components/BotanicalArt.jsx';
import { assetUrl, money, qty, variantLabel } from '../lib/format.js';
import { FadeIn } from '../components/animate.jsx';

export default function CartPage() {
  const { isAuthed, ready } = useAuth();
  const { cart, refresh, setQuantity, removeItem, itemCount, pendingSync, syncing } = useCart();
  const toast = useToast();
  const navigate = useNavigate();
  const [coupon, setCoupon] = useState('');
  const [couponInfo, setCouponInfo] = useState(null);
  const [couponError, setCouponError] = useState('');
  const [busy, setBusy] = useState(false);
  const [issues, setIssues] = useState([]);
  const outlet = useStoreStatus(cart?.storeId);
  const outletBlocked = outletBlockedReason(outlet);
  const subtotal = Number(cart?.totals?.itemsSubtotal || 0);
  const { remaining, progress, freeDelivery } = useFreeDelivery(cart?.storeId, subtotal);

  useEffect(() => { if (ready) refresh(); }, [ready, refresh]);

  if (!ready) return <div className="py-10 text-center text-sm text-muted">Loading cart…</div>;
  // Guests browse and build a cart without signing in; checkout redirects to
  // phone verification (RequireAuth on /checkout) and merges the cart after.
  const guestOpts = isAuthed ? {} : { auth: false, guestToken: getGuestToken() };
  if (!cart) return <div className="py-10 text-center text-sm text-muted">Loading cart…</div>;
  if (!cart.items?.length) {
    return (
      <EmptyState
        title="Your cart is empty"
        body="Fresh produce is waiting."
        action={<Link to="/products" className="inline-flex items-center gap-1.5 rounded-lg bg-brand px-5 py-2.5 text-sm font-semibold text-white hover:bg-brand-dark">Start shopping <ArrowRight size={15} /></Link>}
      />
    );
  }

  const applyCoupon = async () => {
    setCouponError(''); setCouponInfo(null); setBusy(true);
    try {
      const res = await api('/coupons/validate', { method: 'POST', ...guestOpts, body: { code: coupon.trim(), storeId: cart.storeId, cartSubtotal: cart.totals?.itemsSubtotal } });
      if (res.valid) setCouponInfo({ code: coupon.trim(), discountAmount: res.discountAmount });
      else setCouponError(res.reason || 'Coupon is not valid');
    } catch (e) { setCouponError(e.message); }
    finally { setBusy(false); }
  };

  const validateCart = async () => {
    try {
      const v = await api('/cart/validate', { method: 'POST', ...guestOpts });
      setIssues(v.issues || []);
      return v;
    } catch (e) { toast.error(e.message); return null; }
  };

  const checkout = async () => {
    setBusy(true);
    const v = await validateCart();
    if (v?.migrationRequired) {
      toast.info('Your cart needs review for a different outlet', { label: 'Review', onClick: () => navigate('/cart/migration') });
      setBusy(false); return;
    }
    if (v && !v.valid) {
      toast.error(v.issues?.[0]?.message || 'Some items need attention');
      setBusy(false); return;
    }
    navigate('/checkout');
    setBusy(false);
  };

  const discount = couponInfo?.discountAmount ? Number(couponInfo.discountAmount) : 0;
  const estimatedTotal = Math.max(0, subtotal - discount);
  const hasOutOfStock = cart.items.some((i) => i.availabilityStatus === 'OUT_OF_STOCK');
  const checkoutDisabled = busy || Boolean(outletBlocked) || pendingSync > 0 || hasOutOfStock;

  return (
    <div className="pb-20 lg:pb-0">
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="flex items-center gap-2 font-display text-2xl font-bold">
            <ShoppingBag size={22} className="text-brand" /> Your cart
            <span className="rounded-full bg-brand-soft px-2.5 py-0.5 font-tabular text-xs font-semibold text-brand-dark">
              {itemCount} {itemCount === 1 ? 'item' : 'items'}
            </span>
          </h1>
        </div>
        <Link to="/products" className="text-sm font-medium text-brand hover:underline">← Continue shopping</Link>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="flex flex-col gap-4 lg:col-span-2">
          <div className="flex items-center justify-between rounded-xl border border-brand-soft bg-brand-soft/70 px-4 py-3 text-sm">
            <span className="flex items-center gap-2">
              <MapPin size={15} className="shrink-0 text-brand" />
              <span>Items from <strong>{cart.storeName || 'selected outlet'}</strong></span>
            </span>
            <Link to="/location" className="font-semibold text-brand hover:underline">Change</Link>
          </div>

          {/* Free-delivery progress */}
          <div className={`rounded-xl border px-4 py-3 ${freeDelivery ? 'border-success/25 bg-success-soft/70' : 'border-black/[0.06] bg-white shadow-xs'}`}>
            <div className={`flex items-center gap-2 text-xs font-medium ${freeDelivery ? 'text-success' : 'text-brand-dark'}`}>
              {freeDelivery ? <CheckCircle2 size={15} className="shrink-0" /> : <Truck size={15} className="shrink-0" />}
              {freeDelivery
                ? <span>Free delivery unlocked on this order</span>
                : <span>Add <strong className="font-tabular">{money(remaining)}</strong> more for <strong>FREE delivery</strong></span>}
            </div>
            <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-brand-soft">
              <motion.div
                className={`h-full rounded-full ${freeDelivery ? 'bg-success' : 'bg-brand'}`}
                initial={false}
                animate={{ width: `${progress * 100}%` }}
                transition={{ type: 'spring', stiffness: 120, damping: 20 }}
              />
            </div>
          </div>

          {outletBlocked && (
            <div className="rounded-xl border border-danger/40 bg-danger-soft px-4 py-3 text-sm text-danger" role="alert">
              {outletBlocked} You can keep your cart — checkout will be available when the outlet reopens.
            </div>
          )}

          {pendingSync > 0 && (
            <div className="rounded-xl border border-amber-300 bg-amber-50 px-4 py-3 text-sm text-amber-800" role="status">
              {syncing
                ? `Syncing ${pendingSync} offline change(s)…`
                : `${pendingSync} change(s) saved offline — prices and stock will be confirmed when you reconnect. Checkout is unavailable until then.`}
            </div>
          )}

          {issues.length > 0 && (
            <div className="rounded-xl border border-warning/40 bg-warning-soft px-4 py-3 text-sm text-warning">
              Some items need attention — <Link to="/cart/migration" className="font-semibold underline">review cart</Link>
            </div>
          )}

          <div className="overflow-hidden rounded-xl border border-black/[0.06] bg-white shadow-xs">
            <AnimatePresence initial={false}>
              {cart.items.map((item) => (
                <motion.div
                  key={item.variantId ?? `p${item.productId}`}
                  layout
                  initial={{ opacity: 0, y: 8 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, x: -24, transition: { duration: 0.18 } }}
                  transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
                  className="flex flex-wrap items-center gap-3 border-b border-line p-3.5 last:border-0 sm:flex-nowrap"
                >
                  <div className="h-16 w-16 shrink-0 overflow-hidden rounded-lg border border-stone-100 bg-[#f8faf7] p-1">
                    {item.imageUrl ? (
                      <img src={assetUrl(item.imageUrl)} alt={item.productName} className="h-full w-full rounded-md object-contain" loading="lazy" />
                    ) : (
                      <CategoryFallbackIllustration product={{ name: item.productName, slug: item.productSlug }} className="h-full w-full" />
                    )}
                  </div>
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-semibold">
                      {item.productName}
                      {item.offlinePending && <span className="ml-1.5 rounded bg-amber-100 px-1.5 py-0.5 text-[10px] font-bold text-amber-800">PENDING</span>}
                    </p>
                    <p className="text-xs text-muted">{variantLabel(item.variantName, item.unit)} · {money(item.unitPrice)} each</p>
                    {item.availabilityStatus && item.availabilityStatus !== 'IN_STOCK' && (
                      <p className={`mt-0.5 text-xs font-medium ${item.availabilityStatus === 'OUT_OF_STOCK' ? 'text-danger' : 'text-warning'}`}>
                        {item.availabilityStatus === 'OUT_OF_STOCK'
                          ? 'Out of stock'
                          : item.availabilityStatus === 'LOW_STOCK'
                            ? `Only ${qty(item.availableQty)} left`
                            : item.availabilityStatus}
                      </p>
                    )}
                  </div>
                  <div className="flex w-full items-center justify-between gap-3 sm:w-auto sm:justify-end">
                    <Stepper
                      value={item.quantity}
                      onChange={(q) => setQuantity(item.variantId, q, { productId: item.productId, name: item.productName, unitPrice: item.unitPrice }).catch((e) => toast.error(e.message))}
                      min={0}
                      max={item.availableQty != null ? Number(item.availableQty) : undefined}
                    />
                    <span className="w-20 text-right font-tabular text-sm font-bold">{money(item.lineTotal)}</span>
                    <button
                      onClick={() => removeItem(item.variantId, { productId: item.productId, name: item.productName, unitPrice: item.unitPrice }).catch((e) => toast.error(e.message))}
                      className="rounded-md p-1.5 text-muted transition hover:bg-danger-soft hover:text-danger"
                      aria-label={`Remove ${item.productName}`}
                    >
                      <Trash2 size={16} />
                    </button>
                  </div>
                </motion.div>
              ))}
            </AnimatePresence>
          </div>
        </div>

        <aside className="lg:sticky lg:top-24 lg:self-start">
          <FadeIn className="rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
            <h2 className="font-display text-lg font-bold">Order summary</h2>
            <div className="mt-3 space-y-2 text-sm">
              <div className="flex justify-between">
                <span className="text-ink-soft">Items subtotal ({itemCount})</span>
                <span className="font-tabular font-medium">{money(subtotal)}</span>
              </div>
              <div className="flex justify-between text-xs text-muted">
                <span>Delivery</span>
                <span className={freeDelivery ? 'font-semibold text-success' : ''}>
                  {freeDelivery ? 'FREE' : 'Calculated at checkout'}
                </span>
              </div>
              {couponInfo && (
                <div className="flex items-center justify-between text-sm text-success">
                  <span className="flex items-center gap-1.5">
                    <Tag size={13} /> {couponInfo.code}
                    <button className="text-xs text-muted underline hover:text-ink" onClick={() => { setCouponInfo(null); setCoupon(''); }}>remove</button>
                  </span>
                  <span className="font-tabular font-semibold">−{money(discount)}</span>
                </div>
              )}
            </div>

            <div className="mt-3.5 flex gap-2">
              <input className={inputCls} placeholder="Coupon code" value={coupon} onChange={(e) => setCoupon(e.target.value.toUpperCase())} />
              <button onClick={applyCoupon} disabled={busy || !coupon.trim()} className="h-11 shrink-0 rounded-lg border border-brand px-4 text-sm font-semibold text-brand transition hover:bg-brand-soft/50 disabled:opacity-40">Apply</button>
            </div>
            {couponError && <p className="mt-1 text-xs text-danger">{couponError}</p>}

            <div className="mt-4 flex items-center justify-between border-t border-line pt-4">
              <span className="font-semibold">Estimated total</span>
              <span className="font-tabular text-xl font-bold">{money(estimatedTotal)}</span>
            </div>
            <p className="mt-1 text-xs text-muted">Delivery fee and taxes calculated at checkout.</p>
            <button
              onClick={checkout}
              disabled={checkoutDisabled}
              className="mt-4 inline-flex h-12 w-full items-center justify-center gap-1.5 rounded-lg bg-brand font-semibold text-white shadow-xs transition hover:bg-brand-dark disabled:opacity-50"
            >
              {busy ? 'Checking…' : outletBlocked ? 'Outlet unavailable' : hasOutOfStock ? 'Remove out-of-stock items' : 'Proceed to Checkout'}
              {!busy && !outletBlocked && !hasOutOfStock && <ArrowRight size={16} />}
            </button>
          </FadeIn>
        </aside>
      </div>

      {/* Mobile sticky checkout bar */}
      <div className="fixed inset-x-0 bottom-14 z-30 border-t border-line bg-white/95 px-4 py-3 backdrop-blur lg:hidden">
        <div className="flex items-center justify-between gap-3">
          <div>
            <p className="text-[11px] text-muted">{itemCount} {itemCount === 1 ? 'item' : 'items'}</p>
            <p className="font-tabular text-base font-bold">{money(estimatedTotal)}</p>
          </div>
          <button
            onClick={checkout}
            disabled={checkoutDisabled}
            className="inline-flex h-11 flex-1 max-w-[220px] items-center justify-center gap-1.5 rounded-lg bg-brand px-4 text-sm font-semibold text-white disabled:opacity-50"
          >
            {busy ? 'Checking…' : outletBlocked ? 'Outlet unavailable' : 'Checkout'} <ArrowRight size={15} />
          </button>
        </div>
      </div>
    </div>
  );
}
