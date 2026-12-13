import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';

import { api, downloadAdminCsv } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { formatDateTime, money, ORDER_STATUS_LABELS } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, PageHeader, Pagination, Select, Skeleton, inputCls, statusTone } from '../components/ui.jsx';

const STATUSES = ['', 'PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED', 'FAILED'];
const PAYMENT_STATUSES = [
  ['', 'All payments'],
  ['INITIATED', 'Payment initiated'],
  ['AUTHORIZED', 'Payment authorized'],
  ['CAPTURED', 'Paid'],
  ['FAILED', 'Payment failed'],
];

function paymentLabel(method, status) {
  if (!method && !status) return '—';
  const m = method === 'COD' ? 'COD' : method === 'ONLINE' ? 'Online' : method || '—';
  return `${m} · ${status || '—'}`;
}

export default function OrdersPage() {
  const { storeId, stores, setStoreId } = useAuth();
  const [status, setStatus] = useState('');
  const [payStatus, setPayStatus] = useState('');
  const [q, setQ] = useState('');
  const [qInput, setQInput] = useState('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [rows, setRows] = useState(null);
  const [err, setErr] = useState(null);
  const [loading, setLoading] = useState(false);
  const debounce = useRef(null);

  const load = useCallback((p = 0, st = status, ps = payStatus, query = q, f = from, t = to) => {
    setErr(null); setLoading(true);
    const endpoint = storeId ? `/admin/stores/${storeId}/orders` : '/admin/orders';
    api(endpoint, {
      params: {
        status: st || undefined, paymentStatus: ps || undefined, q: query || undefined,
        from: f ? new Date(`${f}T00:00:00`).toISOString() : undefined,
        to: t ? new Date(`${t}T23:59:59.999`).toISOString() : undefined,
        page: p, size: 20,
      },
    }).then((res) => {
      setRows(res.content || []);
      setPage({ number: res.number ?? res.page?.number ?? p, totalPages: res.totalPages ?? res.page?.totalPages ?? 1 });
    }).catch((e) => setErr(e.message))
      .finally(() => setLoading(false));
  }, [storeId, status, payStatus, q, from, to]);

  useEffect(() => { load(0); }, [load]); // eslint-disable-line react-hooks/exhaustive-deps

  // Debounce search input into the query param.
  useEffect(() => {
    clearTimeout(debounce.current);
    debounce.current = setTimeout(() => { setQ(qInput.trim()); setPage((p) => ({ ...p, number: 0 })); }, 350);
    return () => clearTimeout(debounce.current);
  }, [qInput]);

  const resetFilters = () => { setQInput(''); setQ(''); setFrom(''); setTo(''); setStatus(''); setPayStatus(''); };

  const storeName = storeId ? (stores.find((s) => s.id === storeId)?.name || `Outlet ${storeId}`) : 'All permitted outlets';

  return (
    <div>
      <PageHeader
        title="Orders"
        subtitle={`Order management — ${storeName}`}
        actions={(
          <button
            type="button"
            className="btn-secondary text-xs"
            onClick={() => downloadAdminCsv('/admin/exports/orders.csv', 'orders.csv', {
              storeId: storeId || undefined,
              status: status || undefined,
            }).catch((e) => setErr(e.message))}
          >
            Export CSV
          </button>
        )}
      />

      {/* Filters */}
      <div className="mb-4 flex flex-wrap items-center gap-2">
        <input className={`${inputCls('!w-64')} !py-1.5 text-sm`} placeholder="Search order #, customer, phone"
          value={qInput} onChange={(e) => setQInput(e.target.value)} />
        <input type="date" className={`${inputCls('!w-auto')} !py-1.5 text-sm`} value={from}
          onChange={(e) => setFrom(e.target.value)} aria-label="From date" />
        <span className="text-xs text-muted">to</span>
        <input type="date" className={`${inputCls('!w-auto')} !py-1.5 text-sm`} value={to}
          onChange={(e) => setTo(e.target.value)} aria-label="To date" />
        <Select className="!w-auto !py-1.5 text-sm" value={payStatus} onChange={(e) => setPayStatus(e.target.value)} aria-label="Payment status">
          {PAYMENT_STATUSES.map(([v, label]) => <option key={v} value={v}>{label}</option>)}
        </Select>
        <button onClick={resetFilters} className="text-xs font-medium text-brand hover:underline">Reset</button>
        <button onClick={() => load(page.number)} className="ml-auto text-xs font-medium text-brand hover:underline">
          {loading ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      <div className="mb-4 flex flex-wrap gap-1.5">
        {STATUSES.map((s) => (
          <button key={s || 'all'} onClick={() => setStatus(s)}
            className={`rounded-full px-3 py-1 text-xs font-medium ${status === s ? 'bg-brand text-white' : 'bg-white text-ink-soft ring-1 ring-line'}`}>
            {s ? (ORDER_STATUS_LABELS[s] || s.replace(/_/g, ' ')) : 'All'}
          </button>
        ))}
      </div>

      {err ? <ErrorState message={err} onRetry={() => load(page.number)} /> : !rows ? <Skeleton className="h-96" /> : rows.length === 0 ? (
        <EmptyState title="No orders" hint="Orders for this outlet will appear here." />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[900px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Order</th>
                <th className="px-4 py-2.5 font-medium">Customer</th>
                <th className="px-4 py-2.5 font-medium text-right">Items</th>
                <th className="px-4 py-2.5 font-medium text-right">Total</th>
                <th className="px-4 py-2.5 font-medium">Payment</th>
                <th className="px-4 py-2.5 font-medium">Delivery</th>
                <th className="px-4 py-2.5 font-medium">Fulfilment</th>
                <th className="px-4 py-2.5 font-medium">Placed</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((o) => (
                <tr key={o.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5">
                    <Link to={`/orders/${o.id}`} className="font-mono text-xs font-medium text-brand hover:underline">{o.orderNumber}</Link>
                  </td>
                  <td className="px-4 py-2.5">
                    <div className="font-medium">{o.contactName || '—'}</div>
                    <div className="text-xs text-muted">{o.contactPhone || ''}</div>
                  </td>
                  <td className="px-4 py-2.5 text-right text-ink-soft">{o.itemCount ?? '—'}</td>
                  <td className="px-4 py-2.5 text-right font-tabular">{money(o.totalAmount)}</td>
                  <td className="px-4 py-2.5 text-xs text-ink-soft">{paymentLabel(o.paymentMethod, o.paymentStatus)}</td>
                  <td className="px-4 py-2.5">
                    {o.deliveryStatus
                      ? <Badge tone="blue">{o.deliveryStatus.replace(/_/g, ' ')}</Badge>
                      : <span className="text-xs text-muted">—</span>}
                  </td>
                  <td className="px-4 py-2.5"><Badge tone={statusTone(o.status)}>{ORDER_STATUS_LABELS[o.status] || (o.status || '').replace(/_/g, ' ')}</Badge></td>
                  <td className="px-4 py-2.5 text-xs text-muted">{formatDateTime(o.placedAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination page={page.number} totalPages={page.totalPages} onPage={(p) => load(p)} />
        </Card>
      )}
    </div>
  );
}
