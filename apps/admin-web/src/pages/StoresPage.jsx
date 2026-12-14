import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet } from '../lib/roles.js';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';
import OutletLocationPicker from '../components/OutletLocationPicker.jsx';

const EMPTY = { code: '', name: '', addressLine: '', area: '', city: 'Bengaluru', state: 'Karnataka', pincode: '', latitude: '', longitude: '', deliveryRadiusKm: '5', phone: '', email: '' };

export default function StoresPage() {
  const { user, stores, refreshStores } = useAuth();
  const { toast, error: toastError } = useToast();
  const canManage = isAllOutlet(user?.roles || []) || (user?.roles || []).includes('OUTLET_MANAGER');
  const [list, setList] = useState(null);
  const [err, setErr] = useState(null);
  const [creating, setCreating] = useState(false);
  const [form, setForm] = useState(EMPTY);
  const [busy, setBusy] = useState(false);
  const [opTarget, setOpTarget] = useState(null); // store being switched online/offline
  const [opMode, setOpMode] = useState('OFFLINE');
  const [opForm, setOpForm] = useState({ reason: '', reopenAt: '' });
  const [opBusy, setOpBusy] = useState(false);
  const [locPicker, setLocPicker] = useState(false);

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
      refreshStores();
      setCreating(false);
      setForm(EMPTY);
      reload();
    } catch (e2) { toastError(e2.message); } finally { setBusy(false); }
  }

  function openOperating(s) {
    const online = (s.operatingStatus || (s.acceptsOrders ? 'ONLINE' : 'OFFLINE')) === 'ONLINE';
    setOpTarget(s);
    setOpMode(online ? 'OFFLINE' : 'ONLINE');
    setOpForm({ reason: '', reopenAt: '' });
  }

  async function saveOperating(e) {
    e.preventDefault();
    setOpBusy(true);
    try {
      const body = { acceptingOrders: opMode === 'ONLINE' };
      if (opMode === 'OFFLINE') {
        body.offlineReason = opForm.reason || null;
        body.expectedReopenAt = opForm.reopenAt ? new Date(opForm.reopenAt).toISOString() : null;
      }
      await api(`/admin/stores/${opTarget.id}/status`, { method: 'PUT', body });
      toast(opMode === 'ONLINE' ? `${opTarget.name} is now ONLINE` : `${opTarget.name} is now OFFLINE`);
      setOpTarget(null);
      refreshStores();
      reload();
    } catch (e2) { toastError(e2.message); } finally { setOpBusy(false); }
  }

  return (
    <div>
      <PageHeader
        title="Outlets"
        subtitle={list ? `${list.length} outlet${list.length === 1 ? '' : 's'}` : '…'}
        actions={canManage && <button className="btn-primary" onClick={() => setCreating(true)}>New outlet</button>}
      />
      {list && list.length > 0 && (
        <div className="mb-4 flex flex-wrap gap-2 text-xs">
          <Badge tone="green">{list.filter((s) => s.operatingStatus === 'ONLINE').length} online</Badge>
          <Badge tone="amber">{list.filter((s) => s.operatingStatus === 'OFFLINE').length} offline</Badge>
          <Badge tone="gray">{list.filter((s) => ['DRAFT', 'PAUSED', 'INACTIVE', 'CLOSED'].includes(s.status)).length} not operating</Badge>
        </div>
      )}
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
                <th className="px-4 py-2.5 font-medium">Operating</th>
                {canManage && <th className="px-4 py-2.5 font-medium text-right">Switch</th>}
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
                  <td className="px-4 py-2.5">
                    <Badge tone={s.operatingStatus === 'ONLINE' ? 'green' : s.operatingStatus === 'OFFLINE' ? 'amber' : 'gray'}>
                      {s.operatingStatus || (s.acceptsOrders ? 'ONLINE' : 'OFFLINE')}
                    </Badge>
                  </td>
                  {canManage && (
                    <td className="px-4 py-2.5 text-right">
                      {s.status === 'ACTIVE' ? (
                        <button type="button"
                          className={(s.operatingStatus || (s.acceptsOrders ? 'ONLINE' : 'OFFLINE')) === 'ONLINE' ? 'btn-secondary !px-3 !py-1 text-xs' : 'btn-primary !px-3 !py-1 text-xs'}
                          onClick={() => openOperating(s)}>
                          {(s.operatingStatus || (s.acceptsOrders ? 'ONLINE' : 'OFFLINE')) === 'ONLINE' ? 'Switch offline' : 'Switch online'}
                        </button>
                      ) : (
                        <span className="text-xs text-muted">Not eligible</span>
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}

      {/* Operating status switch */}
      <Modal open={!!opTarget} onClose={() => setOpTarget(null)}
        title={opTarget ? `${opMode === 'ONLINE' ? 'Switch online' : 'Switch offline'} — ${opTarget.name}` : ''}>
        <form onSubmit={saveOperating} className="flex flex-col gap-3">
          {opMode === 'OFFLINE' ? (
            <>
              <p className="text-sm text-ink-soft">
                Customers will <strong>not</strong> be able to place new orders through this outlet.
                Existing orders, products, stock and delivery zones are unaffected.
              </p>
              <Field label="Reason (optional)">
                <input className={inputCls()} value={opForm.reason}
                  onChange={(e) => setOpForm({ ...opForm, reason: e.target.value })}
                  placeholder="e.g. Renovation, stocktake" />
              </Field>
              <Field label="Expected reopening (optional)">
                <input type="datetime-local" className={inputCls()} value={opForm.reopenAt}
                  onChange={(e) => setOpForm({ ...opForm, reopenAt: e.target.value })} />
              </Field>
            </>
          ) : (
            <p className="text-sm text-ink-soft">
              {opTarget?.status === 'ACTIVE'
                ? 'This outlet will start accepting new customer orders immediately.'
                : `Lifecycle status is ${opTarget?.status} — it must be ACTIVE before it can go online.`}
            </p>
          )}
          <div className="flex justify-end gap-2 pt-1">
            <button type="button" className="btn-secondary" onClick={() => setOpTarget(null)}>Cancel</button>
            <button type="submit" className={opMode === 'ONLINE' ? 'btn-primary' : 'btn-secondary'} disabled={opBusy || (opMode === 'ONLINE' && opTarget?.status !== 'ACTIVE')}>
              {opBusy ? 'Saving…' : opMode === 'ONLINE' ? 'Confirm online' : 'Confirm offline'}
            </button>
          </div>
        </form>
      </Modal>

      <Modal open={creating} onClose={() => setCreating(false)} title="New outlet" wide>
        <form onSubmit={create} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="Code"><input required className={inputCls()} value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value.toUpperCase() })} placeholder="HSR" /></Field>
          <Field label="Name"><input required className={inputCls()} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></Field>
          <Field label="Address line" className="col-span-full"><input className={inputCls()} value={form.addressLine} onChange={(e) => setForm({ ...form, addressLine: e.target.value })} /></Field>
          <Field label="Area"><input className={inputCls()} value={form.area} onChange={(e) => setForm({ ...form, area: e.target.value })} /></Field>
          <Field label="City"><input required className={inputCls()} value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} /></Field>
          <Field label="State"><input className={inputCls()} value={form.state} onChange={(e) => setForm({ ...form, state: e.target.value })} /></Field>
          <Field label="Pincode"><input className={inputCls()} value={form.pincode} onChange={(e) => setForm({ ...form, pincode: e.target.value })} /></Field>
          <div className="col-span-full rounded-md border border-line p-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <p className="text-sm font-medium">Physical location</p>
                <p className="mt-0.5 text-xs text-muted">
                  {form.latitude !== '' && form.longitude !== ''
                    ? <>Picked: <span className="font-mono">{Number(form.latitude).toFixed(6)}, {Number(form.longitude).toFixed(6)}</span> — provisional until confirmed</>
                    : 'Optional — you can also set it after creating the outlet.'}
                </p>
              </div>
              <button type="button" className="btn-secondary" onClick={() => setLocPicker(true)}>
                {form.latitude !== '' ? 'Adjust on map' : 'Pick on map'}
              </button>
            </div>
          </div>
          <Field label="Delivery radius (km)"><input type="number" step="0.5" min="1" max="25" required className={inputCls()} value={form.deliveryRadiusKm} onChange={(e) => setForm({ ...form, deliveryRadiusKm: e.target.value })} /></Field>
          <Field label="Phone"><input className={inputCls()} value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} /></Field>
          <Field label="Email"><input type="email" className={inputCls()} value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></Field>
          <div className="col-span-full flex justify-end gap-2 pt-2">
            <button type="button" className="btn-secondary" onClick={() => setCreating(false)}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={busy}>{busy ? 'Creating…' : 'Create outlet'}</button>
          </div>
        </form>
      </Modal>

      <OutletLocationPicker
        open={locPicker}
        onClose={() => setLocPicker(false)}
        onConfirm={(lat, lng) => setForm({ ...form, latitude: lat, longitude: lng })}
        initial={form.latitude !== '' ? { latitude: form.latitude, longitude: form.longitude } : null}
      />
    </div>
  );
}
