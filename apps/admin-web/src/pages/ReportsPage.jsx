import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet } from '../lib/roles.js';
import { money, qty } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';

function isoDaysAgo(n) {
  return new Date(Date.now() - n * 86400000).toISOString().slice(0, 10);
}

const REPORTS = [
  { key: 'sales', label: 'Sales' },
  { key: 'orders', label: 'Orders' },
  { key: 'inventory', label: 'Inventory' },
];

export default function ReportsPage() {
  const { user, stores, storeId } = useAuth();
  const roles = user?.roles || [];
  const isAdmin = isAllOutlet(roles);
  const [report, setReport] = useState('sales');
  const [from, setFrom] = useState(isoDaysAgo(29));
  const [to, setTo] = useState(isoDaysAgo(0));
  const [scopeStore, setScopeStore] = useState(isAdmin ? storeId : (storeId ?? stores[0]?.id ?? null));
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);

  function load() {
    setErr(null);
    setData(null);
    const params = { storeId: scopeStore || undefined };
    if (report !== 'inventory') {
      params.from = from;
      params.to = to;
    }
    api(`/admin/analytics/${report}`, { params })
      .then(setData)
      .catch((e) => setErr(e.message));
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(load, [report, scopeStore, from, to]);

  return (
    <div>
      <PageHeader title="Reports & analytics" subtitle="Outlet-scoped unless you have all-outlet access" />
      <Card className="mb-4 flex flex-wrap items-end gap-3 p-3">
        <div className="flex gap-1.5">
          {REPORTS.map((r) => (
            <button key={r.key} onClick={() => setReport(r.key)}
              className={`rounded-full px-3 py-1 text-xs font-medium ${report === r.key ? 'bg-brand text-white' : 'bg-white text-ink-soft ring-1 ring-line'}`}>
              {r.label}
            </button>
          ))}
        </div>
        {isAdmin && (
          <Field label="Outlet">
            <select className={inputCls('!w-full sm:!w-48')} value={scopeStore ?? ''} onChange={(e) => setScopeStore(e.target.value ? Number(e.target.value) : null)}>
              <option value="">All outlets</option>
              {stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
            </select>
          </Field>
        )}
        {report !== 'inventory' && (
          <>
            <Field label="From"><input type="date" className={inputCls('!w-auto')} value={from} onChange={(e) => setFrom(e.target.value)} /></Field>
            <Field label="To"><input type="date" className={inputCls('!w-auto')} value={to} onChange={(e) => setTo(e.target.value)} /></Field>
          </>
        )}
      </Card>

      {err ? <ErrorState message={err} onRetry={load} /> : !data ? <Skeleton className="h-96" /> : (
        <div className="space-y-4">
          {report === 'sales' && <SalesReport data={data} stores={stores} />}
          {report === 'orders' && <OrdersReport data={data} />}
          {report === 'inventory' && <InventoryReport data={data} stores={stores} />}
        </div>
      )}
    </div>
  );
}

function SalesReport({ data, stores }) {
  const c = data.combined || {};
  const rows = data.byStore || [];
  const max = Math.max(...rows.map((r) => Number(r.grossSales || 0)), 1);
  return (
    <>
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-5">
        <StatCard label="Orders" value={c.orderCount ?? 0} />
        <StatCard label="Gross sales" value={money(c.grossSales)} />
        <StatCard label="Subtotal" value={money(c.subtotal)} />
        <StatCard label="Discounts" value={money(c.discountAmount)} />
        <StatCard label="Avg order" value={money(c.averageOrderValue)} />
      </div>
      {rows.length > 0 && (
        <Card className="p-4">
          <h2 className="mb-3 text-sm font-semibold">Gross sales by outlet</h2>
          <div className="space-y-2">
            {rows.map((r) => (
              <div key={r.storeId ?? 'all'} className="flex items-center gap-3 text-sm">
                <span className="w-40 truncate">{stores.find((s) => s.id === r.storeId)?.name || `Outlet ${r.storeId}`}</span>
                <div className="h-5 flex-1 rounded bg-neutral-soft">
                  <div className="h-5 rounded bg-brand" style={{ width: `${(Number(r.grossSales || 0) / max) * 100}%` }} />
                </div>
                <span className="w-28 text-right font-tabular">{money(r.grossSales)}</span>
              </div>
            ))}
          </div>
        </Card>
      )}
    </>
  );
}

function OrdersReport({ data }) {
  const statuses = Object.entries(data.byStatus || {});
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <div className="grid grid-cols-2 gap-3">
        <StatCard label="Total orders" value={data.totalOrders ?? 0} />
        <StatCard label="Delivered" value={data.deliveredOrders ?? 0} />
        <StatCard label="Cancellation rate" value={`${data.cancellationRatePercent ?? 0}%`} warn={Number(data.cancellationRatePercent) > 10} />
        <StatCard label="Avg fulfilment" value={data.averageFulfilmentMinutes ? `${Math.round(data.averageFulfilmentMinutes)} min` : '—'} />
      </div>
      <Card className="p-4">
        <h2 className="mb-3 text-sm font-semibold">By status</h2>
        {statuses.length === 0 ? <EmptyState title="No orders" /> : (
          <div className="flex flex-wrap gap-2">
            {statuses.map(([st, c]) => <Badge key={st} tone={statusTone(st)}>{st.replace(/_/g, ' ')} · {c}</Badge>)}
          </div>
        )}
      </Card>
    </div>
  );
}

function InventoryReport({ data, stores }) {
  const rows = data.stores || [];
  return (
    <Card className="overflow-x-auto">
      <table className="w-full min-w-[720px] text-sm">
        <thead>
          <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
            <th className="px-4 py-2.5 font-medium">Outlet</th>
            <th className="px-4 py-2.5 font-medium text-right">Offered SKUs</th>
            <th className="px-4 py-2.5 font-medium text-right">Tracked</th>
            <th className="px-4 py-2.5 font-medium text-right">On hand</th>
            <th className="px-4 py-2.5 font-medium text-right">Reserved</th>
            <th className="px-4 py-2.5 font-medium text-right">Low stock</th>
            <th className="px-4 py-2.5 font-medium text-right">Out of stock</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((r) => (
            <tr key={r.storeId ?? 'all'} className="border-b border-line last:border-0">
              <td className="px-4 py-2.5 font-medium">{stores.find((s) => s.id === r.storeId)?.name || `Outlet ${r.storeId}`}</td>
              <td className="px-4 py-2.5 text-right font-tabular">{r.offeredSkus}</td>
              <td className="px-4 py-2.5 text-right font-tabular">{r.trackedSkus}</td>
              <td className="px-4 py-2.5 text-right font-tabular">{qty(r.unitsOnHand)}</td>
              <td className="px-4 py-2.5 text-right font-tabular">{qty(r.unitsReserved)}</td>
              <td className={`px-4 py-2.5 text-right font-tabular ${r.lowStockSkus > 0 ? 'text-warning' : ''}`}>{r.lowStockSkus}</td>
              <td className={`px-4 py-2.5 text-right font-tabular ${r.outOfStockSkus > 0 ? 'text-danger' : ''}`}>{r.outOfStockSkus}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </Card>
  );
}

function StatCard({ label, value, warn }) {
  return (
    <Card className="p-4">
      <div className="text-xs text-muted">{label}</div>
      <div className={`mt-1 font-tabular text-lg font-semibold ${warn ? 'text-danger' : ''}`}>{value}</div>
    </Card>
  );
}
