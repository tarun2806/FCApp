import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet } from '../lib/roles.js';
import { useToast } from '../lib/toast.jsx';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';
import ServiceAreasPanel from '../components/ServiceAreasPanel.jsx';

const DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];

export default function StoreDetailPage() {
  const { id } = useParams();
  const storeId = Number(id);
  const { user, stores } = useAuth();
  const { toast, error: toastError } = useToast();
  const canManage = isAllOutlet(user?.roles || []) || (user?.roles || []).includes('OUTLET_MANAGER');

  const [store, setStore] = useState(null);
  const [hours, setHours] = useState(null);
  const [settings, setSettings] = useState(null);
  const [err, setErr] = useState(null);
  const [tab, setTab] = useState('profile');
  const [busy, setBusy] = useState(false);
  const [form, setForm] = useState(null);

  function reload() {
    setErr(null);
    Promise.all([
      api(`/admin/stores/${storeId}`),
      api(`/admin/stores/${storeId}/hours`).catch(() => null),
      api(`/admin/settings`, { params: { storeId } }).catch(() => ({})),
    ]).then(([s, h, set]) => {
      setStore(s);
      setHours(h);
      setSettings(set || {});
      setForm({
        code: s.code, name: s.name,
        addressLine: [s.addressLine1, s.addressLine2].filter(Boolean).join(', ') || '',
        area: s.area || '', city: s.city || '', state: s.state || '', pincode: s.pincode || '',
        latitude: s.latitude ?? '', longitude: s.longitude ?? '',
        phone: s.phone || '', email: '',
        deliveryRadiusKm: set?.delivery_radius_km || '5',
      });
    }).catch((e) => setErr(e.message));
  }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(reload, [storeId]);

  async function saveProfile(e) {
    e.preventDefault();
    setBusy(true);
    try {
      await api(`/admin/stores/${storeId}`, {
        method: 'PUT',
        body: {
          code: form.code, name: form.name, addressLine: form.addressLine || null,
          area: form.area || null, city: form.city, state: form.state || null,
          pincode: form.pincode || null,
          latitude: form.latitude === '' ? null : Number(form.latitude),
          longitude: form.longitude === '' ? null : Number(form.longitude),
          deliveryRadiusKm: Number(form.deliveryRadiusKm) || 5,
          phone: form.phone || null, email: form.email || null,
        },
      });
      await api('/admin/settings', {
        method: 'PUT',
        params: { storeId },
        body: { delivery_radius_km: String(form.deliveryRadiusKm) },
      }).catch(() => {});
      toast('Outlet updated');
      reload();
    } catch (e2) { toastError(e2.message); } finally { setBusy(false); }
  }

  async function setStatus(patch) {
    try {
      await api(`/admin/stores/${storeId}/status`, { method: 'PUT', body: patch });
      toast('Status updated');
      reload();
    } catch (e) { toastError(e.message); }
  }

  async function saveHours() {
    if (!hours) return;
    setBusy(true);
    try {
      await api(`/admin/stores/${storeId}/hours`, {
        method: 'PUT',
        body: {
          hours: (hours.hours || []).map((h) => ({ ...h, closed: !!h.closed })),
          holidays: hours.holidays || [],
          slots: (hours.slots || []).map((s) => ({ ...s, active: s.active !== false })),
        },
      });
      toast('Hours saved');
    } catch (e) { toastError(e.message); } finally { setBusy(false); }
  }

  if (err) return <ErrorState message={err} />;
  if (!store || !form) return <Skeleton className="h-96" />;

  const name = stores.find((s) => s.id === storeId)?.name || store.name;

  return (
    <div>
      <PageHeader
        title={name}
        subtitle={`Outlet ${store.code} · ${[store.area, store.city].filter(Boolean).join(', ')}`}
        actions={(
          <div className="flex items-center gap-2">
            <Badge tone={statusTone(store.status)}>{store.status}</Badge>
            {canManage && (
              <>
                <button className="btn-secondary" onClick={() => setStatus({ status: store.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE' })}>
                  {store.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                </button>
                <button className={store.acceptsOrders ? 'btn-secondary' : 'btn-primary'}
                  onClick={() => setStatus({ acceptingOrders: !store.acceptsOrders })}>
                  {store.acceptsOrders ? 'Stop accepting orders' : 'Accept orders'}
                </button>
              </>
            )}
          </div>
        )}
      />

      <div className="mb-4 flex gap-1 border-b border-line">
        {['profile', 'areas', 'hours', 'settings'].map((t) => (
          <button key={t} onClick={() => setTab(t)}
            className={`px-3 py-2 text-sm capitalize ${tab === t ? 'border-b-2 border-brand font-medium text-brand' : 'text-muted hover:text-ink'}`}>
            {t}
          </button>
        ))}
      </div>

      {tab === 'profile' && (
        <Card className="max-w-2xl p-5">
          <form onSubmit={saveProfile} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Field label="Code"><input required className={inputCls()} value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value.toUpperCase() })} /></Field>
            <Field label="Name"><input required className={inputCls()} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></Field>
            <Field label="Address" className="col-span-full"><input className={inputCls()} value={form.addressLine} onChange={(e) => setForm({ ...form, addressLine: e.target.value })} /></Field>
            <Field label="Area"><input className={inputCls()} value={form.area} onChange={(e) => setForm({ ...form, area: e.target.value })} /></Field>
            <Field label="City"><input required className={inputCls()} value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} /></Field>
            <Field label="State"><input className={inputCls()} value={form.state} onChange={(e) => setForm({ ...form, state: e.target.value })} /></Field>
            <Field label="Pincode"><input className={inputCls()} value={form.pincode} onChange={(e) => setForm({ ...form, pincode: e.target.value })} /></Field>
            <Field label="Latitude"><input type="number" step="any" className={inputCls()} value={form.latitude} onChange={(e) => setForm({ ...form, latitude: e.target.value })} /></Field>
            <Field label="Longitude"><input type="number" step="any" className={inputCls()} value={form.longitude} onChange={(e) => setForm({ ...form, longitude: e.target.value })} /></Field>
            <Field label="Delivery radius (km)"><input type="number" step="0.5" min="1" className={inputCls()} value={form.deliveryRadiusKm} onChange={(e) => setForm({ ...form, deliveryRadiusKm: e.target.value })} /></Field>
            <Field label="Phone"><input className={inputCls()} value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} /></Field>
            <Field label="Contact email"><input type="email" className={inputCls()} value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} placeholder="ops@…" /></Field>
            <div className="col-span-full">
              <button type="submit" className="btn-primary" disabled={busy || !canManage}>{busy ? 'Saving…' : 'Save profile'}</button>
            </div>
          </form>
        </Card>
      )}

      {tab === 'areas' && <ServiceAreasPanel storeId={storeId} canManage={canManage} />}

      {tab === 'hours' && (
        <Card className="max-w-2xl p-5">
          {!hours ? <Skeleton className="h-40" /> : (
            <>
              <div className="mb-3 flex items-center justify-between">
                <p className="text-xs text-muted">Times are outlet-local (Asia/Kolkata).</p>
                {canManage && <button className="btn-primary" disabled={busy} onClick={saveHours}>{busy ? 'Saving…' : 'Save hours'}</button>}
              </div>
              <div className="space-y-2">
                {(hours.hours || []).map((h, i) => (
                  <div key={i} className="flex items-center gap-3 text-sm">
                    <span className="w-24 font-medium">{DAYS[h.dayOfWeek - 1] || `Day ${h.dayOfWeek}`}</span>
                    <label className="flex items-center gap-1 text-xs text-muted">
                      <input type="checkbox" checked={!!h.closed}
                        onChange={(e) => setHours({ ...hours, hours: hours.hours.map((x, j) => j === i ? { ...x, closed: e.target.checked } : x) })} />
                      Closed
                    </label>
                    {!h.closed && (
                      <>
                        <input type="time" className={inputCls('!w-auto')} value={h.openTime || ''}
                          onChange={(e) => setHours({ ...hours, hours: hours.hours.map((x, j) => j === i ? { ...x, openTime: e.target.value } : x) })} />
                        <span className="text-muted">to</span>
                        <input type="time" className={inputCls('!w-auto')} value={h.closeTime || ''}
                          onChange={(e) => setHours({ ...hours, hours: hours.hours.map((x, j) => j === i ? { ...x, closeTime: e.target.value } : x) })} />
                      </>
                    )}
                  </div>
                ))}
                {(!hours.hours || hours.hours.length === 0) && <EmptyState title="No hours configured" hint="Set weekly hours to make this outlet discoverable." />}
              </div>
            </>
          )}
        </Card>
      )}

      {tab === 'settings' && (
        <Card className="max-w-2xl p-5">
          <p className="mb-3 text-xs text-muted">Outlet-level overrides of global business settings.</p>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            {Object.entries(settings || {}).map(([k, v]) => (
              <Field key={k} label={k.replace(/_/g, ' ')}>
                <input className={inputCls()} defaultValue={v}
                  onBlur={async (e) => {
                    if (e.target.value === v) return;
                    try {
                      await api('/admin/settings', { method: 'PUT', params: { storeId }, body: { [k]: e.target.value } });
                      toast('Setting saved');
                    } catch (err) { toastError(err.message); }
                  }} />
              </Field>
            ))}
            {Object.keys(settings || {}).length === 0 && <p className="col-span-full text-sm text-muted">No outlet settings yet.</p>}
          </div>
        </Card>
      )}
    </div>
  );
}
