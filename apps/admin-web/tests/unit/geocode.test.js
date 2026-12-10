import { afterEach, expect, test, vi } from 'vitest';

import { searchPlaces, GeocodeError, GEOCODE_MESSAGES } from '../../src/lib/geocode.js';

afterEach(() => vi.unstubAllGlobals());

function mockFetch(impl) {
  vi.stubGlobal('fetch', vi.fn(impl));
}

const geoPayload = (results) => ({ query: 'hsr', results });

test('returns parsed results for a successful search', async () => {
  mockFetch(async () => ({
    ok: true, status: 200,
    json: async () => geoPayload([
      { id: 'p1', label: 'HSR Layout, Bengaluru', locality: 'HSR Layout', city: 'Bengaluru',
        state: 'Karnataka', pincode: '560102', latitude: 12.9, longitude: 77.6 },
    ]),
  }));
  const out = await searchPlaces('hsr');
  expect(out).toHaveLength(1);
  expect(out[0].place_id).toBe('p1');
  // legacy shape the outlet picker consumes: lat/lon as strings
  expect(out[0].lat).toBe('12.9');
  expect(out[0].lon).toBe('77.6');
  expect(out[0].display_name).toBe('HSR Layout, Bengaluru');
});

test('empty result set resolves to [] (distinct from failures)', async () => {
  mockFetch(async () => ({ ok: true, status: 200, json: async () => geoPayload([]) }));
  await expect(searchPlaces('zzzznothing')).resolves.toEqual([]);
});

test('provider 404 surfaces as unavailable, not "no results"', async () => {
  mockFetch(async () => ({ ok: false, status: 404, json: async () => ({}) }));
  await expect(searchPlaces('x')).rejects.toMatchObject({ kind: 'unavailable' });
});

test('HTTP 429 surfaces as rate-limit', async () => {
  mockFetch(async () => ({ ok: false, status: 429, json: async () => ({}) }));
  await expect(searchPlaces('x')).rejects.toMatchObject({ kind: 'rate-limit' });
});

test('HTTP 5xx surfaces as unavailable', async () => {
  mockFetch(async () => ({ ok: false, status: 503, json: async () => ({}) }));
  await expect(searchPlaces('x')).rejects.toMatchObject({ kind: 'unavailable' });
});

test('network failure (fetch rejects) surfaces as network', async () => {
  mockFetch(async () => { throw new TypeError('fetch failed'); });
  await expect(searchPlaces('x')).rejects.toMatchObject({ kind: 'network' });
});

test('unparseable body surfaces as invalid', async () => {
  mockFetch(async () => ({ ok: true, status: 200, json: async () => { throw new Error('bad json'); } }));
  await expect(searchPlaces('x')).rejects.toMatchObject({ kind: 'invalid' });
});

test('payload without a results array surfaces as invalid', async () => {
  mockFetch(async () => ({ ok: true, status: 200, json: async () => ({ error: 'nope' }) }));
  await expect(searchPlaces('x')).rejects.toMatchObject({ kind: 'invalid' });
});

test('search hits the backend geo proxy, not a public provider', async () => {
  mockFetch(async () => ({ ok: true, status: 200, json: async () => geoPayload([]) }));
  await searchPlaces('hsr layout');
  const url = String(fetch.mock.calls[0][0]);
  expect(url).toContain('/geo/search');
  expect(url).toContain('q=hsr%20layout');
  expect(url).not.toContain('nominatim');
});

test('every kind has a user-facing message that keeps manual positioning possible', () => {
  for (const kind of ['rate-limit', 'unavailable', 'network', 'invalid']) {
    expect(GEOCODE_MESSAGES[kind]).toMatch(/manually|pin|map/i);
  }
  expect(new GeocodeError('network', 'x').kind).toBe('network');
});
