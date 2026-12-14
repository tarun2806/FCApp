import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { scopeStoreFor } from '../lib/roles.js';
import { money, qty } from '../lib/format.js';
import { Card, EmptyState, ErrorState, Field, inputCls, PageHeader, Skeleton } from '../components/ui.jsx';
import { CompareBars, RevenueAreaChart, StatusBreakdown, useDailyRevenue } from '../components/charts.jsx';

function isoDaysAgo(n) {
  const d = new Date(Date.now() - n * 86400000);
  return new Date(d.getTime() + 5.5 * 3600_000).toISOString().slice(0, 10);
}

const REPORTS = [
  { key: 'sales', label: 'Sales' },
  { key: 'orders', label: 'Orders' },
  { key: 'inventory', label: 'Inventory' },
];

export default function ReportsPage() {
  const { user, stores, storeId } = useAuth();
  const roles = user?.roles || [];
  const [report, setReport] = useState('sales');
  const [from, setFrom] = useState(isoDaysAgo(29));
  const [to, setTo] = useState(isoDaysAgo(0));
  const scopeStore = scopeStoreFor(roles, storeId, stores);
  const scopeName = scopeStore ? (stores.find((s) => s.id === scopeStore)?.name || `Outlet ${scopeStore}`) : 'All outlets';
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
      <PageHeader title="Reports & analytics" subtitle={`Scope: ${scopeName} — change it with the outlet switcher above`} />
      <Card className="mb-4 flex flex-wrap items-end gap-3 p-3">
        <div className="flex gap-1.5">
          {REPORTS.map((r) => (
            <button key={r.key} onClick={() => setReport(r.key)}
              className={`rounded-full px-3 py-1 text-xs font-medium ${report === r.key ? 'bg-brand text-white' : 'bg-white text-ink-soft ring-1 ring-line'}`}>
              {r.label}
            </button>
          ))}
        </div>
        {report !== 'inventory' && (
          <>
            <Field label="From"><input type="date" className={inputCls('!w-auto')} value={from} onChange={(e) => setFrom(e.target.value)} /></Field>
            <Field label="To"><input type="date" className={inputCls('!w-auto')} value={to} onChange={(e) => setTo(e.target.value)} /></Field>
          </>
        )}
      </Card>

      {err ? <ErrorState message={err} onRetry={load} /> : !data ? <Skeleton className="h-96" /> : (
        <div className="space-y-4">
          {report === 'sales' && <SalesReport data={data} stores={stores} scopeStore={scopeStore} from={from} to={to} />}
          {report === 'orders' && <OrdersReport data={data} />}
          {report === 'inventory' && <InventoryReport data={data} stores={stores} />}
        </div>
      )}
    </div>
  );
}

function SalesReport({ data, stores, scopeStore, from, to }) {
  const c = data.combined || {};
  const rows = data.byStore || [];
  const [granularity, setGranularity] = useState('DAILY');
  const revenue = useDailyRevenue(stores, scopeStore, {
    from: new Date(`${from}T00:00:00`),
    to: new Date(`${to}T23:59:59`),
    granularity,
  });
  return (
    <>
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-5">
        <StatCard label="Orders" value={c.orderCount ?? 0} />
        <StatCard label="Gross sales" value={money(c.grossSales)} />
        <StatCard label="Subtotal" value={money(c.subtotal)} />
        <StatCard label="Discounts" value={money(c.discountAmount)} />
        <StatCard label="Avg order" value={money(c.averageOrderValue)} />
      </div>
      <Card className="p-4">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-sm font-semibold">Revenue trend</h2>
          <div className="flex rounded-md border border-line text-xs">
            {['DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY'].map((g) => (
              <button
                key={g}
                type="button"
                onClick={() => setGranularity(g)}
                className={`px-2.5 py-1 capitalize ${granularity === g ? 'bg-brand text-white' : 'text-ink-soft hover:text-ink'}`}
              >
                {g.toLowerCase()}
              </button>
            ))}
          </div>
        </div>
        <RevenueAreaChart data={revenue.data} height={200} />
      </Card>
      {rows.length > 0 && (
        <Card className="p-4">
          <h2 className="mb-3 text-sm font-semibold">Gross sales by outlet</h2>
          <CompareBars
            rows={rows}
            getLabel={(r) => stores.find((s) => s.id === r.storeId)?.name || `Outlet ${r.storeId}`}
            getValue={(r) => r.grossSales}
          />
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
        {statuses.length === 0 ? <EmptyState title="No orders" /> : <StatusBreakdown byStatus={data.byStatus} />}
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
