import { lazy, Suspense, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Check, MapPin } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { Field, inputCls, ErrorCard } from '../components/ui.jsx';
const MapPicker = lazy(() => import('../components/MapPicker.jsx'));
import { geocodeAddress, searchAddresses, resultLabel } from '../lib/geocode.js';
import { requestCurrentPosition } from '../lib/geo.js';
import { money, etaLabel, joinAddr } from '../lib/format.js';
import { FadeIn } from '../components/animate.jsx';

const SEARCH_MIN = 3;

/** Debounced, stale-guarded address search with a result dropdown. */
function LocationSearch({ onPick, disabled }) {
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);
  const [error, setError] = useState('');
  const seq = useRef(0);

  useEffect(() => {
    const q = query.trim();
    if (q.length < SEARCH_MIN) {
      setResults([]);
      setError('');
      return undefined;
    }
    const id = ++seq.current;
    const t = setTimeout(async () => {
      setSearching(true);
      setError('');
      try {
        const res = await searchAddresses(q);
        if (id !== seq.current) return;
        setResults(res?.results || []);
      } catch (e) {
        if (id !== seq.current) return;
        setResults([]);
        setError(e?.code === 'OFFLINE'
          ? 'You appear to be offline — check your connection.'
          : 'Address search is unavailable right now. Try again, use your current location, or enter the address manually.');
      } finally {
        if (id === seq.current) setSearching(false);
      }
    }, 350);
    return () => clearTimeout(t);
  }, [query]);

  const pick = (r) => {
    setQuery('');
    setResults([]);
    onPick(r);
  };

  return (
    <div className="relative">
      <span className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" aria-hidden="true">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><circle cx="11" cy="11" r="7" /><path d="m21 21-4.3-4.3" /></svg>
      </span>
      <input
        className="h-12 w-full rounded-md border border-line bg-white pl-9 pr-9 text-sm outline-none focus:border-brand"
        placeholder="Search area, street, landmark or PIN code"
        value={query}
        disabled={disabled}
        onChange={(e) => setQuery(e.target.value)}
        aria-label="Search delivery location"
        role="combobox"
        aria-expanded={results.length > 0}
        aria-controls="location-suggest"
      />
      {query && (
        <button type="button" aria-label="Clear search" onClick={() => { setQuery(''); setResults([]); setError(''); }}
          className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-muted hover:text-ink">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><path d="M18 6 6 18M6 6l12 12" /></svg>
        </button>
      )}
      {searching && <p className="absolute right-9 top-3.5 text-xs text-muted" role="status">Searching…</p>}
      {results.length > 0 && (
        <ul id="location-suggest" className="absolute inset-x-0 top-full z-20 mt-1 max-h-64 overflow-y-auto rounded-md border border-line bg-white shadow-pop">
          {results.map((r) => (
            <li key={r.id || r.label}>
              <button type="button" onClick={() => pick(r)} className="block w-full px-3 py-2.5 text-left text-sm hover:bg-brand-soft">
                <span className="block font-medium text-ink">{resultLabel(r)}</span>
                <span className="block text-xs text-muted">{[r.locality, r.city, r.state].filter(Boolean).join(', ')}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {error && <p className="mt-1 text-xs text-warning" role="alert">{error}</p>}
      {!error && query.trim().length >= SEARCH_MIN && !searching && results.length === 0 && (
        <p className="mt-1 text-xs text-muted">No results — try a landmark or PIN code.</p>
      )}
    </div>
  );
}

export default function LocationPage() {
  const { location, setLocation, isAuthed, user, setAddressId } = useAuth();
  const { cart, refreshContext } = useCart();
  const toast = useToast();
  const navigate = useNavigate();
  const [panel, setPanel] = useState('map'); // 'map' | 'manual'
  const [locating, setLocating] = useState(false);
  const [discovering, setDiscovering] = useState(false);
  const [result, setResult] = useState(null);
  const [lastSource, setLastSource] = useState(null);
  const [geoError, setGeoError] = useState('');
  const [error, setError] = useState(null);
  const [addresses, setAddresses] = useState([]);
  const [form, setForm] = useState({ line1: '', line2: '', landmark: '', area: '', city: 'Bengaluru', state: 'Karnataka', pincode: '', contactName: user?.fullName || '', contactPhone: user?.phone || '' });
  const [addrLabel, setAddrLabel] = useState('Home');
  const [pinCoords, setPinCoords] = useState(null); // exact map pin awaiting address confirmation
  const [manualAddressId, setManualAddressId] = useState(null);

  useEffect(() => {
    if (!isAuthed) { setAddresses([]); return undefined; }
    let cancelled = false;
    api('/addresses', { auth: true })
      .then((r) => { if (!cancelled) setAddresses(r.content || r || []); })
      .catch(() => { if (!cancelled) setAddresses([]); });
    return () => { cancelled = true; };
  }, [isAuthed]);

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
      return res;
    } catch (e) {
      // Technical failure is a fourth state — never conflated with
      // store-offline or not-deliverable.
      setError(e?.code === 'OFFLINE' || e?.status === 0
        ? new Error("Couldn't check delivery availability. Please try again.")
        : e);
      return null;
    }
    finally { setDiscovering(false); }
  };

  /** Prefill the manual form from a reverse-geocoded pin (Zepto-style:
   *  pin on map → detected address shown editable → customer confirms). */
  const prefillFormFromGeo = (geo, fallbackLabel) => {
    const label = geo?.label || fallbackLabel || '';
    const parts = label.split(',').map((s) => s.trim()).filter(Boolean);
    setForm((f) => ({
      ...f,
      line1: parts[0] || f.line1,
      area: geo?.locality || parts.slice(1).join(', ') || f.area,
      city: geo?.city || f.city,
      state: geo?.state || f.state,
      pincode: geo?.pincode || f.pincode,
    }));
  };

  /** Permission-aware current-location pick (pre-checks denied grants). */
  const useGps = async () => {
    setGeoError('');
    setLocating(true);
    try {
      const pos = await requestCurrentPosition();
      if (pos.status === 'ok') {
        setResult(null);
        setPinCoords(null);
        await runDiscovery({ latitude: pos.latitude, longitude: pos.longitude });
      } else {
        setGeoError(pos.message || 'Location access is optional — search or enter your address instead.');
      }
    } finally {
      setLocating(false);
    }
  };

  const pickSuggestion = (r) => {
    const lat = Number(r.latitude), lng = Number(r.longitude);
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) return;
    setResult(null);
    setPinCoords(null);
    runDiscovery({ latitude: lat, longitude: lng }, resultLabel(r) || null);
  };

  const pickAddress = (addr) => {
    setResult(null);
    setPinCoords(null);
    runDiscovery({ addressId: addr.id },
      joinAddr([addr.area, addr.city, addr.pincode]) || addr.label);
  };

  const submitManual = async (e) => {
    e.preventDefault();
    const pin = (form.pincode || '').trim();
    if (!/^[1-9]\d{5}$/.test(pin)) {
      setError(new Error('Enter a valid 6-digit PIN code.'));
      return;
    }
    // Coordinates, in order of trust: an explicit map pin the customer
    // placed → a best-effort geocode of the typed address → none (the bare
    // pincode remains the fallback). Never fabricated. Exactly one
    // discovery source is sent: addressId for signed-in customers (the
    // saved address now carries the coordinates), coordinates otherwise.
    const geo = pinCoords ? null : await geocodeAddress(form);
    const lat = pinCoords?.latitude ?? geo?.latitude ?? null;
    const lng = pinCoords?.longitude ?? geo?.longitude ?? null;
    if (isAuthed) {
      try {
        const addr = await api('/addresses', { method: 'POST', body: {
          ...form, label: addrLabel, latitude: lat, longitude: lng,
        } });
        setManualAddressId(addr.id);
        setAddressId(addr.id);
        await runDiscovery({ addressId: addr.id }, geo?.label || null);
        return;
      } catch (err) {
        setError(err); return;
      }
    }
    if (lat != null && lng != null) {
      await runDiscovery({ latitude: lat, longitude: lng }, geo?.label || null);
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

  const shownAddresses = addresses.slice(0, 3);

  return (
    <div className="mx-auto max-w-2xl">
      <h1 className="text-2xl font-bold">Choose your delivery location</h1>
      <p className="mt-1 text-sm text-ink-soft">Search your area, use your current location, or pick on the map — we'll find the right outlet, prices and delivery fee.</p>

      <FadeIn className="mt-5 rounded-2xl border border-black/[0.06] bg-white p-5 shadow-xs">
        <LocationSearch onPick={pickSuggestion} disabled={discovering} />

        <div className="mt-3 flex flex-wrap items-center gap-2">
          <button onClick={useGps} disabled={locating || discovering}
            className="flex h-10 items-center gap-2 rounded-md border border-line bg-white px-4 text-sm font-medium hover:border-brand disabled:opacity-50">
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden><path d="M12 21s-7-5.5-7-11a7 7 0 1 1 14 0c0 5.5-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/></svg>
            {locating ? 'Locating…' : 'Use my current location'}
          </button>
          <button onClick={() => setPanel(panel === 'manual' ? 'map' : 'manual')}
            className="h-10 rounded-md border border-line bg-white px-4 text-sm font-medium hover:border-brand">
            {panel === 'manual' ? 'Pick on map instead' : 'Enter address manually'}
          </button>
        </div>
        {geoError && <p className="mt-2 text-sm text-warning" role="alert">{geoError}</p>}

        {isAuthed && shownAddresses.length > 0 && (
          <div className="mt-4">
            <p className="mb-1.5 text-[11px] font-semibold uppercase tracking-wide text-muted">Saved addresses</p>
            <div className="flex flex-col gap-2">
              {shownAddresses.map((a) => (
                <button key={a.id} onClick={() => pickAddress(a)} disabled={discovering}
                  className={`rounded-md border p-3 text-left ${location?.addressId === a.id ? 'border-brand bg-brand-soft' : 'border-line hover:border-brand'} disabled:opacity-50`}>
                  <span className="flex items-center gap-2">
                    <span className="rounded-full bg-canvas px-2 py-0.5 text-[10px] font-bold text-ink-soft">{a.label || 'Other'}</span>
                    {a.isDefault && <span className="text-[10px] font-semibold text-muted">Default</span>}
                  </span>
                  <span className="mt-1 block truncate text-sm font-medium">{joinAddr([a.line1, a.area]) || a.city}</span>
                  <span className="block truncate text-xs text-ink-soft">{joinAddr([a.area, a.city, a.pincode])}</span>
                </button>
              ))}
            </div>
          </div>
        )}

        <div className="mt-4 border-t border-line pt-4">
          <p className="mb-2 text-[11px] font-semibold uppercase tracking-wide text-muted">
            {panel === 'manual' ? 'Enter address manually' : 'Drop a pin on the map'}
          </p>
          {panel === 'map' ? (
            <Suspense fallback={<div className="shimmer h-72 rounded-md sm:h-96" />}>
              <MapPicker busy={discovering}
                onConfirm={async ({ latitude, longitude, address, geo }) => {
                  setResult(null);
                  setPinCoords({ latitude, longitude });
                  const res = await runDiscovery({ latitude, longitude }, address || null);
                  prefillFormFromGeo(geo, address);
                  // Not deliverable / store offline → drop the customer on
                  // the editable, prefilled address form to fix and retry.
                  if (!res?.serviceable) setPanel('manual');
                }} />
            </Suspense>
          ) : (
            <form onSubmit={submitManual} className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              {!isAuthed && (
                <p className="text-xs text-muted sm:col-span-2">
                  <a href="/login" className="py-1 text-brand font-medium">Sign in</a> to save this address for faster checkout.
                </p>
              )}
              {isAuthed && (
                <div className="sm:col-span-2">
                  <p className="mb-1.5 text-xs font-medium text-ink-soft">Save this address as</p>
                  <div className="flex gap-2">
                    {['Home', 'Work', 'Other'].map((l) => (
                      <button key={l} type="button" onClick={() => setAddrLabel(l)}
                        className={`h-9 rounded-full px-4 text-sm font-medium ${addrLabel === l ? 'bg-brand text-white' : 'border border-line bg-white text-ink-soft hover:border-brand'}`}>
                        {l}
                      </button>
                    ))}
                  </div>
                </div>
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
        </div>
        {discovering && <p className="mt-3 text-sm text-ink-soft">Checking which outlets serve you…</p>}
        {error && <div className="mt-3"><ErrorCard error={error} /></div>}
      </FadeIn>

      {/* Discovery result */}
      {result && (
        <FadeIn className="mt-5 rounded-2xl border border-black/[0.06] bg-white p-5 shadow-xs">
          {result.serviceable ? (
            <>
              <p className="inline-flex items-center gap-1.5 font-semibold text-success">
                <Check className="h-4 w-4" aria-hidden />
                We deliver to you
              </p>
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
          ) : (result.status || (result.unavailableOutlets?.length > 0 ? 'STORE_OFFLINE' : 'NOT_DELIVERABLE')) === 'STORE_OFFLINE' ? (
            <div>
              <p className="inline-flex items-center gap-1.5 font-semibold text-warning">
                <MapPin className="h-4 w-4" aria-hidden />
                Store is temporarily offline
              </p>
              <p className="mt-1 text-sm text-ink-soft">
                Outlets serve your area, but none can take orders right now — please check back later or try another location.
              </p>
              {result.unavailableOutlets?.length > 0 && (
                <ul className="mt-3 flex flex-col gap-1.5">
                  {result.unavailableOutlets.map((o) => (
                    <li key={o.storeId} className="rounded-md border border-line bg-canvas/60 px-3 py-2 text-sm">
                      <span className="font-medium">{o.name}</span>
                      {o.area ? ` · ${o.area}` : ''} — <span className="text-ink-soft">{o.reason}</span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          ) : (
            <div className="text-center">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-brand-soft text-brand" aria-hidden="true">
                <MapPin className="h-6 w-6" />
              </div>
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
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  if (done) return <p className="mt-3 text-sm font-medium text-success">Thanks! We'll notify you.</p>;
  return (
    <form className="mx-auto mt-4 flex max-w-xs gap-2" onSubmit={async (e) => {
      e.preventDefault();
      if (busy) return;
      setBusy(true);
      try {
        await api('/support/tickets', { method: 'POST', body: { category: 'OTHER', subject: 'Notify me for new outlet', description: `Please notify ${phone} when delivery expands to my area.` } });
        setDone(true);
      } catch { toast.error('Could not submit. Try again.'); }
      finally { setBusy(false); }
    }}>
      <input className={inputCls} inputMode="tel" placeholder="Mobile number" value={phone} onChange={(e) => setPhone(e.target.value)} required />
      <button type="submit" disabled={busy} className="h-11 shrink-0 rounded-md bg-brand px-4 text-sm font-semibold text-white disabled:opacity-50">
        {busy ? 'Sending…' : 'Notify me'}
      </button>
    </form>
  );
}
