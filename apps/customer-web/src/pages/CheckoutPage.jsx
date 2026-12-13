import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';

import { api, newIdempotencyKey } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useConnectivity } from '../lib/connectivity.js';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, ErrorCard, Field, inputCls } from '../components/ui.jsx';
import { money } from '../lib/format.js';
import { joinAddr } from '../lib/format.js';
import { dedupeAddresses } from '../lib/addresses.js';
import { geocodeAddress } from '../lib/geocode.js';
import { savePendingPayment } from '../lib/pendingPayment.js';
import { outletBlockedReason, useStoreStatus } from '../lib/storeStatus.js';
import { FadeIn } from '../components/animate.jsx';

export default function CheckoutPage() {
  const { isAuthed, user, addressId: globalAddressId } = useAuth();
  const { cart, refresh } = useCart();
  const toast = useToast();
  const navigate = useNavigate();

  const [addresses, setAddresses] = useState([]);
  const [addressId, setAddressId] = useState(null);
  const [showNewAddr, setShowNewAddr] = useState(false);
  const [addrForm, setAddrForm] = useState({ label: 'Home', contactName: user?.fullName || '', contactPhone: user?.phone || '', line1: '', area: '', city: 'Bengaluru', state: 'Karnataka', pincode: '' });
  const [couponInput, setCouponInput] = useState('');
  const [coupon, setCoupon] = useState(''); // applied coupon — changing it requotes
  const [paymentMethod, setPaymentMethod] = useState('COD');
  const [quote, setQuote] = useState(null);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);
  const [placing, setPlacing] = useState(false);
  const [savingAddress, setSavingAddress] = useState(false);
  const [placeError, setPlaceError] = useState('');
  const { online } = useConnectivity();
  const outlet = useStoreStatus(cart?.storeId);
  const outletBlocked = outletBlockedReason(outlet);
  // One idempotency key per quote — retries of the SAME order attempt reuse it
  // so a lost response can't create a duplicate order.
  const idemRef = useRef({ body: null, key: null });

  // load addresses
  useEffect(() => {
    if (!isAuthed) return;
    api('/addresses').then((r) => {
      // Defensive: legacy duplicate rows may exist until admin dedupe runs —
      // show each distinct address once, preferring the default/first row.
      const list = dedupeAddresses(r.content || r || []);
      setAddresses(list);
      // The globally selected address (header/location sheet) wins over the
      // server default so checkout matches what the customer just chose.
      const def = list.find((a) => a.id === globalAddressId)
        || list.find((a) => a.isDefault) || list[0];
      if (def) setAddressId(def.id);
    }).catch(() => {});
  }, [isAuthed, globalAddressId]);

  const quoteBody = useMemo(() => ({
    addressId: addressId || undefined,
    couponCode: coupon || undefined,
    paymentMethod,
  }), [addressId, coupon, paymentMethod]);

  const loadQuote = async () => {
    if (!addressId) { setQuote(null); setState('ready'); return; }
    setState('loading'); setError(null);
    try {
      const q = await api('/checkout/quote', { method: 'POST', body: quoteBody });
      setQuote(q);
      setState('ready');
      if (q.paymentMethods?.length && !q.paymentMethods.includes(paymentMethod)) {
        setPaymentMethod(q.paymentMethods[0]);
      }
    } catch (e) { setError(e); setState('error'); }
  };

  useEffect(() => { loadQuote(); }, [quoteBody]); // eslint-disable-line react-hooks/exhaustive-deps

  const createAddress = async () => {
    if (savingAddress) return;
    setSavingAddress(true);
    try {
      // Best-effort geocode so polygon delivery zones can be evaluated for
      // this address; null coords fall back to pincode matching. Never
      // fabricated — the backend validates pairing/range too.
      const geo = await geocodeAddress(addrForm);
      const a = await api('/addresses', { method: 'POST', body: {
        ...addrForm,
        latitude: geo?.latitude ?? null,
        longitude: geo?.longitude ?? null,
      } });
      if (a.matchedExisting) {
        // Server recognised an identical saved address — select it, don't duplicate the row.
        setAddresses((x) => (x.some((e) => e.id === a.id) ? x : [...x, a]));
        setAddressId(a.id);
        toast.info('This address is already saved — selected it for you.');
      } else {
        setAddresses((x) => [...x, a]);
        setAddressId(a.id);
        toast.toast('Address saved');
      }
      setShowNewAddr(false);
    } catch (e) { toast.error(e.message); }
    finally { setSavingAddress(false); }
  };

  const placeOrder = async () => {
    if (placing) return;
    if (outletBlocked) { setPlaceError(outletBlocked); return; }
    if (!online) { setPlaceError('You are offline — reconnect before placing your order.'); return; }
    setPlacing(true); setPlaceError('');
    try {
      const bodyKey = JSON.stringify(quoteBody);
      if (idemRef.current.body !== bodyKey) {
        idemRef.current = { body: bodyKey, key: newIdempotencyKey() };
      }
      const placed = await api('/checkout/place', {
        method: 'POST', body: quoteBody, idemKey: idemRef.current.key,
      });
      await refresh();
      if (placed.payment?.razorpayOrderId) {
        savePendingPayment(placed.orderNumber, placed.payment);
        navigate(`/order/${placed.orderNumber}/confirmed?payment=pending`);
      } else {
        navigate(`/order/${placed.orderNumber}/confirmed`);
      }
    } catch (e) {
      if (e.code === 'CART_MIGRATION_REQUIRED' || /migration/i.test(e.message || '')) {
        toast.info('Cart needs review for another outlet', { label: 'Review', onClick: () => navigate('/cart/migration') });
      } else {
        setPlaceError(e.message || 'Could not place order');
      }
    } finally { setPlacing(false); }
  };

  if (!isAuthed) {
    return <EmptyCheckout />;
  }
  if (!cart?.items?.length) {
    return (
      <EmptyState title="Nothing to check out" body="Your cart is empty."
        action={<Link to="/products" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Browse products</Link>} />
    );
  }

  const methods = quote?.paymentMethods || ['COD'];
  const onlineEnabled = methods.includes('ONLINE');

  return (
    <div className="grid gap-6 lg:grid-cols-3">
      <div className="flex flex-col gap-6 lg:col-span-2">
        {/* Address */}
        <FadeIn><section className="rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
          <h2 className="font-semibold">1. Delivery address</h2>
          <div className="mt-3 flex flex-col gap-2">
            {addresses.map((a) => (
              <label key={a.id} className={`flex cursor-pointer items-start gap-3 rounded-md border p-3 ${addressId === a.id ? 'border-brand bg-brand-soft' : 'border-line'}`}>
                <input type="radio" name="addr" checked={addressId === a.id} onChange={() => setAddressId(a.id)} className="mt-1" />
                <span className="text-sm">
                  <strong>{a.label}</strong> — {joinAddr([a.line1, a.area, a.city, a.pincode])}
                  {a.isDefault && <span className="ml-2 rounded-full bg-brand-soft px-2 py-0.5 text-[10px] font-semibold text-brand">Default</span>}
                </span>
              </label>
            ))}
            <button onClick={() => setShowNewAddr(!showNewAddr)} className="text-sm font-medium text-brand hover:underline">
              + Add new address
            </button>
            {showNewAddr && (
              <div className="grid grid-cols-1 gap-3 rounded-md border border-line p-4 sm:grid-cols-2">
                <Field label="Save as">
                  <select className={inputCls} value={addrForm.label} onChange={(e) => setAddrForm({ ...addrForm, label: e.target.value })}>
                    {['Home', 'Work', 'Hotel', 'Other'].map((l) => <option key={l} value={l}>{l}</option>)}
                  </select>
                </Field>
                <Field label="Contact name" required><input className={inputCls} value={addrForm.contactName} onChange={(e) => setAddrForm({ ...addrForm, contactName: e.target.value })} required /></Field>
                <Field label="Contact phone" required><input className={inputCls} inputMode="tel" value={addrForm.contactPhone} onChange={(e) => setAddrForm({ ...addrForm, contactPhone: e.target.value.replace(/\D/g, '').slice(0, 10) })} required /></Field>
                <Field label="Pincode" required><input className={inputCls} inputMode="numeric" maxLength={6} value={addrForm.pincode} onChange={(e) => setAddrForm({ ...addrForm, pincode: e.target.value.replace(/\D/g, '') })} required /></Field>
                <div className="sm:col-span-2"><Field label="Address line" required><input className={inputCls} value={addrForm.line1} onChange={(e) => setAddrForm({ ...addrForm, line1: e.target.value })} required /></Field></div>
                <Field label="Area"><input className={inputCls} value={addrForm.area} onChange={(e) => setAddrForm({ ...addrForm, area: e.target.value })} /></Field>
                <button type="button" onClick={createAddress} disabled={savingAddress} className="h-11 self-end rounded-md bg-brand font-semibold text-white disabled:opacity-50">
                  {savingAddress ? 'Saving…' : 'Save address'}
                </button>
              </div>
            )}
          </div>
          {!addressId && <p className="mt-2 text-sm text-warning">Select or add a delivery address to see pricing.</p>}
        </section></FadeIn>

        {/* Payment */}
        <FadeIn delay={0.08}><section className="rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
          <h2 className="font-semibold">2. Payment method</h2>
          <div className="mt-3 flex flex-col gap-2">
            {methods.map((m) => (
              <label key={m} className={`flex cursor-pointer items-center gap-3 rounded-md border p-3 ${paymentMethod === m ? 'border-brand bg-brand-soft' : 'border-line'}`}>
                <input type="radio" name="pay" checked={paymentMethod === m} onChange={() => setPaymentMethod(m)} />
                <span className="text-sm font-medium">{m === 'COD' ? 'Cash on Delivery' : 'Online payment (UPI, cards, netbanking)'}</span>
              </label>
            ))}
          </div>
          {onlineEnabled && (
            <p className="mt-2 text-xs text-muted">You'll be redirected to our secure payment partner to complete payment.</p>
          )}
        </section></FadeIn>
      </div>

      {/* Summary */}
      <aside className="lg:sticky lg:top-24 lg:self-start">
        <FadeIn delay={0.12} className="rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
          <h2 className="font-semibold">3. Order summary</h2>
          {state === 'loading' && <p className="mt-3 text-sm text-muted">Calculating…</p>}
          {state === 'error' && <div className="mt-3"><ErrorCard error={error} onRetry={loadQuote} /></div>}
          {quote && (
            <div className="mt-3 flex flex-col gap-1.5 text-sm">
              <div className="flex justify-between"><span className="text-ink-soft">Items ({quote.items?.length})</span><span className="font-tabular">{money(quote.itemsSubtotal)}</span></div>
              {Number(quote.discountTotal) > 0 && <div className="flex justify-between text-success"><span>Discount{quote.coupon?.code ? ` (${quote.coupon.code})` : ''}</span><span className="font-tabular">−{money(quote.discountTotal)}</span></div>}
              <div className="flex justify-between"><span className="text-ink-soft">Delivery{quote.delivery?.etaMinutes ? ` · ${quote.delivery.etaMinutes} min` : ''}</span><span className="font-tabular">{Number(quote.deliveryCharge) === 0 ? 'Free' : money(quote.deliveryCharge)}</span></div>
              {Number(quote.taxTotal) > 0 && <div className="flex justify-between"><span className="text-ink-soft">Taxes</span><span className="font-tabular">{money(quote.taxTotal)}</span></div>}
              <div className="mt-2 flex items-center justify-between border-t border-line pt-3">
                <span className="font-semibold">Total</span>
                <span className="font-tabular text-xl font-bold">{money(quote.grandTotal)}</span>
              </div>
              {quote.storeName && <p className="mt-2 text-xs text-muted">Fulfilled by {quote.storeName} outlet</p>}
            </div>
          )}

          <div className="mt-3 flex gap-2">
            <input className={inputCls} placeholder="Coupon code" value={couponInput}
              onChange={(e) => setCouponInput(e.target.value.toUpperCase())} />
            <button type="button" onClick={() => setCoupon(couponInput.trim())}
              disabled={!couponInput.trim()}
              className="h-11 shrink-0 rounded-md border border-brand px-3 text-sm font-semibold text-brand disabled:opacity-40">
              {coupon ? 'Update' : 'Apply'}
            </button>
            {coupon && <button type="button" onClick={() => { setCoupon(''); setCouponInput(''); }}
              className="h-11 shrink-0 rounded-md border border-line px-3 text-sm font-semibold text-ink-soft">Clear</button>}
          </div>

          {placeError && <p className="mt-3 rounded-md bg-danger-soft px-3 py-2 text-sm text-danger">{placeError}</p>}
          {outletBlocked && <p className="mt-3 rounded-md bg-danger-soft px-3 py-2 text-sm text-danger" role="alert">{outletBlocked}</p>}
          {!online && <p className="mt-3 rounded-md bg-warning-soft px-3 py-2 text-sm text-warning">You're offline — checkout requires a connection.</p>}
          <button onClick={placeOrder} disabled={placing || !online || !!outletBlocked || !addressId || !quote?.eligible}
            className="mt-4 h-12 w-full rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
            {placing ? 'Placing order…' : paymentMethod === 'COD' ? 'Place Order (COD)' : 'Confirm & Pay'}
          </button>
          {!quote?.eligible && quote?.issues?.length > 0 && (
            <p className="mt-2 text-xs text-danger">{quote.issues[0]}</p>
          )}
        </FadeIn>
      </aside>
    </div>
  );
}

function EmptyCheckout() {
  return (
    <div className="mx-auto max-w-sm py-16 text-center">
      <h1 className="text-xl font-bold">Sign in to checkout</h1>
      <p className="mt-2 text-sm text-ink-soft">You need an account to place an order.</p>
      <Link to="/login?next=/checkout" className="mt-4 inline-block rounded-md bg-brand px-5 py-2.5 font-semibold text-white">Sign in</Link>
    </div>
  );
}
