import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, ErrorCard, Field, inputCls, Skeleton } from '../components/ui.jsx';
import { geocodeAddress } from '../lib/geocode.js';
import { FadeIn, Stagger, StaggerItem } from '../components/animate.jsx';

const EMPTY = { label: 'Home', contactName: '', contactPhone: '', line1: '', line2: '', landmark: '', area: '', city: 'Bengaluru', state: 'Karnataka', pincode: '' };
const LABELS = ['Home', 'Work', 'Other'];

function addrText(a) {
  return [a.line1, a.line2, a.landmark, a.area, a.city, a.state, a.pincode].filter(Boolean).join(', ');
}

export default function AddressesPage() {
  const { isAuthed, ready, user, setAddressId } = useAuth();
  const toast = useToast();
  const [list, setList] = useState(null);
  const [error, setError] = useState(null);
  const [editing, setEditing] = useState(null); // null | 'new' | address
  const [form, setForm] = useState(EMPTY);
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    setError(null);
    api('/addresses')
      .then((r) => setList(r?.content || r || []))
      .catch((e) => setError(e));
  }, []);

  useEffect(() => { if (ready && isAuthed) load(); }, [ready, isAuthed, load]);

  if (!isAuthed) {
    return <EmptyState title="Sign in to manage addresses" action={<Link to="/login?next=/account/addresses" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Sign in</Link>} />;
  }

  const openNew = () => { setForm({ ...EMPTY, contactName: user?.fullName || '', contactPhone: user?.phone || '' }); setEditing('new'); };
  const openEdit = (a) => setEditing(a) || setForm({
    label: LABELS.includes(a.label) ? a.label : 'Other', contactName: a.contactName || '', contactPhone: a.contactPhone || '',
    line1: a.line1 || '', line2: a.line2 || '', landmark: a.landmark || '', area: a.area || '', city: a.city || '', state: a.state || '', pincode: a.pincode || '',
  });

  const save = async (e) => {
    e.preventDefault(); setBusy(true);
    try {
      // Best-effort geocode so polygon delivery zones can be evaluated for
      // this address later; null coords simply fall back to pincode matching.
      const geo = await geocodeAddress(form);
      // Preserve existing coordinates on edit when re-geocoding fails —
      // the API overwrites lat/lng unconditionally.
      const keep = editing !== 'new' ? editing : null;
      const body = { ...form, contactPhone: form.contactPhone.replace(/\D/g, ''), pincode: form.pincode.replace(/\D/g, ''),
        latitude: geo?.latitude ?? keep?.latitude ?? null,
        longitude: geo?.longitude ?? keep?.longitude ?? null };
      if (editing === 'new') {
        const a = await api('/addresses', { method: 'POST', body });
        toast.toast(a.matchedExisting ? 'This address is already saved' : 'Address saved');
      } else {
        await api(`/addresses/${editing.id}`, { method: 'PUT', body });
        toast.toast('Address updated');
      }
      setEditing(null); load();
    } catch (err) { toast.error(err.message); }
    finally { setBusy(false); }
  };

  const makeDefault = async (a) => {
    try {
      await api(`/addresses/${a.id}/default`, { method: 'POST', body: {} });
      setAddressId(a.id);
      toast.toast('Default address updated');
      load();
    } catch (e) { toast.error(e.message); }
  };

  const remove = async (a) => {
    try {
      await api(`/addresses/${a.id}`, { method: 'DELETE' });
      toast.toast('Address removed');
      load();
    } catch (e) { toast.error(e.message); }
  };

  return (
    <div className="mx-auto max-w-3xl">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold">Saved addresses</h1>
        <button onClick={openNew} className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">+ Add address</button>
      </div>

      {error && <div className="mt-4"><ErrorCard error={error} onRetry={load} /></div>}
      {!list && !error && <div className="mt-4 space-y-3">{[0, 1].map((i) => <Skeleton key={i} className="h-20" />)}</div>}
      {list?.length === 0 && (
        <EmptyState title="No saved addresses" body="Add a delivery address to check out faster."
          action={<button onClick={openNew} className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Add address</button>} />
      )}

      <Stagger className="mt-4 space-y-3">
        {(list || []).map((a) => (
          <StaggerItem key={a.id}>
          <div className="rounded-xl border border-black/[0.06] bg-white p-4 shadow-xs">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <p className="font-semibold">{a.label || 'Address'}{a.isDefault && <span className="ml-2 rounded-full bg-brand-soft px-2 py-0.5 text-[10px] font-semibold text-brand">Default</span>}</p>
                <p className="mt-0.5 text-sm text-ink-soft">{a.contactName} · {a.contactPhone}</p>
                <p className="mt-0.5 text-sm">{addrText(a)}</p>
              </div>
              <div className="flex shrink-0 flex-col gap-1 text-right text-xs">
                {!a.isDefault && <button onClick={() => makeDefault(a)} className="font-medium text-brand hover:underline">Set default</button>}
                <button onClick={() => openEdit(a)} className="font-medium text-brand hover:underline">Edit</button>
                <button onClick={() => remove(a)} className="font-medium text-danger hover:underline">Delete</button>
              </div>
            </div>
          </div>
          </StaggerItem>
        ))}
      </Stagger>

      {editing && (
        <FadeIn className="mt-5">
        <form onSubmit={save} className="grid grid-cols-1 gap-4 rounded-xl border border-black/[0.06] bg-white p-5 shadow-xs sm:grid-cols-2">
          <h2 className="font-semibold sm:col-span-2">{editing === 'new' ? 'New address' : 'Edit address'}</h2>
          <Field label="Label">
        <select className={inputCls} value={form.label} onChange={(e) => setForm({ ...form, label: e.target.value })}>
          {LABELS.map((l) => <option key={l} value={l}>{l}</option>)}
        </select>
      </Field>
          <Field label="Contact name" required><input required className={inputCls} value={form.contactName} onChange={(e) => setForm({ ...form, contactName: e.target.value })} /></Field>
          <Field label="Contact phone" required hint="10-digit Indian mobile"><input required className={inputCls} inputMode="tel" maxLength={10} value={form.contactPhone} onChange={(e) => setForm({ ...form, contactPhone: e.target.value.replace(/\D/g, '').slice(0, 10) })} /></Field>
          <Field label="Pincode" required><input required className={inputCls} inputMode="numeric" maxLength={6} value={form.pincode} onChange={(e) => setForm({ ...form, pincode: e.target.value.replace(/\D/g, '') })} /></Field>
          <div className="sm:col-span-2"><Field label="Address line" required><input required className={inputCls} value={form.line1} onChange={(e) => setForm({ ...form, line1: e.target.value })} placeholder="House no, street" /></Field></div>
          <Field label="Address line 2"><input className={inputCls} value={form.line2} onChange={(e) => setForm({ ...form, line2: e.target.value })} placeholder="Apartment, floor, block" /></Field>
          <Field label="Landmark / delivery instructions"><input className={inputCls} value={form.landmark} onChange={(e) => setForm({ ...form, landmark: e.target.value })} placeholder="Near the blue gate, ring bell twice…" /></Field>
          <Field label="Area / locality"><input className={inputCls} value={form.area} onChange={(e) => setForm({ ...form, area: e.target.value })} /></Field>
          <Field label="City"><input className={inputCls} value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} /></Field>
          <Field label="State"><input className={inputCls} value={form.state} onChange={(e) => setForm({ ...form, state: e.target.value })} /></Field>
          <div className="flex gap-2 sm:col-span-2">
            <button type="button" onClick={() => setEditing(null)} className="h-11 rounded-md border border-line px-5 text-sm font-semibold">Cancel</button>
            <button disabled={busy} className="h-11 rounded-md bg-brand px-5 text-sm font-semibold text-white disabled:opacity-50">{busy ? 'Saving…' : 'Save address'}</button>
          </div>
        </form>
        </FadeIn>
      )}
    </div>
  );
}
