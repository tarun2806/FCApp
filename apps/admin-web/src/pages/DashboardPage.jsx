import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { scopeStoreFor } from '../lib/roles.js';
import { formatDate, money, qty } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, PageHeader, Skeleton } from '../components/ui.jsx';
import { CompareBars, RevenueAreaChart, StatusBreakdown, useDailyRevenue } from '../components/charts.jsx';
import { FadeIn, Stagger, StaggerItem } from '../components/animate.jsx';

function isoDaysAgo(n) {
  const d = new Date();
  d.setDate(d.getDate() - n);
  return d.toISOString().slice(0, 10);
}

export default function DashboardPage() {
  const { user, stores, storeId } = useAuth();
  const roles = user?.roles || [];
  const [sales, setSales] = useState(null);
  const [orders, setOrders] = useState(null);
  const [inventory, setInventory] = useState(null);
  const [error, setError] = useState(null);
  const scopeStore = scopeStoreFor(roles, storeId, stores);
  const revenueTo = new Date();
  const revenue = useDailyRevenue(stores, scopeStore, {
    from: new Date(revenueTo.getTime() - 6 * 86400000), to: revenueTo,
  });

  useEffect(() => {
    let cancelled = false;
    const from = isoDaysAgo(6);
    const to = isoDaysAgo(0);
    const params = scopeStore ? { storeId: scopeStore } : {};
    Promise.allSettled([
      api('/admin/analytics/sales', { params: { ...params, from, to } }),
      api('/admin/analytics/orders', { params: { ...params, from, to } }),
      api('/admin/analytics/inventory', { params }),
    ]).then(([s, o, i]) => {
      if (cancelled) return;
      setSales(s.status === 'fulfilled' ? s.value : null);
      setOrders(o.status === 'fulfilled' ? o.value : null);
      setInventory(i.status === 'fulfilled' ? i.value : null);
      if (s.status === 'rejected' && o.status === 'rejected') setError(s.reason?.message || 'Failed to load');
    });
    return () => { cancelled = true; };
  }, [scopeStore]);

  const combined = sales?.combined;
  const invRows = inventory?.stores || [];
  const totalLow = invRows.reduce((a, r) => a + (r.lowStockSkus || 0), 0);
  const totalOut = invRows.reduce((a, r) => a + (r.outOfStockSkus || 0), 0);

  return (
    <div>
      <PageHeader title="Dashboard" subtitle={`Last 7 days${scopeStore && stores.length ? ` · ${stores.find((s) => s.id === scopeStore)?.name || ''}` : ''}`} />
      {error ? <ErrorState message={error} /> : (
        <>
          <Stagger className="mb-5 grid grid-cols-1 gap-3 min-[400px]:grid-cols-2 lg:grid-cols-4">
            {[
              <Kpi key="g" label="Gross sales" value={combined ? money(combined.grossSales) : '…'} />,
              <Kpi key="o" label="Orders" value={orders ? String(orders.totalOrders ?? 0) : '…'} />,
              <Kpi key="a" label="Avg order value" value={combined ? money(combined.averageOrderValue) : '…'} />,
              <Kpi key="s" label="Stock alerts" value={inventory ? `${totalLow + totalOut}` : '…'} hint={`${totalLow} low · ${totalOut} out`}
                to="/inventory?filter=low_or_out" />,
            ].map((k) => <StaggerItem key={k.key}>{k}</StaggerItem>)}
          </Stagger>

          <div className="mb-4 grid gap-4 lg:grid-cols-2">
            <FadeIn><Card className="min-w-0 p-4">
              <div className="mb-3 flex items-center justify-between">
                <h2 className="text-sm font-semibold">Revenue trend (7d)</h2>
                <Link to="/reports" className="text-xs text-brand hover:underline">Full report</Link>
              </div>
              <RevenueAreaChart data={revenue.data} />
            </Card></FadeIn>
            <FadeIn delay={0.08}><Card className="min-w-0 p-4">
              <h2 className="mb-3 text-sm font-semibold">Order status (7d)</h2>
              {!orders ? <Skeleton className="h-24" /> : <StatusBreakdown byStatus={orders.byStatus} />}
            </Card></FadeIn>
          </div>

          <div className="grid gap-4 lg:grid-cols-2">
            <Card className="min-w-0 p-4">
              <div className="mb-3 flex items-center justify-between">
                <h2 className="text-sm font-semibold">Outlets</h2>
                <Link to="/stores" className="text-xs text-brand hover:underline">Manage</Link>
              </div>
              {!stores.length ? <EmptyState title="No outlets assigned" /> : (
                <>
                  {/* Stacked cards on narrow screens — no clipped outlet names */}
                  <ul className="space-y-2 sm:hidden">
                    {stores.map((s) => {
                      const inv = invRows.find((r) => r.storeId === s.id);
                      return (
                        <li key={s.id} className="rounded-md border border-line p-3">
                          <div className="flex items-start justify-between gap-2">
                            <div className="min-w-0">
                              <Link to={`/stores/${s.id}`} className="block truncate font-medium text-brand hover:underline">{s.name}</Link>
                              <span className="block truncate text-xs text-muted">{s.area || s.city}</span>
                            </div>
                            <div className="flex shrink-0 flex-wrap justify-end gap-1">
                              <Badge tone={s.status === 'ACTIVE' ? 'green' : 'red'}>{s.status}</Badge>
                              {!s.acceptsOrders && <Badge tone="amber">closed</Badge>}
                            </div>
                          </div>
                          <div className="mt-1.5 text-xs text-muted">Offered SKUs: <span className="font-tabular text-ink">{inv ? inv.offeredSkus : '—'}</span></div>
                        </li>
                      );
                    })}
                  </ul>
                  <div className="hidden overflow-x-auto sm:block">
                    <table className="w-full text-sm">
                      <thead>
                        <tr className="border-b border-line text-left text-xs text-muted">
                          <th className="py-2 pr-3 font-medium">Outlet</th>
                          <th className="py-2 pr-3 font-medium">Status</th>
                          <th className="py-2 font-medium text-right">Offered SKUs</th>
                        </tr>
                      </thead>
                      <tbody>
                        {stores.map((s) => {
                          const inv = invRows.find((r) => r.storeId === s.id);
                          return (
                            <tr key={s.id} className="border-b border-line last:border-0">
                              <td className="py-2 pr-3">
                                <Link to={`/stores/${s.id}`} className="font-medium text-brand hover:underline">{s.name}</Link>
                                <span className="block text-xs text-muted">{s.area || s.city}</span>
                              </td>
                              <td className="py-2 pr-3">
                                <Badge tone={s.status === 'ACTIVE' ? 'green' : 'red'}>{s.status}</Badge>
                                {!s.acceptsOrders && <Badge tone="amber" >closed</Badge>}
                              </td>
                              <td className="py-2 text-right font-tabular">{inv ? inv.offeredSkus : '—'}</td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                </>
              )}
            </Card>

            <Card className="min-w-0 p-4">
              <h2 className="mb-3 text-sm font-semibold">Sales by outlet (7d)</h2>
              {!sales ? <Skeleton className="h-32" /> : (sales.byStore || []).length === 0 ? (
                <EmptyState title="No sales in range" hint="Orders placed in the last 7 days will appear here." />
              ) : (
                <>
                  <CompareBars
                    rows={sales.byStore || []}
                    getLabel={(r) => stores.find((s) => s.id === r.storeId)?.name || `Outlet ${r.storeId}`}
                    getValue={(r) => r.grossSales}
                  />
                  <div className="mt-4 overflow-x-auto">
                  <table className="w-full min-w-[420px] text-sm">
                    <thead>
                      <tr className="border-b border-line text-left text-xs text-muted">
                        <th className="py-2 pr-3 font-medium">Outlet</th>
                        <th className="py-2 pr-3 font-medium text-right">Orders</th>
                        <th className="py-2 font-medium text-right">Gross sales</th>
                      </tr>
                    </thead>
                    <tbody>
                      {(sales.byStore || []).map((r) => (
                        <tr key={r.storeId ?? 'all'} className="border-b border-line last:border-0">
                          <td className="py-2 pr-3">{stores.find((s) => s.id === r.storeId)?.name || `Outlet ${r.storeId}`}</td>
                          <td className="py-2 pr-3 text-right font-tabular">{r.orderCount}</td>
                          <td className="py-2 text-right font-tabular">{money(r.grossSales)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                  </div>
                </>
              )}
            </Card>
          </div>

          <div className="mt-4 grid gap-4 lg:grid-cols-2">
            <Card className="min-w-0 p-4">
              <h2 className="mb-3 text-sm font-semibold">Inventory snapshot</h2>
              {!inventory ? <Skeleton className="h-24" /> : (
                <div className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
                  <Stat label="Tracked SKUs" value={invRows.reduce((a, r) => a + (r.trackedSkus || 0), 0)} />
                  <Stat label="Units on hand" value={qty(invRows.reduce((a, r) => a + Number(r.unitsOnHand || 0), 0))} />
                  <Stat label="Units reserved" value={qty(invRows.reduce((a, r) => a + Number(r.unitsReserved || 0), 0))} />
                  <Stat label="Out of stock" value={totalOut} warn={totalOut > 0} />
                </div>
              )}
            </Card>
          </div>
        </>
      )}
    </div>
  );
}

function Kpi({ label, value, hint, to }) {
  const inner = (
    <>
      <div className="text-xs font-medium text-muted">{label}</div>
      <div className="mt-1 break-words font-tabular text-lg font-semibold sm:text-xl">{value}</div>
      {hint && <div className="mt-0.5 text-xs text-muted">{hint}</div>}
    </>
  );
  if (to) {
    return (
      <Link to={to} className="block rounded-md transition-shadow hover:shadow-md">
        <Card className="min-w-0 p-4">{inner}</Card>
      </Link>
    );
  }
  return <Card className="min-w-0 p-4">{inner}</Card>;
}

function Stat({ label, value, warn }) {
  return (
    <div>
      <div className="text-xs text-muted">{label}</div>
      <div className={`font-tabular text-lg font-semibold ${warn ? 'text-danger' : ''}`}>{value}</div>
    </div>
  );
}
