import { useCallback, useEffect, useRef, useState } from 'react';
import { Map, Marker } from 'maplibre-gl';
import 'maplibre-gl/dist/maplibre-gl.css';

import { searchAddresses, reverseGeocode, resultLabel } from '../lib/geocode.js';
import { requestCurrentPosition } from '../lib/geo.js';
import {
  MAP_STYLE_URL, SATELLITE_MAP_STYLE, DEFAULT_CENTER, DEFAULT_ZOOM, PIN_ZOOM, prefersReducedMotion,
} from '../lib/mapConfig.js';

function pinElement() {
  const el = document.createElement('div');
  el.className = 'f2c-map-pin';
  el.innerHTML = '<span class="f2c-map-pin__dot"></span>';
  return el;
}

/**
 * Interactive delivery-location picker on MapLibre GL + configurable vector
 * tiles (default OpenFreeMap — keyless, commercially permitted; swap the
 * style via VITE_MAP_STYLE_URL without touching this component).
 *
 * Contract (asserted by tests): onConfirm receives
 * { latitude, longitude, address, geo } — the single-source payload for
 * /store-discovery plus the reverse-geocode details used to prefill the
 * manual address form. Reverse geocoding is debounced and stale-guarded;
 * a failed or inconclusive reverse leaves the exact coordinates
 * confirmable and geo null.
 */
