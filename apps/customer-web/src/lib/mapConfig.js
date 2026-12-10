/**
 * Map rendering configuration (Phase 5 — provider abstraction).
 *
 * Default: MapLibre GL JS + OpenFreeMap vector tiles (keyless, commercial
 * use permitted, $0 — see docs/location-experience/map-provider-comparison.md).
 * The style URL is env-swappable: point VITE_MAP_STYLE_URL at MapTiler /
 * Google / a self-hosted style without touching the picker component.
 * Attribution comes from the style itself (MapLibre renders it).
 */
export const MAP_STYLE_URL =
  import.meta.env.VITE_MAP_STYLE_URL || 'https://tiles.openfreemap.org/styles/liberty';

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
