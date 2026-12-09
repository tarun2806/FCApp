const NOMINATIM = 'https://nominatim.openstreetmap.org';

/**
 * Typed geocoding failure so the UI can tell the admin exactly what went
 * wrong instead of a generic "search failed". Manual map interaction is
 * never blocked by any of these — the picker works without search.
 */
export class GeocodeError extends Error {
  constructor(kind, message) {
    super(message);
    this.kind = kind; // 'rate-limit' | 'unavailable' | 'network' | 'invalid'
  }
}

export const GEOCODE_MESSAGES = {
  'rate-limit': 'Geocoding service is rate limiting requests — wait a moment and retry, or position the pin manually.',
  unavailable: 'Address search service is unavailable right now — you can still pan, zoom and click the map.',
  network: 'Could not reach the address search service — check your connection, or position the pin manually.',
  invalid: 'Address search returned an unexpected response — you can still position the pin manually.',
};

/**
 * Best-effort place search via OpenStreetMap Nominatim (India only).
 * Provider-agnostic seam: swap for a keyed provider later via env.
 * Resolves to [] only for a valid empty result set; every failure mode
 * throws a GeocodeError so callers can show a precise message.
 */
export async function searchNominatim(q) {
  const url = `${NOMINATIM}/search?format=jsonv2&countrycodes=in&limit=5&addressdetails=1&q=${encodeURIComponent(q)}`;
  let res;
  try {
    res = await fetch(url, { headers: { Accept: 'application/json' } });
  } catch {
    throw new GeocodeError('network', 'fetch failed');
  }
  if (res.status === 429) {
    throw new GeocodeError('rate-limit', 'HTTP 429');
  }
  if (!res.ok) {
    throw new GeocodeError('unavailable', `HTTP ${res.status}`);
  }
  let data;
  try {
    data = await res.json();
  } catch {
    throw new GeocodeError('invalid', 'unparseable JSON');
  }
  if (!Array.isArray(data)) {
    throw new GeocodeError('invalid', 'unexpected payload shape');
  }
  return data;
}

export function resultLabel(r) {
  const a = r.address || {};
  return [a.road || a.pedestrian || a.suburb, a.city || a.town || a.village || a.county,
    a.state, a.postcode].filter(Boolean).join(', ') || r.display_name;
}
