import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { Badge, Card, ConfirmButton, EmptyState, ErrorState, Field, inputCls, PageHeader } from '../components/ui.jsx';
import DeliveryZoneMap from '../components/DeliveryZoneMap.jsx';
import OutletPicker from '../components/OutletPicker.jsx';
import { isAllOutlet } from '../lib/roles.js';

/** Admin "Delivery Areas / Service Zones": per-outlet polygon boundaries drawn
 *  on a map. Zones-win coverage is enforced server-side in store discovery. */
export default function DeliveryAreasPage() {
  const { user, storeId, stores, setStoreId } = useAuth();
  const { toast, error: toastError } = useToast();
  const canManage = isAllOutlet(user?.roles || []);

  const [zones, setZones] = useState(null);
  const [err, setErr] = useState(null);
  const [drawing, setDrawing] = useState(false);
  const [draft, setDraft] = useState([]);
  const [editing, setEditing] = useState(null); // zone being edited
  const [zoneName, setZoneName] = useState('');
  const [zonePriority, setZonePriority] = useState(0);
  const [busy, setBusy] = useState(false);
  const [testing, setTesting] = useState(false);
  const [testPoint, setTestPoint] = useState(null);
  const [preview, setPreview] = useState(null);

  const store = useMemo(() => stores.find((s) => s.id === storeId) || null, [stores, storeId]);
  // The map centers on the outlet marker ONLY when the physical location was
  // manually confirmed — provisional/geocoded coords never position it, and
  // there is no city-center fallback for the outlet itself.
  const confirmedCenter = useMemo(() => {
    if (store?.locationConfirmed && store?.latitude != null && store?.longitude != null) {
      return [Number(store.latitude), Number(store.longitude)];
    }
    return null;
  }, [store]);

  // Bounding-box overlap between ACTIVE zones of this outlet — a cheap
  // warning that two zones may compete for the same points (priority then
  // decides which is credited). Not a precise polygon intersection test.
  const overlappingPairs = useMemo(() => {
    const bbox = (z) => {
      try {
        const ring = JSON.parse(z.boundary)?.coordinates?.[0] || [];
        if (ring.length < 3) return null;
        const lngs = ring.map((c) => c[0]), lats = ring.map((c) => c[1]);
        return [Math.min(...lngs), Math.min(...lats), Math.max(...lngs), Math.max(...lats)];
      } catch { return null; }
    };
    const active = (zones || []).filter((z) => z.active).map((z) => ({ z, b: bbox(z) })).filter((x) => x.b);
    const pairs = [];
    for (let i = 0; i < active.length; i++) {
      for (let j = i + 1; j < active.length; j++) {
        const [a, b] = [active[i].b, active[j].b];
        if (a[0] <= b[2] && b[0] <= a[2] && a[1] <= b[3] && b[1] <= a[3]) {
          pairs.push([active[i].z.name, active[j].z.name]);
        }
      }
    }
    return pairs;
  }, [zones]);

  const load = useCallback(() => {
    if (!storeId) { setZones([]); return; }
    setErr(null);
    api(`/admin/stores/${storeId}/delivery-zones`)
      .then(setZones)
      .catch((e) => setErr(e.message));
  }, [storeId]);
  useEffect(load, [load]);

  // New zones default to the next available priority (one above the current
  // maximum). Existing zones keep their priority unless the admin edits it.
  const nextPriority = useCallback(() => {
    const max = (zones || []).reduce((m, z) => Math.max(m, Number(z.priority) || 0), 0);
    return max + 1;
  }, [zones]);

  const resetDraw = () => { setDrawing(false); setDraft([]); setEditing(null); setZoneName(''); setZonePriority(nextPriority()); };

  const toggleTest = () => {
    setTesting((v) => !v);
    setPreview(null);
    if (drawing) resetDraw();
  };

  const onTestPoint = async ({ lat, lng }) => {
    setTestPoint({ lat, lng });
    setPreview(null);
    try {
      // Cross-outlet preview — same service logic as customer discovery.
      const res = await api('/admin/delivery-zones/preview', {
        method: 'POST', body: { latitude: lat, longitude: lng },
      });
      setPreview(res);
    } catch (e) {
      toastError(e.message || 'Could not check this point.');
    }
  };

  const onVertex = useCallback(({ lat, lng }) => {
    setDraft((d) => {
      const next = [...d, { lat, lng }];
      // clicking the first vertex again closes the ring visually
      if (d.length >= 3) {
        const first = d[0];
        const dx = (lat - first.lat) * 111000, dy = (lng - first.lng) * 111000 * Math.cos((lat * Math.PI) / 180);
        if (Math.hypot(dx, dy) < 25) return d; // ignore near-duplicate of first point
      }
      return next;
    });
  }, []);

  const finishDraw = () => {
    if (draft.length < 3) {
      toastError('Draw at least 3 corners, then finish.');
      return;
    }
    setDrawing(false);
  };

  const geoJsonFromDraft = () => {
    const ring = [...draft.map((p) => [p.lng, p.lat]), [draft[0].lng, draft[0].lat]];
    return JSON.stringify({ type: 'Polygon', coordinates: [ring] });
  };

  const startEdit = (z) => {
    try {
      const geo = JSON.parse(z.boundary);
      const ring = geo?.coordinates?.[0] || [];
      // drop closing vertex for editing
      const pts = ring.slice(0, -1).map(([lng, lat]) => ({ lat, lng }));
      setEditing(z);
      setZoneName(z.name);
      setZonePriority(z.priority || 0);
      setDraft(pts);
      setDrawing(true);
    } catch {
      toastError('Could not read this zone boundary.');
    }
  };

  const saveZone = async () => {
    if (!zoneName.trim()) { toastError('Give the zone a name.'); return; }
    if (!Number.isInteger(zonePriority) || zonePriority < 1) {
      toastError('Priority must be a whole number of at least 1.');
      return;
    }
    setBusy(true);
    try {
      const body = { name: zoneName.trim(), boundary: geoJsonFromDraft(), priority: zonePriority };
      if (editing) {
        await api(`/admin/stores/${storeId}/delivery-zones/${editing.id}`, { method: 'PUT', body });
        toast('Delivery zone updated');
      } else {
        await api(`/admin/stores/${storeId}/delivery-zones`, { method: 'POST', body: { ...body, active: true } });
        toast('Delivery zone created');
      }
      resetDraw();
      load();
    } catch (e) {
      toastError(e.message || 'Could not save the zone.');
    } finally {
      setBusy(false);
    }
  };

  const toggleZone = async (z) => {
    try {
      await api(`/admin/stores/${storeId}/delivery-zones/${z.id}/status`, {
        method: 'PUT', body: { active: !z.active },
      });
      load();
    } catch (e) { toastError(e.message); }
  };

  if (!storeId) {
    return (
      <div>
        <PageHeader title="Delivery areas" subtitle="Polygon delivery boundaries per outlet" />
        <Card>
          <OutletPicker stores={stores} onPick={setStoreId}
            hint="Delivery zones are configured per outlet on a map. Pick an outlet to draw its service boundary." />
        </Card>
      </div>
    );
  }

  return (
    <div>
      <PageHeader
        title="Delivery areas"
        subtitle={`${store?.name || 'Outlet'} — draw the exact areas this outlet delivers to. Active zones replace the radius/pincode fallback for this outlet.`}
        actions={(
          <div className="flex gap-2">
            <button onClick={toggleTest}
              className={`h-10 rounded-md px-4 text-sm font-semibold ${testing ? 'bg-accent text-white' : 'border border-line bg-white text-ink'}`}>
              {testing ? 'Stop testing' : 'Test a point'}
            </button>
            {canManage && !drawing && !testing && (
              <button onClick={() => { resetDraw(); setZonePriority(nextPriority()); setDrawing(true); }}
                className="h-10 rounded-md bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-dark">
                + Draw new zone
              </button>
            )}
          </div>
        )}
      />

      {store && (store.latitude == null || store.longitude == null || !store.locationConfirmed) && (
        <p className="mb-3 rounded-md bg-warning-soft px-3 py-2 text-sm text-warning">
          {store.latitude == null || store.longitude == null
            ? 'This outlet has no physical location set — distance and delivery-fee estimates are unavailable.'
            : 'This outlet’s location is provisional — confirm the exact shop position so distance and delivery coverage use it.'}
          {' '}<Link to={`/stores/${store.id}`} className="font-medium underline">Set outlet location</Link>
        </p>
      )}

      <div className="grid gap-4 lg:grid-cols-[1fr_320px]">
        <div>
          <DeliveryZoneMap
            center={confirmedCenter}
            zoom={confirmedCenter ? 16 : 5}
            storeMarker={confirmedCenter}
            zones={zones || []}
            draft={draft}
            drawing={drawing && !testing}
            onVertex={onVertex}
            onFinishDraw={finishDraw}
            testMode={testing}
            onTestPoint={onTestPoint}
            testPoint={testPoint}
          />
          {testing && (
            <p className="mt-2 rounded-md bg-info-soft px-3 py-2 text-sm text-ink">
              Click the map to see which outlet would serve that point — the same check customers get.
            </p>
          )}
          {preview && (
            <div className="mt-2 rounded-md border border-line bg-white p-3 text-sm">
              <p className="font-semibold">
                {preview.selectedStoreId != null
                  ? `Would be served by “${preview.outlets.find((o) => o.storeId === preview.selectedStoreId)?.storeName || ''}”`
                  : 'No outlet would serve this point'}
              </p>
              <p className="mt-0.5 text-ink-soft">{preview.message}</p>
              <p className="mt-0.5 text-xs text-muted">
                Point: {Number(preview.latitude).toFixed(5)}, {Number(preview.longitude).toFixed(5)}
              </p>
              <ul className="mt-2 flex flex-col gap-1.5">
                {preview.outlets.filter((o) => o.covered).map((o) => (
                  <li key={o.storeId} className={`rounded border p-2 ${o.selected ? 'border-success/50 bg-success-soft' : 'border-line'}`}>
                    <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5">
                      <span className="font-medium">{o.storeName}</span>
                      {o.selected && <Badge tone="green">Selected</Badge>}
                      <span className="text-xs text-muted">
                        {o.storeStatus.toLowerCase()} · {o.acceptsOrders ? 'accepting orders' : 'not accepting orders'}
                        {o.openNow === false ? ' · closed now' : ''}
                        {o.distanceKm != null ? ` · ${Number(o.distanceKm).toFixed(1)} km away` : ''}
                      </span>
                    </div>
                    {o.unavailableReason && <p className="mt-0.5 text-xs text-warning">{o.unavailableReason}</p>}
                    {o.matchingZones.length > 0 && (
                      <p className="mt-0.5 text-xs text-muted">
                        {o.matchingZones.length > 1 && `${o.matchingZones.length} overlapping zones — `}
                        {o.matchingZones.map((z) => (
                          <span key={z.zoneId} className={z.credited ? 'font-medium text-ink' : ''}>
                            “{z.name}” (priority {z.priority}){z.credited ? ' ✓' : ''}
                          </span>
                        ))}
                        {o.matchingZones.length > 1 && ' — lower priority number wins within this outlet'}
                      </p>
                    )}
                  </li>
                ))}
                {preview.outlets.filter((o) => !o.covered).length > 0 && (
                  <li className="text-xs text-muted">
                    Not covering: {preview.outlets.filter((o) => !o.covered).map((o) => o.storeName).join(', ')}
                  </li>
                )}
              </ul>
            </div>
          )}
          {(drawing || draft.length > 0) && (
            <div className="mt-2 flex flex-wrap items-center gap-2 rounded-md border border-line bg-white p-3">
              <Field label="Zone name"><input className={inputCls()} value={zoneName} onChange={(e) => setZoneName(e.target.value)} placeholder="e.g. HSR Layout core" /></Field>
              <Field label="Zone priority (within this outlet)"
                hint="Lower numbers mean higher priority. Priority only resolves overlapping zones within this outlet; it does not determine which outlet serves a customer.">
                <input className={inputCls()} type="number" min="1" step="1" value={zonePriority}
                  onChange={(e) => setZonePriority(Number(e.target.value))} />
              </Field>
              <div className="flex gap-2 self-end">
                <button onClick={saveZone} disabled={busy || draft.length < 3}
                  className="h-10 rounded-md bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
                  {busy ? 'Saving…' : editing ? 'Save changes' : 'Create zone'}
                </button>
                <button onClick={resetDraw} className="h-10 rounded-md border border-line px-4 text-sm font-medium">Cancel</button>
              </div>
              <p className="w-full text-xs text-muted">Click the map to add corners ({draft.length} placed). Press “Finish zone” inside the map, then name and save.</p>
            </div>
          )}
        </div>

        <Card>
          <h2 className="text-sm font-semibold">Zones ({zones?.length ?? '…'})</h2>
          <p className="mt-0.5 text-xs text-muted">Outlet: {store?.name || '—'}</p>
          {overlappingPairs.length > 0 && (
            <p className="mt-1 rounded-md bg-warning-soft px-2 py-1 text-xs text-warning">
              Possible overlap: {overlappingPairs.map(([a, b]) => `“${a}” & “${b}”`).join(', ')} — when both cover a point, the lower priority number is credited.
            </p>
          )}
          {err && <div className="mt-2"><ErrorState message={err} /></div>}
          {!err && zones && zones.length === 0 && (
            <div className="mt-3"><EmptyState title="No zones yet" hint="Draw a polygon to define where this outlet delivers. Until a zone is active, radius/pincode rules apply." /></div>
          )}
          <ul className="mt-3 flex flex-col gap-2">
            {(zones || []).map((z) => (
              <li key={z.id} className="rounded-md border border-line p-3">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold">{z.name}</p>
                    <p className="text-xs text-muted">
                      priority {z.priority} (lower = higher) · outlet {store?.name || '—'} · updated {z.updatedAt ? new Date(z.updatedAt).toLocaleDateString() : '—'}
                    </p>
                  </div>
                  <Badge tone={z.active ? 'green' : 'gray'}>{z.active ? 'Active' : 'Disabled'}</Badge>
                </div>
                {canManage && (
                  <div className="mt-2 flex gap-2">
                    <button onClick={() => startEdit(z)} disabled={drawing}
                      className="text-xs font-medium text-brand hover:underline disabled:opacity-40">Edit</button>
                    <button onClick={() => toggleZone(z)} disabled={drawing}
                      className="text-xs font-medium text-ink-soft hover:underline disabled:opacity-40">
                      {z.active ? 'Disable' : 'Enable'}
                    </button>
                    <ConfirmButton label="Delete" confirmLabel="Delete zone?" disabled={drawing}
                      onConfirm={() => api(`/admin/stores/${storeId}/delivery-zones/${z.id}`, { method: 'DELETE' })
                        .then(() => { toast('Zone deleted'); load(); })
                        .catch((e) => toastError(e.message))}
                      className="text-xs font-medium text-danger hover:underline" />
                  </div>
                )}
              </li>
            ))}
          </ul>
        </Card>
      </div>
    </div>
  );
}
