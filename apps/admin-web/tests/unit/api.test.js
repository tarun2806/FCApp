import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { api, ApiError, newIdempotencyKey, resetSessionGate, setAccessToken, setSessionExpiredHandler } from '../../src/lib/api.js';

const jsonRes = (data, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

describe('admin api client', () => {
  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken(null);
    resetSessionGate();
    setSessionExpiredHandler(null);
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

describe('token refresh lifecycle', () => {
  const refreshOk = () => jsonRes({ accessToken: 'new-tok', refreshToken: 'r2', expiresIn: 900, user: { id: 1 } });
  const isRefreshCall = (url) => String(url).includes('/auth/refresh');

  beforeEach(() => {
    sessionStorage.clear();
    setAccessToken('expired-tok');
    resetSessionGate();
    setSessionExpiredHandler(null);
    vi.unstubAllGlobals();
  });
  afterEach(() => vi.unstubAllGlobals());

  it('refreshes once on 401 and retries the request', async () => {
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) return refreshOk();
      return jsonRes({ code: 'X' }, String(url).includes('retry') ? 200 : 401);
    });
    // first api call 401s, retried call succeeds
    let calls = 0;
    fetchMock.mockImplementation((url) => {
      if (isRefreshCall(url)) return refreshOk();
      calls += 1;
      return calls === 1 ? jsonRes({ code: 'UNAUTHENTICATED' }, 401) : jsonRes({ ok: true });
    });
    vi.stubGlobal('fetch', fetchMock);
    const out = await api('/admin/stores');
    expect(out.ok).toBe(true);
    expect(fetchMock.mock.calls.filter(([u]) => isRefreshCall(u))).toHaveLength(1);
  });

  it('keeps the session on transient refresh failure (5xx)', async () => {
    const expired = vi.fn();
    setSessionExpiredHandler(expired);
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) return jsonRes({ code: 'ERR' }, 500);
      return jsonRes({ code: 'UNAUTHENTICATED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('/admin/stores')).rejects.toMatchObject({ status: 0, code: 'REFRESH_UNAVAILABLE' });
    expect(expired).not.toHaveBeenCalled();
    expect(sessionStorage.getItem('f2c.admin.sessionExpired')).toBeNull();
  });

  it('keeps the session on refresh network failure', async () => {
    const expired = vi.fn();
    setSessionExpiredHandler(expired);
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) return Promise.reject(new TypeError('network down'));
      return jsonRes({ code: 'UNAUTHENTICATED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('/admin/stores')).rejects.toMatchObject({ code: 'REFRESH_UNAVAILABLE' });
    expect(expired).not.toHaveBeenCalled();
  });

  it('retries a rejected refresh once — in-flight rotation losers replay successfully', async () => {
    // Concurrent tabs share one refresh cookie; the backend 401s losers that
    // raced the rotation commit, then replays the successor to a post-commit
    // retry. The client must not treat that first 401 as session death.
    const expired = vi.fn();
    setSessionExpiredHandler(expired);
    let refreshCalls = 0;
    let apiCalls = 0;
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) {
        refreshCalls += 1;
        return refreshCalls === 1
          ? jsonRes({ code: 'TOKEN_INVALID' }, 401)
          : refreshOk();
      }
      apiCalls += 1;
      return apiCalls === 1 ? jsonRes({ code: 'UNAUTHENTICATED' }, 401) : jsonRes({ ok: true });
    });
    vi.stubGlobal('fetch', fetchMock);
    const out = await api('/admin/stores');
    expect(out.ok).toBe(true);
    expect(refreshCalls).toBe(2);
    expect(expired).not.toHaveBeenCalled();
  });

  it('latches sessionDead only after the refresh retry also rejects', async () => {
    const expired = vi.fn();
    setSessionExpiredHandler(expired);
    let refreshCalls = 0;
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) {
        refreshCalls += 1;
        return jsonRes({ code: 'TOKEN_INVALID' }, 401);
      }
      return jsonRes({ code: 'UNAUTHENTICATED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('/admin/stores')).rejects.toMatchObject({ status: 401, code: 'UNAUTHENTICATED' });
    expect(refreshCalls).toBe(2);
    expect(expired).toHaveBeenCalledTimes(1);
  });

  it('does not retry a 400 refresh rejection (no credential presented)', async () => {
    let refreshCalls = 0;
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) {
        refreshCalls += 1;
        return jsonRes({ code: 'VALIDATION_ERROR' }, 400);
      }
      return jsonRes({ code: 'UNAUTHENTICATED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('/admin/stores')).rejects.toMatchObject({ status: 401 });
    expect(refreshCalls).toBe(1);
  });

  it('expires the session on definitive refresh rejection (401)', async () => {
    const expired = vi.fn();
    setSessionExpiredHandler(expired);
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) return jsonRes({ code: 'TOKEN_INVALID' }, 401);
      return jsonRes({ code: 'UNAUTHENTICATED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('/admin/stores')).rejects.toMatchObject({ status: 401, code: 'UNAUTHENTICATED' });
    expect(expired).toHaveBeenCalledTimes(1);
    expect(sessionStorage.getItem('f2c.admin.sessionExpired')).toBe('1');
  });

  it('does not expire the session on refresh rate-limit (429)', async () => {
    const expired = vi.fn();
    setSessionExpiredHandler(expired);
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) {
        return Promise.resolve(new Response('{}', { status: 429, headers: { 'Retry-After': '30' } }));
      }
      return jsonRes({ code: 'UNAUTHENTICATED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('/admin/stores')).rejects.toMatchObject({ status: 429, code: 'RATE_LIMITED' });
    expect(expired).not.toHaveBeenCalled();
  });

  it('shares a single refresh across concurrent 401s', async () => {
    let apiCalls = 0;
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) return refreshOk();
      apiCalls += 1;
      return apiCalls <= 2 ? jsonRes({ code: 'UNAUTHENTICATED' }, 401) : jsonRes({ ok: true });
    });
    vi.stubGlobal('fetch', fetchMock);
    const [a, b] = await Promise.all([api('/admin/stores'), api('/admin/staff')]);
    expect(a.ok).toBe(true);
    expect(b.ok).toBe(true);
    expect(fetchMock.mock.calls.filter(([u]) => isRefreshCall(u))).toHaveLength(1);
  });

  it('expires session when retried request still 401s after refresh', async () => {
    const expired = vi.fn();
    setSessionExpiredHandler(expired);
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) return refreshOk();
      return jsonRes({ code: 'UNAUTHENTICATED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('/admin/stores')).rejects.toMatchObject({ status: 401 });
    expect(expired).toHaveBeenCalledTimes(1);
  });

  it('treats a hung/timed-out refresh as transient, not session death', async () => {
    const expired = vi.fn();
    setSessionExpiredHandler(expired);
    const abortErr = () => Object.assign(new Error('The operation was aborted'), { name: 'AbortError' });
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) return Promise.reject(abortErr());
      return jsonRes({ code: 'UNAUTHENTICATED' }, 401);
    });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('/admin/stores')).rejects.toMatchObject({ code: 'REFRESH_UNAVAILABLE' });
    expect(expired).not.toHaveBeenCalled();
  });

  it('propagates caller-initiated aborts instead of OFFLINE', async () => {
    const controller = new AbortController();
    controller.abort();
    const fetchMock = vi.fn(() => Promise.reject(
      Object.assign(new Error('aborted'), { name: 'AbortError' })));
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('/admin/stores', { signal: controller.signal }))
      .rejects.toMatchObject({ name: 'AbortError' });
  });

  it('uses navigator.locks to serialize refresh across tabs when available', async () => {
    const lockRequest = vi.fn((_name, cb) => Promise.resolve(cb()));
    const original = Object.getOwnPropertyDescriptor(window.navigator, 'locks');
    Object.defineProperty(window.navigator, 'locks', {
      value: { request: lockRequest }, configurable: true,
    });
    try {
      let apiCalls = 0;
      let refreshCalls = 0;
      vi.stubGlobal('fetch', vi.fn((url) => {
        if (isRefreshCall(url)) {
          refreshCalls += 1;
          // First refresh rejected (rotation loser), retry replays OK.
          return refreshCalls === 1 ? jsonRes({ code: 'TOKEN_INVALID' }, 401) : refreshOk();
        }
        apiCalls += 1;
        return apiCalls === 1 ? jsonRes({ code: 'UNAUTHENTICATED' }, 401) : jsonRes({ ok: true });
      }));
      await api('/admin/stores');
      expect(lockRequest).toHaveBeenCalledWith('f2c.admin.auth.refresh', expect.any(Function));
    } finally {
      if (original) Object.defineProperty(window.navigator, 'locks', original);
      else delete window.navigator.locks;
    }
  });

  it('falls back to module single-flight when navigator.locks is unavailable', async () => {
    // jsdom has no navigator.locks — every other test in this file already
    // exercises the fallback. Assert the refresh still dedupes concurrent
    // callers into one HTTP request.
    let apiCalls = 0;
    const fetchMock = vi.fn((url) => {
      if (isRefreshCall(url)) return refreshOk();
      apiCalls += 1;
      return apiCalls <= 2 ? jsonRes({ code: 'UNAUTHENTICATED' }, 401) : jsonRes({ ok: true });
    });
    vi.stubGlobal('fetch', fetchMock);
    await Promise.all([api('/admin/stores'), api('/admin/staff')]);
    expect(fetchMock.mock.calls.filter(([u]) => isRefreshCall(u))).toHaveLength(1);
  });

  it('passes a timeout signal to fetch so hung requests cannot stall forever', async () => {
    const fetchMock = vi.fn(() => jsonRes({ ok: true }));
    vi.stubGlobal('fetch', fetchMock);
    await api('/admin/stores');
    const init = fetchMock.mock.calls[0][1];
    expect(init.signal).toBeInstanceOf(AbortSignal);
  });
});
