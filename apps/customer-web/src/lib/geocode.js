import { api } from './api.js';

/**
 * Geocoding for the customer location experience.
 *
 * All provider traffic goes through the backend proxy
 * (`GET /api/v1/geo/search`, `GET /api/v1/geo/reverse`) so the provider key,
 * quota and rate limits stay server-side and the vendor stays swappable
 * (f2c.geo.provider — google | photon | disabled). The public Nominatim
 * endpoint is deliberately NOT used: its policy forbids autocomplete-style
 * traffic.
 *
 * Failure contract:
 *  - searchAddresses throws ApiError (503 provider down / 429 busy / 0 offline)
 *    so callers can render a distinct "search unavailable" state;
 *  - reverseGeocode returns null on any failure — callers keep the raw
 *    coordinates and may still confirm a manually placed pin.
 */

/** Forward geocode / autocomplete. → { query, results: GeoSearchResult[] } */
export async function searchAddresses(q, { lat, lng, limit = 5 } = {}) {
  const params = { q, limit };
  if (lat != null && lng != null) { params.lat = lat; params.lng = lng; }
  return api('/geo/search', { params, auth: false });
}

/**
 * Reverse geocode a pin. → { latitude, longitude, label, locality, city,
 * state, pincode, resolved } | null. `resolved:false` means the provider
 * had no address text — the coordinates are still the requested ones.
 */
export async function reverseGeocode(lat, lng) {
  try {
    return await api('/geo/reverse', { params: { lat, lng }, auth: false });
  } catch {
    return null;
  }
}

/** Build the most specific query for a manual address form. */
export function addressQuery(form) {
  return [form.line1, form.line2, form.area, form.landmark, form.city, form.state, form.pincode]
    .map((s) => (s || '').trim()).filter(Boolean).join(', ');
}

/**
 * Ordered fallback queries, most specific first. House numbers and long
 * locality strings frequently return nothing, so we retry with progressively
 * coarser queries — including each comma-separated part of the area field
 * ("SR Naidu Layout, Hongasandra" → try "Hongasandra") and finally
 * city+pincode. Every candidate is a real geocoded place; a pincode-only hit
 * is a genuine area centroid, never an invented point.
 */
export function candidateQueries(form) {
  const f = (k) => (form[k] || '').trim();
  const line1 = f('line1'), line2 = f('line2'), area = f('area');
  const landmark = f('landmark'), city = f('city'), state = f('state'), pincode = f('pincode');
  const queries = [];
  const push = (parts) => {
    const q = parts.filter(Boolean).join(', ');
    if (q && !queries.includes(q)) queries.push(q);
  };
  push([line1, line2, area, landmark, city, state, pincode]);
  push([line2, area, landmark, city, state, pincode]);
  push([area, landmark, city, state, pincode]);
  for (const part of area.split(',').map((s) => s.trim()).filter((s) => s.length > 3)) {
    push([part, city, pincode]);
  }
  push([city, state, pincode]);
  return queries;
}

/** Human label from a backend search result. */
export function resultLabel(r) {
  if (!r) return '';
  if (r.label) return r.label;
  return [r.locality, r.city, r.state, r.pincode].filter(Boolean).join(', ');
}

/**
 * Geocode a manual address to { latitude, longitude, label } using the best
 * provider match, or null when nothing usable comes back. Never fabricates
 * coordinates — a null result means "no coordinate source", not (0,0).
 */
export async function geocodeAddress(form) {
  const queries = candidateQueries(form);
  if (queries.length === 0) return null;
  for (const q of queries) {
    try {
      const res = await searchAddresses(q, { limit: 1 });
      const r = res?.results?.[0];
      const lat = Number(r?.latitude), lng = Number(r?.longitude);
      if (!Number.isFinite(lat) || !Number.isFinite(lng)) continue;
      if (lat < -90 || lat > 90 || lng < -180 || lng > 180) continue;
      return { latitude: lat, longitude: lng, label: resultLabel(r) || null };
    } catch {
      // try the next, coarser query (503/429 on the first does not abort)
    }
  }
  return null;
}
