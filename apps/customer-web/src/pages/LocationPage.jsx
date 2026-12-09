import { useState } from 'react';
import { useNavigate } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { Field, inputCls, ErrorCard } from '../components/ui.jsx';
import MapPicker from '../components/MapPicker.jsx';
import { geocodeAddress } from '../lib/geocode.js';
import { money, etaLabel } from '../lib/format.js';
import { FadeIn } from '../components/animate.jsx';

export default function LocationPage() {
  const { location, setLocation, isAuthed, user, setAddressId } = useAuth();
  const { cart, refreshContext } = useCart();
  const toast = useToast();
  const navigate = useNavigate();
  const [tab, setTab] = useState('map');
  const [locating, setLocating] = useState(false);
  const [discovering, setDiscovering] = useState(false);
  const [result, setResult] = useState(null);
  const [lastSource, setLastSource] = useState(null);
  const [geoError, setGeoError] = useState('');
  const [error, setError] = useState(null);
  const [form, setForm] = useState({ line1: '', line2: '', landmark: '', area: '', city: 'Bengaluru', state: 'Karnataka', pincode: '', contactName: user?.fullName || '', contactPhone: user?.phone || '' });
  const [manualAddressId, setManualAddressId] = useState(null);

  const runDiscovery = async (payload, label = null) => {
    setDiscovering(true); setError(null);
    try {
      const res = await api('/store-discovery', { method: 'POST', body: payload, auth: isAuthed });
      setResult(res);
      // Remember the resolution source so a manually picked outlet keeps
      // re-resolvable coordinates/pincode/addressId in the saved location.
      setLastSource({
        latitude: res.location?.latitude ?? payload.latitude ?? null,
        longitude: res.location?.longitude ?? payload.longitude ?? null,
        pincode: payload.pincode || null,
        addressId: payload.addressId || null,
      });
      if (res.serviceable && res.recommendedStoreId) {
        const outlet = res.outlets.find((o) => o.storeId === res.recommendedStoreId) || res.outlets[0];
        setLocation({
          storeId: outlet.storeId, outletName: outlet.name,
          label: label || outlet.area || outlet.name, addressId: payload.addressId || null,
          latitude: res.location?.latitude ?? payload.latitude ?? null,
          longitude: res.location?.longitude ?? payload.longitude ?? null,
          pincode: payload.pincode || null,
        });
        await refreshContext();
      }
    } catch (e) { setError(e); }
    finally { setDiscovering(false); }
  };

  const useGps = () => {
    setGeoError(''); setLocating(true);
    if (!navigator.geolocation) { setGeoError('Geolocation is not supported by this browser.'); setLocating(false); return; }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setLocating(false);
        runDiscovery({ latitude: pos.coords.latitude, longitude: pos.coords.longitude });
      },
      () => { setLocating(false); setGeoError('Location access is optional — enter your address instead.'); },
      { timeout: 10000 },
    );
  };

  const submitManual = async (e) => {
    e.preventDefault();
    if (isAuthed) {
      try {
        const addr = await api('/addresses', { method: 'POST', body: { ...form, label: 'Home' } });
        setManualAddressId(addr.id);
        setAddressId(addr.id);
        await runDiscovery({ addressId: addr.id });
        return;
      } catch (err) {
        setError(err); return;
      }
    }
    const pin = (form.pincode || '').trim();
    if (!/^[1-9]\d{5}$/.test(pin)) {
      setError(new Error('Enter a valid 6-digit PIN code.'));
      return;
    }
    // Polygon delivery zones can only be evaluated with coordinates, so
    // geocode the typed address first (best-effort — never fabricated).
    // Exactly one discovery source is still sent: addressId for signed-in
    // customers (the saved address now carries the coordinates), coordinates
    // for guests, or the bare pincode when geocoding finds nothing.
    const geo = await geocodeAddress(form);
    if (isAuthed) {
      try {
        const addr = await api('/addresses', { method: 'POST', body: {
          ...form, label: 'Home',
          latitude: geo?.latitude ?? null, longitude: geo?.longitude ?? null,
        } });
        setManualAddressId(addr.id);
        setAddressId(addr.id);
        await runDiscovery({ addressId: addr.id }, geo?.label || null);
        return;
      } catch (err) {
        setError(err); return;
      }
    }
    if (geo) {
      await runDiscovery({ latitude: geo.latitude, longitude: geo.longitude }, geo.label);
    } else {
      await runDiscovery({ pincode: pin });
    }
  };

  const pickOutlet = async (outlet) => {
    const aid = location?.addressId ?? manualAddressId ?? lastSource?.addressId ?? null;
    if (aid) setAddressId(aid);
    setLocation({
      storeId: outlet.storeId, outletName: outlet.name,
      label: outlet.area || outlet.name, addressId: aid,
      latitude: lastSource?.latitude ?? location?.latitude ?? null,
      longitude: lastSource?.longitude ?? location?.longitude ?? null,
      pincode: lastSource?.pincode || location?.pincode || null,
    });
    await refreshContext();
    toast.toast(`Delivering from ${outlet.name}`);
    navigate('/');
  };

  return (
    <div className="mx-auto max-w-2xl">
      <h1 className="text-2xl font-bold">Delivery location</h1>
      <p className="mt-1 text-sm text-ink-soft">We use this to show the right outlet, prices and delivery fee.</p>

      <div className="mt-5 flex gap-2">
        {['map', 'gps', 'manual'].map((t) => (
          <button key={t} onClick={() => setTab(t)}
            className={`h-10 rounded-full px-4 text-sm font-medium ${tab === t ? 'bg-brand text-white' : 'border border-line bg-white text-ink-soft'}`}>
            {t === 'map' ? 'Pick on map' : t === 'gps' ? 'Use current location' : 'Enter address manually'}
          </button>
        ))}
      </div>

      <FadeIn className="mt-4 rounded-2xl border border-black/[0.06] bg-white p-5 shadow-xs">
        {tab === 'map' ? (
          <MapPicker busy={discovering}
            onConfirm={async ({ latitude, longitude, address }) => {
              setResult(null);
              await runDiscovery({ latitude, longitude }, address || null);
              if (address) setForm((f) => ({ ...f, line1: address.split(',')[0] || f.line1, area: address }));
            }} />
        ) : tab === 'gps' ? (
          <div className="flex flex-col items-start gap-3">
            <p className="text-sm text-ink-soft">We'll use your browser location to find the nearest outlet.</p>
            <button onClick={useGps} disabled={locating || discovering}
              className="h-11 rounded-md bg-brand px-5 font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
              {locating || discovering ? 'Locating…' : 'Detect my location'}
            </button>
            {geoError && <p className="text-sm text-warning">{geoError}</p>}
          </div>
        ) : (
          <form onSubmit={submitManual} className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            {!isAuthed && (
              <p className="text-xs text-muted sm:col-span-2">
                <a href="/login" className="py-1 text-brand font-medium">Sign in</a> to save this address for faster checkout.
              </p>
            )}
            {isAuthed && (
              <div className="sm:col-span-2"><Field label="Contact name" required><input className={inputCls} value={form.contactName} onChange={(e) => setForm({ ...form, contactName: e.target.value })} required /></Field></div>
            )}
            {isAuthed && (
              <div className="sm:col-span-2"><Field label="Contact phone" required hint="10-digit Indian mobile"><input className={inputCls} inputMode="tel" pattern="[6-9][0-9]{9}" title="10-digit Indian mobile starting 6-9" value={form.contactPhone} onChange={(e) => setForm({ ...form, contactPhone: e.target.value.replace(/\D/g, '').slice(0, 10) })} required /></Field></div>
            )}
            <div className="sm:col-span-2"><Field label="Address line" required><input className={inputCls} value={form.line1} onChange={(e) => setForm({ ...form, line1: e.target.value })} placeholder="House no, street" required /></Field></div>
            <Field label="Landmark / delivery instructions"><input className={inputCls} value={form.landmark} onChange={(e) => setForm({ ...form, landmark: e.target.value })} placeholder="Near the blue gate…" /></Field>
            <Field label="Area / locality"><input className={inputCls} value={form.area} onChange={(e) => setForm({ ...form, area: e.target.value })} /></Field>
            <Field label="State" required><input className={inputCls} value={form.state} onChange={(e) => setForm({ ...form, state: e.target.value })} required /></Field>
            <Field label="Pincode" required><input className={inputCls} inputMode="numeric" pattern="[1-9][0-9]{5}" maxLength={6} title="6-digit pincode" value={form.pincode} onChange={(e) => setForm({ ...form, pincode: e.target.value.replace(/\D/g, '') })} required /></Field>
            <div className="sm:col-span-2">
              <button disabled={discovering} className="h-11 w-full rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
                {discovering ? 'Checking outlets…' : 'Check delivery availability'}
              </button>
            </div>
          </form>
        )}
        {discovering && <p className="mt-3 text-sm text-ink-soft">Checking which outlets serve you…</p>}
        {error && <div className="mt-3"><ErrorCard error={error} /></div>}
      </FadeIn>

      {/* Discovery result */}
      {result && (
        <FadeIn className="mt-5 rounded-2xl border border-black/[0.06] bg-white p-5 shadow-xs">
          {result.serviceable ? (
            <>
              <p className="font-semibold text-success">✓ We deliver to you</p>
              <div className="mt-3 flex flex-col gap-2">
                {result.outlets.map((o) => (
                  <button key={o.storeId} onClick={() => pickOutlet(o)}
                    className={`flex items-center justify-between rounded-md border p-3 text-left ${o.recommended ? 'border-brand bg-brand-soft' : 'border-line hover:border-brand'}`}>
                    <div>
                      <p className="font-semibold">{o.name}</p>
                      <p className="text-xs text-ink-soft">
                        {[o.area, o.distanceKm != null ? `${Number(o.distanceKm).toFixed(1)} km` : null, etaLabel(o.etaMinutes), o.openNow === false ? 'Closed now' : null].filter(Boolean).join(' · ')}
                      </p>
                    </div>
                    <div className="text-right text-sm">
                      <p className="font-tabular font-semibold">{money(o.deliveryFee)}</p>
                      <p className="text-xs text-muted">delivery fee{o.recommended ? ' · recommended' : ''}</p>
                    </div>
                  </button>
                ))}
              </div>
              {result.unavailableOutlets?.length > 0 && (
                <div className="mt-3 rounded-md border border-line bg-canvas/60 p-3">
                  <p className="text-xs font-semibold uppercase tracking-wide text-muted">Nearby outlets not taking orders</p>
                  <ul className="mt-1.5 flex flex-col gap-1">
                    {result.unavailableOutlets.map((o) => (
                      <li key={o.storeId} className="text-sm text-ink-soft">
                        <span className="font-medium text-ink">{o.name}</span>
                        {o.area ? ` · ${o.area}` : ''} — {o.reason}
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </>
          ) : result.unavailableOutlets?.length > 0 ? (
            <div>
              <p className="font-semibold">Outlets serve your area, but none can take orders right now</p>
              <p className="mt-1 text-sm text-ink-soft">They're temporarily unavailable — please check back soon.</p>
              <ul className="mt-3 flex flex-col gap-1.5">
                {result.unavailableOutlets.map((o) => (
                  <li key={o.storeId} className="rounded-md border border-line bg-canvas/60 px-3 py-2 text-sm">
                    <span className="font-medium">{o.name}</span>
                    {o.area ? ` · ${o.area}` : ''} — <span className="text-ink-soft">{o.reason}</span>
                  </li>
                ))}
              </ul>
            </div>
          ) : (
            <div className="text-center">
              <p className="text-3xl">📍</p>
              <p className="mt-2 font-semibold">We don't deliver to this address yet</p>
              <p className="mt-1 text-sm text-ink-soft">We're expanding soon. Leave your number and we'll let you know.</p>
              <NotifyForm />
            </div>
          )}
        </FadeIn>
      )}

      {cart?.storeName && (
        <p className="mt-4 text-sm text-ink-soft">
          Current cart outlet: <strong>{cart.storeName}</strong> — changing location may require cart review.
        </p>
      )}
    </div>
  );
}

function NotifyForm() {
  const [phone, setPhone] = useState('');
  const [done, setDone] = useState(false);
  const toast = useToast();
  if (done) return <p className="mt-3 text-sm font-medium text-success">Thanks! We'll notify you.</p>;
  return (
    <form className="mx-auto mt-4 flex max-w-xs gap-2" onSubmit={async (e) => {
      e.preventDefault();
      try {
        await api('/support/tickets', { method: 'POST', body: { category: 'OTHER', subject: 'Notify me for new outlet', description: `Please notify ${phone} when delivery expands to my area.` } });
        setDone(true);
      } catch { toast.error('Could not submit. Try again.'); }
    }}>
      <input className={inputCls} inputMode="tel" placeholder="Mobile number" value={phone} onChange={(e) => setPhone(e.target.value)} required />
      <button className="h-11 shrink-0 rounded-md bg-brand px-4 text-sm font-semibold text-white">Notify me</button>
    </form>
  );
}
