import { afterEach, expect, test, vi } from 'vitest';

import { searchNominatim, GeocodeError, GEOCODE_MESSAGES } from '../../src/lib/geocode.js';

afterEach(() => vi.unstubAllGlobals());

function mockFetch(impl) {
  vi.stubGlobal('fetch', vi.fn(impl));
}

test('returns parsed results for a successful search', async () => {
  mockFetch(async () => ({
    ok: true, status: 200,
    json: async () => [{ place_id: 1, lat: '12.9', lon: '77.6', display_name: 'HSR Layout' }],
  }));
  const out = await searchNominatim('hsr');
  expect(out).toHaveLength(1);
  expect(out[0].place_id).toBe(1);
});

test('empty result set resolves to [] (distinct from failures)', async () => {
  mockFetch(async () => ({ ok: true, status: 200, json: async () => [] }));
  await expect(searchNominatim('zzzznothing')).resolves.toEqual([]);
});

test('provider 404 surfaces as unavailable, not "no results"', async () => {
  mockFetch(async () => ({ ok: false, status: 404, json: async () => ({}) }));
  await expect(searchNominatim('x')).rejects.toMatchObject({ kind: 'unavailable' });
});

test('HTTP 429 surfaces as rate-limit', async () => {
  mockFetch(async () => ({ ok: false, status: 429, json: async () => ({}) }));
  await expect(searchNominatim('x')).rejects.toMatchObject({ kind: 'rate-limit' });
});

test('HTTP 5xx surfaces as unavailable', async () => {
  mockFetch(async () => ({ ok: false, status: 503, json: async () => ({}) }));
  await expect(searchNominatim('x')).rejects.toMatchObject({ kind: 'unavailable' });
});

test('network failure (fetch rejects) surfaces as network', async () => {
  mockFetch(async () => { throw new TypeError('fetch failed'); });
  await expect(searchNominatim('x')).rejects.toMatchObject({ kind: 'network' });
});

test('unparseable body surfaces as invalid', async () => {
  mockFetch(async () => ({ ok: true, status: 200, json: async () => { throw new Error('bad json'); } }));
  await expect(searchNominatim('x')).rejects.toMatchObject({ kind: 'invalid' });
});

test('non-array payload surfaces as invalid', async () => {
  mockFetch(async () => ({ ok: true, status: 200, json: async () => ({ error: 'nope' }) }));
  await expect(searchNominatim('x')).rejects.toMatchObject({ kind: 'invalid' });
});

test('every kind has a user-facing message that keeps manual positioning possible', () => {
  for (const kind of ['rate-limit', 'unavailable', 'network', 'invalid']) {
    expect(GEOCODE_MESSAGES[kind]).toMatch(/manually|pin|map/i);
  }
  expect(new GeocodeError('network', 'x').kind).toBe('network');
});
