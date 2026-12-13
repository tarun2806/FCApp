import { useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { ASSIGNABLE_ROLES, isAllOutlet, roleLabel } from '../lib/roles.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Pagination, Skeleton, statusTone } from '../components/ui.jsx';

const EMPTY = { fullName: '', email: '', password: '', roles: [], storeIds: [], status: 'ACTIVE' };

export default function StaffPage() {
  const { stores } = useAuth();
  const { toast, error: toastError } = useToast();
  const [data, setData] = useState(null);
  const [err, setErr] = useState(null);
  const [page, setPage] = useState({ number: 0, totalPages: 0 });
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY);
  const [busy, setBusy] = useState(false);

  function load(p = page.number) {
    setErr(null);
    api('/admin/staff', { params: { page: p, size: 20 } })
      .then((res) => {
        setData(res.content || []);
        setPage({ number: res.page?.number ?? p, totalPages: res.page?.totalPages ?? 1 });
      })
      .catch((e) => { setErr(e.message); toastError(e.message); });
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => load(0), []);

  function openNew() { setEditing('new'); setForm(EMPTY); }
  function openEdit(s) {
    setEditing(s);
    setForm({
      fullName: s.fullName, email: s.email, password: '',
      roles: [...(s.roles || [])], storeIds: [...(s.storeIds || [])], status: s.status,
    });
  }

  function toggle(arr, val, key) {
    const cur = form[key];
    setForm({ ...form, [key]: cur.includes(val) ? cur.filter((x) => x !== val) : [...cur, val] });
  }

  async function save(e) {
    e.preventDefault();
    setBusy(true);
    const body = {
      fullName: form.fullName.trim(), email: form.email.trim(),
      roles: form.roles, storeIds: form.storeIds.map(Number), status: form.status,
      ...(form.password ? { password: form.password } : {}),
    };
    try {
      if (editing === 'new') {
        await api('/admin/staff', { method: 'POST', body: { ...body, password: form.password } });
        toast('Staff account created');
      } else {
        await api(`/admin/staff/${editing.id}`, { method: 'PUT', body });
        toast('Staff updated');
      }
      setEditing(null);
      load();
    } catch (err) { toastError(err.message); } finally { setBusy(false); }
  }

  return (
    <div>
      <PageHeader title="Staff & permissions" subtitle="Accounts and outlet assignments" actions={<button className="btn-primary" onClick={openNew}>New staff</button>} />
      {err ? <ErrorState message={err} onRetry={() => load(0)} /> : !data ? <Skeleton className="h-96" /> : data.length === 0 ? (
        <EmptyState title="No staff" hint="Add staff accounts and assign outlet permissions." action={<button className="btn-primary" onClick={openNew}>New staff</button>} />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[720px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Name</th>
                <th className="px-4 py-2.5 font-medium">Email</th>
                <th className="px-4 py-2.5 font-medium">Roles</th>
                <th className="px-4 py-2.5 font-medium">Outlets</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5" />
              </tr>
            </thead>
            <tbody>
              {data.map((s) => (
                <tr key={s.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5 font-medium">{s.fullName}</td>
                  <td className="px-4 py-2.5 text-ink-soft">{s.email}</td>
                  <td className="px-4 py-2.5">
                    <div className="flex flex-wrap gap-1">
                      {(s.roles || []).map((r) => <Badge key={r} tone="brand">{roleLabel(r)}</Badge>)}
                    </div>
                  </td>
                  <td className="px-4 py-2.5 text-xs text-ink-soft">
                    {isAllOutlet(s.roles) ? 'All outlets' : (s.storeIds || []).map((sid) => stores.find((x) => x.id === sid)?.name || `#${sid}`).join(', ') || '—'}
                  </td>
                  <td className="px-4 py-2.5"><Badge tone={statusTone(s.status)}>{s.status}</Badge></td>
                  <td className="px-4 py-2.5 text-right"><button className="btn-ghost !px-2 !py-1 text-xs" onClick={() => openEdit(s)}>Edit</button></td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination page={page.number} totalPages={page.totalPages} onPage={load} />
        </Card>
      )}

      <Modal open={!!editing} onClose={() => setEditing(null)} title={editing === 'new' ? 'New staff account' : `Edit ${editing?.fullName || ''}`} wide>
        <form onSubmit={save} className="space-y-3">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Field label="Full name"><input required className={inputCls()} value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} /></Field>
            <Field label="Email"><input required type="email" className={inputCls()} value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></Field>
          </div>
          <Field label={editing === 'new' ? 'Password (share securely — shown to admin only)' : 'New password (leave blank to keep)'}>
            <input type="password" required={editing === 'new'} minLength={8} className={inputCls()} value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
          </Field>
          <Field label="Roles">
            <div className="flex flex-wrap gap-1.5">
              {ASSIGNABLE_ROLES.map((r) => (
                <button type="button" key={r} onClick={() => toggle(null, r, 'roles')}
                  className={`rounded-full px-2.5 py-1 text-xs font-medium ${form.roles.includes(r) ? 'bg-brand text-white' : 'bg-neutral-soft text-ink-soft'}`}>
                  {roleLabel(r)}
                </button>
              ))}
            </div>
          </Field>
          <Field label="Outlet assignments">
            <div className="flex flex-wrap gap-1.5">
              {isAllOutlet(form.roles) ? (
                <span className="text-xs text-muted">Admin roles have access to all outlets.</span>
              ) : stores.length === 0 ? (
                <span className="text-xs text-muted">No outlets available.</span>
              ) : stores.map((s) => (
                <button type="button" key={s.id} onClick={() => toggle(null, s.id, 'storeIds')}
                  className={`rounded-full px-2.5 py-1 text-xs font-medium ${form.storeIds.includes(s.id) ? 'bg-brand text-white' : 'bg-neutral-soft text-ink-soft'}`}>
                  {s.name}
                </button>
              ))}
            </div>
          </Field>
          <Field label="Status">
            <select className={inputCls()} value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
              <option value="ACTIVE">Active</option>
              <option value="INACTIVE">Inactive</option>
            </select>
          </Field>
          <div className="flex justify-end gap-2 pt-1">
            <button type="button" className="btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
