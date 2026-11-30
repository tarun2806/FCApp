import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { api, ApiError, newIdempotencyKey, setAccessToken } from '../../src/lib/api.js';

const jsonRes = (data, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

describe('admin api client', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken(null);
    vi.unstubAllGlobals();
  });
  afterEach(() => vi.unstubAllGlobals());

  it('adds auth header and serialises body', async () => {
    setAccessToken('tok123');
    const fetchMock = vi.fn(() => jsonRes({ ok: true }));
    vi.stubGlobal('fetch', fetchMock);
    const out = await api('/admin/stores', { method: 'POST', body: { code: 'X' } });
    expect(out.ok).toBe(true);
    const [url, init] = fetchMock.mock.calls[0];
    expect(String(url)).toContain('/admin/stores');
    expect(init.headers.Authorization).toBe('Bearer tok123');
    expect(init.headers['Content-Type']).toBe('application/json');
    expect(init.body).toBe(JSON.stringify({ code: 'X' }));
  });

  it('appends query params and skips empty values', async () => {
    const fetchMock = vi.fn(() => jsonRes({ content: [] }));
    vi.stubGlobal('fetch', fetchMock);
    await api('/admin/audit-logs', { params: { entityType: 'order', storeId: '', page: 0 } });
    const url = String(fetchMock.mock.calls[0][0]);
    expect(url).toContain('entityType=order');
    expect(url).toContain('page=0');
    expect(url).not.toContain('storeId');
  });

  it('throws ApiError with server code on HTTP errors', async () => {
    vi.stubGlobal('fetch', vi.fn(() => jsonRes({ code: 'FORBIDDEN', message: 'denied' }, 403)));
    await expect(api('/admin/staff')).rejects.toMatchObject({ status: 403, code: 'FORBIDDEN', message: 'denied' });
  });

  it('throws OFFLINE ApiError on network failure for non-GET', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new TypeError('fetch failed'))));
    await expect(api('/admin/stores', { method: 'POST', body: {} }))
      .rejects.toMatchObject({ status: 0, code: 'OFFLINE' });
  });

  it('serves cached GET when offline (read-only mode)', async () => {
    vi.stubGlobal('fetch', vi.fn(() => jsonRes([{ id: 1, name: 'HSR' }])));
    await api('/admin/stores'); // primes sessionStorage cache
    vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new TypeError('offline'))));
    const out = await api('/admin/stores');
    expect(out[0].name).toBe('HSR');
    expect(out.__stale).toBe(true);
  });

  it('newIdempotencyKey returns a uuid', () => {
    expect(newIdempotencyKey()).toMatch(/^[0-9a-f-]{36}$/);
  });

  it('ApiError is an Error subclass', () => {
    const e = new ApiError(500, 'X', 'msg');
    expect(e).toBeInstanceOf(Error);
    expect(e.status).toBe(500);
  });
});
