import { afterEach, describe, expect, it, vi } from 'vitest';

import { addressQuery, candidateQueries, geocodeAddress, resultLabel } from '../../src/lib/geocode.js';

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

  it('falls back to coarser queries when the full address matches nothing', async () => {
    // Real-world case: "Devarachikkanahalli Main Rd, SR Naidu Layout,
    // Hongasandra, Bengaluru, 560114" — the full string returns no Nominatim
    // results, but the "Hongasandra" area part resolves correctly.
    const fetchMock = vi.fn((url) => {
      const q = decodeURIComponent(url.split('q=')[1] || '');
      if (q === 'Hongasandra, Bengaluru, 560114') {
        return jsonRes([{ lat: '12.8974892', lon: '77.6250869',
          display_name: 'Hongasandra, Bengaluru', address: {} }]);
      }
      return jsonRes([]);
    });
    vi.stubGlobal('fetch', fetchMock);
    const g = await geocodeAddress({
      line1: 'Devarachikkanahalli Main Rd,', area: 'SR Naidu Layout, Hongasandra, Bengaluru,',
      city: 'Bengaluru', state: 'Karnataka', pincode: '560114',
    });
    expect(g).toEqual({ latitude: 12.8974892, longitude: 77.6250869, label: 'Hongasandra, Bengaluru' });
    expect(fetchMock.mock.calls.length).toBeGreaterThan(1);
  });

  it('reaches the city+pincode fallback when nothing else matches', async () => {
    const fetchMock = vi.fn((url) => {
      const q = decodeURIComponent(url.split('q=')[1] || '');
      if (q === 'Bengaluru, 560114') {
        return jsonRes([{ lat: '12.8764445', lon: '77.6360430',
          display_name: '560114, Bengaluru', address: {} }]);
      }
      return jsonRes([]);
    });
    vi.stubGlobal('fetch', fetchMock);
    const g = await geocodeAddress({ line1: 'Unknown Tower 7', city: 'Bengaluru', pincode: '560114' });
    expect(g?.latitude).toBeCloseTo(12.8764445);
  });
});

describe('candidateQueries', () => {
  it('orders candidates from most to least specific and dedupes', () => {
    const qs = candidateQueries({
      line1: 'H No 5', line2: '', area: 'SR Naidu Layout, Hongasandra', landmark: '',
      city: 'Bengaluru', state: 'Karnataka', pincode: '560114',
    });
    expect(qs[0]).toContain('H No 5');
    expect(qs).toContain('Hongasandra, Bengaluru, 560114');
    expect(qs[qs.length - 1]).toBe('Bengaluru, Karnataka, 560114');
    expect(new Set(qs).size).toBe(qs.length);
  });
});
