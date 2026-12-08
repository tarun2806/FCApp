import { afterEach, describe, expect, it, vi } from 'vitest';

import { addressQuery, geocodeAddress, resultLabel } from '../../src/lib/geocode.js';

const jsonRes = (data, status = 200) => Promise.resolve(
  new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

afterEach(() => vi.unstubAllGlobals());

describe('addressQuery', () => {
  it('joins the most specific fields and skips blanks', () => {
    expect(addressQuery({
      line1: '383/1-10', line2: '', area: 'Bandepalya', landmark: '',
      city: 'Bengaluru', state: 'Karnataka', pincode: '560068',
    })).toBe('383/1-10, Bandepalya, Bengaluru, Karnataka, 560068');
    expect(addressQuery({})).toBe('');
  });
});

describe('resultLabel', () => {
  it('prefers road + city + state + postcode', () => {
    expect(resultLabel({
      display_name: 'full name',
      address: { road: '5th Cross', city: 'Bengaluru', state: 'Karnataka', postcode: '560068' },
    })).toBe('5th Cross, Bengaluru, Karnataka, 560068');
  });
});

describe('geocodeAddress', () => {
  const form = { line1: '383/1-10', area: 'Bandepalya', city: 'Bengaluru', pincode: '560068' };

  it('returns coordinates from the best Nominatim match', async () => {
    vi.stubGlobal('fetch', vi.fn(() => jsonRes([
      { lat: '12.8804001', lon: '77.6491258', display_name: 'Bandepalya, Bengaluru', address: {} },
    ])));
    const g = await geocodeAddress(form);
    expect(g).toEqual({ latitude: 12.8804001, longitude: 77.6491258, label: 'Bandepalya, Bengaluru' });
  });

  it('returns null on empty results — never fabricates coordinates', async () => {
    vi.stubGlobal('fetch', vi.fn(() => jsonRes([])));
    expect(await geocodeAddress(form)).toBeNull();
  });

  it('returns null on invalid coordinates', async () => {
    vi.stubGlobal('fetch', vi.fn(() => jsonRes([{ lat: 'abc', lon: '77.6' }])));
    expect(await geocodeAddress(form)).toBeNull();
  });

  it('returns null on network failure', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new TypeError('fetch failed'))));
    expect(await geocodeAddress(form)).toBeNull();
  });

  it('skips the request entirely for an empty form', async () => {
    const f = vi.fn();
    vi.stubGlobal('fetch', f);
    expect(await geocodeAddress({})).toBeNull();
    expect(f).not.toHaveBeenCalled();
  });
});
