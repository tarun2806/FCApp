import { Fragment, useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { Package } from 'lucide-react';

import { api, newIdempotencyKey } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { formatDateTime, money, ORDER_STATUS_LABELS, NEXT_ACTIONS, ACTION_LABELS, qty } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';

const FULFILMENT = ['', 'PENDING', 'PACKED', 'UNAVAILABLE', 'SUBSTITUTED'];

export default function OrderDetailPage() {
  const { orderId } = useParams();
  const { storeId } = useAuth();
  const { toast, error: toastError } = useToast();
  const [order, setOrder] = useState(null);
  const [err, setErr] = useState(null);
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState('');
  const [rejectOpen, setRejectOpen] = useState(false);
  const [rejectReason, setRejectReason] = useState('');
  const [packed, setPacked] = useState({}); // itemId -> qty string
  const [sub, setSub] = useState({}); // itemId -> {label, price} for SUBSTITUTED proposals
  const [delivery, setDelivery] = useState({ quotes: null, busy: false });

  const load = useCallback(() => {
    if (!storeId) return;
    setErr(null);
    api(`/admin/stores/${storeId}/orders/${orderId}`)
      .then((o) => {
        setOrder(o);
        const p = {};
        const sp = {};
        (o.items || []).forEach((i) => {
          p[i.id] = i.packedQuantity != null ? String(i.packedQuantity) : String(i.quantity);
          sp[i.id] = { label: i.substituteLabel || '', price: i.substituteUnitPrice != null ? String(i.substituteUnitPrice) : '' };
        });
        setPacked(p);
        setSub(sp);
      })
      .catch((e) => setErr(e.message));
  }, [storeId, orderId]);

  useEffect(load, [load]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!storeId) return <EmptyState title="Select an outlet" hint="Choose an outlet from the switcher above." />;
  if (err) return <ErrorState message={err} onRetry={load} />;
  if (!order) return <Skeleton className="h-96" />;

  const o = order;
  const totals = o.totals || {};
  const actions = NEXT_ACTIONS[o.status] || [];

  async function transition(toStatus) {
    setBusy(true);
    try {
      await api(`/admin/stores/${storeId}/orders/${orderId}/status`, { method: 'POST', body: { toStatus, note: note || undefined } });
      toast(ACTION_LABELS[toStatus] || 'Status updated');
      setNote(''); load();
    } catch (e) { toastError(e.message); }
    finally { setBusy(false); }
  }

  const itemBody = (item, fulfilmentStatus) => ({
    packedQuantity: packed[item.id] === '' ? null : Number(packed[item.id]),
    fulfilmentStatus: fulfilmentStatus ?? item.fulfilmentStatus ?? undefined,
    substituteLabel: sub[item.id]?.label || undefined,
    substituteUnitPrice: sub[item.id]?.price === '' || sub[item.id]?.price == null ? undefined : Number(sub[item.id].price),
  });

  async function saveItem(item) {
    setBusy(true);
    try {
      await api(`/admin/stores/${storeId}/orders/${orderId}/items/${item.id}`, {
        method: 'PUT',
        body: itemBody(item),
      });
      toast('Item updated'); load();
    } catch (e) { toastError(e.message); }
    finally { setBusy(false); }
  }

  async function reject() {
    setBusy(true);
    try {
      await api(`/admin/stores/${storeId}/orders/${orderId}/reject`, { method: 'POST', body: { reason: rejectReason } });
      toast('Order rejected'); setRejectOpen(false); setRejectReason(''); load();
    } catch (e) { toastError(e.message); }
    finally { setBusy(false); }
  }

  async function loadQuotes() {
    setDelivery((d) => ({ ...d, busy: true }));
    try {
      const res = await api(`/admin/stores/${storeId}/orders/${orderId}/delivery/quote`, { method: 'POST', body: {} });
      setDelivery({ quotes: res.quotes || res || [], busy: false });
    } catch (e) { toastError(e.message); setDelivery((d) => ({ ...d, busy: false })); }
  }

  async function book(providerCode) {
    setDelivery((d) => ({ ...d, busy: true }));
    try {
      await api(`/admin/stores/${storeId}/orders/${orderId}/delivery/book`, {
        method: 'POST', body: { providerCode }, idemKey: newIdempotencyKey(),
      });
      toast('Delivery booked'); load(); loadQuotes();
    } catch (e) { toastError(e.message); }
    finally { setDelivery((d) => ({ ...d, busy: false })); }
  }

  async function cancelDelivery() {
    setDelivery((d) => ({ ...d, busy: true }));
    try {
      await api(`/admin/stores/${storeId}/orders/${orderId}/delivery/cancel`, { method: 'POST', body: {} });
      toast('Delivery cancelled'); load();
    } catch (e) { toastError(e.message); }
    finally { setDelivery((d) => ({ ...d, busy: false })); }
  }

  return (
    <div>
      <PageHeader
        title={o.orderNumber}
        subtitle={`${o.store?.name || ''} · placed ${formatDateTime(totals.placedAt)}`}
        actions={(
          <div className="flex items-center gap-2">
            <button type="button" onClick={() => window.print()} className="btn-secondary !py-1 !text-xs print:hidden">
              Print invoice
            </button>
            <Badge tone={statusTone(o.status)}>{(o.status || '').replace(/_/g, ' ')}</Badge>
          </div>
        )}
      />
      <Link to="/orders" className="mb-4 inline-block text-xs text-brand hover:underline">← Order queue</Link>

      <div className="grid gap-4 lg:grid-cols-3">
        <div className="space-y-4 lg:col-span-2">
          <Card className="overflow-x-auto">
            <table className="w-full min-w-[640px] text-sm">
              <thead>
                <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                  <th className="px-4 py-2.5 font-medium">Item</th>
                  <th className="px-4 py-2.5 font-medium text-right">Qty</th>
                  <th className="px-4 py-2.5 font-medium text-right">Packed</th>
                  <th className="px-4 py-2.5 font-medium">Fulfilment</th>
                  <th className="px-4 py-2.5 font-medium text-right">Line total</th>
                  <th className="px-4 py-2.5 font-medium" />
                </tr>
              </thead>
              <tbody>
                {(o.items || []).map((i) => (
                  <Fragment key={i.id}>
                  <tr className="border-b border-line last:border-0">
                    <td className="px-4 py-2.5">
                      <div className="flex items-center gap-2.5">
                        {i.imageUrl
                          ? <img src={i.imageUrl} alt="" className="h-10 w-10 shrink-0 rounded-md object-cover" />
                          : <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-md bg-brand-soft text-brand" aria-hidden><Package size={18} /></div>}
                        <div>
                          <div className="font-medium">{i.productName}</div>
                          <div className="text-xs text-muted">{i.variantName}{i.sku ? ` · ${i.sku}` : ''}</div>
                        </div>
                      </div>
                    </td>
                    <td className="px-4 py-2.5 text-right font-tabular">{qty(i.quantity)}</td>
                    <td className="px-4 py-2.5 text-right">
                      <input className={`${inputCls('!w-20 !py-1 text-right')} font-tabular`} inputMode="decimal"
                        value={packed[i.id] ?? ''} onChange={(e) => setPacked({ ...packed, [i.id]: e.target.value })} />
                    </td>
                    <td className="px-4 py-2.5">
                      <select className={inputCls('!w-auto !py-1 text-xs')} disabled={busy} value={i.fulfilmentStatus || ''}
                        onChange={async (e) => {
                          if (busy) return;
                          setBusy(true);
                          try {
                            await api(`/admin/stores/${storeId}/orders/${orderId}/items/${i.id}`, {
                              method: 'PUT', body: itemBody(i, e.target.value || null),
                            });
                            load();
                          } catch (er) { toastError(er.message); }
                          finally { setBusy(false); }
                        }}>
                        {FULFILMENT.map((f) => <option key={f || 'd'} value={f}>{f ? f.replace(/_/g, ' ') : '—'}</option>)}
                      </select>
                    </td>
                    <td className="px-4 py-2.5 text-right font-tabular">{money(i.lineTotal)}</td>
                    <td className="px-4 py-2.5 text-right">
                      <button className="btn-secondary !px-2 !py-1 text-xs" disabled={busy} onClick={() => saveItem(i)}>Save</button>
                      {i.customerDecision && (
                        <div className="mt-1 text-[10px] text-muted">customer: {i.customerDecision.toLowerCase()}</div>
                      )}
                    </td>
                  </tr>
                  {i.fulfilmentStatus === 'SUBSTITUTED' && (
                    <tr className="border-b border-line bg-warning-soft/40 last:border-0">
                      <td colSpan={6} className="px-4 py-2">
                        <div className="flex flex-wrap items-center gap-2 text-xs">
                          <span className="font-medium text-warning">Substitution proposal (customer approval required):</span>
                          <input className={inputCls('!w-56 !py-1 text-xs')} placeholder="Replacement item name"
                            value={sub[i.id]?.label || ''}
                            onChange={(e) => setSub({ ...sub, [i.id]: { ...sub[i.id], label: e.target.value } })} />
                          <input className={inputCls('!w-24 !py-1 text-xs')} placeholder="Price" inputMode="decimal"
                            value={sub[i.id]?.price || ''}
                            onChange={(e) => setSub({ ...sub, [i.id]: { ...sub[i.id], price: e.target.value } })} />
                          <span className="text-muted">≤ {money(i.unitPrice)} · leave price blank to match ordered price</span>
                        </div>
                      </td>
                    </tr>
                  )}
                  </Fragment>
                ))}
              </tbody>
            </table>
          </Card>

          {/* Status transitions */}
          <Card className="p-4">
            <h2 className="mb-3 text-sm font-semibold">Order status</h2>
            <div className="flex flex-wrap items-center gap-2">
              {actions.map((a) => (
                <button key={a} disabled={busy} onClick={() => transition(a)}
                  className={a === 'CANCELLED' || a === 'FAILED' ? 'btn-danger !py-1.5 text-xs' : 'btn-primary !py-1.5 text-xs'}>
                  {ACTION_LABELS[a] || a}
                </button>
              ))}
              {actions.length === 0 && <span className="text-xs text-muted">No further transitions.</span>}
            </div>
            <div className="mt-3 flex gap-2">
              <input className={`${inputCls()} flex-1`} placeholder="Note (optional)" value={note} onChange={(e) => setNote(e.target.value)} />
            </div>
            {actions.includes('CANCELLED') && !rejectOpen && (
              <button className="btn-secondary mt-3 !py-1.5 text-xs" onClick={() => setRejectOpen(true)}>Reject order…</button>
            )}
            {rejectOpen && (
              <div className="mt-3 flex gap-2">
                <input className={`${inputCls()} flex-1`} placeholder="Rejection reason (required)" value={rejectReason} onChange={(e) => setRejectReason(e.target.value)} />
                <button className="btn-danger !py-1.5 text-xs" disabled={busy || !rejectReason.trim()} onClick={reject}>Reject</button>
              </div>
            )}
          </Card>

          {/* Delivery */}
          <Card className="p-4">
            <div className="mb-3 flex items-center justify-between">
              <h2 className="text-sm font-semibold">Delivery</h2>
              {o.delivery?.status && <Badge tone="blue">{o.delivery.status.replace(/_/g, ' ')}</Badge>}
            </div>
            {o.delivery?.trackingUrl && <a href={o.delivery.trackingUrl} target="_blank" rel="noreferrer" className="mb-2 inline-block text-xs text-brand underline">Tracking link</a>}
            <div className="flex flex-wrap gap-2">
              <button className="btn-secondary !py-1.5 text-xs" disabled={delivery.busy} onClick={loadQuotes}>Get quotes</button>
              {o.delivery?.status && <button className="btn-danger !py-1.5 text-xs" disabled={delivery.busy} onClick={cancelDelivery}>Cancel booking</button>}
            </div>
            {delivery.quotes && (
              <ul className="mt-3 space-y-2">
                {(Array.isArray(delivery.quotes) ? delivery.quotes : []).map((q) => (
                  <li key={q.providerCode || q.provider} className="flex items-center justify-between rounded border border-line px-3 py-2 text-sm">
                    <span>{q.providerCode || q.provider}{q.etaMinutes ? ` · ${q.etaMinutes} min` : ''}</span>
                    <span className="flex items-center gap-2">
                      <span className="font-tabular">{money(q.amount ?? q.deliveryCharge)}</span>
                      <button className="btn-primary !px-2.5 !py-1 text-xs" disabled={delivery.busy} onClick={() => book(q.providerCode || q.provider)}>Book</button>
                    </span>
                  </li>
                ))}
                {(Array.isArray(delivery.quotes) ? delivery.quotes : []).length === 0 && <li className="text-xs text-muted">No providers available.</li>}
              </ul>
            )}
          </Card>
        </div>

        <div className="space-y-4">
          <Card className="p-4 text-sm">
            <h2 className="mb-3 text-sm font-semibold">Totals</h2>
            <dl className="space-y-1.5">
              <Row k="Subtotal" v={money(totals.subtotal)} />
              <Row k="Discount" v={money(totals.discountAmount)} />
              <Row k="Delivery" v={money(totals.deliveryFee)} />
              <Row k="Tax" v={money(totals.taxAmount)} />
              <div className="flex justify-between border-t border-line pt-2 font-semibold"><dt>Total</dt><dd className="font-tabular">{money(totals.totalAmount)}</dd></div>
              <Row k="Payment" v={`${o.paymentMethod === 'COD' ? 'Cash on delivery' : o.paymentMethod || '—'} · ${o.paymentStatus || '—'}`} />
              {o.paymentAmount != null && <Row k="Amount collected" v={money(o.paymentAmount)} />}
            </dl>
          </Card>
          <Card className="p-4 text-sm">
            <h2 className="mb-3 text-sm font-semibold">Customer</h2>
            <dl className="space-y-1.5">
              <Row k="Name" v={o.contactName} />
              <Row k="Phone" v={o.contactPhone} />
            </dl>
          </Card>
          <Card className="p-4 text-sm">
            <h2 className="mb-3 text-sm font-semibold">Delivery address</h2>
            <p className="text-ink-soft">
              {Object.values(o.deliveryAddress || {}).filter(Boolean).join(', ') || '—'}
            </p>
            {o.customerNote ? <p className="mt-2 text-xs text-muted">Note: {o.customerNote}</p> : null}
          </Card>
          {(o.statusHistory || []).length > 0 && (
            <Card className="p-4 text-sm">
              <h2 className="mb-3 text-sm font-semibold">History</h2>
              <ul className="space-y-1.5 text-xs text-ink-soft">
                {o.statusHistory.map((h, i) => (
                  <li key={i} className="flex justify-between gap-2">
                    <span>
                      {ORDER_STATUS_LABELS[h.fromStatus] || h.fromStatus} → {ORDER_STATUS_LABELS[h.toStatus] || h.toStatus}
                      {h.changedByName ? ` · ${h.changedByName}` : ''}
                      {h.note ? ` — ${h.note}` : ''}
                    </span>
                    <span className="shrink-0 text-muted">{formatDateTime(h.createdAt)}</span>
                  </li>
                ))}
              </ul>
            </Card>
          )}
        </div>
      </div>
    </div>
  );
}

function Row({ k, v }) {
  if (v == null || v === '' || v === '—') return null;
  return <div className="flex justify-between gap-3"><dt className="text-muted">{k}</dt><dd className="text-right font-tabular">{v}</dd></div>;
}
