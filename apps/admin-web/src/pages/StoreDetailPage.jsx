import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { isAllOutlet } from '../lib/roles.js';
import { useToast } from '../lib/toast.jsx';
import { Badge, Card, EmptyState, ErrorState, Field, inputCls, Modal, PageHeader, Skeleton, statusTone } from '../components/ui.jsx';
import ServiceAreasPanel from '../components/ServiceAreasPanel.jsx';
import OutletLocationPicker from '../components/OutletLocationPicker.jsx';

const DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];

export default function StoreDetailPage() {
  const { id } = useParams();
  const storeId = Number(id);
  const { user, stores, refreshStores } = useAuth();
  const { toast, error: toastError } = useToast();
  const canManage = isAllOutlet(user?.roles || []) || (user?.roles || []).includes('OUTLET_MANAGER');

  const [store, setStore] = useState(null);
  const [hours, setHours] = useState(null);
  const [settings, setSettings] = useState(null);
  const [err, setErr] = useState(null);
  const [tab, setTab] = useState('profile');
  const [busy, setBusy] = useState(false);
  const [form, setForm] = useState(null);
  const [offlineModal, setOfflineModal] = useState(false);
  const [offlineForm, setOfflineForm] = useState({ reason: '', reopenAt: '' });
  const [history, setHistory] = useState(null);
  const [locPicker, setLocPicker] = useState(false);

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
      api(`/admin/stores/${storeId}/status-history`).then(setHistory).catch(() => setHistory([]));
      setForm({
        code: s.code, name: s.name,
        addressLine: [s.addressLine1, s.addressLine2].filter(Boolean).join(', ') || '',
        area: s.area || '', city: s.city || '', state: s.state || '', pincode: s.pincode || '',
        phone: s.phone || '', email: s.email || '',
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
      refreshStores();
      reload();
    } catch (e2) { toastError(e2.message); } finally { setBusy(false); }
  }

  async function setStatus(patch) {
    try {
      await api(`/admin/stores/${storeId}/status`, { method: 'PUT', body: patch });
      toast('Status updated');
      setOfflineModal(false);
      refreshStores();
      reload();
    } catch (e) { toastError(e.message); }
  }

  const goOffline = () => setStatus({
    acceptingOrders: false,
    offlineReason: offlineForm.reason || null,
    expectedReopenAt: offlineForm.reopenAt ? new Date(offlineForm.reopenAt).toISOString() : null,
  });
  const goOnline = () => setStatus({ acceptingOrders: true });

  async function confirmLocation(lat, lng) {
    await api(`/admin/stores/${storeId}/location`, {
      method: 'PUT',
      body: { latitude: lat, longitude: lng },
    });
    toast('Location confirmed');
    refreshStores(); // outlet list feeds Delivery Areas — drop stale coords/flags
    reload();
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
            <Badge tone={store.operatingStatus === 'ONLINE' ? 'green' : 'gray'}>
              {store.operatingStatus || (store.acceptsOrders ? 'ONLINE' : 'OFFLINE')}
            </Badge>
          </div>
        )}
      />

      {/* Operating status */}
      <Card className="mb-4 max-w-2xl p-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-sm font-semibold">Operating status</h2>
            <p className="mt-0.5 text-xs text-muted">
              {store.status !== 'ACTIVE'
                ? `Lifecycle is ${store.status} — this outlet cannot accept orders until it is ACTIVE.`
                : store.acceptsOrders
                  ? 'Online — customers can place orders for delivery here.'
                  : 'Offline — customers cannot place new orders through this outlet.'}
            </p>
            {store.offlineReason && !store.acceptsOrders && (
              <p className="mt-1 text-xs text-ink-soft">Reason: {store.offlineReason}</p>
            )}
            {store.expectedReopenAt && !store.acceptsOrders && (
              <p className="mt-0.5 text-xs text-ink-soft">
                Expected back: {new Date(store.expectedReopenAt).toLocaleString('en-IN')}
              </p>
            )}
            {store.operatingChangedAt && (
              <p className="mt-0.5 text-xs text-muted">
                Last changed {new Date(store.operatingChangedAt).toLocaleString('en-IN')}
                {store.operatingChangedBy ? ` by user #${store.operatingChangedBy}` : ''}
              </p>
            )}
          </div>
          {canManage && store.status === 'ACTIVE' && (
            store.acceptsOrders ? (
              <button className="btn-secondary" onClick={() => { setOfflineForm({ reason: '', reopenAt: '' }); setOfflineModal(true); }}>
                Switch offline
              </button>
            ) : (
              <button className="btn-primary" onClick={goOnline}>
                Switch online
              </button>
            )
          )}
          {canManage && store.status !== 'ACTIVE' && (
            <Badge tone="gray">Not eligible — lifecycle {store.status}</Badge>
          )}
        </div>

        {/* Lifecycle control stays separate from the online/offline switch */}
        {canManage && (
          <div className="mt-4 border-t border-line pt-3">
            <p className="mb-2 text-xs font-medium text-ink-soft">Lifecycle status</p>
            <div className="flex flex-wrap gap-2">
              {['ACTIVE', 'PAUSED', 'INACTIVE', 'CLOSED'].map((st) => (
                <button key={st}
                  className={store.status === st ? 'btn-primary !px-3 !py-1.5 text-xs' : 'btn-secondary !px-3 !py-1.5 text-xs'}
                  disabled={store.status === st}
                  onClick={() => setStatus({ status: st })}>
                  {st}
                </button>
              ))}
            </div>
            <p className="mt-2 text-xs text-muted">PAUSED/CLOSED/INACTIVE outlets cannot accept orders regardless of the online switch.</p>
          </div>
        )}
      </Card>

      {/* Offline confirmation */}
      <Modal open={offlineModal} onClose={() => setOfflineModal(false)} title={`Switch ${name} offline`}>
        <div className="flex flex-col gap-3">
          <p className="text-sm text-ink-soft">
            Customers will <strong>not</strong> be able to place new orders through this outlet.
            Existing orders continue normally. Browsing and order history stay available.
          </p>
          <Field label="Reason (optional)" hint="Shown to customers as 'store offline' context.">
            <input className={inputCls()} value={offlineForm.reason}
              onChange={(e) => setOfflineForm({ ...offlineForm, reason: e.target.value })}
              placeholder="e.g. Renovation, stocktake, staff shortage" />
          </Field>
          <Field label="Expected reopening (optional)">
            <input type="datetime-local" className={inputCls()} value={offlineForm.reopenAt}
              onChange={(e) => setOfflineForm({ ...offlineForm, reopenAt: e.target.value })} />
          </Field>
          <div className="flex justify-end gap-2 pt-1">
            <button className="btn-secondary" onClick={() => setOfflineModal(false)}>Cancel</button>
            <button className="btn-primary" onClick={goOffline}>Confirm offline</button>
          </div>
        </div>
      </Modal>

      {/* Status history */}
      {history && history.length > 0 && (
        <Card className="mb-4 max-w-2xl p-5">
          <h2 className="mb-3 text-sm font-semibold">Status history</h2>
          <ul className="flex flex-col gap-1.5">
            {history.map((h, i) => (
              <li key={i} className="flex items-baseline justify-between gap-3 text-xs">
                <span className="text-ink-soft">
                  {h.action?.replace(/_/g, ' ')}
                  {h.details ? ` — ${h.details}` : ''}
                </span>
                <span className="shrink-0 text-muted">
                  {h.at ? new Date(h.at).toLocaleString('en-IN') : ''}
                  {h.actorId ? ` · user #${h.actorId}` : ''}
                </span>
              </li>
            ))}
          </ul>
        </Card>
      )}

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
            <div className="col-span-full rounded-md border border-line p-3">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <p className="text-sm font-medium">Physical location</p>
                  <p className="mt-0.5 text-xs text-muted">
                    {store.latitude == null || store.longitude == null
                      ? 'No coordinates set.'
                      : <>Coordinates: <span className="font-mono">{Number(store.latitude).toFixed(6)}, {Number(store.longitude).toFixed(6)}</span></>}
                  </p>
                  <p className="mt-1">
                    {store.locationConfirmed ? (
                      <Badge tone="green">Confirmed{store.locationConfirmedAt ? ` ${new Date(store.locationConfirmedAt).toLocaleDateString('en-IN')}` : ''}</Badge>
                    ) : store.latitude != null ? (
                      <Badge tone="amber">Provisional — confirm on the map</Badge>
                    ) : (
                      <Badge tone="gray">Not set</Badge>
                    )}
                  </p>
                </div>
                {canManage && (
                  <button type="button" className="btn-secondary" onClick={() => setLocPicker(true)}>
                    {store.locationConfirmed ? 'Reposition location' : 'Set store location'}
                  </button>
                )}
              </div>
              <p className="mt-2 text-xs text-muted">
                Only a manually confirmed location is used for distance and delivery coverage. Profile edits never move it.
              </p>
            </div>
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

      <OutletLocationPicker
        open={locPicker}
        onClose={() => setLocPicker(false)}
        onConfirm={confirmLocation}
        initial={store?.latitude != null && store?.longitude != null
          ? { latitude: store.latitude, longitude: store.longitude }
          : null}
      />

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
