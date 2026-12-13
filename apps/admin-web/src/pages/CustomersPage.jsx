import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Search, UserCheck, UserX } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet } from '../lib/roles.js';
import { useToast } from '../lib/toast.jsx';
import { formatDateTime, money } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, inputCls, Modal, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';

const STATUSES = ['', 'ACTIVE', 'SUSPENDED', 'DELETED'];

export default function CustomersPage() {
  const { user } = useAuth();
  const canManageStatus = isAllOutlet(user?.roles || []);
  const { toast, error: toastError } = useToast();

  const [qInput, setQInput] = useState('');
  const [q, setQ] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);
  const [selectedId, setSelectedId] = useState(null);
  const [detail, setDetail] = useState(null);
  const [detailErr, setDetailErr] = useState(null);
  const [busyStatus, setBusyStatus] = useState(false);

  const load = useCallback(() => {
    setErr(null);
    api('/admin/customers', {
      params: { q: q || undefined, status: status || undefined, page, size: 20 },
    })
      .then(setData)
      .catch((e) => setErr(e.message));
  }, [q, status, page]);

  useEffect(() => { load(); }, [load]);

  const openDetail = useCallback((id) => {
    setSelectedId(id);
    setDetail(null);
    setDetailErr(null);
    api(`/admin/customers/${id}`)
      .then(setDetail)
      .catch((e) => setDetailErr(e.message));
  }, []);

  async function toggleStatus(customer) {
    if (busyStatus) return;
    const next = customer.status === 'SUSPENDED' ? 'ACTIVE' : 'SUSPENDED';
    setBusyStatus(true);
    try {
      await api(`/admin/customers/${customer.id}/status`, {
        method: 'PUT',
        body: { status: next },
      });
      toast(`Customer ${next === 'ACTIVE' ? 'reactivated' : 'suspended'}`);
      load();
      openDetail(customer.id);
    } catch (e) {
      toastError(e.message);
    } finally {
      setBusyStatus(false);
    }
  }

  const rows = data?.content || [];
  const totalPages = data?.page?.totalPages ?? data?.totalPages ?? 1;

  return (
    <div>
      <PageHeader
        title="Customers"
        subtitle="Customer profiles, order history, and account status"
      />

      <Card className="mb-4 p-3">
        <div className="flex flex-wrap items-center gap-2">
          <form
            className="flex flex-1 min-w-[220px] gap-2"
            onSubmit={(e) => { e.preventDefault(); setPage(0); setQ(qInput.trim()); }}
          >
            <div className="relative flex-1">
              <Search size={14} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" />
              <input
                className={inputCls('pl-8')}
                placeholder="Search name, phone, or email…"
                value={qInput}
                onChange={(e) => setQInput(e.target.value)}
              />
            </div>
            <button type="submit" className="btn-secondary">Search</button>
          </form>
          <select
            className={inputCls('!w-auto')}
            aria-label="Filter by status"
            value={status}
            onChange={(e) => { setPage(0); setStatus(e.target.value); }}
          >
            {STATUSES.map((s) => (
              <option key={s || 'all'} value={s}>{s || 'All statuses'}</option>
            ))}
          </select>
        </div>
      </Card>

      {err ? (
        <ErrorState message={err} onRetry={load} />
      ) : !data ? (
        <Skeleton className="h-96" />
      ) : rows.length === 0 ? (
        <EmptyState
          title="No customers found"
          hint={q || status ? 'Try clearing the search or status filter.' : 'Customer accounts will appear here after sign-up.'}
          action={(q || status) && (
            <button type="button" className="btn-secondary" onClick={() => { setQInput(''); setQ(''); setStatus(''); setPage(0); }}>
              Clear filters
            </button>
          )}
        />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[720px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Customer</th>
                <th className="px-4 py-2.5 font-medium">Phone</th>
                <th className="px-4 py-2.5 font-medium text-right">Orders</th>
                <th className="px-4 py-2.5 font-medium text-right">Total spent</th>
                <th className="px-4 py-2.5 font-medium">Last order</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5" />
              </tr>
            </thead>
            <tbody>
              {rows.map((c) => (
                <tr key={c.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5">
                    <div className="font-medium text-ink">{c.fullName || 'Unnamed customer'}</div>
                    {c.email && <div className="text-xs text-muted">{c.email}</div>}
                  </td>
                  <td className="px-4 py-2.5 font-mono text-xs">{c.phone || '—'}</td>
                  <td className="px-4 py-2.5 text-right font-tabular">{c.orderCount ?? 0}</td>
                  <td className="px-4 py-2.5 text-right font-tabular font-medium">{money(c.totalSpent ?? 0)}</td>
                  <td className="px-4 py-2.5 text-xs text-muted">{c.lastOrderAt ? formatDateTime(c.lastOrderAt) : '—'}</td>
                  <td className="px-4 py-2.5"><Badge tone={statusTone(c.status)}>{c.status}</Badge></td>
                  <td className="px-4 py-2.5 text-right">
                    <button type="button" className="btn-secondary !px-2.5 !py-1 text-xs" onClick={() => openDetail(c.id)}>
                      View
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <div className="border-t border-line p-3">
            <Pagination page={page} totalPages={totalPages} onChange={setPage} />
          </div>
        </Card>
      )}

      <Modal open={!!selectedId} onClose={() => setSelectedId(null)} title="Customer profile" wide>
        {detailErr ? (
          <ErrorState message={detailErr} onRetry={() => openDetail(selectedId)} />
        ) : !detail ? (
          <Skeleton className="h-64" />
        ) : (
          <div className="space-y-4">
            <div className="flex flex-wrap items-start justify-between gap-3 rounded-md border border-line bg-neutral-soft/40 p-3">
              <div>
                <h3 className="font-semibold text-ink">{detail.customer.fullName || 'Unnamed customer'}</h3>
                <p className="text-xs text-muted">
                  {detail.customer.phone || 'No phone'} {detail.customer.email ? `· ${detail.customer.email}` : ''}
                </p>
                <p className="mt-1 text-xs text-muted">
                  Joined {formatDateTime(detail.customer.createdAt)}
                  {detail.customer.lastLoginAt ? ` · Last login ${formatDateTime(detail.customer.lastLoginAt)}` : ''}
                </p>
              </div>
              <div className="flex items-center gap-2">
                <Badge tone={statusTone(detail.customer.status)}>{detail.customer.status}</Badge>
                {canManageStatus && detail.customer.status !== 'DELETED' && (
                  <button
                    type="button"
                    disabled={busyStatus}
                    onClick={() => toggleStatus(detail.customer)}
                    className={detail.customer.status === 'SUSPENDED' ? 'btn-secondary inline-flex items-center gap-1 text-xs' : 'btn-danger inline-flex items-center gap-1 text-xs'}
                  >
                    {detail.customer.status === 'SUSPENDED' ? <><UserCheck size={14} /> Reactivate</> : <><UserX size={14} /> Suspend</>}
                  </button>
                )}
              </div>
            </div>

            <div>
              <h4 className="mb-2 text-xs font-semibold uppercase tracking-wide text-muted">Saved addresses ({detail.addresses?.length || 0})</h4>
              {!detail.addresses?.length ? (
                <p className="text-xs text-muted">No saved addresses.</p>
              ) : (
                <ul className="grid gap-2 sm:grid-cols-2">
                  {detail.addresses.map((a) => (
                    <li key={a.id} className="rounded-md border border-line p-2.5 text-xs">
                      <div className="font-semibold">{a.label || 'Address'}{a.isDefault ? ' · Default' : ''}</div>
                      <div className="mt-0.5 text-ink-soft">{[a.line1, a.area, a.city, a.pincode].filter(Boolean).join(', ')}</div>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            <div>
              <h4 className="mb-2 text-xs font-semibold uppercase tracking-wide text-muted">Recent orders ({detail.recentOrders?.length || 0})</h4>
              {!detail.recentOrders?.length ? (
                <p className="text-xs text-muted">No orders placed yet.</p>
              ) : (
                <ul className="divide-y divide-line rounded-md border border-line text-xs">
                  {detail.recentOrders.map((o) => (
                    <li key={o.id} className="flex items-center justify-between gap-2 px-3 py-2">
                      <div>
                        <Link to={`/orders/${o.id}`} onClick={() => setSelectedId(null)} className="font-mono font-semibold text-brand hover:underline">
                          {o.orderNumber}
                        </Link>
                        <span className="ml-2 text-muted">{formatDateTime(o.placedAt)}</span>
                      </div>
                      <div className="flex items-center gap-2">
                        <span className="font-tabular font-semibold">{money(o.totalAmount)}</span>
                        <Badge tone={statusTone(o.status)}>{(o.status || '').replace(/_/g, ' ')}</Badge>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
