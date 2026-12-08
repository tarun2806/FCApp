import { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';

const NOMINATIM = 'https://nominatim.openstreetmap.org';
const BENGALURU = [12.9716, 77.5946];

const pinIcon = L.divIcon({
  className: 'f2c-pin',
  html: '<span style="display:block;width:18px;height:18px;margin:0 auto;border-radius:50% 50% 50% 0;transform:rotate(-45deg);background:#1b7a43;border:3px solid #fff;box-shadow:0 2px 6px rgba(0,0,0,.35)"></span>',
  iconSize: [18, 18],
  iconAnchor: [9, 18],
});

async function searchNominatim(q) {
  const url = `${NOMINATIM}/search?format=jsonv2&countrycodes=in&limit=5&addressdetails=1&q=${encodeURIComponent(q)}`;
  const res = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!res.ok) return [];
  return res.json();
}

async function reverseNominatim(lat, lng) {
  const url = `${NOMINATIM}/reverse?format=jsonv2&addressdetails=1&zoom=18&lat=${lat}&lon=${lng}`;
  const res = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!res.ok) return null;
  const data = await res.json();
  return data?.display_name || null;
}

function resultLabel(r) {
  const a = r.address || {};
  return [a.road || a.pedestrian || a.suburb, a.city || a.town || a.village || a.county,
    a.state, a.postcode].filter(Boolean).join(', ') || r.display_name;
}

/**
 * Interactive delivery-location picker on Leaflet + OpenStreetMap.
 * Click/drag the pin or search an address; onConfirm returns
 * { latitude, longitude, address } for /store-discovery.
 * Provider-agnostic seam: swap Nominatim/tiles for Google later via env.
 */
export default function MapPicker({ initial, onConfirm, busy = false, confirmLabel = 'Confirm this location' }) {
  const mapEl = useRef(null);
  const mapRef = useRef(null);
  const markerRef = useRef(null);
  const [point, setPoint] = useState(initial || null); // {lat,lng}
  const [address, setAddress] = useState('');
  const [geocoding, setGeocoding] = useState(false);
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);

  // init map once
  useEffect(() => {
    if (mapRef.current || !mapEl.current) return undefined;
    const start = point || { lat: BENGALURU[0], lng: BENGALURU[1] };
    const map = L.map(mapEl.current, { zoomControl: true }).setView([start.lat, start.lng], 13);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(map);
    mapRef.current = map;
    const marker = L.marker([start.lat, start.lng], { draggable: true, icon: pinIcon }).addTo(map);
    markerRef.current = marker;
    marker.on('dragend', () => {
      const p = marker.getLatLng();
      setPoint({ lat: p.lat, lng: p.lng });
      reverseAndSet(p.lat, p.lng);
    });
    map.on('click', (e) => {
      marker.setLatLng(e.latlng);
      setPoint({ lat: e.latlng.lat, lng: e.latlng.lng });
      reverseAndSet(e.latlng.lat, e.latlng.lng);
    });
    if (point) reverseAndSet(start.lat, start.lng);
    // eslint-disable-next-line react-hooks/exhaustive-deps
    return () => { map.remove(); mapRef.current = null; markerRef.current = null; };
  }, []);

  // external initial-point changes (e.g. GPS fix)
  useEffect(() => {
    if (!point || !mapRef.current || !markerRef.current) return;
    mapRef.current.setView([point.lat, point.lng], Math.max(mapRef.current.getZoom(), 15));
    markerRef.current.setLatLng([point.lat, point.lng]);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [point?.lat, point?.lng]);

  const reverseAndSet = async (lat, lng) => {
    setGeocoding(true);
    try {
      const name = await reverseNominatim(lat, lng);
      setAddress(name || `${lat.toFixed(5)}, ${lng.toFixed(5)}`);
    } catch {
      setAddress(`${lat.toFixed(5)}, ${lng.toFixed(5)}`);
    } finally {
      setGeocoding(false);
    }
  };

  // debounced search
  useEffect(() => {
    const q = query.trim();
    if (q.length < 3) { setResults([]); return undefined; }
    const t = setTimeout(async () => {
      setSearching(true);
      try { setResults(await searchNominatim(q)); }
      catch { setResults([]); }
      finally { setSearching(false); }
    }, 450);
    return () => clearTimeout(t);
  }, [query]);

  const pickResult = (r) => {
    const lat = parseFloat(r.lat), lng = parseFloat(r.lon);
    setPoint({ lat, lng });
    setQuery(''); setResults([]);
    setAddress(resultLabel(r));
    if (mapRef.current) mapRef.current.setView([lat, lng], 16);
  };

  const [geoError, setGeoError] = useState('');

  const useDeviceLocation = () => {
    setGeoError('');
    if (!navigator.geolocation) { setGeoError('Location is not supported by this browser.'); return; }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = pos.coords.latitude, lng = pos.coords.longitude;
        setPoint({ lat, lng });
        reverseAndSet(lat, lng);
      },
      (err) => {
        setGeoError(err?.code === 1
          ? 'Location permission was declined — search or tap the map instead.'
          : 'Could not detect your location — search or tap the map instead.');
      },
      { timeout: 10000 },
    );
  };

  return (
    <div className="flex flex-col gap-2">
      <div className="relative">
        <input
          className="h-11 w-full rounded-md border border-line bg-white px-3 text-sm outline-none focus:border-brand"
          placeholder="Search area, street, landmark or PIN code"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          aria-label="Search location"
        />
        {results.length > 0 && (
          <ul className="absolute inset-x-0 top-full z-[500] mt-1 max-h-56 overflow-y-auto rounded-md border border-line bg-white shadow-pop">
            {results.map((r) => (
              <li key={r.place_id}>
                <button type="button" onClick={() => pickResult(r)}
                  className="block w-full px-3 py-2 text-left text-sm hover:bg-brand-soft">
                  {resultLabel(r)}
                </button>
              </li>
            ))}
          </ul>
        )}
        {searching && <p className="absolute right-3 top-3 text-xs text-muted">Searching…</p>}
      </div>

      <div ref={mapEl} className="h-64 w-full overflow-hidden rounded-md border border-line sm:h-80" />

      <div className="flex items-center justify-between gap-2">
        <button type="button" onClick={useDeviceLocation}
          className="text-sm font-medium text-brand hover:underline">
          Use my current location
        </button>
        <span className="text-xs text-muted">{geocoding ? 'Reading address…' : 'Tap the map or drag the pin'}</span>
      </div>
      {geoError && <p className="text-xs text-warning">{geoError}</p>}

      {address && (
        <p className="rounded-md bg-canvas px-3 py-2 text-sm text-ink">
          <span className="font-medium">Selected: </span>{address}
        </p>
      )}

      <button type="button" disabled={!point || busy} onClick={() => onConfirm?.({ latitude: point.lat, longitude: point.lng, address })}
        className="h-11 w-full rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
        {busy ? 'Checking delivery…' : confirmLabel}
      </button>
    </div>
  );
}
