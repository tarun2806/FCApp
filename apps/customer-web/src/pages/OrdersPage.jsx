import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, CreditCard, MapPin, Package, RotateCcw, Search, Truck, X } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useCartDrawer } from '../lib/cartDrawer.jsx';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, ErrorCard, OrderStatusBadge, Skeleton } from '../components/ui.jsx';
import { Stagger, StaggerItem } from '../components/animate.jsx';
import { formatDate, money, ORDER_STATUS_LABELS } from '../lib/format.js';

const STATUSES = ['', 'PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED', 'FAILED'];
const ACTIVE_STATUSES = new Set(['PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY']);
const REORDERABLE_STATUSES = new Set(['DELIVERED', 'CANCELLED', 'FAILED']);

export default function OrdersPage() {
  const { isAuthed, ready } = useAuth();
  const { refresh: refreshCart } = useCart();
  const { openCart } = useCartDrawer();
  const toast = useToast();
  const [status, setStatus] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState({ number: 0, totalPages: 0, totalElements: 0 });
  const [items, setItems] = useState(null);
  const [error, setError] = useState(null);
  const [reordering, setReordering] = useState(null);

  const load = useCallback((p = 0, st = status) => {
    setError(null);
    api('/orders', { params: { status: st || undefined, page: p, size: 10 } })
      .then((res) => {
        setItems(res.content || res || []);
        setPage({
          number: res.page?.number ?? res.number ?? p,
          totalPages: res.page?.totalPages ?? res.totalPages ?? 1,
          totalElements: res.page?.totalElements ?? res.totalElements ?? (res.content || res || []).length,
        });
      })
      .catch((e) => setError(e));
  }, [status]);

  useEffect(() => { if (ready && isAuthed) load(0); }, [ready, isAuthed, load]);

  const filtered = useMemo(() => {
    if (!items) return null;
    const q = query.trim().toLowerCase();
    if (!q) return items;
    return items.filter((o) =>
      String(o.orderNumber || '').toLowerCase().includes(q)
      || String(o.store?.name || o.storeName || '').toLowerCase().includes(q)
    );
  }, [items, query]);

  const handleReorder = async (e, orderNumber) => {
    e.preventDefault();
    e.stopPropagation();
    setReordering(orderNumber);
    try {
      const res = await api(`/orders/${orderNumber}/reorder`, { method: 'POST', body: {} });
      await refreshCart();
      toast.toast(res?.added != null ? `${res.added} item(s) added to cart` : 'Items added to cart');
      openCart();
    } catch (err) {
      toast.error(err.message || 'Could not reorder items');
    } finally {
      setReordering(null);
    }
  };

  if (!isAuthed) {
    return (
      <EmptyState
        title="Sign in to see your orders"
        action={<Link to="/login?next=/orders" className="rounded-lg bg-brand px-5 py-2.5 text-sm font-semibold text-white">Sign in</Link>}
      />
    );
  }

  const total = (o) => o.totals?.totalAmount ?? o.totals?.grandTotal ?? o.totalAmount ?? o.grandTotal;
  const storeName = (o) => o.store?.name || o.storeName;
  const placedAt = (o) => o.totals?.placedAt || o.placedAt || o.createdAt;

  return (
    <div>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="flex items-center gap-2 font-display text-2xl font-bold">
            My orders
            {items && (
              <span className="rounded-full bg-brand-soft px-2.5 py-0.5 font-tabular text-xs font-semibold text-brand-dark">
                {page.totalElements || items.length}
              </span>
            )}
          </h1>
          <p className="mt-0.5 text-xs text-muted">Track active deliveries, view receipts, or reorder past baskets.</p>
        </div>

        <div className="relative w-full sm:w-64">
          <Search size={15} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search order # or outlet…"
            className="h-10 w-full rounded-lg border border-line bg-white pl-9 pr-8 text-sm outline-none transition focus:border-brand"
            aria-label="Search orders"
          />
          {query && (
            <button
              onClick={() => setQuery('')}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-muted hover:text-ink"
              aria-label="Clear search"
            >
              <X size={14} />
            </button>
          )}
        </div>
      </div>

      <div className="mt-4 flex gap-1.5 overflow-x-auto pb-1">
        {STATUSES.map((s) => (
          <button
            key={s || 'all'}
            onClick={() => { setStatus(s); load(0, s); }}
            className={`shrink-0 rounded-full px-3.5 py-1.5 text-xs font-semibold transition ${
              status === s
                ? 'bg-brand text-white shadow-xs'
                : 'border border-line bg-white text-ink-soft hover:border-brand/40 hover:text-ink'
            }`}
          >
            {s ? (ORDER_STATUS_LABELS[s] || s.replace(/_/g, ' ')) : 'All'}
          </button>
        ))}
      </div>

      {error && <div className="mt-4"><ErrorCard error={error} onRetry={() => load(page.number)} /></div>}
      {!items && !error && <div className="mt-4 space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-28 rounded-xl" />)}</div>}

      {filtered?.length === 0 && (
        <EmptyState
          title={query ? 'No matching orders' : 'No orders yet'}
          body={query ? 'Try a different order number or clear your search.' : 'Your orders will appear here once you place one.'}
          action={query
            ? <button onClick={() => setQuery('')} className="rounded-lg border border-line bg-white px-4 py-2 text-sm font-semibold text-ink-soft hover:bg-neutral-soft">Clear search</button>
            : <Link to="/products" className="rounded-lg bg-brand px-5 py-2.5 text-sm font-semibold text-white">Start shopping</Link>}
        />
      )}

      <Stagger className="mt-4 space-y-3">
        {(filtered || []).map((o) => {
          const isActive = ACTIVE_STATUSES.has(o.status);
          const canReorder = REORDERABLE_STATUSES.has(o.status);
          const isBusy = reordering === o.orderNumber;
          return (
            <StaggerItem key={o.id || o.orderNumber}>
              <Link
                to={`/orders/${o.orderNumber}`}
                className={`block rounded-xl border bg-white p-4 shadow-xs transition hover:border-brand hover:shadow-sm ${
                  isActive ? 'border-brand/35 ring-1 ring-brand/10' : 'border-black/[0.06]'
                }`}
              >
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="font-mono text-sm font-bold text-ink">{o.orderNumber}</span>
                      <OrderStatusBadge status={o.status} className="px-2.5 py-0.5 text-[11px]" />
                    </div>
                    <p className="mt-1 text-xs text-muted">{formatDate(placedAt(o))}</p>
                  </div>
                  <div className="text-right">
                    <span className="font-tabular text-base font-bold text-ink">{money(total(o))}</span>
                  </div>
                </div>

                <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1.5 border-t border-line/70 pt-3 text-xs text-ink-soft">
                  {storeName(o) && (
                    <span className="inline-flex items-center gap-1">
                      <MapPin size={13} className="text-brand" /> {storeName(o)}
                    </span>
                  )}
                  {o.itemCount != null && (
                    <span className="inline-flex items-center gap-1">
                      <Package size={13} className="text-muted" /> {o.itemCount} {o.itemCount === 1 ? 'item' : 'items'}
                    </span>
                  )}
                  {o.paymentMethod && (
                    <span className="inline-flex items-center gap-1">
                      <CreditCard size={13} className="text-muted" />
                      {o.paymentMethod}{o.paymentStatus ? ` · ${o.paymentStatus.replace(/_/g, ' ')}` : ''}
                    </span>
                  )}
                  {o.deliveryStatus && (
                    <span className="inline-flex items-center gap-1">
                      <Truck size={13} className="text-muted" /> {o.deliveryStatus.replace(/_/g, ' ')}
                    </span>
                  )}

                  <div className="ml-auto flex items-center gap-2">
                    {canReorder && (
                      <button
                        type="button"
                        onClick={(e) => handleReorder(e, o.orderNumber)}
                        disabled={isBusy}
                        className="inline-flex items-center gap-1 rounded-lg border border-line bg-canvas px-2.5 py-1 text-xs font-semibold text-ink-soft transition hover:border-brand hover:bg-brand-soft/40 hover:text-brand-dark disabled:opacity-50"
                      >
                        <RotateCcw size={12} /> {isBusy ? 'Adding…' : 'Reorder'}
                      </button>
                    )}
                    <span className="inline-flex items-center gap-1 font-semibold text-brand">
                      {isActive ? 'Track order' : 'View details'} <ArrowRight size={13} />
                    </span>
                  </div>
                </div>
              </Link>
            </StaggerItem>
          );
        })}
      </Stagger>

      {page.totalPages > 1 && (
        <div className="mt-5 flex items-center justify-center gap-3 text-sm">
          <button
            disabled={page.number <= 0}
            onClick={() => load(page.number - 1)}
            className="rounded-lg border border-line bg-white px-3.5 py-1.5 font-medium disabled:opacity-40"
          >
            ← Prev
          </button>
          <span className="text-muted">Page {page.number + 1} of {page.totalPages}</span>
          <button
            disabled={page.number >= page.totalPages - 1}
            onClick={() => load(page.number + 1)}
            className="rounded-lg border border-line bg-white px-3.5 py-1.5 font-medium disabled:opacity-40"
          >
            Next →
          </button>
        </div>
      )}
    </div>
  );
}
