import { lazy, Suspense, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { requestCurrentPosition } from '../lib/geo.js';
import { joinAddr } from '../lib/format.js';
const MapPicker = lazy(() => import('./MapPicker.jsx'));
const mapFallback = <div className="shimmer h-72 rounded-md sm:h-96" />;

const LABEL_STYLES = {
  Home: 'bg-brand-soft text-brand-dark',
  Work: 'bg-accent-soft text-warning',
  Other: 'bg-canvas text-ink-soft',
};

function PinArt() {
  return (
    <svg width="44" height="44" viewBox="0 0 48 48" fill="none" aria-hidden>
      <circle cx="24" cy="24" r="22" fill="#e8f5ec" />
      <path d="M24 10c-6.6 0-11 4.5-11 10.2 0 7.6 11 17.8 11 17.8s11-10.2 11-17.8C35 14.5 30.6 10 24 10z" fill="#1b7a43" />
      <circle cx="24" cy="20.5" r="4" fill="#fff" />
    </svg>
  );
}

/** Delivery-location picker: bottom sheet on mobile, centered modal on
 *  desktop. GPS (permission-aware), share-with-friend, saved addresses and
 *  location search — all resolving outlets through /store-discovery. */
export default function LocationSheet({ open, onClose }) {
  const { isAuthed, location, setLocation, setAddressId } = useAuth();
  const { refreshContext } = useCart();
  const toast = useToast();
  const navigate = useNavigate();
  const [addresses, setAddresses] = useState([]);
  const [busy, setBusy] = useState(false);
  const [geo, setGeo] = useState('idle'); // idle | locating | denied | unavailable | timeout | error
  const [geoMsg, setGeoMsg] = useState('');
  const [shareMsg, setShareMsg] = useState('');
  const [error, setError] = useState('');
  const [mapOpen, setMapOpen] = useState(false);

  useEffect(() => {
    if (!open) return;
    setError(''); setGeo('idle'); setGeoMsg(''); setShareMsg(''); setMapOpen(false);
    document.body.style.overflow = 'hidden';
    if (isAuthed) {
      api('/addresses', { auth: true }).then((r) => setAddresses(r.content || r || [])).catch(() => setAddresses([]));
    } else {
      setAddresses([]);
    }
    const onKey = (e) => { if (e.key === 'Escape') onClose(); };
    window.addEventListener('keydown', onKey);
    return () => {
      document.body.style.overflow = '';
      window.removeEventListener('keydown', onKey);
    };
  }, [open, isAuthed, onClose]);

  if (!open) return null;

  const applyDiscovery = async (res, { addressId = null, latitude = null, longitude = null, label = null, pincode = null } = {}) => {
    if (res.serviceable && res.recommendedStoreId) {
      const outlet = res.outlets.find((o) => o.storeId === res.recommendedStoreId) || res.outlets[0];
      if (addressId) setAddressId?.(addressId);
      setLocation({
        storeId: outlet.storeId, outletName: outlet.name,
        label: label || outlet.area || outlet.name, addressId,
        latitude: latitude ?? res.location?.latitude ?? null,
        longitude: longitude ?? res.location?.longitude ?? null,
        pincode,
      });
      await refreshContext();
      toast.toast(`Delivering from ${outlet.name}`);
      onClose();
      return true;
    }
    // Structured status from the backend; fall back to deriving it from
    // unavailableOutlets for older responses.
    const status = res.status
      || (res.serviceable ? 'DELIVERABLE'
        : res.unavailableOutlets?.length > 0 ? 'STORE_OFFLINE' : 'NOT_DELIVERABLE');
    if (status === 'STORE_OFFLINE' && res.unavailableOutlets?.length > 0) {
      const names = res.unavailableOutlets.map((o) => o.name).join(', ');
      const detail = res.unavailableOutlets.slice(0, 2)
        .map((o) => `${o.name}${o.reason ? ` — ${o.reason}` : ''}`).join('; ');
      setError(`Store is offline right now (${names}). ${detail}. Please try again later.`);
    } else if (status === 'STORE_OFFLINE') {
      setError('Store is offline right now — please try again later.');
    } else {
      setError("Not deliverable — we don't deliver to this location yet. Try a nearby area or search your address.");
    }
    return false;
  };

  const discoverByCoords = async (lat, lng, label = null) => {
    setBusy(true); setError('');
    try {
      const res = await api('/store-discovery', { method: 'POST', auth: isAuthed, body: { latitude: lat, longitude: lng } });
      await applyDiscovery(res, { latitude: lat, longitude: lng, label });
    } catch (e) {
      setError(e?.code === 'OFFLINE'
        ? "Couldn't check delivery availability — check your connection and try again."
        : e.message || 'Could not detect outlets.');
    }
    finally { setBusy(false); }
  };

  const useGps = async () => {
    setGeo('locating'); setGeoMsg(''); setError('');
    const res = await requestCurrentPosition();
    if (res.status !== 'ok') {
      setGeo(res.status === 'error' ? 'error' : res.status);
      setGeoMsg(res.message);
      return;
    }
    setGeo('idle');
    await discoverByCoords(res.latitude, res.longitude);
  };

  const pickAddress = async (addr) => {
    setBusy(true); setError('');
    try {
      const res = await api('/store-discovery', { method: 'POST', auth: true, body: { addressId: addr.id } });
      const summary = joinAddr([addr.area, addr.city, addr.pincode]);
      await applyDiscovery(res, {
        addressId: addr.id, label: summary || addr.label,
        latitude: res.location?.latitude ?? null, longitude: res.location?.longitude ?? null,
        pincode: addr.pincode || null,
      });
    } catch (e) { setError(e.message || 'Could not check this address.'); }
    finally { setBusy(false); }
  };

  const shareAddress = async () => {
    setShareMsg(''); setError('');
    const url = `${window.location.origin}/location`;
    const text = 'Set your delivery location on Farmers2Customers to see fresh products near you.';
    try {
      if (navigator.share) {
        await navigator.share({ title: 'Farmers2Customers delivery location', text, url });
        return;
      }
      // Desktop / no Web Share API: WhatsApp share URL (properly encoded —
      // no tokens, ids or private data in the link) + clipboard fallback.
      window.open(`https://wa.me/?text=${encodeURIComponent(`${text} ${url}`)}`, '_blank', 'noopener');
      try { await navigator.clipboard.writeText(url); } catch { /* clipboard optional */ }
      setShareMsg('WhatsApp opened — the link is also copied to your clipboard.');
    } catch (e) {
      if (e?.name === 'AbortError') return; // user dismissed the share sheet
      try {
        window.open(`https://wa.me/?text=${encodeURIComponent(`${text} ${url}`)}`, '_blank', 'noopener');
        setShareMsg('WhatsApp opened — send the link to your friend.');
      } catch {
        setShareMsg(url);
      }
    }
  };

  const goSearch = () => { onClose(); navigate('/location'); };
  const goAddresses = () => { onClose(); navigate('/account/addresses'); };

  const shownAddresses = addresses.slice(0, 3);

  return (
    <div className="fixed inset-0 z-[70] flex items-end justify-center bg-black/40 sm:items-center sm:p-4" role="dialog" aria-modal="true" aria-label="Set your delivery location">
      <button className="absolute inset-0" onClick={onClose} aria-label="Dismiss" tabIndex={-1} />
      <div className="relative flex max-h-[85dvh] w-full max-w-md flex-col overflow-hidden rounded-t-2xl bg-surface pb-[env(safe-area-inset-bottom)] shadow-pop sm:rounded-2xl">
        <div className="mx-auto mt-2 h-1 w-10 shrink-0 rounded-full bg-line sm:hidden" />
        <button onClick={onClose} className="absolute right-3 top-3 z-10 flex h-8 w-8 items-center justify-center rounded-full text-muted hover:bg-brand-soft" aria-label="Close">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M6 6l12 12M18 6 6 18"/></svg>
        </button>

        <div className="flex flex-col items-center px-6 pb-4 pt-5 text-center">
          <PinArt />
          <h2 className="mt-3 text-lg font-bold">Set your delivery location</h2>
          <p className="mt-1 text-sm text-muted">Choose your location to find fresh products available near you.</p>
        </div>

        <div className="flex-1 overflow-y-auto px-4 pb-4">
          {location?.label && (
            <p className="mb-3 rounded-md bg-brand-soft px-3 py-2 text-xs text-brand-dark">
              Currently delivering to <strong>{location.label}</strong>
            </p>
          )}
          {error && <p className="mb-3 rounded-md bg-danger-soft px-3 py-2 text-xs text-danger">{error}</p>}
          {shareMsg && <p className="mb-3 rounded-md bg-brand-soft px-3 py-2 text-xs text-brand-dark">{shareMsg}</p>}

          <div className="flex flex-col gap-2">
            {/* Option 1 — current location */}
            <div className="rounded-md border border-line bg-white p-3.5">
              <div className="flex items-center gap-3">
                <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-brand-soft">
                  <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#1b7a43" strokeWidth="1.8" aria-hidden><path d="M12 21s-7-5.5-7-11a7 7 0 1 1 14 0c0 5.5-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/></svg>
                </span>
                <span className="min-w-0 flex-1">
                  <span className="block text-sm font-semibold">Use my Current Location</span>
                  <span className="block text-xs text-muted">We only ask once — used to find outlets near you</span>
                </span>
                <button onClick={useGps} disabled={busy || geo === 'locating'}
                  className="h-9 shrink-0 rounded-md bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
                  {geo === 'locating' || busy ? 'Locating…' : 'Enable'}
                </button>
              </div>
              {geo !== 'idle' && geoMsg && (
                <p className="mt-2 text-xs text-warning">{geoMsg}</p>
              )}
            </div>

            {/* Option 2 — share with a friend */}
            <button onClick={shareAddress}
              className="flex items-center gap-3 rounded-md border border-line bg-white p-3.5 text-left hover:border-brand">
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[#e7f6ec]">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#128c4b" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden><path d="M21 11.5a8.5 8.5 0 0 1-8.5 8.5c-1.5 0-3-.4-4.2-1.1L3 20l1.1-5.3A8.5 8.5 0 1 1 21 11.5z"/><path d="M8.5 12h7M8.5 15.5h4.5"/></svg>
              </span>
              <span className="min-w-0 flex-1">
                <span className="block text-sm font-semibold">Request address from a friend</span>
                <span className="block text-xs text-muted">Share a link to set or confirm a delivery address</span>
              </span>
            </button>

            {/* Saved addresses */}
            {isAuthed && shownAddresses.length > 0 && (
              <div>
                <div className="mb-1.5 mt-2 flex items-center justify-between">
                  <p className="text-[11px] font-semibold uppercase tracking-wide text-muted">Saved addresses</p>
                  {addresses.length > shownAddresses.length && (
                    <button onClick={goAddresses} className="text-xs font-medium text-brand hover:underline">See all</button>
                  )}
                </div>
                <div className="flex flex-col gap-2">
                  {shownAddresses.map((a) => (
                    <button key={a.id} onClick={() => pickAddress(a)} disabled={busy}
                      className={`rounded-md border p-3 text-left ${location?.addressId === a.id ? 'border-brand bg-brand-soft' : 'border-line bg-white hover:border-brand'} disabled:opacity-50`}>
                      <span className="flex items-center gap-2">
                        <span className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${LABEL_STYLES[a.label] || LABEL_STYLES.Other}`}>
                          {a.label || 'Other'}
                        </span>
                        {a.isDefault && <span className="text-[10px] font-semibold text-muted">Default</span>}
                      </span>
                      <span className="mt-1 block truncate text-sm font-medium">{joinAddr([a.line1, a.area]) || a.city}</span>
                      <span className="block truncate text-xs text-ink-soft">{joinAddr([a.area, a.city, a.pincode])}</span>
                    </button>
                  ))}
                </div>
              </div>
            )}

            {/* Select on map */}
            <button onClick={() => setMapOpen((v) => !v)}
              className="flex items-center gap-3 rounded-md border border-line bg-white p-3.5 text-left hover:border-brand">
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-brand-soft">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#1b7a43" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden><path d="M9 4 3 6v14l6-2 6 2 6-2V4l-6 2-6-2z"/><path d="M9 4v14M15 6v14"/></svg>
              </span>
              <span className="min-w-0 flex-1">
                <span className="block text-sm font-semibold">{mapOpen ? 'Hide map' : 'Select on map'}</span>
                <span className="block text-xs text-muted">Pin your exact delivery spot</span>
              </span>
            </button>

            {mapOpen && (
              <div className="rounded-md border border-line bg-white p-3">
                <Suspense fallback={mapFallback}>
                  <MapPicker busy={busy}
                    initial={location?.latitude != null && location?.longitude != null
                      ? { lat: location.latitude, lng: location.longitude } : undefined}
                    onConfirm={({ latitude, longitude, address }) => discoverByCoords(latitude, longitude, address)} />
                </Suspense>
              </div>
            )}

            {/* Search */}
            <button onClick={goSearch}
              className="mt-1 flex items-center gap-3 rounded-md border border-line bg-white p-3.5 text-left hover:border-brand">
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-accent-soft">
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#b45309" strokeWidth="1.8" strokeLinecap="round" aria-hidden><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>
              </span>
              <span className="min-w-0 flex-1">
                <span className="block text-sm font-semibold">Search your Location</span>
                <span className="block text-xs text-muted">Area, street, landmark or PIN code</span>
              </span>
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
