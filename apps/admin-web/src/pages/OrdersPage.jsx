import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { formatDateTime, money, ORDER_STATUS_LABELS } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';
import OutletPicker from '../components/OutletPicker.jsx';

const STATUSES = ['', 'PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED', 'FAILED'];

export default function OrdersPage() {
  const { storeId, stores, setStoreId } = useAuth();
  const [status, setStatus] = useState('');
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [rows, setRows] = useState(null);
  const [err, setErr] = useState(null);

  const load = useCallback((p = 0, st = status) => {
    if (!storeId) { setRows([]); return; }
    setErr(null);
    api(`/admin/stores/${storeId}/orders`, {
      params: { status: st || undefined, page: p, size: 20 },
    }).then((res) => {
      setRows(res.content || []);
      setPage({ number: res.number ?? res.page?.number ?? p, totalPages: res.totalPages ?? res.page?.totalPages ?? 1 });
    }).catch((e) => setErr(e.message));
  }, [storeId, status]);

  useEffect(() => { load(0); }, [load]);

  if (!storeId) {
    return (
      <div>
        <PageHeader title="Order queue" subtitle="Scope: All outlets — pick one to work its orders" />
        <OutletPicker stores={stores} onPick={setStoreId}
          hint="Orders are fulfilled per outlet. Pick an outlet to see its queue — the choice applies across the dashboard." />
      </div>
    );
  }

  return (
    <div>
      <PageHeader title="Order queue" subtitle="Orders for the selected outlet" />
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
          <table className="w-full min-w-[720px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Order</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5 font-medium text-right">Total</th>
                <th className="px-4 py-2.5 font-medium">Items</th>
                <th className="px-4 py-2.5 font-medium">Placed</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((o) => (
                <tr key={o.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5">
                    <Link to={`/orders/${o.id}`} className="font-mono text-xs font-medium text-brand hover:underline">{o.orderNumber}</Link>
                  </td>
                  <td className="px-4 py-2.5"><Badge tone={statusTone(o.status)}>{(o.status || '').replace(/_/g, ' ')}</Badge></td>
                  <td className="px-4 py-2.5 text-right font-tabular">{money(o.totalAmount)}</td>
                  <td className="px-4 py-2.5 text-ink-soft">{o.itemCount ?? '—'}</td>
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
