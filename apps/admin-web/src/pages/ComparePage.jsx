import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { money } from '../lib/format.js';
import { Card, EmptyState, ErrorState, PageHeader, Skeleton, statusTone, Badge } from '../components/ui.jsx';

function istDateKey(d) {
  // Calendar date in Asia/Kolkata — toISOString() would shift the window a
  // day near IST midnight.
  return new Date(d.getTime() + 5.5 * 3600_000).toISOString().slice(0, 10);
}

function isoDaysAgo(n) {
  return istDateKey(new Date(Date.now() - n * 86400000));
}

/** Side-by-side outlet comparison — all-outlet roles only (backend enforces). */
export default function ComparePage() {
  const { stores } = useAuth();
  const [from, setFrom] = useState(isoDaysAgo(6));
  const [to, setTo] = useState(isoDaysAgo(0));
  const [sales, setSales] = useState(null);
  const [orders, setOrders] = useState(null);
  const [inventory, setInventory] = useState(null);
  const [err, setErr] = useState(null);

  useEffect(() => {
    setErr(null);
    Promise.all([
      api('/admin/analytics/sales', { params: { from, to } }),
      api('/admin/analytics/orders', { params: { from, to } }),
      api('/admin/analytics/inventory', { params: {} }),
    ]).then(([s, o, i]) => {
      setSales(s); setOrders(o); setInventory(i);
    }).catch((e) => setErr(e.message));
  }, [from, to]);

  const salesByStore = new Map((sales?.byStore || []).map((r) => [r.storeId, r]));
  // orders analytics is aggregate-only; per-outlet status counts are not
  // available from /admin/analytics/orders, so no ordersByStore map exists.
  const invByStore = new Map((inventory?.stores || []).map((r) => [r.storeId, r]));

  return (
    <div>
      <PageHeader title="Outlet comparison" subtitle="Per-outlet performance snapshot" />
      <Card className="mb-4 flex flex-wrap items-end gap-3 p-3">
        <label className="text-xs text-muted">From <input type="date" className="ml-1 rounded border border-line px-2 py-1 text-sm" value={from} onChange={(e) => setFrom(e.target.value)} /></label>
        <label className="text-xs text-muted">To <input type="date" className="ml-1 rounded border border-line px-2 py-1 text-sm" value={to} onChange={(e) => setTo(e.target.value)} /></label>
      </Card>
      {err ? <ErrorState message={err} /> : !sales || !inventory ? <Skeleton className="h-96" /> : stores.length === 0 ? (
        <EmptyState title="No outlets" />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[860px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Outlet</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5 font-medium text-right">Orders</th>
                <th className="px-4 py-2.5 font-medium text-right">Gross sales</th>
                <th className="px-4 py-2.5 font-medium text-right">AOV</th>
                <th className="px-4 py-2.5 font-medium text-right">Offered SKUs</th>
                <th className="px-4 py-2.5 font-medium text-right">Low stock</th>
                <th className="px-4 py-2.5 font-medium text-right">Out of stock</th>
              </tr>
            </thead>
            <tbody>
              {stores.map((s) => {
                const sl = salesByStore.get(s.id) || {};
                const inv = invByStore.get(s.id) || {};
                return (
                  <tr key={s.id} className="border-b border-line last:border-0">
                    <td className="px-4 py-2.5 font-medium">{s.name}</td>
                    <td className="px-4 py-2.5"><Badge tone={statusTone(s.status)}>{s.status}</Badge>{!s.acceptsOrders && <Badge tone="amber">closed</Badge>}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{sl.orderCount ?? 0}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{money(sl.grossSales)}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{money(sl.averageOrderValue)}</td>
                    <td className="px-4 py-2.5 text-right font-tabular">{inv.offeredSkus ?? '—'}</td>
                    <td className={`px-4 py-2.5 text-right font-tabular ${inv.lowStockSkus > 0 ? 'text-warning' : ''}`}>{inv.lowStockSkus ?? '—'}</td>
                    <td className={`px-4 py-2.5 text-right font-tabular ${inv.outOfStockSkus > 0 ? 'text-danger' : ''}`}>{inv.outOfStockSkus ?? '—'}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </Card>
      )}
      {orders && (
        <p className="mt-3 text-xs text-muted">
          Combined cancellation rate {orders.cancellationRatePercent ?? 0}% · avg fulfilment {orders.averageFulfilmentMinutes ? `${Math.round(orders.averageFulfilmentMinutes)} min` : '—'} (all outlets, {from} → {to}).
        </p>
      )}
    </div>
  );
}
