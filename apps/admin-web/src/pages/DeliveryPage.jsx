import { useCallback, useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { Badge, Card, EmptyState, ErrorState, PageHeader, Skeleton, statusTone, inputCls } from '../components/ui.jsx';
import { isAllOutlet } from '../lib/auth.jsx';

export default function DeliveryPage() {
  const { user } = useAuth();
  const { toast, error: toastError } = useToast();
  const [rows, setRows] = useState(null);
  const [err, setErr] = useState(null);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState({});
  const [busy, setBusy] = useState(false);
  const canManage = isAllOutlet(user?.roles || []);

  const load = useCallback(() => {
    setErr(null);
    api('/admin/delivery-providers').then(setRows).catch((e) => setErr(e.message));
  }, []);
  useEffect(load, [load]);

  const save = async (p) => {
    setBusy(true);
    try {
      await api(`/admin/delivery-providers/${p.code}`, {
        method: 'PUT',
        body: { enabled: form.enabled ?? p.active, priority: form.priority ?? p.priority, config: form.config ?? p.config },
      });
      toast('Provider updated'); setEditing(null); load();
    } catch (e) { toastError(e.message); }
    finally { setBusy(false); }
  };

  return (
    <div>
      <PageHeader title="Delivery providers" subtitle="Booking partners available for order dispatch" />
      {err ? <ErrorState message={err} onRetry={load} /> : !rows ? <Skeleton className="h-64" /> : rows.length === 0 ? (
        <EmptyState title="No delivery providers" hint="Providers are configured on the backend." />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[640px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Provider</th>
                <th className="px-4 py-2.5 font-medium">Code</th>
                <th className="px-4 py-2.5 font-medium">Priority</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                {canManage && <th className="px-4 py-2.5 font-medium text-right">Actions</th>}
              </tr>
            </thead>
            <tbody>
              {rows.map((p) => (
                <tr key={p.code} className="border-b border-line last:border-0">
                  <td className="px-4 py-2.5 font-medium">{p.name}</td>
                  <td className="px-4 py-2.5 font-mono text-xs">{p.code}</td>
                  <td className="px-4 py-2.5 font-tabular">{p.priority}</td>
                  <td className="px-4 py-2.5"><Badge tone={p.active ? 'green' : 'gray'}>{p.active ? 'Enabled' : 'Disabled'}</Badge></td>
                  {canManage && (
                    <td className="px-4 py-2.5 text-right">
                      <button className="btn-secondary !px-2 !py-1 text-xs" onClick={() => { setEditing(p); setForm({ enabled: p.active, priority: p.priority }); }}>Edit</button>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}

      {editing && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-ink/40 p-4" onClick={() => setEditing(null)}>
          <div className="w-full max-w-sm rounded-md bg-white p-5 shadow-pop" onClick={(e) => e.stopPropagation()}>
            <h2 className="mb-3 text-base font-semibold">{editing.name}</h2>
            <label className="mb-3 flex items-center gap-2 text-sm">
              <input type="checkbox" checked={!!form.enabled} onChange={(e) => setForm({ ...form, enabled: e.target.checked })} />
              Enabled
            </label>
            <label className="mb-4 block text-xs font-medium text-ink-soft">
              Priority
              <input type="number" className={`${inputCls()} mt-1`} value={form.priority ?? ''} onChange={(e) => setForm({ ...form, priority: Number(e.target.value) })} />
            </label>
            <div className="flex justify-end gap-2">
              <button className="btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
              <button className="btn-primary" disabled={busy} onClick={() => save(editing)}>{busy ? 'Saving…' : 'Save'}</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
