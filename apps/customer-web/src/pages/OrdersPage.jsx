import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { EmptyState, ErrorCard, OrderStatusBadge, Skeleton } from '../components/ui.jsx';
import { Stagger, StaggerItem } from '../components/animate.jsx';
import { formatDate, money, ORDER_STATUS_LABELS } from '../lib/format.js';

const STATUSES = ['', 'PLACED', 'CONFIRMED', 'PICKING', 'PACKED', 'READY_FOR_DISPATCH', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED', 'FAILED'];

export default function OrdersPage() {
  const { isAuthed, ready } = useAuth();
  const [status, setStatus] = useState('');
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [items, setItems] = useState(null);
  const [error, setError] = useState(null);

  const load = useCallback((p = 0, st = status) => {
    setError(null);
    api('/orders', { params: { status: st || undefined, page: p, size: 10 } })
      .then((res) => {
        setItems(res.content || res || []);
        setPage({ number: res.page?.number ?? res.number ?? p, totalPages: res.page?.totalPages ?? res.totalPages ?? 1 });
      })
      .catch((e) => setError(e));
  }, [status]);

  useEffect(() => { if (ready && isAuthed) load(0); }, [ready, isAuthed, load]);

  if (!isAuthed) {
    return <EmptyState title="Sign in to see your orders" action={<Link to="/login?next=/orders" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Sign in</Link>} />;
  }

  const total = (o) => o.totals?.totalAmount ?? o.totals?.grandTotal ?? o.totalAmount ?? o.grandTotal;
  const storeName = (o) => o.store?.name || o.storeName;
  const placedAt = (o) => o.totals?.placedAt || o.placedAt || o.createdAt;

  return (
    <div>
      <h1 className="text-xl font-bold">My orders</h1>
      <div className="mt-3 flex flex-wrap gap-1.5">
        {STATUSES.map((s) => (
          <button key={s || 'all'} onClick={() => { setStatus(s); load(0, s); }}
            className={`rounded-full px-3 py-1 text-xs font-medium ${status === s ? 'bg-brand text-white' : 'border border-line bg-white text-ink-soft'}`}>
            {s ? (ORDER_STATUS_LABELS[s] || s.replace(/_/g, ' ')) : 'All'}
          </button>
        ))}
      </div>

      {error && <div className="mt-4"><ErrorCard error={error} onRetry={() => load(page.number)} /></div>}
      {!items && !error && <div className="mt-4 space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-20" />)}</div>}
      {items?.length === 0 && (
        <EmptyState title="No orders yet" body="Your orders will appear here once you place one."
          action={<Link to="/products" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Start shopping</Link>} />
      )}

      <Stagger className="mt-4 space-y-3">
        {(items || []).map((o) => (
          <StaggerItem key={o.id || o.orderNumber}>
            <Link to={`/orders/${o.orderNumber}`}
              className="flex items-center justify-between gap-3 rounded-xl border border-black/[0.06] bg-white p-4 shadow-xs transition hover:border-brand hover:shadow-sm">
              <div className="min-w-0">
                <p className="font-mono text-sm font-semibold">{o.orderNumber}</p>
                <p className="mt-0.5 text-xs text-muted">
                  {formatDate(placedAt(o))}{storeName(o) ? ` · ${storeName(o)}` : ''}{o.itemCount != null ? ` · ${o.itemCount} item(s)` : ''}
                </p>
              </div>
              <div className="flex shrink-0 items-center gap-3">
                <span className="font-tabular text-sm font-bold">{money(total(o))}</span>
                <OrderStatusBadge status={o.status} className="px-2.5 py-1 text-[11px]" />
              </div>
            </Link>
          </StaggerItem>
        ))}
      </Stagger>

      {page.totalPages > 1 && (
        <div className="mt-4 flex items-center justify-center gap-3 text-sm">
          <button disabled={page.number <= 0} onClick={() => load(page.number - 1)} className="rounded-md border border-line px-3 py-1.5 disabled:opacity-40">← Prev</button>
          <span className="text-muted">Page {page.number + 1} of {page.totalPages}</span>
          <button disabled={page.number >= page.totalPages - 1} onClick={() => load(page.number + 1)} className="rounded-md border border-line px-3 py-1.5 disabled:opacity-40">Next →</button>
        </div>
      )}
    </div>
  );
}
