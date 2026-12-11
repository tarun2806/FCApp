const CARTO_API_KEY = import.meta.env.VITE_CARTO_API_KEY || '';
const CARTO_QUERY = CARTO_API_KEY ? `?key=${encodeURIComponent(CARTO_API_KEY)}` : '';

export const CARTO_VOYAGER_URL =
  `https://basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png${CARTO_QUERY}`;

export const CARTO_LABELS_URL =
  `https://basemaps.cartocdn.com/rastertiles/voyager_only_labels/{z}/{x}/{y}{r}.png${CARTO_QUERY}`;

export const ESRI_STREET_URL =
  'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}';

export const ESRI_SATELLITE_URL =
  'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}';

export const ESRI_TRANSPORT_URL =
  'https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}';

export const ESRI_LABELS_URL =
  'https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}';

/**
 * Swap Leaflet base tile layers between CARTO Voyager (when VITE_CARTO_API_KEY
 * is set, falling back to Esri World Street Map) and Esri Satellite + labels.
 * Uses maxNativeZoom so zooming past native tile zoom scales cleanly instead of
 * showing "Map data not yet available".
 */
export function applyLeafletBaseLayers(L, map, mode, prevLayersRef) {
  if (!map) return;
  for (const layer of prevLayersRef.current || []) {
    map.removeLayer?.(layer);
  }
  const next = [];
  if (mode === 'satellite') {
    next.push(
      L.tileLayer(ESRI_SATELLITE_URL, {
        maxNativeZoom: 17,
        maxZoom: 20,
        attribution: 'Tiles &copy; Esri &mdash; Source: Esri, Maxar, Earthstar Geographics',
      }).addTo(map),
    );
    if (CARTO_API_KEY) {
      next.push(
        L.tileLayer(CARTO_LABELS_URL, {
          maxNativeZoom: 18,
          maxZoom: 20,
          attribution: '&copy; OpenStreetMap contributors &copy; CARTO',
        }).addTo(map),
      );
    } else {
      next.push(
        L.tileLayer(ESRI_TRANSPORT_URL, {
          maxNativeZoom: 17,
          maxZoom: 20,
          attribution: 'Tiles &copy; Esri',
        }).addTo(map),
      );
      next.push(
        L.tileLayer(ESRI_LABELS_URL, {
          maxNativeZoom: 17,
          maxZoom: 20,
          attribution: 'Tiles &copy; Esri',
        }).addTo(map),
      );
    }
  } else if (CARTO_API_KEY) {
    next.push(
      L.tileLayer(CARTO_VOYAGER_URL, {
        maxNativeZoom: 18,
        maxZoom: 20,
        attribution: '&copy; OpenStreetMap contributors &copy; CARTO',
      }).addTo(map),
    );
  } else {
    next.push(
      L.tileLayer(ESRI_STREET_URL, {
        maxNativeZoom: 17,
        maxZoom: 20,
        attribution: 'Tiles &copy; Esri',
      }).addTo(map),
    );
  }
  prevLayersRef.current = next;
}

/** Segmented Map / Satellite toggle pill overlaid on the map canvas. */
export function MapLayerToggle({ value, onChange }) {
  return (
    <div
      className="absolute right-2.5 top-2.5 z-[400] inline-flex overflow-hidden rounded-lg border border-black/15 bg-white/95 p-0.5 text-xs font-semibold shadow-sm backdrop-blur"
      role="group"
      aria-label="Map style"
    >
      <button
        type="button"
        onClick={() => onChange('street')}
        className={`rounded-md px-2.5 py-1 transition ${
          value === 'street' ? 'bg-brand text-white' : 'text-ink-soft hover:text-ink'
        }`}
      >
        Map
      </button>
      <button
        type="button"
        onClick={() => onChange('satellite')}
        className={`rounded-md px-2.5 py-1 transition ${
          value === 'satellite' ? 'bg-brand text-white' : 'text-ink-soft hover:text-ink'
        }`}
      >
        Satellite
      </button>
    </div>
  );
}