export default function MapPicker({ initial, onConfirm, busy = false, confirmLabel = 'Confirm this location' }) {
  const mapEl = useRef(null);
  const mapRef = useRef(null);
  const markerRef = useRef(null);
  const reverseSeq = useRef(0);
  const searchSeq = useRef(0);
  const skipReverse = useRef(false);

  const [point, setPoint] = useState(initial || null); // {lat,lng}
  const [address, setAddress] = useState('');
  const [geo, setGeo] = useState(null); // last reverse-geocode result {label, locality, city, state, pincode, resolved}
  const [reverseState, setReverseState] = useState('idle'); // idle | loading | unresolved
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);
  const [searchError, setSearchError] = useState('');
  const [geoError, setGeoError] = useState('');
  const [locating, setLocating] = useState(false);
  const [mapLayer, setMapLayer] = useState('street');
  const styleInitialized = useRef(false);

  /** Single entry point for moving the pin (click, drag, search, GPS). */
  const place = useCallback((lat, lng, { fly = true, zoom, address: known } = {}) => {
    setPoint({ lat, lng });
    markerRef.current?.setLngLat([lng, lat]);
    if (known != null) {
      skipReverse.current = true;
      setAddress(known);
      setGeo({ label: known });
      setReverseState('idle');
    } else {
      skipReverse.current = false;
      setGeo(null);
    }
    const map = mapRef.current;
    if (map && fly) {
      const target = { center: [lng, lat], zoom: zoom ?? Math.max(map.getZoom(), 15) };
      if (prefersReducedMotion()) map.jumpTo(target);
      else map.flyTo({ ...target, duration: 600, essential: true });
    }
  }, []);

  // init map once
  useEffect(() => {
    if (mapRef.current || !mapEl.current) return undefined;
    const start = initial || DEFAULT_CENTER;
    const map = new Map({
      container: mapEl.current,
      style: MAP_STYLE_URL,
      center: [start.lng, start.lat],
      zoom: initial ? PIN_ZOOM : DEFAULT_ZOOM,
      attributionControl: { compact: false },
    });
    mapRef.current = map;
    const marker = new Marker({ draggable: true, anchor: 'bottom', element: pinElement() })
      .setLngLat([start.lng, start.lat])
      .addTo(map);
    markerRef.current = marker;
    marker.on('dragend', () => {
      const p = marker.getLngLat();
      place(p.lat, p.lng, { fly: false });
    });
    map.on('click', (e) => place(e.lngLat.lat, e.lngLat.lng, { fly: false }));
    return () => {
      map.remove();
      mapRef.current = null;
      markerRef.current = null;
      styleInitialized.current = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!styleInitialized.current) {
      styleInitialized.current = true;
      return;
    }
    mapRef.current?.setStyle?.(mapLayer === 'satellite' ? SATELLITE_MAP_STYLE : MAP_STYLE_URL);
  }, [mapLayer]);

  // debounced reverse geocoding for the current pin (stale-guarded)
  useEffect(() => {
    if (!point) return undefined;
    if (skipReverse.current) {
      skipReverse.current = false;
      return undefined;
    }
    const seq = ++reverseSeq.current;
    setReverseState('loading');
    const t = setTimeout(async () => {
      const res = await reverseGeocode(point.lat, point.lng);
      if (seq !== reverseSeq.current) return; // superseded by a newer pin move
      if (res?.label && res.resolved !== false) {
        setAddress(res.label);
        setReverseState('idle');
      } else {
        // Provider had no address text (or failed) — coordinates remain
        // valid; the customer may still confirm this exact point.
        setAddress('');
        setReverseState('unresolved');
      }
      // Keep whatever structured fields the provider did return (partial
      // locality/pincode still prefill the manual form) — null on failure.
      setGeo(res && (res.label || res.locality || res.city || res.pincode) ? res : null);
    }, 400);
    return () => clearTimeout(t);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [point?.lat, point?.lng]);

  // debounced address search (stale-guarded; distinct error state)
  useEffect(() => {
    const q = query.trim();
    if (q.length < 3) {
      setResults([]);
      setSearchError('');
      return undefined;
    }
    const seq = ++searchSeq.current;
    const t = setTimeout(async () => {
      setSearching(true);
      setSearchError('');
      try {
        const res = await searchAddresses(q, point ? { lat: point.lat, lng: point.lng } : {});
        if (seq !== searchSeq.current) return;
        setResults(res?.results || []);
      } catch (e) {
        if (seq !== searchSeq.current) return;
        setResults([]);
        setSearchError(e?.code === 'OFFLINE'
          ? 'You appear to be offline — check your connection.'
          : 'Address search is unavailable right now. Try again, use your current location, or drop a pin on the map.');
      } finally {
        if (seq === searchSeq.current) setSearching(false);
      }
    }, 400);
    return () => clearTimeout(t);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [query]);

  const pickResult = (r) => {
    const lat = Number(r.latitude), lng = Number(r.longitude);
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) return;
    place(lat, lng, { fly: true, zoom: PIN_ZOOM, address: resultLabel(r) });
    setQuery('');
    setResults([]);
    setSearchError('');
  };

  const useDeviceLocation = async () => {
    setGeoError('');
    setLocating(true);
    try {
      const pos = await requestCurrentPosition();
      if (pos.status === 'ok') {
        place(pos.latitude, pos.longitude, { fly: true, zoom: Math.max(PIN_ZOOM - 1, 15) });
      } else {
        setGeoError(pos.message || 'Could not detect your location — search or tap the map instead.');
      }
    } finally {
      setLocating(false);
    }
  };

  const summary = address
    || (reverseState === 'loading' ? 'Reading address…' : '');
  const unresolved = !address && (reverseState === 'unresolved' || reverseState === 'loading');

  return (
    <div className="flex flex-col gap-2">
      <div className="relative">
        <span className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted" aria-hidden="true">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><circle cx="11" cy="11" r="7" /><path d="m21 21-4.3-4.3" /></svg>
        </span>
        <input
          className="h-11 w-full rounded-md border border-line bg-white pl-9 pr-9 text-sm outline-none focus:border-brand"
          placeholder="Search area, street, landmark or PIN code"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          aria-label="Search location"
        />
        {query && (
          <button type="button" aria-label="Clear search" onClick={() => { setQuery(''); setResults([]); setSearchError(''); }}
            className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-muted hover:text-ink">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><path d="M18 6 6 18M6 6l12 12" /></svg>
          </button>
        )}
        {searching && <p className="absolute right-9 top-3 text-xs text-muted" role="status">Searching…</p>}
        {results.length > 0 && (
          <ul className="absolute inset-x-0 top-full z-[500] mt-1 max-h-56 overflow-y-auto rounded-md border border-line bg-white shadow-pop">
            {results.map((r) => (
              <li key={r.id || r.label}>
                <button type="button" onClick={() => pickResult(r)}
                  className="block w-full px-3 py-2 text-left text-sm hover:bg-brand-soft">
                  <span className="block font-medium text-ink">{resultLabel(r)}</span>
                  {[r.locality, r.city, r.state].filter(Boolean).join(', ') && (
                    <span className="block text-xs text-muted">{[r.locality, r.city, r.state].filter(Boolean).join(', ')}</span>
                  )}
                </button>
              </li>
            ))}
          </ul>
        )}
        {searchError && <p className="mt-1 text-xs text-warning" role="alert">{searchError}</p>}
        {!searchError && query.trim().length >= 3 && !searching && results.length === 0 && (
          <p className="mt-1 text-xs text-muted">No results — try a landmark or PIN code.</p>
        )}
      </div>

      <div className="relative h-72 w-full overflow-hidden rounded-md border border-line sm:h-96">
        <div ref={mapEl} className="h-full w-full" />
        <div
          className="absolute right-2.5 top-2.5 z-10 inline-flex overflow-hidden rounded-lg border border-black/15 bg-white/95 p-0.5 text-xs font-semibold shadow-sm backdrop-blur"
          role="group"
          aria-label="Map style"
        >
          <button
            type="button"
            onClick={() => setMapLayer('street')}
            className={`rounded-md px-2.5 py-1 transition ${
              mapLayer === 'street' ? 'bg-brand text-white' : 'text-ink-soft hover:text-ink'
            }`}
          >
            Map
          </button>
          <button
            type="button"
            onClick={() => setMapLayer('satellite')}
            className={`rounded-md px-2.5 py-1 transition ${
              mapLayer === 'satellite' ? 'bg-brand text-white' : 'text-ink-soft hover:text-ink'
            }`}
          >
            Satellite
          </button>
        </div>
      </div>

      <div className="flex items-center justify-between gap-2">
        <button type="button" onClick={useDeviceLocation} disabled={locating}
          className="text-sm font-medium text-brand hover:underline disabled:opacity-50">
          {locating ? 'Locating…' : 'Use my current location'}
        </button>
        <span className="text-xs text-muted" role="status">
          {reverseState === 'loading' ? 'Reading address…' : 'Move the map or drag the pin'}
        </span>
      </div>
      {geoError && <p className="text-xs text-warning" role="alert">{geoError}</p>}

      <div className="rounded-md bg-canvas px-3 py-2 text-sm text-ink" aria-live="polite">
        <span className="font-medium">Selected: </span>
        {summary || (point ? `${point.lat.toFixed(5)}, ${point.lng.toFixed(5)}` : 'tap the map to place a pin')}
        {unresolved && point && (
          <span className="mt-0.5 block text-xs text-warning">
            We couldn't read an address here — confirm these coordinates or type the address manually.
          </span>
        )}
      </div>

      <button type="button" disabled={!point || busy} onClick={() => onConfirm?.({ latitude: point.lat, longitude: point.lng, address, geo })}
        className="h-11 w-full rounded-md bg-brand font-semibold text-white hover:bg-brand-dark disabled:opacity-50">
        {busy ? 'Checking delivery…' : confirmLabel}
      </button>
    </div>
  );
}
