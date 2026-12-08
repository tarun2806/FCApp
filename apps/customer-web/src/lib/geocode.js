const NOMINATIM = 'https://nominatim.openstreetmap.org';

/**
 * Best-effort forward/reverse geocoding via OpenStreetMap Nominatim.
 * Provider-agnostic seam: swap for a keyed provider later via env.
 * All functions return null on any failure — callers must fall back to
 * non-coordinate location sources (addressId / pincode).
 */

export async function searchNominatim(q) {
  const url = `${NOMINATIM}/search?format=jsonv2&countrycodes=in&limit=5&addressdetails=1&q=${encodeURIComponent(q)}`;
  const res = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!res.ok) return [];
  return res.json();
}

export async function reverseNominatim(lat, lng) {
  const url = `${NOMINATIM}/reverse?format=jsonv2&addressdetails=1&zoom=18&lat=${lat}&lon=${lng}`;
  const res = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!res.ok) return null;
  const data = await res.json();
  return data?.display_name || null;
}

export function resultLabel(r) {
  const a = r.address || {};
  return [a.road || a.pedestrian || a.suburb, a.city || a.town || a.village || a.county,
    a.state, a.postcode].filter(Boolean).join(', ') || r.display_name;
}

/** Build the most specific Nominatim query for a manual address form. */
export function addressQuery(form) {
  return [form.line1, form.line2, form.area, form.landmark, form.city, form.state, form.pincode]
    .map((s) => (s || '').trim()).filter(Boolean).join(', ');
}

/**
 * Geocode a manual address to { latitude, longitude, label } using the best
 * Nominatim match, or null when nothing usable comes back. Never fabricates
 * coordinates — a null result means "no coordinate source", not (0,0).
 */
export async function geocodeAddress(form) {
  const q = addressQuery(form);
  if (!q) return null;
  try {
    const results = await searchNominatim(q);
    const r = results?.[0];
    const lat = parseFloat(r?.lat), lng = parseFloat(r?.lon);
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
    if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return null;
    return { latitude: lat, longitude: lng, label: resultLabel(r) || r.display_name || null };
  } catch {
    return null;
  }
}
