import { useCallback, useEffect, useMemo, useState } from 'react';
import { RefreshCw } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { formatDateTime } from '../lib/format.js';
import { Badge, Card, EmptyState, ErrorState, Field, PageHeader, Pagination, Select, Skeleton } from '../components/ui.jsx';

const ENTITY_TYPES = [
  ['', 'All entity types'],
  ['store', 'Outlet'],
  ['store_settings', 'Outlet settings'],
  ['delivery_zone', 'Delivery zone'],
  ['order', 'Order'],
  ['product', 'Product'],
  ['user', 'Staff / User'],
  ['coupon', 'Coupon'],
  ['payment', 'Payment'],
  ['refund', 'Refund'],
  ['support_ticket', 'Support ticket'],
];

const ENTITY_LABEL = Object.fromEntries(ENTITY_TYPES.filter(([k]) => k));

function humanize(code) {
  if (!code) return '—';
  const s = String(code).replace(/_/g, ' ').toLowerCase();
  return s.charAt(0).toUpperCase() + s.slice(1);
}

function actionTone(action) {
  const a = String(action || '').toUpperCase();
  if (a.includes('DELETE') || a.includes('REVOKE') || a.includes('DISABLE') || a.includes('FAIL')) return 'red';
  if (a.includes('CREATE') || a.includes('CONFIRM') || a.includes('ENABLE') || a.includes('APPROVE')) return 'green';
  if (a.includes('STATUS') || a.includes('UPDATE') || a.includes('CHANGE')) return 'amber';
  return 'brand';
}

export default function AuditPage() {
  const { storeId, stores, setStoreId } = useAuth();
  const [filters, setFilters] = useState({ entityType: '', actorId: '' });
  const [staff, setStaff] = useState([]);
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [rows, setRows] = useState(null);
  const [err, setErr] = useState(null);

  useEffect(() => {
    api('/admin/staff', { params: { size: 100 } })
      .then((res) => setStaff(Array.isArray(res) ? res : res?.content || []))
      .catch(() => {});
  }, []);

  const storeMap = useMemo(() => {
    const m = new Map();
    for (const s of stores || []) m.set(Number(s.id), s.name);
    return m;
  }, [stores]);

  const staffMap = useMemo(() => {
    const m = new Map();
    for (const u of staff) m.set(Number(u.id), u);
    return m;
  }, [staff]);

  const load = useCallback((p = 0, f = filters) => {
    setErr(null);
    api('/admin/audit-logs', {
      params: {
        entityType: f.entityType || undefined,
        storeId: storeId || undefined,
        actorId: f.actorId || undefined,
        page: p,
        size: 25,
      },
    }).then((res) => {
      setRows(res.content || []);
      setPage({ number: res.number ?? res.page?.number ?? p, totalPages: res.totalPages ?? res.page?.totalPages ?? 1 });
    }).catch((e) => setErr(e.message));
  }, [filters, storeId]);

  useEffect(() => { load(0); }, [load]);

  const resetFilters = () => {
    const empty = { entityType: '', actorId: '' };
    setFilters(empty);
    setStoreId(null);
  };

  const renderActor = (a) => {
    if (a.actorId == null) return <span className="text-muted">{humanize(a.actorType)}</span>;
    const u = staffMap.get(Number(a.actorId));
    if (u) {
      return (
        <div>
          <p className="font-medium text-ink">{u.fullName || u.email}</p>
          {u.email && u.fullName && <p className="text-[11px] text-muted">{u.email}</p>}
        </div>
      );
    }
    return <span className="text-ink-soft">{humanize(a.actorType)} #{a.actorId}</span>;
  };

  const renderEntity = (a) => {
    const typeLabel = ENTITY_LABEL[a.entityType] || humanize(a.entityType);
    if ((a.entityType === 'store' || a.entityType === 'store_settings') && a.entityId != null) {
      const name = storeMap.get(Number(a.entityId));
      if (name) {
        return (
          <div>
            <p className="font-medium text-ink">{typeLabel}</p>
            <p className="text-[11px] text-muted">{name}</p>
          </div>
        );
      }
    }
    return (
      <span className="text-ink-soft">
        {typeLabel}{a.entityId != null ? ` #${a.entityId}` : ''}
      </span>
    );
  };

  const renderStore = (a) => {
    if (a.storeId == null) return <span className="text-muted">Global</span>;
    return storeMap.get(Number(a.storeId)) || `Outlet #${a.storeId}`;
  };

  const hasFilters = Boolean(filters.entityType || filters.actorId || storeId);

  return (
    <div>
      <PageHeader
        title="Audit logs"
        subtitle="Administrative and sensitive-action trail"
        actions={(
          <button
            type="button"
            onClick={() => load(page.number)}
            className="btn-secondary inline-flex items-center gap-1.5"
          >
            <RefreshCw size={14} /> Refresh
          </button>
        )}
      />

      <Card className="mb-4 flex flex-wrap items-end gap-3 p-4">
        <Field label="Action target" className="w-48">
          <Select value={filters.entityType} onChange={(e) => setFilters({ ...filters, entityType: e.target.value })}>
            {ENTITY_TYPES.map(([val, lbl]) => <option key={val || 'all'} value={val}>{lbl}</option>)}
          </Select>
        </Field>
        <Field label="Outlet" className="w-48">
          <Select value={storeId ?? ''} onChange={(e) => setStoreId(e.target.value ? Number(e.target.value) : null)}>
            <option value="">All outlets</option>
            {stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </Select>
        </Field>
        <Field label="Performed by" className="w-56">
          <Select value={filters.actorId} onChange={(e) => setFilters({ ...filters, actorId: e.target.value })}>
            <option value="">All staff members</option>
            {staff.map((u) => (
              <option key={u.id} value={u.id}>
                {u.fullName ? `${u.fullName} (${u.email})` : u.email}
              </option>
            ))}
          </Select>
        </Field>
        {hasFilters && (
          <button type="button" className="btn-secondary" onClick={resetFilters}>
            Clear filters
          </button>
        )}
      </Card>

      {err ? <ErrorState message={err} onRetry={() => load(page.number)} /> : !rows ? <Skeleton className="h-96" /> : rows.length === 0 ? (
        <EmptyState title="No audit entries" body="No administrative actions match the selected filters." />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[720px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">When</th>
                <th className="px-4 py-2.5 font-medium">Action</th>
                <th className="px-4 py-2.5 font-medium">Performed by</th>
                <th className="px-4 py-2.5 font-medium">Target</th>
                <th className="px-4 py-2.5 font-medium">Outlet</th>
                <th className="px-4 py-2.5 font-medium">IP address</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((a, i) => (
                <tr key={a.id ?? i} className="border-b border-line last:border-0 hover:bg-canvas/60">
                  <td className="whitespace-nowrap px-4 py-3 text-xs text-muted">{formatDateTime(a.createdAt)}</td>
                  <td className="px-4 py-3"><Badge tone={actionTone(a.action)}>{humanize(a.action)}</Badge></td>
                  <td className="px-4 py-3 text-xs">{renderActor(a)}</td>
                  <td className="px-4 py-3 text-xs">{renderEntity(a)}</td>
                  <td className="px-4 py-3 text-xs font-medium text-ink">{renderStore(a)}</td>
                  <td className="px-4 py-3 font-mono text-xs text-muted">{a.ipAddress || '—'}</td>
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
