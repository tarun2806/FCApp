import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, ErrorCard, Skeleton } from '../components/ui.jsx';
import { Stagger, StaggerItem } from '../components/animate.jsx';
import { formatDateTime } from '../lib/format.js';

export default function NotificationsPage() {
  const { isAuthed, ready } = useAuth();
  const toast = useToast();
  const [items, setItems] = useState(null);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [error, setError] = useState(null);

  const load = useCallback(() => {
    setError(null);
    api('/notifications', { params: { unread: unreadOnly ? 'true' : undefined, size: 30 } })
      .then((res) => setItems(res.content || res || []))
      .catch((e) => setError(e));
  }, [unreadOnly]);

  useEffect(() => { if (ready && isAuthed) load(); }, [ready, isAuthed, load]);

  const [markingId, setMarkingId] = useState(null);

  const markRead = async (n) => {
    if (n.readAt || n.read || markingId === n.id) return;
    setMarkingId(n.id);
    try {
      await api(`/notifications/${n.id}/read`, { method: 'POST', body: {} });
      setItems((xs) => (xs || []).map((x) => (x.id === n.id ? { ...x, readAt: new Date().toISOString(), read: true } : x)));
    } catch (e) { toast.error(e.message); }
    finally { setMarkingId((cur) => (cur === n.id ? null : cur)); }
  };

  if (!isAuthed) {
    return <EmptyState title="Sign in to see notifications" action={<Link to="/login?next=/notifications" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Sign in</Link>} />;
  }

  const isUnread = (n) => !n.readAt && !n.read;

  return (
    <div className="mx-auto max-w-2xl">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold">Notifications</h1>
        <button onClick={() => setUnreadOnly(!unreadOnly)}
          className={`rounded-full px-3 py-1 text-xs font-medium ${unreadOnly ? 'bg-brand text-white' : 'border border-line bg-white text-ink-soft'}`}>
          {unreadOnly ? 'Unread only' : 'All'}
        </button>
      </div>

      {error && <div className="mt-4"><ErrorCard error={error} onRetry={load} /></div>}
      {!items && !error && <div className="mt-4 space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-16" />)}</div>}
      {items?.length === 0 && (
        <EmptyState
          title={unreadOnly ? 'No unread notifications' : 'No notifications yet'}
          body={unreadOnly ? 'You are all caught up on unread alerts.' : 'Order, delivery, and account updates will appear here.'}
          action={unreadOnly ? (
            <button type="button" onClick={() => setUnreadOnly(false)} className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">
              Show all notifications
            </button>
          ) : (
            <Link to="/products" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">
              Browse products
            </Link>
          )}
        />
      )}

      <Stagger className="mt-4 space-y-2">
        {(items || []).map((n) => (
          <StaggerItem key={n.id}>
          <div
            onClick={() => markRead(n)}
            className={`cursor-pointer rounded-xl border p-4 shadow-xs transition ${isUnread(n) ? 'border-brand/40 bg-brand-soft/50' : 'border-black/[0.06] bg-white hover:border-brand/30'}`}>
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <p className="text-sm font-semibold">{n.title || n.type || 'Notification'}</p>
                <p className="mt-0.5 text-sm text-ink-soft">{n.body || n.message || ''}</p>
              </div>
              <span className="shrink-0 text-xs text-muted">{formatDateTime(n.createdAt)}</span>
            </div>
          </div>
          </StaggerItem>
        ))}
      </Stagger>
    </div>
  );
}
