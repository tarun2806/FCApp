import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { api, setAccessToken } from '../../src/lib/api.js';

const jsonRes = (data, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

describe('admin cache invalidation after mutations', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken('tok');
    vi.unstubAllGlobals();
  });
  afterEach(() => vi.unstubAllGlobals());

  const seed = (key) => sessionStorage.setItem(`f2c.adminCache.${key}`, JSON.stringify({ data: {}, ts: Date.now() }));
  const has = (key) => sessionStorage.getItem(`f2c.adminCache.${key}`) != null;

  it('product mutation clears product/store/analytics caches only', async () => {
    seed('/admin/products?x=1');
    seed('/admin/stores?x=1');
    seed('/admin/analytics/inventory');
    seed('/admin/coupons?x=1');
    seed('/admin/categories?x=1');
    vi.stubGlobal('fetch', vi.fn(() => jsonRes({ id: 5 })));
    await api('/admin/products/5', { method: 'PUT', body: { name: 'X' } });
    expect(has('/admin/products?x=1')).toBe(false);
    expect(has('/admin/stores?x=1')).toBe(false);
    expect(has('/admin/analytics/inventory')).toBe(false);
    expect(has('/admin/coupons?x=1')).toBe(true);   // unrelated resource kept
    expect(has('/admin/categories?x=1')).toBe(true); // unrelated resource kept
  });

  it('store-scoped mutation clears store + analytics caches', async () => {
    seed('/admin/stores/1/products?x=1');
    seed('/admin/stores/1/orders?x=1');
    seed('/admin/analytics/sales');
    seed('/admin/coupons?x=1');
    vi.stubGlobal('fetch', vi.fn(() => jsonRes({ ok: true })));
    await api('/admin/stores/1/status', { method: 'PUT', body: { status: 'ACTIVE' } });
    expect(has('/admin/stores/1/products?x=1')).toBe(false);
    expect(has('/admin/stores/1/orders?x=1')).toBe(false);
    expect(has('/admin/analytics/sales')).toBe(false);
    expect(has('/admin/coupons?x=1')).toBe(true);
  });

  it('GET requests do not trigger invalidation', async () => {
    seed('/admin/products?x=1');
    vi.stubGlobal('fetch', vi.fn(() => jsonRes({ content: [] })));
    await api('/admin/products');
    expect(has('/admin/products?x=1')).toBe(true);
  });
});
