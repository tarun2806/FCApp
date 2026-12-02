import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { api } from '../../src/lib/api.js';

const failFetch = () => Promise.reject(new TypeError('fetch failed'));
const seed = (path, data, ageMs) => {
  // cacheKey = 'f2c.catCache.' + pathname + search; API base path is /api/v1
  localStorage.setItem(`f2c.catCache./api/v1${path}`, JSON.stringify({ data, ts: Date.now() - ageMs }));
};

describe('catalogue read-cache TTL', () => {
  beforeEach(() => { localStorage.clear(); vi.unstubAllGlobals(); });
  afterEach(() => vi.unstubAllGlobals());

  it('serves fresh mutable catalogue data from cache when offline', async () => {
    vi.stubGlobal('fetch', failFetch);
    seed('/stores/1/products', { content: [{ id: 1 }], totalElements: 1 }, 60_000);
    const out = await api('/stores/1/products', { auth: false });
    expect(out.totalElements).toBe(1);
  });

  it('expires mutable catalogue entries after 15 minutes', async () => {
    vi.stubGlobal('fetch', failFetch);
    seed('/stores/1/products', { content: [] }, 16 * 60 * 1000);
    await expect(api('/stores/1/products', { auth: false })).rejects.toMatchObject({ status: 0, code: 'OFFLINE' });
  });

  it('keeps static reads (brand) cached for 24h', async () => {
    vi.stubGlobal('fetch', failFetch);
    seed('/brand', { name: 'F2C' }, 60 * 60 * 1000);
    const out = await api('/brand', { auth: false });
    expect(out.name).toBe('F2C');
  });

  it('expires static reads after 24h', async () => {
    vi.stubGlobal('fetch', failFetch);
    seed('/brand', { name: 'F2C' }, 25 * 60 * 60 * 1000);
    await expect(api('/brand', { auth: false })).rejects.toMatchObject({ code: 'OFFLINE' });
  });

  it('noCache bypasses the offline cache entirely', async () => {
    vi.stubGlobal('fetch', failFetch);
    seed('/stores/1/products', { content: [{ id: 1 }] }, 1000);
    await expect(api('/stores/1/products', { auth: false, noCache: true })).rejects.toMatchObject({ code: 'OFFLINE' });
  });
});
