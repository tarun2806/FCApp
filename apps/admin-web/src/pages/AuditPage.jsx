import { useCallback, useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { formatDateTime } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';

export default function AuditPage() {
  const { storeId, stores, setStoreId } = useAuth();
  const [filters, setFilters] = useState({ entityType: '', actorId: '' });
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [rows, setRows] = useState(null);
  const [err, setErr] = useState(null);

  const load = useCallback((p = 0, f = filters) => {
    setErr(null);
    api('/admin/audit-logs', {
      params: {
        entityType: f.entityType || undefined,
        storeId: storeId || undefined,
        actorId: f.actorId || undefined,
        page: p, size: 25,
      },
    }).then((res) => {
      setRows(res.content || []);
      setPage({ number: res.number ?? res.page?.number ?? p, totalPages: res.totalPages ?? res.page?.totalPages ?? 1 });
    }).catch((e) => setErr(e.message));
  }, [filters, storeId]);

  useEffect(() => { load(0); }, [load]);

  const apply = () => load(0, filters);

  return (
    <div>
      <PageHeader title="Audit logs" subtitle="Administrative and sensitive-action trail" />
      <Card className="mb-4 flex flex-wrap items-end gap-3 p-4">
        <Field label="Entity type" className="w-44">
          <input className={inputCls()} placeholder="e.g. order" value={filters.entityType} onChange={(e) => setFilters({ ...filters, entityType: e.target.value })} />
        </Field>
        <Field label="Outlet" className="w-44">
          <select className={inputCls()} value={storeId ?? ''} onChange={(e) => setStoreId(e.target.value ? Number(e.target.value) : null)}>
            <option value="">All outlets</option>
            {stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </Field>
        <Field label="Actor ID" className="w-28">
          <input className={inputCls()} inputMode="numeric" value={filters.actorId} onChange={(e) => setFilters({ ...filters, actorId: e.target.value })} />
        </Field>
        <button className="btn-primary" onClick={apply}>Apply</button>
      </Card>

      {err ? <ErrorState message={err} onRetry={() => load(page.number)} /> : !rows ? <Skeleton className="h-96" /> : rows.length === 0 ? (
        <EmptyState title="No audit entries" />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[720px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">When</th>
                <th className="px-4 py-2.5 font-medium">Action</th>
                <th className="px-4 py-2.5 font-medium">Actor</th>
                <th className="px-4 py-2.5 font-medium">Entity</th>
                <th className="px-4 py-2.5 font-medium">Store</th>
                <th className="px-4 py-2.5 font-medium">IP</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((a, i) => (
                <tr key={a.id ?? i} className="border-b border-line last:border-0">
                  <td className="whitespace-nowrap px-4 py-2.5 text-xs text-muted">{formatDateTime(a.createdAt)}</td>
                  <td className="px-4 py-2.5"><Badge tone="brand">{a.action}</Badge></td>
                  <td className="px-4 py-2.5 text-xs">{a.actorType} {a.actorId ?? ''}</td>
                  <td className="px-4 py-2.5 text-xs">{a.entityType}{a.entityId ? ` #${a.entityId}` : ''}</td>
                  <td className="px-4 py-2.5 text-xs">{a.storeId ?? '—'}</td>
                  <td className="px-4 py-2.5 font-mono text-xs text-muted">{a.ipAddress || '—'}</td>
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

