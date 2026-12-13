import { lazy, Suspense, useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useToast } from '../lib/toast.jsx';
import { EmptyState, ErrorCard, Field, inputCls, Modal, Skeleton } from '../components/ui.jsx';
import { geocodeAddress } from '../lib/geocode.js';
import { joinAddr } from '../lib/format.js';
const MapPicker = lazy(() => import('../components/MapPicker.jsx'));
import { FadeIn, Stagger, StaggerItem } from '../components/animate.jsx';

const EMPTY = { label: 'Home', contactName: '', contactPhone: '', line1: '', line2: '', landmark: '', area: '', city: 'Bengaluru', state: 'Karnataka', pincode: '', latitude: null, longitude: null, mapAddress: '' };
const LABELS = ['Home', 'Work', 'Hotel', 'Other'];

function addrText(a) {
  return joinAddr([a.line1, a.line2, a.landmark, a.area, a.city, a.state, a.pincode]);
}

export default function AddressesPage() {
  const { isAuthed, ready, user, addressId: selectedAddressId, setAddressId } = useAuth();
  const toast = useToast();
  const [list, setList] = useState(null);
  const [error, setError] = useState(null);
  const [editing, setEditing] = useState(null); // null | 'new' | address
  const [form, setForm] = useState(EMPTY);
  const [recipient, setRecipient] = useState('myself'); // 'myself' | 'other'
  const [showMap, setShowMap] = useState(false);
  const [busy, setBusy] = useState(false);
  const [pendingDelete, setPendingDelete] = useState(null);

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

  const openNew = () => {
    setForm({ ...EMPTY, contactName: user?.fullName || '', contactPhone: (user?.phone || '').replace(/^\+91/, '') });
    setRecipient('myself');
    setShowMap(false);
    setEditing('new');
  };

  const openEdit = (a) => {
    setEditing(a);
    const sameAsMe = !!user && !!a.contactPhone
      && (a.contactPhone.replace(/\D/g, '').slice(-10) === (user.phone || '').replace(/\D/g, '').slice(-10));
    setRecipient(sameAsMe ? 'myself' : 'other');
    setShowMap(a.latitude != null && a.longitude != null);
    setForm({
      label: LABELS.includes(a.label) ? a.label : 'Other',
      contactName: a.contactName || '', contactPhone: a.contactPhone || '',
      line1: a.line1 || '', line2: a.line2 || '', landmark: a.landmark || '', area: a.area || '',
      city: a.city || '', state: a.state || '', pincode: a.pincode || '',
      latitude: a.latitude ?? null, longitude: a.longitude ?? null, mapAddress: '',
    });
  };

  const setRecipientMode = (mode) => {
    setRecipient(mode);
    if (mode === 'myself') {
      setForm((f) => ({ ...f, contactName: user?.fullName || f.contactName, contactPhone: (user?.phone || '').replace(/^\+91/, '') || f.contactPhone }));
    } else {
      setForm((f) => ({ ...f, contactName: '', contactPhone: '' }));
    }
  };

  const save = async (e) => {
    e.preventDefault(); setBusy(true);
    try {
      const phoneDigits = form.contactPhone.replace(/\D/g, '');
      if (!/^[6-9]\d{9}$/.test(phoneDigits)) {
        toast.error('Enter a valid 10-digit Indian mobile number.');
        setBusy(false);
        return;
      }
      // Coordinates, in order of trust: an explicit pin the customer placed
      // on the map → a best-effort geocode of the typed address → none
      // (pincode-only matching). Never fabricated.
      let latitude = form.latitude;
      let longitude = form.longitude;
      if (latitude == null || longitude == null) {
        const geo = await geocodeAddress(form);
        latitude = geo?.latitude ?? null;
        longitude = geo?.longitude ?? null;
      }
      // Preserve existing coordinates on edit when re-geocoding fails —
      // the API overwrites lat/lng unconditionally.
      const keep = editing !== 'new' ? editing : null;
      const { mapAddress, ...rest } = form;
      const body = { ...rest, contactPhone: phoneDigits, pincode: form.pincode.replace(/\D/g, ''),
        latitude: latitude ?? keep?.latitude ?? null,
        longitude: longitude ?? keep?.longitude ?? null };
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
    if (busy) return;
    setBusy(true);
    try {
      await api(`/addresses/${a.id}/default`, { method: 'POST', body: {} });
      setAddressId(a.id);
      toast.toast('Default address updated');
      load();
    } catch (e) { toast.error(e.message); }
    finally { setBusy(false); }
  };

  const confirmDelete = async () => {
    const a = pendingDelete;
    if (!a) return;
    setPendingDelete(null);
    try {
      await api(`/addresses/${a.id}`, { method: 'DELETE' });
      // Deleting the active delivery address leaves a stale selection —
      // clear it so the next discovery/checkout re-resolves a real outlet
      // instead of trusting a deleted addressId.
      if (selectedAddressId === a.id) {
        setAddressId(null);
        toast.toast('Address removed — please select a new delivery location.');
      } else {
        toast.toast('Address removed');
      }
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
                {a.latitude != null && a.longitude != null && (
                  <p className="mt-1 flex items-center gap-1 text-[11px] text-muted" title={`${Number(a.latitude).toFixed(5)}, ${Number(a.longitude).toFixed(5)}`}>
                    <svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden><path d="M12 21s-7-5.5-7-11a7 7 0 1 1 14 0c0 5.5-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/></svg>
                    Exact pin set · {Number(a.latitude).toFixed(4)}, {Number(a.longitude).toFixed(4)}
                  </p>
                )}
              </div>
              <div className="flex shrink-0 flex-col gap-1 text-right text-xs">
                {!a.isDefault && <button type="button" disabled={busy} onClick={() => makeDefault(a)} className="font-medium text-brand hover:underline disabled:opacity-50">Set default</button>}
                <button onClick={() => openEdit(a)} className="font-medium text-brand hover:underline">Edit</button>
                <button onClick={() => setPendingDelete(a)} className="font-medium text-danger hover:underline">Delete</button>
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

          {/* Address type */}
          <div className="sm:col-span-2">
            <p className="mb-1.5 text-xs font-medium text-ink-soft">Save as</p>
            <div className="flex flex-wrap gap-2">
              {LABELS.map((l) => (
                <button key={l} type="button" onClick={() => setForm({ ...form, label: l })}
                  className={`h-9 rounded-full px-4 text-sm font-medium ${form.label === l ? 'bg-brand text-white' : 'border border-line bg-white text-ink-soft hover:border-brand'}`}>
                  {l}
                </button>
              ))}
            </div>
          </div>

          {/* Recipient: Myself / Someone else */}
          <div className="sm:col-span-2">
            <p className="mb-1.5 text-xs font-medium text-ink-soft">Who is this order for?</p>
            <div className="flex gap-2">
              {[['myself', 'For myself'], ['other', 'Someone else']].map(([mode, text]) => (
                <button key={mode} type="button" onClick={() => setRecipientMode(mode)}
                  className={`h-9 rounded-full px-4 text-sm font-medium ${recipient === mode ? 'bg-brand text-white' : 'border border-line bg-white text-ink-soft hover:border-brand'}`}>
                  {text}
                </button>
              ))}
            </div>
          </div>
          <Field label={recipient === 'myself' ? 'Your name' : 'Recipient name'} required>
            <input required className={inputCls} value={form.contactName} disabled={recipient === 'myself' && !!user?.fullName && form.contactName === user.fullName}
              onChange={(e) => setForm({ ...form, contactName: e.target.value })} />
          </Field>
          <Field label={recipient === 'myself' ? 'Your phone' : 'Recipient phone'} required hint="10-digit Indian mobile">
            <input required className={inputCls} inputMode="tel" maxLength={10} value={form.contactPhone} disabled={recipient === 'myself' && !!user?.phone}
              onChange={(e) => setForm({ ...form, contactPhone: e.target.value.replace(/\D/g, '').slice(0, 10) })} />
          </Field>

          <Field label="Pincode" required><input required className={inputCls} inputMode="numeric" maxLength={6} value={form.pincode} onChange={(e) => setForm({ ...form, pincode: e.target.value.replace(/\D/g, '') })} /></Field>
          <div className="sm:col-span-2"><Field label="Address line" required><input required className={inputCls} value={form.line1} onChange={(e) => setForm({ ...form, line1: e.target.value })} placeholder="House no, street" /></Field></div>
          <Field label="Address line 2"><input className={inputCls} value={form.line2} onChange={(e) => setForm({ ...form, line2: e.target.value })} placeholder="Apartment, floor, block" /></Field>
          <Field label="Landmark / delivery instructions"><input className={inputCls} value={form.landmark} onChange={(e) => setForm({ ...form, landmark: e.target.value })} placeholder="Near the blue gate, ring bell twice…" /></Field>
          <Field label="Area / locality"><input className={inputCls} value={form.area} onChange={(e) => setForm({ ...form, area: e.target.value })} /></Field>
          <Field label="City"><input className={inputCls} value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} /></Field>
          <Field label="State"><input className={inputCls} value={form.state} onChange={(e) => setForm({ ...form, state: e.target.value })} /></Field>

          {/* Exact pin (G4) — optional but preferred for polygon zones */}
          <div className="sm:col-span-2">
            <button type="button" onClick={() => setShowMap((v) => !v)}
              className="flex w-full items-center justify-between rounded-md border border-line bg-canvas/60 px-3 py-2.5 text-left hover:border-brand">
              <span className="text-sm font-medium">
                {form.latitude != null && form.longitude != null ? 'Edit exact location on map' : 'Set exact location on map'}
              </span>
              <span className="text-xs text-muted">
                {form.latitude != null && form.longitude != null
                  ? `Pin: ${Number(form.latitude).toFixed(4)}, ${Number(form.longitude).toFixed(4)}`
                  : 'Recommended for faster delivery'}
              </span>
            </button>
            {showMap && (
              <div className="mt-3 rounded-md border border-line p-3">
                <Suspense fallback={<Skeleton className="h-72 sm:h-96" />}>
                  <MapPicker
                    initial={form.latitude != null && form.longitude != null ? { lat: form.latitude, lng: form.longitude } : undefined}
                    confirmLabel="Use this location"
                    onConfirm={({ latitude, longitude, address }) => {
                      setForm((f) => ({ ...f, latitude, longitude, mapAddress: address || f.mapAddress }));
                      setShowMap(false);
                      toast.toast('Location pinned');
                    }} />
                </Suspense>
                {form.mapAddress && <p className="mt-2 text-xs text-ink-soft">Pinned: {form.mapAddress}</p>}
              </div>
            )}
          </div>

          <div className="flex gap-2 sm:col-span-2">
            <button type="button" onClick={() => setEditing(null)} className="h-11 rounded-md border border-line px-5 text-sm font-semibold">Cancel</button>
            <button disabled={busy} className="h-11 rounded-md bg-brand px-5 text-sm font-semibold text-white disabled:opacity-50">{busy ? 'Saving…' : 'Save address'}</button>
          </div>
        </form>
        </FadeIn>
      )}

      <Modal open={!!pendingDelete} onClose={() => setPendingDelete(null)} title="Delete address?">
        {pendingDelete && (
          <div>
            <p className="text-sm text-ink-soft">
              Delete <strong>{pendingDelete.label || 'this address'}</strong>
              {' '}({[pendingDelete.line1, pendingDelete.area, pendingDelete.city].map((s) => (s || '').trim()).filter(Boolean).join(', ')})?
              This cannot be undone.
            </p>
            {selectedAddressId === pendingDelete.id && (
              <p className="mt-2 rounded-md bg-warning/10 px-3 py-2 text-xs font-medium text-warning">
                This is your selected delivery address — deleting it will clear your delivery location so you can pick a new one.
              </p>
            )}
            <div className="mt-4 flex justify-end gap-2">
              <button type="button" onClick={() => setPendingDelete(null)}
                className="h-10 rounded-md border border-line px-4 text-sm font-semibold">Cancel</button>
              <button type="button" onClick={confirmDelete}
                className="h-10 rounded-md bg-danger px-4 text-sm font-semibold text-white">Delete</button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
