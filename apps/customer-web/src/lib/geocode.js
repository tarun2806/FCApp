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
 * Ordered fallback queries, most specific first. House numbers and long
 * locality strings frequently make Nominatim return nothing, so we retry
 * with progressively coarser queries — including each comma-separated part
 * of the area field ("SR Naidu Layout, Hongasandra" → try "Hongasandra")
 * and finally city+pincode. Every candidate is a real geocoded place; a
 * pincode-only hit is a genuine area centroid, never an invented point.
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

/**
 * Geocode a manual address to { latitude, longitude, label } using the best
 * Nominatim match, or null when nothing usable comes back. Never fabricates
 * coordinates — a null result means "no coordinate source", not (0,0).
 */
export async function geocodeAddress(form) {
  const queries = candidateQueries(form);
  if (queries.length === 0) return null;
  for (const q of queries) {
    try {
      const results = await searchNominatim(q);
      const r = results?.[0];
      const lat = parseFloat(r?.lat), lng = parseFloat(r?.lon);
      if (!Number.isFinite(lat) || !Number.isFinite(lng)) continue;
      if (lat < -90 || lat > 90 || lng < -180 || lng > 180) continue;
      return { latitude: lat, longitude: lng, label: resultLabel(r) || r.display_name || null };
    } catch {
      // try the next, coarser query
    }
  }
  return null;
}
