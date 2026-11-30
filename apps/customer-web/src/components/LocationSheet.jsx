import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';

/** Mobile bottom-sheet location picker: GPS, saved addresses, manual entry. */
export default function LocationSheet({ open, onClose }) {
  const { isAuthed, location, setLocation, setAddressId } = useAuth();
  const { refreshContext } = useCart();
  const toast = useToast();
  const navigate = useNavigate();
  const [addresses, setAddresses] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!open) return;
    setError('');
    if (isAuthed) {
      api('/addresses', { auth: true }).then((r) => setAddresses(r.content || r || [])).catch(() => setAddresses([]));
    }
  }, [open, isAuthed]);

  if (!open) return null;

  const discoverByCoords = async (lat, lng) => {
    setBusy(true); setError('');
    try {
      const res = await api('/store-discovery', { method: 'POST', auth: isAuthed, body: { latitude: lat, longitude: lng } });
      if (res.serviceable && res.recommendedStoreId) {
        const outlet = res.outlets.find((o) => o.storeId === res.recommendedStoreId) || res.outlets[0];
        setLocation({ storeId: outlet.storeId, outletName: outlet.name, label: outlet.area || outlet.name, latitude: lat, longitude: lng });
        await refreshContext();
        toast.toast(`Delivering from ${outlet.name}`);
        onClose();
      } else {
        setError("We don't deliver to this location yet.");
      }
    } catch (e) { setError(e.message || 'Could not detect outlets.'); }
    finally { setBusy(false); }
  };

  const useGps = () => {
    if (!navigator.geolocation) { setError('Location is not supported here — enter an address instead.'); return; }
    setBusy(true); setError('');
    navigator.geolocation.getCurrentPosition(
      (pos) => discoverByCoords(pos.coords.latitude, pos.coords.longitude),
      () => { setBusy(false); setError('Location access was declined — enter an address instead.'); },
      { timeout: 10000 },
    );
  };

  const pickAddress = async (addr) => {
    setBusy(true); setError('');
    try {
      setAddressId?.(addr.id);
      const res = await api('/store-discovery', { method: 'POST', auth: true, body: { addressId: addr.id } });
      if (res.serviceable && res.recommendedStoreId) {
        const outlet = res.outlets.find((o) => o.storeId === res.recommendedStoreId) || res.outlets[0];
        setLocation({ storeId: outlet.storeId, outletName: outlet.name, label: addr.area || addr.line1 || outlet.name, addressId: addr.id });
        await refreshContext();
        toast.toast(`Delivering from ${outlet.name}`);
        onClose();
      } else {
        setError("We don't deliver to this address yet.");
      }
    } catch (e) { setError(e.message || 'Could not check this address.'); }
    finally { setBusy(false); }
  };

  const goManual = () => { onClose(); navigate('/location'); };

  return (
    <div className="fixed inset-0 z-[60] md:hidden" role="dialog" aria-modal="true" aria-label="Delivery location">
      <button className="absolute inset-0 bg-black/40" onClick={onClose} aria-label="Close" />
      <div className="absolute inset-x-0 bottom-0 max-h-[80vh] overflow-y-auto rounded-t-2xl bg-white pb-[env(safe-area-inset-bottom)]">
        <div className="mx-auto mt-2 h-1 w-10 rounded-full bg-line" />
        <div className="flex items-center justify-between px-4 pb-2 pt-3">
          <h2 className="text-base font-bold">Delivery location</h2>
          <button onClick={onClose} className="flex h-8 w-8 items-center justify-center rounded-full text-muted hover:bg-brand-soft" aria-label="Close">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M6 6l12 12M18 6 6 18"/></svg>
          </button>
        </div>

        {location?.label && (
          <p className="mx-4 mb-3 rounded-md bg-brand-soft px-3 py-2 text-xs text-brand-dark">
            Currently delivering to <strong>{location.label}</strong>
          </p>
        )}
        {error && <p className="mx-4 mb-3 rounded-md bg-danger-soft px-3 py-2 text-xs text-danger">{error}</p>}

        <div className="flex flex-col gap-2 px-4 pb-4">
          <button onClick={useGps} disabled={busy}
            className="flex items-center gap-3 rounded-md border border-line bg-white p-3.5 text-left hover:border-brand disabled:opacity-50">
            <span className="flex h-10 w-10 items-center justify-center rounded-full bg-brand-soft text-lg">📍</span>
            <span>
              <span className="block text-sm font-semibold">{busy ? 'Checking…' : 'Use current location'}</span>
              <span className="block text-xs text-muted">Find the nearest serving outlet</span>
            </span>
          </button>

          {isAuthed && addresses.length > 0 && (
            <div>
              <p className="mb-1.5 mt-2 text-[11px] font-semibold uppercase tracking-wide text-muted">Saved addresses</p>
              <div className="flex flex-col gap-2">
                {addresses.map((a) => (
                  <button key={a.id} onClick={() => pickAddress(a)} disabled={busy}
                    className={`rounded-md border p-3 text-left ${location?.addressId === a.id ? 'border-brand bg-brand-soft' : 'border-line bg-white hover:border-brand'} disabled:opacity-50`}>
                    <span className="block text-sm font-semibold">{a.label || 'Address'}{a.isDefault ? ' · Default' : ''}</span>
                    <span className="block truncate text-xs text-ink-soft">{[a.line1, a.area, a.city].filter(Boolean).join(', ')}</span>
                  </button>
                ))}
              </div>
            </div>
          )}

          <button onClick={goManual}
            className="flex items-center gap-3 rounded-md border border-line bg-white p-3.5 text-left hover:border-brand">
            <span className="flex h-10 w-10 items-center justify-center rounded-full bg-accent-soft text-lg">✏️</span>
            <span>
              <span className="block text-sm font-semibold">Enter address manually</span>
              <span className="block text-xs text-muted">Pincode, area or full address</span>
            </span>
          </button>
        </div>
      </div>
    </div>
  );
}
