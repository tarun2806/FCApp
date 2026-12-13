import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { ClipboardList, IndianRupee, Package, PackageSearch, Plus, RefreshCw, Store, TrendingUp, Upload, Users } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { scopeStoreFor } from '../lib/roles.js';
import { formatDateTime, money, qty } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, PageHeader, Skeleton, StatCard, statusTone } from '../components/ui.jsx';
import { CompareBars, RevenueAreaChart, StatusBreakdown, useDailyRevenue } from '../components/charts.jsx';
import { FadeIn, Stagger, StaggerItem } from '../components/animate.jsx';

const RANGES = [
  { days: 1, label: 'Today' },
  { days: 7, label: '7 days' },
  { days: 30, label: '30 days' },
];

function istDateKey(d) {
  // Calendar date in Asia/Kolkata — toISOString() would shift the window a
  // day near IST midnight.
  return new Date(d.getTime() + 5.5 * 3600_000).toISOString().slice(0, 10);
}

function isoDaysAgo(n) {
  const d = new Date();
  d.setDate(d.getDate() - n);
  return istDateKey(d);
}

export default function DashboardPage() {
  const { user, stores, storeId } = useAuth();
  const roles = user?.roles || [];
  const [days, setDays] = useState(7);
  const [refreshKey, setRefreshKey] = useState(0);
  const [sales, setSales] = useState(null);
  const [orders, setOrders] = useState(null);
  const [inventory, setInventory] = useState(null);
  const [recentOrders, setRecentOrders] = useState(null);
  const [error, setError] = useState(null);
  const scopeStore = scopeStoreFor(roles, storeId, stores);

  const revenueRange = useMemo(() => {
    const to = new Date();
    const from = new Date(to.getTime() - (days - 1) * 86400000);
    return { from, to };
  }, [days, refreshKey]); // eslint-disable-line react-hooks/exhaustive-deps

  const revenue = useDailyRevenue(stores, scopeStore, revenueRange);

  const load = useCallback(() => {
    setRefreshKey((k) => k + 1);
  }, []);

  useEffect(() => {
    let cancelled = false;
    setError(null);
    const from = isoDaysAgo(days - 1);
    const to = isoDaysAgo(0);
    const params = scopeStore ? { storeId: scopeStore } : {};
    Promise.allSettled([
      api('/admin/analytics/sales', { params: { ...params, from, to } }),
      api('/admin/analytics/orders', { params: { ...params, from, to } }),
      api('/admin/analytics/inventory', { params }),
      api('/admin/orders', { params: { ...params, page: 0, size: 5 } }),
    ]).then(([s, o, i, r]) => {
      if (cancelled) return;
      setSales(s.status === 'fulfilled' ? s.value : null);
      setOrders(o.status === 'fulfilled' ? o.value : null);
      setInventory(i.status === 'fulfilled' ? i.value : null);
      setRecentOrders(r.status === 'fulfilled' ? (r.value?.content || r.value || []) : []);
      if (s.status === 'rejected' && o.status === 'rejected') setError(s.reason?.message || 'Failed to load');
    });
    return () => { cancelled = true; };
  }, [scopeStore, days, refreshKey]);

  const combined = sales?.combined;
  const invRows = inventory?.stores || [];
  const totalLow = invRows.reduce((a, r) => a + (r.lowStockSkus || 0), 0);
  const totalOut = invRows.reduce((a, r) => a + (r.outOfStockSkus || 0), 0);
  const rangeLabel = days === 1 ? 'Today' : `Last ${days} days`;
  const outletLabel = scopeStore && stores.length ? ` · ${stores.find((s) => s.id === scopeStore)?.name || ''}` : '';

  return (
    <div>
      <PageHeader
        title="Dashboard"
        subtitle={`${rangeLabel}${outletLabel}`}
        actions={(
          <div className="flex items-center gap-2">
            <div className="inline-flex rounded-lg border border-line bg-white p-0.5 text-xs font-semibold" role="group" aria-label="Date range">
              {RANGES.map((r) => (
                <button
                  key={r.days}
                  type="button"
                  onClick={() => setDays(r.days)}
                  className={`rounded-md px-2.5 py-1 transition ${
                    days === r.days ? 'bg-brand text-white' : 'text-ink-soft hover:text-ink'
                  }`}
                >
                  {r.label}
                </button>
              ))}
            </div>
            <button
              type="button"
              onClick={load}
              className="btn-secondary inline-flex items-center gap-1.5 !py-1.5 !text-xs"
              aria-label="Refresh dashboard"
            >
              <RefreshCw size={13} /> Refresh
            </button>
          </div>
        )}
      />

      {error ? <ErrorState message={error} onRetry={load} /> : (
        <>
          <Stagger className="mb-4 grid grid-cols-1 gap-3 min-[400px]:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
            {[
              <StatCard key="g" label="Gross sales" value={combined ? money(combined.grossSales) : '—'} icon={<IndianRupee size={17} />} />,
              <StatCard key="o" label="Orders" value={orders ? String(orders.totalOrders ?? 0) : '—'} icon={<ClipboardList size={17} />} tone="blue" />,
              <StatCard key="a" label="Avg order value" value={combined ? money(combined.averageOrderValue) : '—'} icon={<TrendingUp size={17} />} tone="amber" />,
              <StatCard key="c" label="Customers" value={sales?.totalCustomers != null ? String(sales.totalCustomers) : '—'} icon={<Users size={17} />} to="/customers" />,
              <StatCard key="p" label="Products" value={sales?.totalProducts != null ? String(sales.totalProducts) : '—'} icon={<Package size={17} />} to="/products" />,
              <StatCard key="s" label="Stock alerts" value={inventory ? `${totalLow + totalOut}` : '—'} hint={inventory ? `${totalLow} low · ${totalOut} out` : 'Unavailable'}
                icon={<PackageSearch size={17} />} tone={totalOut > 0 ? 'red' : 'brand'} to="/inventory?filter=low_or_out" />,
            ].map((k) => <StaggerItem key={k.key}>{k}</StaggerItem>)}
          </Stagger>

          <div className="mb-5 flex flex-wrap items-center gap-2">
            <span className="text-xs font-medium text-muted">Quick actions:</span>
            <Link to="/products/new" className="btn-secondary inline-flex items-center gap-1 !py-1 !text-xs"><Plus size={13} /> Add product</Link>
            <Link to="/orders" className="btn-secondary inline-flex items-center gap-1 !py-1 !text-xs"><ClipboardList size={13} /> Manage orders</Link>
            <Link to="/stores" className="btn-secondary inline-flex items-center gap-1 !py-1 !text-xs"><Store size={13} /> Manage outlets</Link>
            <Link to="/imports" className="btn-secondary inline-flex items-center gap-1 !py-1 !text-xs"><Upload size={13} /> Import CSV</Link>
          </div>

          <div className="mb-4 grid grid-cols-1 gap-4 lg:grid-cols-2">
            <FadeIn className="min-w-0"><Card className="min-w-0 p-4">
              <div className="mb-3 flex items-center justify-between">
                <h2 className="text-sm font-semibold">Revenue trend ({days === 1 ? 'today' : `${days}d`})</h2>
                <Link to="/reports" className="text-xs text-brand hover:underline">Full report</Link>
              </div>
              <RevenueAreaChart data={revenue.data} />
            </Card></FadeIn>
            <FadeIn delay={0.08} className="min-w-0"><Card className="min-w-0 p-4">
              <h2 className="mb-3 text-sm font-semibold">Order status ({days === 1 ? 'today' : `${days}d`})</h2>
              {!orders ? <Skeleton className="h-24" /> : <StatusBreakdown byStatus={orders.byStatus} />}
            </Card></FadeIn>
          </div>

          <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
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
                                {!s.acceptsOrders && <Badge tone="amber">closed</Badge>}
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
              <h2 className="mb-3 text-sm font-semibold">Sales by outlet ({days === 1 ? 'today' : `${days}d`})</h2>
              {!sales ? <Skeleton className="h-32" /> : (sales.byStore || []).length === 0 ? (
                <EmptyState title="No sales in range" hint="Orders placed in this date range will appear here." />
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

          <div className="mt-4 grid grid-cols-1 gap-4 lg:grid-cols-2">
            <Card className="min-w-0 p-4">
              <div className="mb-3 flex items-center justify-between">
                <h2 className="text-sm font-semibold">Inventory snapshot</h2>
                <Link to="/inventory" className="text-xs text-brand hover:underline">Manage</Link>
              </div>
              {!inventory ? <Skeleton className="h-24" /> : (
                <div className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
                  <Stat label="Tracked SKUs" value={invRows.reduce((a, r) => a + (r.trackedSkus || 0), 0)} />
                  <Stat label="Units on hand" value={qty(invRows.reduce((a, r) => a + Number(r.unitsOnHand || 0), 0))} />
                  <Stat label="Units reserved" value={qty(invRows.reduce((a, r) => a + Number(r.unitsReserved || 0), 0))} />
                  <Stat label="Out of stock" value={totalOut} warn={totalOut > 0} />
                </div>
              )}
            </Card>

            <Card className="min-w-0 p-4">
              <div className="mb-3 flex items-center justify-between">
                <h2 className="text-sm font-semibold">Recent orders</h2>
                <Link to="/orders" className="text-xs text-brand hover:underline">View all</Link>
              </div>
              {!recentOrders ? <Skeleton className="h-24" /> : recentOrders.length === 0 ? (
                <EmptyState title="No recent orders" />
              ) : (
                <ul className="divide-y divide-line text-sm">
                  {recentOrders.map((o) => (
                    <li key={o.id || o.orderNumber} className="flex items-center justify-between gap-3 py-2 first:pt-0 last:pb-0">
                      <div className="min-w-0">
                        <Link to={`/orders/${o.id}`} className="font-mono text-xs font-semibold text-brand hover:underline">
                          {o.orderNumber}
                        </Link>
                        <p className="truncate text-xs text-muted">
                          {o.storeName || o.store?.name || 'Outlet'} · {formatDateTime(o.placedAt || o.createdAt)}
                        </p>
                      </div>
                      <div className="flex shrink-0 items-center gap-2">
                        <span className="font-tabular text-xs font-semibold">{money(o.totalAmount ?? o.totals?.totalAmount)}</span>
                        <Badge tone={statusTone(o.status)}>{(o.status || '').replace(/_/g, ' ')}</Badge>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </Card>
          </div>
        </>
      )}
    </div>
  );
}

function Stat({ label, value, warn }) {
  return (
    <div>
      <div className="text-xs text-muted">{label}</div>
      <div className={`font-tabular text-lg font-semibold ${warn ? 'text-danger' : ''}`}>{value}</div>
    </div>
  );
}
