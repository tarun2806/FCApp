const NOMINATIM = 'https://nominatim.openstreetmap.org';

/**
 * Best-effort place search via OpenStreetMap Nominatim (India only).
 * Provider-agnostic seam: swap for a keyed provider later via env.
 * Returns [] on any failure — the picker still works via pan/zoom/click.
 */
export async function searchNominatim(q) {
  const url = `${NOMINATIM}/search?format=jsonv2&countrycodes=in&limit=5&addressdetails=1&q=${encodeURIComponent(q)}`;
  const res = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!res.ok) return [];
  return res.json();
}

export function resultLabel(r) {
  const a = r.address || {};
  return [a.road || a.pedestrian || a.suburb, a.city || a.town || a.village || a.county,
    a.state, a.postcode].filter(Boolean).join(', ') || r.display_name;
}
