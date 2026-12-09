import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';

import { api, newIdempotencyKey } from '../lib/api.js';
import { getGuestToken } from '../lib/guestCart.js';
import { outletBlockedReason, useStoreStatus } from '../lib/storeStatus.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, ErrorCard, Stepper, inputCls } from '../components/ui.jsx';
import CategoryFallbackIllustration from '../components/BotanicalArt.jsx';
import { money, qty, variantLabel } from '../lib/format.js';
import { FadeIn } from '../components/animate.jsx';

export default function CartPage() {
  const { isAuthed, ready } = useAuth();
  const { cart, refresh, setQuantity, removeItem, pendingSync, syncing } = useCart();
  const toast = useToast();
  const navigate = useNavigate();
  const [coupon, setCoupon] = useState('');
  const [couponInfo, setCouponInfo] = useState(null);
  const [couponError, setCouponError] = useState('');
  const [busy, setBusy] = useState(false);
  const [issues, setIssues] = useState([]);
  const outlet = useStoreStatus(cart?.storeId);
  const outletBlocked = outletBlockedReason(outlet);

  useEffect(() => { if (ready) refresh(); }, [ready, refresh]);

  if (!ready) return null;
  // Guests browse and build a cart without signing in; checkout redirects to
  // phone verification (RequireAuth on /checkout) and merges the cart after.
  const guestOpts = isAuthed ? {} : { auth: false, guestToken: getGuestToken() };
  if (!cart) return <div className="py-10 text-center text-sm text-muted">Loading cart…</div>;
  if (!cart.items?.length) {
    return <EmptyState title="Your cart is empty" body="Fresh produce is waiting."
      action={<Link to="/products" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Start shopping</Link>} />;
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

  const subtotal = Number(cart.totals?.itemsSubtotal || 0);

  return (
    <div className="grid gap-6 lg:grid-cols-3">
      <div className="flex flex-col gap-4 lg:col-span-2">
        <div className="flex items-center justify-between rounded-md border border-brand-soft bg-brand-soft px-4 py-2.5 text-sm">
          <span>Items from <strong>{cart.storeName || 'selected outlet'}</strong></span>
          <Link to="/location" className="font-semibold text-brand hover:underline">Change</Link>
        </div>

        {outletBlocked && (
          <div className="rounded-md border border-danger/40 bg-danger-soft px-4 py-2.5 text-sm text-danger" role="alert">
            {outletBlocked} You can keep your cart — checkout will be available when the outlet reopens.
          </div>
        )}

        {pendingSync > 0 && (
          <div className="rounded-md border border-amber-300 bg-amber-50 px-4 py-2.5 text-sm text-amber-800" role="status">
            {syncing
              ? `Syncing ${pendingSync} offline change(s)…`
              : `${pendingSync} change(s) saved offline — prices and stock will be confirmed when you reconnect. Checkout is unavailable until then.`}
          </div>
        )}

        {issues.length > 0 && (
          <div className="rounded-md border border-warning/40 bg-warning-soft px-4 py-3 text-sm text-warning">
            Some items need attention — <Link to="/cart/migration" className="font-semibold underline">review cart</Link>
          </div>
        )}

        <div className="overflow-hidden rounded-xl border border-black/[0.06] bg-white shadow-xs">
          <AnimatePresence initial={false}>
          {cart.items.map((item) => (
            <motion.div key={item.variantId ?? `p${item.productId}`}
              layout
              initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, x: -24, transition: { duration: 0.18 } }}
              transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
              className="flex items-center gap-3 border-b border-line p-3 last:border-0">
              <div className="h-16 w-16 shrink-0 overflow-hidden rounded-md bg-gradient-to-br from-brand-soft/70 to-[#f3efe6]"><CategoryFallbackIllustration product={{ name: item.productName }} className="h-full w-full" /></div>
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-semibold">{item.productName}{item.offlinePending && <span className="ml-1.5 rounded bg-amber-100 px-1.5 py-0.5 text-[10px] font-bold text-amber-800">PENDING</span>}</p>
                <p className="text-xs text-muted">{variantLabel(item.variantName, item.unit)} · {money(item.unitPrice)} each</p>
                {item.availabilityStatus && item.availabilityStatus !== 'IN_STOCK' && (
                  <p className="mt-0.5 text-xs font-medium text-warning">{item.availabilityStatus === 'OUT_OF_STOCK' ? 'Out of stock' : item.availabilityStatus === 'LOW_STOCK' ? `Only ${qty(item.availableQty)} left` : item.availabilityStatus}</p>
                )}
              </div>
              <Stepper value={item.quantity}
                onChange={(q) => setQuantity(item.variantId, q, { productId: item.productId, name: item.productName, unitPrice: item.unitPrice }).catch((e) => toast.error(e.message))}
                min={0} max={item.availableQty != null ? Number(item.availableQty) : undefined} />
              <span className="w-20 text-right font-tabular text-sm font-bold">{money(item.lineTotal)}</span>
              <button onClick={() => removeItem(item.variantId, { productId: item.productId, name: item.productName, unitPrice: item.unitPrice }).catch((e) => toast.error(e.message))}
                className="rounded-md p-1.5 text-muted hover:bg-danger-soft hover:text-danger" aria-label={`Remove ${item.productName}`}>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M4 7h16M9 7V4h6v3m-8 0l1 13h8l1-13"/></svg>
              </button>
            </motion.div>
          ))}
          </AnimatePresence>
        </div>
        <Link to="/products" className="text-sm font-medium text-brand hover:underline">← Continue shopping</Link>
      </div>

      <aside className="lg:sticky lg:top-24 lg:self-start">
        <FadeIn className="rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
          <h2 className="text-lg font-semibold">Order summary</h2>
          <div className="mt-3 flex justify-between text-sm"><span className="text-ink-soft">Items subtotal</span><span className="font-tabular">{money(subtotal)}</span></div>
          {couponInfo && (
            <div className="mt-2 flex justify-between text-sm text-success">
              <span>Coupon {couponInfo.code}</span>
              <button className="text-xs text-muted underline" onClick={() => { setCouponInfo(null); setCoupon(''); }}>remove</button>
            </div>
          )}

          <div className="mt-3 flex gap-2">
            <input className={inputCls} placeholder="Coupon code" value={coupon} onChange={(e) => setCoupon(e.target.value.toUpperCase())} />
            <button onClick={applyCoupon} disabled={busy || !coupon.trim()} className="h-11 shrink-0 rounded-md border border-brand px-4 text-sm font-semibold text-brand disabled:opacity-40">Apply</button>
          </div>
          {couponError && <p className="mt-1 text-xs text-danger">{couponError}</p>}

          <div className="mt-4 flex items-center justify-between border-t border-line pt-4">
            <span className="font-semibold">Estimated total</span>
            <span className="font-tabular text-xl font-bold">{money(subtotal - (couponInfo?.discountAmount ? Number(couponInfo.discountAmount) : 0))}</span>
          </div>
          <p className="mt-1 text-xs text-muted">Delivery fee and taxes calculated at checkout.</p>
          <button onClick={checkout} disabled={busy || !!outletBlocked}
            className="mt-4 h-12 w-full rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
            {busy ? 'Checking…' : outletBlocked ? 'Outlet unavailable' : 'Proceed to Checkout'}
          </button>
        </FadeIn>
      </aside>
    </div>
  );
}
