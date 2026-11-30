import { useCallback, useEffect, useState } from 'react';

import { api } from '../lib/api.js';
import { useToast } from '../lib/toast.jsx';
import { Badge, Card, ConfirmButton, EmptyState, ErrorState, Field, inputCls, Modal, Select, Skeleton } from './ui.jsx';

const EMPTY = { name: '', pincode: '', latitude: '', longitude: '', radiusKm: '', active: true };

function toForm(a) {
  return {
    name: a.name || '', pincode: a.pincode || '',
    latitude: a.latitude ?? '', longitude: a.longitude ?? '',
    radiusKm: a.radiusKm ?? '', active: a.active,
  };
}

function validate(form) {
  const hasPin = !!form.pincode.trim();
  const hasLat = form.latitude !== '' && form.latitude != null;
  const hasLng = form.longitude !== '' && form.longitude != null;
  if (hasPin && !/^\d{6}$/.test(form.pincode.trim())) return 'Pincode must be a 6-digit PIN code';
  if (hasLat !== hasLng) return 'Latitude and longitude must be provided together';
  if (!hasPin && !hasLat) return 'Enter a pincode or a latitude+longitude pair';
  return null;
}

export default function ServiceAreasPanel({ storeId, canManage }) {
  const { toast, error: toastError } = useToast();
  const [list, setList] = useState(null);
  const [err, setErr] = useState(null);
  const [q, setQ] = useState('');
  const [activeFilter, setActiveFilter] = useState('');
  const [editing, setEditing] = useState(null); // null | 'new' | area object
  const [form, setForm] = useState(EMPTY);
  const [formError, setFormError] = useState(null);
  const [busy, setBusy] = useState(false);

  const reload = useCallback(() => {
    setErr(null);
    api(`/admin/stores/${storeId}/service-areas`, {
      params: { q: q || undefined, active: activeFilter === '' ? undefined : activeFilter === 'true' },
    }).then(setList).catch((e) => setErr(e.message));
  }, [storeId, q, activeFilter]);

  useEffect(() => { reload(); }, [reload]);

  function openNew() { setForm(EMPTY); setFormError(null); setEditing('new'); }
  function openEdit(a) { setForm(toForm(a)); setFormError(null); setEditing(a); }

  async function save(e) {
    e.preventDefault();
    const problem = validate(form);
    if (problem) { setFormError(problem); return; }
    setBusy(true); setFormError(null);
    const body = {
      name: form.name || null,
      pincode: form.pincode.trim() || null,
      latitude: form.latitude === '' ? null : Number(form.latitude),
      longitude: form.longitude === '' ? null : Number(form.longitude),
      radiusKm: form.radiusKm === '' ? null : Number(form.radiusKm),
      active: !!form.active,
    };
    try {
      if (editing === 'new') {
        await api(`/admin/stores/${storeId}/service-areas`, { method: 'POST', body });
        toast('Service area added');
      } else {
        await api(`/admin/stores/${storeId}/service-areas/${editing.id}`, { method: 'PUT', body });
        toast('Service area updated');
      }
      setEditing(null);
      reload();
    } catch (e2) {
      setFormError(e2.message);
    } finally { setBusy(false); }
  }

  async function toggleActive(a) {
    try {
      await api(`/admin/stores/${storeId}/service-areas/${a.id}/status`, {
        method: 'PUT', body: { active: !a.active },
      });
      toast(a.active ? 'Service area deactivated' : 'Service area activated');
      reload();
    } catch (e) { toastError(e.message); }
  }

  async function remove(a) {
    try {
      await api(`/admin/stores/${storeId}/service-areas/${a.id}`, { method: 'DELETE' });
      toast('Service area removed');
      reload();
    } catch (e) { toastError(e.message); }
  }

  return (
    <Card className="max-w-4xl">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line px-4 py-3">
        <div>
          <p className="text-sm font-medium">Service areas</p>
          <p className="text-xs text-muted">Pincodes and zones this outlet delivers to. Used by customer pincode discovery.</p>
        </div>
        {canManage && <button className="btn-primary" onClick={openNew}>Add service area</button>}
      </div>

      <div className="flex flex-wrap items-center gap-2 border-b border-line px-4 py-2">
        <input className={inputCls('!w-full sm:!w-56')} placeholder="Search by name…" value={q}
          onChange={(e) => setQ(e.target.value)} />
        <Select value={activeFilter} onChange={(e) => setActiveFilter(e.target.value)} className="!w-auto">
          <option value="">All statuses</option>
          <option value="true">Active</option>
          <option value="false">Inactive</option>
        </Select>
      </div>

      {err ? <div className="p-4"><ErrorState message={err} onRetry={reload} /></div>
        : !list ? <div className="p-4"><Skeleton className="h-40" /></div>
        : list.length === 0 ? (
          <div className="p-4">
            <EmptyState title="No service areas"
              hint="Add the pincodes or zones this outlet serves so customers can find it by address." />
          </div>
        ) : (
          <div className="overflow-x-auto">
          <table className="w-full min-w-[640px] text-sm">
            <thead>
              <tr className="border-b border-line bg-neutral-soft/50 text-left text-xs text-muted">
                <th className="px-4 py-2.5 font-medium">Name</th>
                <th className="px-4 py-2.5 font-medium">Pincode</th>
                <th className="px-4 py-2.5 font-medium">Coordinates</th>
                <th className="px-4 py-2.5 font-medium">Radius (km)</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                {canManage && <th className="px-4 py-2.5 font-medium text-right">Actions</th>}
              </tr>
            </thead>
            <tbody>
              {list.map((a) => (
                <tr key={a.id} className="border-b border-line last:border-0 hover:bg-neutral-soft/40">
                  <td className="px-4 py-2.5 font-medium">{a.name || '—'}</td>
                  <td className="px-4 py-2.5 font-tabular">{a.pincode || '—'}</td>
                  <td className="px-4 py-2.5 font-tabular text-xs text-ink-soft">
                    {a.latitude != null && a.longitude != null ? `${a.latitude}, ${a.longitude}` : '—'}
                  </td>
                  <td className="px-4 py-2.5 font-tabular">{a.radiusKm ?? '—'}</td>
                  <td className="px-4 py-2.5"><Badge tone={a.active ? 'green' : 'gray'}>{a.active ? 'Active' : 'Inactive'}</Badge></td>
                  {canManage && (
                    <td className="px-4 py-2.5">
                      <div className="flex justify-end gap-2">
                        <button className="btn-secondary !px-2 !py-1 text-xs" onClick={() => openEdit(a)}>Edit</button>
                        <button className="btn-secondary !px-2 !py-1 text-xs" onClick={() => toggleActive(a)}>
                          {a.active ? 'Deactivate' : 'Activate'}
                        </button>
                        <ConfirmButton label="Delete" confirmLabel="Confirm delete?" onConfirm={() => remove(a)} />
                      </div>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
          </div>
        )}

      <Modal open={editing !== null} onClose={() => setEditing(null)}
        title={editing === 'new' ? 'Add service area' : 'Edit service area'} wide>
        <form onSubmit={save} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Field label="Name" className="col-span-full">
            <input className={inputCls()} value={form.name} placeholder="e.g. HSR Layout"
              onChange={(e) => setForm({ ...form, name: e.target.value })} />
          </Field>
          <Field label="Pincode" hint="6-digit PIN code">
            <input className={inputCls()} inputMode="numeric" maxLength={6} value={form.pincode}
              onChange={(e) => setForm({ ...form, pincode: e.target.value.replace(/\D/g, '') })} />
          </Field>
          <Field label="Radius (km)" hint="Optional fallback delivery radius">
            <input type="number" step="0.5" min="0" className={inputCls()} value={form.radiusKm}
              onChange={(e) => setForm({ ...form, radiusKm: e.target.value })} />
          </Field>
          <Field label="Latitude">
            <input type="number" step="any" className={inputCls()} value={form.latitude}
              onChange={(e) => setForm({ ...form, latitude: e.target.value })} />
          </Field>
          <Field label="Longitude">
            <input type="number" step="any" className={inputCls()} value={form.longitude}
              onChange={(e) => setForm({ ...form, longitude: e.target.value })} />
          </Field>
          <label className="col-span-full flex items-center gap-2 text-sm">
            <input type="checkbox" checked={!!form.active}
              onChange={(e) => setForm({ ...form, active: e.target.checked })} />
            Active (included in customer discovery)
          </label>
          {formError && <p className="col-span-full text-sm text-danger">{formError}</p>}
          <div className="col-span-full flex justify-end gap-2 pt-2">
            <button type="button" className="btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
            <button type="submit" className="btn-primary" disabled={busy}>
              {busy ? 'Saving…' : editing === 'new' ? 'Add area' : 'Save changes'}
            </button>
          </div>
        </form>
      </Modal>
    </Card>
  );
}
