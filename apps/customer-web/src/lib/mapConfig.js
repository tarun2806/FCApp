/**
 * Map rendering configuration (Phase 5 — provider abstraction).
 *
 * Default: MapLibre GL JS + OpenFreeMap vector tiles (keyless, commercial
 * use permitted, $0 — see docs/location-experience/map-provider-comparison.md).
 * The style URL is env-swappable: point VITE_MAP_STYLE_URL at MapTiler /
 * Google / a self-hosted style without touching the picker component.
 * Attribution comes from the style itself (MapLibre renders it).
 */
const CARTO_API_KEY = import.meta.env.VITE_CARTO_API_KEY || '';
const CARTO_QUERY = CARTO_API_KEY ? `?key=${encodeURIComponent(CARTO_API_KEY)}` : '';

export const MAP_STYLE_URL =
  import.meta.env.VITE_MAP_STYLE_URL
  || (CARTO_API_KEY
    ? `https://basemaps.cartocdn.com/gl/voyager-gl-style/style.json${CARTO_QUERY}`
    : 'https://tiles.openfreemap.org/styles/liberty');

export const SATELLITE_MAP_STYLE = {
  version: 8,
  sources: {
    'esri-satellite': {
      type: 'raster',
      tiles: ['https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}'],
      tileSize: 256,
      maxzoom: 17,
      attribution: 'Tiles © Esri — Esri, Maxar, Earthstar Geographics',
    },
    ...(CARTO_API_KEY
      ? {
          'carto-labels': {
            type: 'raster',
            tiles: [`https://basemaps.cartocdn.com/rastertiles/voyager_only_labels/{z}/{x}/{y}@2x.png${CARTO_QUERY}`],
            tileSize: 256,
            maxzoom: 18,
            attribution: '© OpenStreetMap contributors © CARTO',
          },
        }
      : {
          'esri-transport': {
            type: 'raster',
            tiles: ['https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}'],
            tileSize: 256,
            maxzoom: 17,
            attribution: 'Tiles © Esri',
          },
          'esri-labels': {
            type: 'raster',
            tiles: ['https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}'],
            tileSize: 256,
            maxzoom: 17,
            attribution: 'Tiles © Esri',
          },
        }),
  },
  layers: CARTO_API_KEY
    ? [
        { id: 'esri-satellite', type: 'raster', source: 'esri-satellite' },
        { id: 'carto-labels', type: 'raster', source: 'carto-labels' },
      ]
    : [
        { id: 'esri-satellite', type: 'raster', source: 'esri-satellite' },
        { id: 'esri-transport', type: 'raster', source: 'esri-transport' },
        { id: 'esri-labels', type: 'raster', source: 'esri-labels' },
      ],
};

export const MAP_LIBRE_ATTRIBUTION = '© OpenStreetMap contributors';

/** Bengaluru fallback center for an empty picker — initial view ONLY; a
 * confirmed location always comes from an explicit customer action. */
export const DEFAULT_CENTER = { lat: 12.9716, lng: 77.5946 };
export const DEFAULT_ZOOM = 13;
export const PIN_ZOOM = 16;

export function prefersReducedMotion() {
  return typeof matchMedia !== 'undefined'
    && matchMedia('(prefers-reduced-motion: reduce)').matches;
}
