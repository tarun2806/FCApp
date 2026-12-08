import { afterEach, describe, expect, it, vi } from 'vitest';

import { requestCurrentPosition } from '../../src/lib/geo.js';

function stubGeolocation(impl) {
  Object.defineProperty(navigator, 'geolocation', { value: impl, configurable: true });
}

afterEach(() => {
  Object.defineProperty(navigator, 'geolocation', { value: undefined, configurable: true });
  Object.defineProperty(navigator, 'permissions', { value: undefined, configurable: true });
  vi.restoreAllMocks();
});

describe('requestCurrentPosition', () => {
  it('returns unsupported when geolocation API is missing', async () => {
    const res = await requestCurrentPosition();
    expect(res.status).toBe('unsupported');
  });

  it('returns ok with coordinates on success', async () => {
    stubGeolocation({
      getCurrentPosition: (ok) => ok({ coords: { latitude: 12.97, longitude: 77.59, accuracy: 20 } }),
    });
    const res = await requestCurrentPosition();
    expect(res.status).toBe('ok');
    expect(res.latitude).toBe(12.97);
    expect(res.longitude).toBe(77.59);
  });

  it('maps permission-denied error without throwing', async () => {
    stubGeolocation({
      getCurrentPosition: (_ok, err) => err({ code: 1 }),
    });
    const res = await requestCurrentPosition();
    expect(res.status).toBe('denied');
  });

  it('maps position-unavailable and timeout errors', async () => {
    stubGeolocation({ getCurrentPosition: (_ok, err) => err({ code: 2 }) });
    expect((await requestCurrentPosition()).status).toBe('unavailable');
    stubGeolocation({ getCurrentPosition: (_ok, err) => err({ code: 3 }) });
    expect((await requestCurrentPosition()).status).toBe('timeout');
  });

  it('short-circuits when Permissions API reports denied (no re-prompt)', async () => {
    const getCurrentPosition = vi.fn();
    stubGeolocation({ getCurrentPosition });
    Object.defineProperty(navigator, 'permissions', {
      value: { query: () => Promise.resolve({ state: 'denied' }) },
      configurable: true,
    });
    const res = await requestCurrentPosition();
    expect(res.status).toBe('denied');
    expect(getCurrentPosition).not.toHaveBeenCalled();
  });
});
