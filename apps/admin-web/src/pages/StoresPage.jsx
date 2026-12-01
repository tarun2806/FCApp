import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet } from '../lib/roles.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';

const EMPTY = { code: '', name: '', addressLine: '', area: '', city: 'Bengaluru', state: 'Karnataka', pincode: '', latitude: '', longitude: '', deliveryRadiusKm: '5', phone: '', email: '' };

export default function StoresPage() {
  const { user, stores } = useAuth();
  const { toast, error: toastError } = useToast();
  const canManage = isAllOutlet(user?.roles || []);
  const [list, setList] = useState(null);
  const [err, setErr] = useState(null);
  const [creating, setCreating] = useState(false);
  const [form, setForm] = useState(EMPTY);
  const [busy, setBusy] = useState(false);

  const reload = () => api('/admin/stores').then(setList).catch((e) => setErr(e.message));
  useEffect(() => { reload(); }, []);

  async function create(e) {
    e.preventDefault();
    setBusy(true);
    try {
      const body = {
        ...form,
        deliveryRadiusKm: Number(form.deliveryRadiusKm),
        latitude: form.latitude === '' ? null : Number(form.latitude),
        longitude: form.longitude === '' ? null : Number(form.longitude),
        pincode: form.pincode || null,
        phone: form.phone || null,
        email: form.email || null,
        addressLine: form.addressLine || null,
        area: form.area || null,
      };
      await api('/admin/stores', { method: 'POST', body });
      toast('Outlet created');
      setCreating(false);
      setForm(EMPTY);
      reload();
    } catch (e2) { toastError(e2.message); } finally { setBusy(false); }
  }

  return (
    <div>
      <PageHeader
        title="Outlets"
        subtitle={`${list ? list.length : '…'} outlet${list?.length === 1 ? '' : 's'}`}
        actions={canManage && <button className="btn-primary" onClick={() => setCreating(true)}>New outlet</button>}
      />
      {err ? <ErrorState message={err} onRetry={reload} /> : !list ? <Skeleton className="h-64" /> : list.length === 0 ? (
        <EmptyState title="No outlets" hint="Create your first outlet to start selling." />
      ) : (
        <Card className="overflow-x-auto">
          <table className="w-full min-w-[640px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Code</th>
                <th className="px-4 py-2.5 font-medium">Name</th>
                <th className="px-4 py-2.5 font-medium">Area</th>
                <th className="px-4 py-2.5 font-medium">Pincode</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5 font-medium">Accepting orders</th>
              </tr>
            </thead>
            <tbody>
              {list.map((s) => (
                <tr key={s.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5 font-mono text-xs">{s.code}</td>
                  <td className="px-4 py-2.5">
                    <Link to={`/stores/${s.id}`} className="font-medium text-brand hover:underline">{s.name}</Link>
                  </td>
                  <td className="px-4 py-2.5 text-ink-soft">{[s.area, s.city].filter(Boolean).join(', ')}</td>
                  <td className="px-4 py-2.5 font-tabular">{s.pincode || '—'}</td>
                  <td className="px-4 py-2.5"><Badge tone={statusTone(s.status)}>{s.status}</Badge></td>
                  <td className="px-4 py-2.5">{s.acceptsOrders ? <Badge tone="green">Yes</Badge> : <Badge tone="amber">No</Badge>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}

      <Modal open={creating} onClose={() => setCreating(false)} title="New outlet" wide>
        <form onSubmit={create} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="Code"><input required className={inputCls()} value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value.toUpperCase() })} placeholder="HSR" /></Field>
          <Field label="Name"><input required className={inputCls()} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></Field>
          <Field label="Address line" className="col-span-full"><input className={inputCls()} value={form.addressLine} onChange={(e) => setForm({ ...form, addressLine: e.target.value })} /></Field>
          <Field label="Area"><input className={inputCls()} value={form.area} onChange={(e) => setForm({ ...form, area: e.target.value })} /></Field>
          <Field label="City"><input required className={inputCls()} value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} /></Field>
          <Field label="State"><input className={inputCls()} value={form.state} onChange={(e) => setForm({ ...form, state: e.target.value })} /></Field>
          <Field label="Pincode"><input className={inputCls()} value={form.pincode} onChange={(e) => setForm({ ...form, pincode: e.target.value })} /></Field>
          <Field label="Latitude"><input type="number" step="any" className={inputCls()} value={form.latitude} onChange={(e) => setForm({ ...form, latitude: e.target.value })} /></Field>
          <Field label="Longitude"><input type="number" step="any" className={inputCls()} value={form.longitude} onChange={(e) => setForm({ ...form, longitude: e.target.value })} /></Field>
          <Field label="Delivery radius (km)"><input type="number" step="0.5" min="1" max="25" required className={inputCls()} value={form.deliveryRadiusKm} onChange={(e) => setForm({ ...form, deliveryRadiusKm: e.target.value })} /></Field>
          <Field label="Phone"><input className={inputCls()} value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} /></Field>
          <Field label="Email"><input type="email" className={inputCls()} value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></Field>
          <div className="col-span-full flex justify-end gap-2 pt-2">
            <button type="button" className="btn-secondary" onClick={() => setCreating(false)}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={busy}>{busy ? 'Creating…' : 'Create outlet'}</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
