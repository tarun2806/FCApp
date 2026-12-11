import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { motion } from 'motion/react';

import { api } from '../lib/api.js';
import RazorpayCheckout from '../components/RazorpayCheckout.jsx';
import { useToast } from '../lib/toast.jsx';
import { ErrorCard, OrderStatusBadge, Skeleton } from '../components/ui.jsx';
import { formatDateTime, money, joinAddr, ORDER_STATUS_LABELS, STATUS_STEPS, qty } from '../lib/format.js';

const CANCELABLE = new Set(['PLACED']);

export default function OrderDetailPage() {
  const { orderNumber } = useParams();
  const toast = useToast();
  const [order, setOrder] = useState(null);
  const [resumePayment, setResumePayment] = useState(null);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  const load = () => {
    setState('loading'); setError(null); setResumePayment(null);
    api(`/orders/${orderNumber}`)
      .then(async (o) => {
        setOrder(o);
        if (o.paymentMethod === 'ONLINE') {
          try { setResumePayment(await api(`/orders/${orderNumber}/payment`)); }
          catch { setResumePayment(null); }
        }
        setState('ready');
      })
      .catch((e) => { setError(e); setState('error'); });
  };
  useEffect(load, [orderNumber]); // eslint-disable-line react-hooks/exhaustive-deps

  const cancel = async () => {
    setBusy(true);
    try {
      await api(`/orders/${orderNumber}/cancel`, { method: 'POST', body: {} });
      toast.toast('Cancellation requested');
      load();
    } catch (e) { toast.error(e.message); }
    finally { setBusy(false); }
  };

  const reorder = async () => {
    setBusy(true);
    try {
      const res = await api(`/orders/${orderNumber}/reorder`, { method: 'POST', body: {} });
      toast.toast(res?.added != null ? `${res.added} item(s) added to cart` : 'Items added to cart');
    } catch (e) { toast.error(e.message); }
    finally { setBusy(false); }
  };

  if (state === 'loading') return <div className="mx-auto max-w-2xl space-y-3"><Skeleton className="h-10 w-56" /><Skeleton className="h-48 w-full" /></div>;
  if (state === 'error') return <ErrorCard error={error} onRetry={load} />;

  const o = order;
  const totals = o.totals || {};
  const stepIdx = STATUS_STEPS.indexOf(o.status);
  const canCancel = CANCELABLE.has(o.status);
  const addr = o.deliveryAddress || {};

  return (
    <div className="mx-auto max-w-2xl">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-mono text-xl font-bold">{o.orderNumber}</h1>
          <p className="mt-0.5 text-sm text-muted">{o.store?.name || 'Outlet'} · placed {formatDateTime(totals.placedAt || o.createdAt)}</p>
        </div>
        <OrderStatusBadge status={o.status} className="px-3 py-1 text-xs" />
      </div>

      {/* Status timeline — connectors draw left→right, dots pop in order */}
      <ol className="mt-5 flex items-center">
        {STATUS_STEPS.map((s, i) => (
          <li key={s} className="flex flex-1 items-center last:flex-none">
            <motion.div
              initial={{ scale: 0.4, opacity: 0 }} animate={{ scale: 1, opacity: 1 }}
              transition={{ delay: 0.15 + i * 0.12, type: 'spring', stiffness: 400, damping: 22 }}
              className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[10px] font-bold ${i <= stepIdx ? 'bg-brand text-white' : 'bg-line text-muted'}`}>{i + 1}</motion.div>
            {i < STATUS_STEPS.length - 1 && (
              <div className={`relative mx-1 h-0.5 flex-1 overflow-hidden rounded ${i < stepIdx ? 'bg-brand/25' : 'bg-line'}`}>
                {i < stepIdx && (
                  <motion.div
                    initial={{ scaleX: 0 }} animate={{ scaleX: 1 }}
                    transition={{ delay: 0.25 + i * 0.12, duration: 0.5, ease: 'easeOut' }}
                    className="absolute inset-0 origin-left bg-brand" />
                )}
              </div>
            )}
          </li>
        ))}
      </ol>
      <div className="mt-1 flex justify-between text-[10px] text-muted"><span>Placed</span><span>Delivered</span></div>

      {/* Items */}
      <section className="mt-6 rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
        <h2 className="font-semibold">Items</h2>
        <ul className="mt-3 divide-y divide-line text-sm">
          {(o.items || []).map((i) => (
            <li key={i.id || i.variantId} className="flex justify-between gap-3 py-2">
              <span className="min-w-0">
                <span className="block truncate font-medium">{i.productName}</span>
                <span className="text-xs text-muted">{[i.variantName, i.sku].filter(Boolean).join(' · ')} × {qty(i.quantity)}</span>
                {i.fulfilmentStatus && i.fulfilmentStatus !== 'PACKED' && <span className="ml-1 text-xs font-medium text-warning">{i.fulfilmentStatus}</span>}
              </span>
              <span className="shrink-0 font-tabular">{money(i.lineTotal)}</span>
            </li>
          ))}
        </ul>
        <div className="mt-3 space-y-1 border-t border-line pt-3 text-sm">
          <div className="flex justify-between"><span className="text-ink-soft">Items subtotal</span><span className="font-tabular">{money(totals.subtotal)}</span></div>
          {Number(totals.discountAmount) > 0 && <div className="flex justify-between text-success"><span>Discount</span><span className="font-tabular">−{money(totals.discountAmount)}</span></div>}
          <div className="flex justify-between"><span className="text-ink-soft">Delivery</span><span className="font-tabular">{Number(totals.deliveryFee) === 0 ? 'Free' : money(totals.deliveryFee)}</span></div>
          {Number(totals.taxAmount) > 0 && <div className="flex justify-between"><span className="text-ink-soft">Taxes</span><span className="font-tabular">{money(totals.taxAmount)}</span></div>}
          <div className="flex justify-between border-t border-line pt-2 font-semibold"><span>Total</span><span className="font-tabular">{money(totals.totalAmount ?? totals.grandTotal)}</span></div>
        </div>
      </section>

      {/* Delivery + payment */}
      <section className="mt-4 grid gap-4 sm:grid-cols-2">
        <div className="rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs text-sm">
          <h2 className="font-semibold">Delivery</h2>
          <p className="mt-2 text-ink-soft">
            {joinAddr([addr.line1, addr.area, addr.city, addr.pincode]) || '—'}
          </p>
          {o.delivery && (
            <p className="mt-2 text-xs text-muted">
              {o.delivery.status}{o.delivery.riderName ? ` · ${o.delivery.riderName}` : ''}
              {o.delivery.trackingUrl && <> · <a href={o.delivery.trackingUrl} target="_blank" rel="noreferrer" className="text-brand underline">Track</a></>}
            </p>
          )}
        </div>
        <div className="rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs text-sm">
          <h2 className="font-semibold">Payment</h2>
          <p className="mt-2 text-ink-soft">{o.paymentMethod === 'COD' ? 'Cash on delivery' : o.paymentMethod}{o.paymentStatus ? ` · ${o.paymentStatus}` : ''}</p>
          {resumePayment?.razorpayOrderId && (
            <RazorpayCheckout orderNumber={orderNumber} payment={resumePayment} autoOpen={false}
              onVerified={load} onCancel={() => {}} />
          )}
        </div>
      </section>

      {/* Status history */}
      {(o.statusHistory || []).length > 0 && (
        <section className="mt-4 rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs">
          <h2 className="font-semibold">History</h2>
          <ul className="mt-2 space-y-1.5 text-sm">
            {o.statusHistory.map((h, i) => (
              <li key={i} className="flex justify-between text-ink-soft">
                <span>{ORDER_STATUS_LABELS[h.toStatus] || h.toStatus}{h.note ? ` — ${h.note}` : ''}</span>
                <span className="text-xs text-muted">{formatDateTime(h.createdAt)}</span>
              </li>
            ))}
          </ul>
        </section>
      )}

      <div className="mt-5 flex gap-3">
        {canCancel && (
          <button onClick={cancel} disabled={busy} className="h-11 flex-1 rounded-md border border-danger px-4 text-sm font-semibold text-danger disabled:opacity-50">
            {busy ? 'Working…' : 'Cancel order'}
          </button>
        )}
        <button onClick={reorder} disabled={busy} className="h-11 flex-1 rounded-md bg-brand px-4 text-sm font-semibold text-white disabled:opacity-50">
          Reorder
        </button>
        <Link to={`/support?orderNumber=${encodeURIComponent(o.orderNumber)}`} className="flex h-11 items-center rounded-md border border-line px-4 text-sm font-semibold">Get help</Link>
        <Link to="/orders" className="flex h-11 items-center rounded-md border border-line px-4 text-sm font-semibold">All orders</Link>
      </div>
    </div>
  );
}
