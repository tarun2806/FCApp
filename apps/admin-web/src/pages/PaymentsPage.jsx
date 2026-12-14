import { useEffect, useState } from 'react';

import { api, newIdempotencyKey } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { formatDate, formatDateTime, money } from '../lib/format.js';
import { Badge, Card, EmptyState, Field, inputCls, Modal, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';

const TABS = ['payments', 'refunds', 'cod'];

export default function PaymentsPage() {
  const { stores, storeId } = useAuth();
  const { toast, error: toastError } = useToast();
  const [tab, setTab] = useState('payments');
  const [payments, setPayments] = useState(null);
  const [refunds, setRefunds] = useState(null);
  const [cod, setCod] = useState(null);
  const [transactions, setTransactions] = useState(null);
  const [txPayment, setTxPayment] = useState(null);
  const [refundFor, setRefundFor] = useState(null);
  const [refundForm, setRefundForm] = useState({ amount: '', reason: '', channel: 'GATEWAY' });
  const [busy, setBusy] = useState(false);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');

  function loadPayments() {
    api('/admin/payments', { params: { storeId: storeId || undefined, from: from || undefined, to: to ? `${to}T23:59:59Z` : undefined, size: 50 } })
      .then((res) => setPayments(res.content || []))
      .catch((e) => toastError(e.message));
  }
  function loadRefunds() {
    api('/admin/refunds', { params: { size: 50 } })
      .then((res) => setRefunds(res.content || []))
      .catch((e) => toastError(e.message));
  }
  function loadCod() {
    api('/admin/reconciliation/cod', { params: { storeId: storeId || undefined, from: from || undefined, to: to || undefined } })
      .then(setCod)
      .catch((e) => toastError(e.message));
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(loadPayments, [storeId, from, to]);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { if (tab === 'refunds' && !refunds) loadRefunds(); }, [tab]);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { if (tab === 'cod') loadCod(); }, [tab, storeId, from, to]);

  async function showTransactions(p) {
    setTxPayment(p);
    setTransactions(null);
    try {
      setTransactions(await api(`/admin/payments/${p.id}/transactions`));
    } catch (e) { toastError(e.message); }
  }

  async function submitRefund(e) {
    e.preventDefault();
    setBusy(true);
    try {
      await api(`/admin/orders/${refundFor.orderId}/refunds`, {
        method: 'POST', idemKey: newIdempotencyKey(),
        body: { amount: Number(refundForm.amount), reason: refundForm.reason.trim(), channel: refundForm.channel },
      });
      toast('Refund initiated');
      setRefundFor(null);
      setRefundForm({ amount: '', reason: '', channel: 'GATEWAY' });
      loadRefunds();
      loadPayments();
    } catch (err) { toastError(err.message); } finally { setBusy(false); }
  }

  return (
    <div>
      <PageHeader
        title="Payments & refunds"
        subtitle="Finance scope — payments, refund queue, COD reconciliation"
        actions={(
          <div className="flex items-center gap-2">
            <input type="date" className={inputCls('!w-auto')} value={from} onChange={(e) => setFrom(e.target.value)} />
            <span className="text-muted">to</span>
            <input type="date" className={inputCls('!w-auto')} value={to} onChange={(e) => setTo(e.target.value)} />
          </div>
        )}
      />
      <div className="mb-4 flex gap-1.5">
        {TABS.map((t) => (
          <button key={t} onClick={() => setTab(t)}
            className={`rounded-full px-3 py-1 text-xs font-medium capitalize ${tab === t ? 'bg-brand text-white' : 'bg-white text-ink-soft ring-1 ring-line'}`}>
            {t === 'cod' ? 'COD reconciliation' : t}
          </button>
        ))}
      </div>

      {tab === 'payments' && (
        !payments ? <Skeleton className="h-96" /> : payments.length === 0 ? <EmptyState title="No payments" /> : (
          <Card className="overflow-x-auto">
            <table className="w-full min-w-[760px] text-sm">
              <thead>
                <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                  <th className="px-4 py-2.5 font-medium">Order</th>
                  <th className="px-4 py-2.5 font-medium">Method</th>
                  <th className="px-4 py-2.5 font-medium">Provider</th>
                  <th className="px-4 py-2.5 font-medium text-right">Amount</th>
                  <th className="px-4 py-2.5 font-medium">Status</th>
                  <th className="px-4 py-2.5 font-medium">Paid at</th>
                  <th className="px-4 py-2.5" />
                </tr>
              </thead>
              <tbody>
                {payments.map((p) => (
                  <tr key={p.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                    <td className="px-4 py-2.5 font-mono text-xs">{p.orderNumber || `#${p.orderId}`}</td>
                    <td className="px-4 py-2.5">{p.method}</td>
                    <td className="px-4 py-2.5 text-ink-soft">{p.provider}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{money(p.amount)} {p.currency || ''}</td>
                    <td className="px-4 py-2.5"><Badge tone={statusTone(p.status)}>{p.status}</Badge></td>
                    <td className="px-4 py-2.5 text-ink-soft">{formatDateTime(p.paidAt || p.createdAt)}</td>
                    <td className="px-4 py-2.5 text-right">
                      <div className="flex justify-end gap-1.5">
                        <button className="btn-ghost !px-2 !py-1 text-xs" onClick={() => showTransactions(p)}>Ledger</button>
                        {['CAPTURED', 'PAID'].includes(p.status) && (
                          <button className="btn-secondary !px-2 !py-1 text-xs" onClick={() => setRefundFor(p)}>Refund</button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
        )
      )}

      {tab === 'refunds' && (
        !refunds ? <Skeleton className="h-96" /> : refunds.length === 0 ? <EmptyState title="No refunds" /> : (
          <Card className="overflow-x-auto">
            <table className="w-full min-w-[640px] text-sm">
              <thead>
                <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                  <th className="px-4 py-2.5 font-medium">Order</th>
                  <th className="px-4 py-2.5 font-medium text-right">Amount</th>
                  <th className="px-4 py-2.5 font-medium">Reason</th>
                  <th className="px-4 py-2.5 font-medium">Channel</th>
                  <th className="px-4 py-2.5 font-medium">Status</th>
                  <th className="px-4 py-2.5 font-medium">Created</th>
                </tr>
              </thead>
              <tbody>
                {refunds.map((r) => (
                  <tr key={r.id} className="border-b border-line last:border-0">
                    <td className="px-4 py-2.5 font-mono text-xs">#{r.orderId}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{money(r.amount)}</td>
                    <td className="px-4 py-2.5 text-ink-soft">{r.reason}</td>
                    <td className="px-4 py-2.5">{r.channel}</td>
                    <td className="px-4 py-2.5"><Badge tone={statusTone(r.status)}>{r.status}</Badge></td>
                    <td className="px-4 py-2.5 text-ink-soft">{formatDateTime(r.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
        )
      )}

      {tab === 'cod' && (
        !cod ? <Skeleton className="h-64" /> : (
          <div className="space-y-4">
            <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
              <Card className="p-4"><div className="text-xs text-muted">COD orders</div><div className="font-tabular text-xl font-semibold">{cod.orderCount}</div></Card>
              <Card className="p-4"><div className="text-xs text-muted">Expected</div><div className="font-tabular text-xl font-semibold">{money(cod.expectedAmount)}</div></Card>
              <Card className="p-4"><div className="text-xs text-muted">Collected</div><div className="font-tabular text-xl font-semibold text-success">{money(cod.collectedAmount)}</div></Card>
              <Card className="p-4"><div className="text-xs text-muted">Pending</div><div className={`font-tabular text-xl font-semibold ${Number(cod.pendingAmount) > 0 ? 'text-warning' : ''}`}>{money(cod.pendingAmount)}</div></Card>
            </div>
            {(cod.rows || []).length > 0 && (
              <Card className="overflow-x-auto">
                <table className="w-full min-w-[640px] text-sm">
                  <thead>
                    <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                      <th className="px-4 py-2.5 font-medium">Order</th>
                      <th className="px-4 py-2.5 font-medium">Order status</th>
                      <th className="px-4 py-2.5 font-medium text-right">Order total</th>
                      <th className="px-4 py-2.5 font-medium">Payment</th>
                      <th className="px-4 py-2.5 font-medium text-right">Paid</th>
                    </tr>
                  </thead>
                  <tbody>
                    {cod.rows.map((r) => (
                      <tr key={r.orderId} className="border-b border-line last:border-0">
                        <td className="px-4 py-2.5 font-mono text-xs">{r.orderNumber}</td>
                        <td className="px-4 py-2.5"><Badge tone={statusTone(r.orderStatus)}>{r.orderStatus}</Badge></td>
                        <td className="px-4 py-2.5 text-right font-tabular">{money(r.orderTotal)}</td>
                        <td className="px-4 py-2.5"><Badge tone={statusTone(r.paymentStatus)}>{r.paymentStatus}</Badge></td>
                        <td className="px-4 py-2.5 text-right font-tabular">{money(r.paymentAmount)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </Card>
            )}
          </div>
        )
      )}

      <Modal open={!!txPayment} onClose={() => setTxPayment(null)} title={`Ledger — ${txPayment?.orderNumber || ''}`}>
        {!transactions ? <Skeleton className="h-24" /> : transactions.length === 0 ? <p className="text-sm text-muted">No transactions.</p> : (
          <ul className="space-y-2 text-sm">
            {transactions.map((t) => (
              <li key={t.id} className="flex items-center justify-between rounded border border-line px-3 py-2">
                <span><Badge tone={statusTone(t.status)}>{t.type}</Badge> <span className="ml-1 text-xs text-muted">{t.providerRef || ''}</span></span>
                <span className="font-tabular">{money(t.amount)} · {formatDate(t.createdAt)}</span>
              </li>
            ))}
          </ul>
        )}
      </Modal>

      <Modal open={!!refundFor} onClose={() => setRefundFor(null)} title={`Refund — ${refundFor?.orderNumber || ''}`}>
        <form onSubmit={submitRefund} className="space-y-3">
          <Field label="Amount (₹)"><input type="number" step="0.01" min="0.01" required className={inputCls()} value={refundForm.amount} onChange={(e) => setRefundForm({ ...refundForm, amount: e.target.value })} /></Field>
          <Field label="Reason"><input required className={inputCls()} value={refundForm.reason} onChange={(e) => setRefundForm({ ...refundForm, reason: e.target.value })} /></Field>
          <Field label="Channel">
            <select className={inputCls()} value={refundForm.channel} onChange={(e) => setRefundForm({ ...refundForm, channel: e.target.value })}>
              <option value="GATEWAY">Original payment method</option>
              <option value="UPI">UPI</option>
              <option value="BANK">Bank transfer</option>
              <option value="STORE_CREDIT">Store credit</option>
            </select>
          </Field>
          <div className="flex justify-end gap-2">
            <button type="button" className="btn-secondary" onClick={() => setRefundFor(null)}>Cancel</button>
            <button type="submit" className="btn-danger" disabled={busy}>{busy ? 'Processing…' : 'Initiate refund'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
