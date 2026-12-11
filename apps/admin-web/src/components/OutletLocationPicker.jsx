import { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';

import { Modal, inputCls } from './ui.jsx';
import { searchPlaces, resultLabel, GeocodeError, GEOCODE_MESSAGES } from '../lib/geocode.js';
import { MapLayerToggle, applyLeafletBaseLayers } from '../lib/mapConfig.jsx';

const INDIA = [22.5937, 78.9629];

const pinIcon = L.divIcon({
  className: 'f2c-location-pin',
  html: '<span style="display:block;width:18px;height:18px;border-radius:50% 50% 50% 0;transform:rotate(-45deg);background:#b45309;border:3px solid #fff;box-shadow:0 2px 6px rgba(0,0,0,.45)"></span>',
  iconSize: [18, 18],
  iconAnchor: [9, 16],
});

function validCoord(lat, lng) {
  const la = Number(lat), ln = Number(lng);
  return Number.isFinite(la) && Number.isFinite(ln)
    && la >= -90 && la <= 90 && ln >= -180 && ln <= 180
    ? { lat: la, lng: ln }
    : null;
}

function PickerBody({ initial, onConfirm, onClose }) {
  const mapEl = useRef(null);
  const mapRef = useRef(null);
  const markerRef = useRef(null);
  const baseLayersRef = useRef([]);
  const [mapLayer, setMapLayer] = useState('street');
  const [pos, setPos] = useState(() => validCoord(initial?.latitude, initial?.longitude));
  const [query, setQuery] = useState('');
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState(null);
  const [initialInvalid, setInitialInvalid] = useState(
    initial?.latitude != null && initial?.longitude != null
      && !validCoord(initial.latitude, initial.longitude));

  const setMarker = (p, map) => {
    if (!markerRef.current) {
      markerRef.current = L.marker([p.lat, p.lng], { icon: pinIcon, draggable: true }).addTo(map);
      markerRef.current.on('dragend', () => {
        const ll = markerRef.current.getLatLng();
        setPos(validCoord(ll.lat, ll.lng));
      });
    } else {
      markerRef.current.setLatLng([p.lat, p.lng]);
    }
  };

  // init map once — the Modal only mounts this body while open
  useEffect(() => {
    if (!mapEl.current || mapRef.current) return undefined;
    const start = pos ? [pos.lat, pos.lng] : INDIA;
    const map = L.map(mapEl.current).setView(start, pos ? 17 : 5);
    applyLeafletBaseLayers(L, map, mapLayer, baseLayersRef);
    if (pos) setMarker(pos, map);
    map.on('click', (e) => {
      const p = validCoord(e.latlng.lat, e.latlng.lng);
      if (!p) return;
      setPos(p);
      setMarker(p, map);
    });
    mapRef.current = map;
    // The modal animates in; Leaflet measures the container before it has
    // its final size and renders tiles/markers in the wrong place without
    // an explicit invalidateSize once layout settles.
    const t1 = requestAnimationFrame(() => map.invalidateSize());
    const t2 = setTimeout(() => map.invalidateSize(), 150);
    return () => {
      cancelAnimationFrame(t1);
      clearTimeout(t2);
      map.remove();
      mapRef.current = null;
      markerRef.current = null;
      baseLayersRef.current = [];
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!mapRef.current) return;
    applyLeafletBaseLayers(L, mapRef.current, mapLayer, baseLayersRef);
  }, [mapLayer]);

  async function runSearch(e) {
    e?.preventDefault();
    const q = query.trim();
    if (!q) return;
    setSearching(true);
    setErr(null);
    try {
      const found = await searchPlaces(q);
      setResults(found);
      if (found.length === 0) setErr('No places found for that search — pan and zoom or click the map instead.');
    } catch (ex) {
      setErr(ex instanceof GeocodeError ? GEOCODE_MESSAGES[ex.kind] : GEOCODE_MESSAGES.invalid);
    } finally {
      setSearching(false);
    }
  }

  function pickResult(r) {
    const p = validCoord(r.lat, r.lon);
    if (!p) return;
    setPos(p);
    setResults([]);
    setQuery(resultLabel(r));
    const map = mapRef.current;
    if (map) {
      map.flyTo([p.lat, p.lng], 17, { duration: 0.6 });
      setMarker(p, map);
    }
  }

  async function confirm() {
    if (!pos) return;
    setBusy(true);
    setErr(null);
    try {
      await onConfirm(pos.lat, pos.lng);
      onClose();
    } catch (e2) {
      setErr(e2?.message || 'Could not save the location.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="flex flex-col gap-3">
      {initialInvalid && (
        <p className="rounded-md bg-amber-50 px-3 py-2 text-sm text-amber-800">
          The saved coordinates are invalid and were ignored — position the pin manually.
        </p>
      )}
      <form onSubmit={runSearch} className="flex gap-2">
        <input
          className={inputCls()}
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Search address or place (e.g. HSR Layout, Bengaluru)"
        />
        <button type="submit" className="btn-secondary shrink-0" disabled={searching || !query.trim()}>
          {searching ? 'Searching…' : 'Search'}
        </button>
      </form>
      {results.length > 0 && (
        <ul className="max-h-36 overflow-y-auto rounded-md border border-line">
          {results.map((r) => (
            <li key={r.place_id}>
              <button type="button" onClick={() => pickResult(r)}
                className="w-full px-3 py-2 text-left text-sm hover:bg-neutral-soft">
                {resultLabel(r)}
              </button>
            </li>
          ))}
        </ul>
      )}

      <div className="relative h-[380px] w-full overflow-hidden rounded-md border border-line">
        <div ref={mapEl} className="h-full w-full" />
        <MapLayerToggle value={mapLayer} onChange={setMapLayer} />
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-sm text-ink-soft">
          {pos
            ? <>Location: <span className="font-mono text-xs">{pos.lat.toFixed(6)}, {pos.lng.toFixed(6)}</span></>
            : 'No location selected — search, pan, or click the map to place the marker.'}
        </p>
        <p className="text-xs text-muted">Drag the marker or click the map to position it at the shop entrance.</p>
      </div>
      {err && <p className="text-sm text-danger">{err}</p>}

      <div className="flex justify-end gap-2">
        <button type="button" className="btn-secondary" onClick={onClose} disabled={busy}>Cancel</button>
        <button type="button" className="btn-primary" onClick={confirm} disabled={busy || !pos}>
          {busy ? 'Saving…' : 'Confirm location'}
        </button>
      </div>
    </div>
  );
}

/**
 * Manual outlet location picker: address search, pan/zoom, draggable marker,
 * click-to-place and explicit confirmation. Coordinates returned here are
 * confirmed server-side via PUT /admin/stores/{id}/location. Opening the
 * picker only stages temporary coordinates — nothing is saved until
 * Confirm location succeeds.
 */
export default function OutletLocationPicker({ open, onClose, onConfirm, initial, title = 'Set store location' }) {
  return (
    <Modal open={open} onClose={onClose} title={title} wide>
      {open && <PickerBody initial={initial} onConfirm={onConfirm} onClose={onClose} />}
    </Modal>
  );
}
