import { afterEach, describe, expect, it, vi } from 'vitest';

import { addressQuery, candidateQueries, geocodeAddress, resultLabel } from '../../src/lib/geocode.js';
import { api } from '../../src/lib/api.js';

// All provider traffic now goes through the backend proxy — mock the API
// client instead of Nominatim directly.
vi.mock('../../src/lib/api.js', () => ({ api: vi.fn() }));

const ok = (results) => Promise.resolve({ query: 'x', results });
const noResults = ok([]);

afterEach(() => vi.clearAllMocks());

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
  it('prefers the provider label verbatim', () => {
    expect(resultLabel({ label: '5th Cross, Bengaluru, Karnataka 560068' }))
      .toBe('5th Cross, Bengaluru, Karnataka 560068');
  });

  it('composes locality/city/state/pincode when no label', () => {
    expect(resultLabel({ locality: 'Bandepalya', city: 'Bengaluru', state: 'Karnataka', pincode: '560068' }))
      .toBe('Bandepalya, Bengaluru, Karnataka, 560068');
    expect(resultLabel(null)).toBe('');
  });
});

describe('geocodeAddress', () => {
  const form = { line1: '383/1-10', area: 'Bandepalya', city: 'Bengaluru', pincode: '560068' };

  it('returns coordinates from the best backend match', async () => {
    api.mockReturnValue(ok([{ latitude: '12.8804001', longitude: '77.6491258', label: 'Bandepalya, Bengaluru' }]));
    const g = await geocodeAddress(form);
    expect(g).toEqual({ latitude: 12.8804001, longitude: 77.6491258, label: 'Bandepalya, Bengaluru' });
    expect(api).toHaveBeenCalledWith('/geo/search', expect.objectContaining({ auth: false }));
  });

  it('returns null on empty results — never fabricates coordinates', async () => {
    api.mockReturnValue(noResults);
    expect(await geocodeAddress(form)).toBeNull();
  });

  it('returns null on invalid coordinates', async () => {
    api.mockReturnValue(ok([{ latitude: 'abc', longitude: '77.6' }]));
    expect(await geocodeAddress(form)).toBeNull();
  });

  it('returns null on out-of-range coordinates', async () => {
    api.mockReturnValue(ok([{ latitude: '95', longitude: '77.6' }]));
    expect(await geocodeAddress(form)).toBeNull();
  });

  it('returns null on network failure', async () => {
    api.mockRejectedValue(Object.assign(new Error('offline'), { status: 0, code: 'OFFLINE' }));
    expect(await geocodeAddress(form)).toBeNull();
  });

  it('skips the request entirely for an empty form', async () => {
    expect(await geocodeAddress({})).toBeNull();
    expect(api).not.toHaveBeenCalled();
  });

  it('falls back to coarser queries when the full address matches nothing', async () => {
    // Real-world case: "Devarachikkanahalli Main Rd, SR Naidu Layout,
    // Hongasandra, Bengaluru, 560114" — the full string returns no results,
    // but the "Hongasandra" area part resolves correctly.
    api.mockImplementation((_path, { params } = {}) => {
      if (params?.q === 'Hongasandra, Bengaluru, 560114') {
        return ok([{ latitude: '12.8974892', longitude: '77.6250869', label: 'Hongasandra, Bengaluru' }]);
      }
      return noResults;
    });
    const g = await geocodeAddress({
      line1: 'Devarachikkanahalli Main Rd,', area: 'SR Naidu Layout, Hongasandra, Bengaluru,',
      city: 'Bengaluru', state: 'Karnataka', pincode: '560114',
    });
    expect(g).toEqual({ latitude: 12.8974892, longitude: 77.6250869, label: 'Hongasandra, Bengaluru' });
    expect(api.mock.calls.length).toBeGreaterThan(1);
  });

  it('reaches the city+state+pincode fallback when nothing else matches', async () => {
    api.mockImplementation((_path, { params } = {}) => {
      if (params?.q === 'Bengaluru, 560114') {
        return ok([{ latitude: '12.8764445', longitude: '77.6360430', label: '560114, Bengaluru' }]);
      }
      return noResults;
    });
    const g = await geocodeAddress({ line1: 'Unknown Tower 7', city: 'Bengaluru', pincode: '560114' });
    expect(g?.latitude).toBeCloseTo(12.8764445);
  });

  it('keeps trying after a provider outage on an earlier candidate', async () => {
    api.mockImplementation((_path, { params } = {}) => {
      if (params?.q === 'Bengaluru, 560068') {
        return ok([{ latitude: '12.9716', longitude: '77.5946', label: 'Bengaluru' }]);
      }
      return Promise.reject(Object.assign(new Error('down'), { status: 503, code: 'SERVICE_UNAVAILABLE' }));
    });
    const g = await geocodeAddress(form);
    expect(g?.latitude).toBeCloseTo(12.9716);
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
