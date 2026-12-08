import { API_BASE_URL } from '../constants/config.js';

let accessToken = null;
let onSessionExpired = null;

export function setAccessToken(token) {
  accessToken = token;
}

export function getAccessToken() {
  return accessToken;
}

export function setSessionExpiredHandler(fn) {
  onSessionExpired = fn;
}

export class ApiError extends Error {
  constructor(status, code, message, details) {
    super(message || 'Request failed');
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

async function parseError(res) {
  try {
    const body = await res.json();
    return new ApiError(res.status, body?.code, body?.message || body?.detail || `HTTP ${res.status}`, body);
  } catch {
    return new ApiError(res.status, 'HTTP_' + res.status, `HTTP ${res.status}`);
  }
}

let refreshing = null;

const REQUEST_TIMEOUT_MS = 30_000;
const REFRESH_TIMEOUT_MS = 15_000;

// Client-side timeout so a hung connection cannot leave `refreshing` pending
// forever (which would keep the app on its boot spinner indefinitely).
function requestSignal(timeoutMs) {
  return typeof AbortSignal !== 'undefined' && AbortSignal.timeout
    ? AbortSignal.timeout(timeoutMs) : undefined;
}

async function tryRefresh() {
  if (!refreshing) {
    refreshing = fetch(`${API_BASE_URL}/auth/refresh`, {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json' },
      body: '{}',
      signal: requestSignal(REFRESH_TIMEOUT_MS),
    })
      .then(async (res) => {
        const text = await res.text().catch(() => '');
        if (!res.ok || !text) return null;
        const data = JSON.parse(text);
        accessToken = data.accessToken;
        return data;
      })
      .catch(() => null)
      .finally(() => { refreshing = null; });
  }
  return refreshing;
}

// Single-flight session refresh — safe to call from multiple places
// concurrently (auth boot + 401 retry share one rotation).
export function refreshSession() {
  return tryRefresh();
}

// Short-lived read cache for public catalogue GETs — lets browsing continue
// offline. Cached data may be stale; checkout always revalidates server-side.
const CACHEABLE_GET = /^\/(categories|stores\/\d+|products\/|store-discovery|brand)/;
// Mutable catalogue data (products, prices, stock, categories, outlets) gets a
// short TTL so admin changes propagate quickly; truly static reads keep 24h.
const MUTABLE_GET = /^\/(categories|stores\/\d+|products\/|store-discovery)/;
const MUTABLE_TTL_MS = 15 * 60 * 1000;
const STATIC_TTL_MS = 24 * 60 * 60 * 1000;
function cacheTtl(path) { return MUTABLE_GET.test(path) ? MUTABLE_TTL_MS : STATIC_TTL_MS; }

function cacheKey(url) { return 'f2c.catCache.' + url.pathname + url.search; }

function readCache(key, ttlMs) {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return null;
    const { data, ts } = JSON.parse(raw);
    if (Date.now() - ts > (ttlMs ?? STATIC_TTL_MS)) return null;
    return data;
  } catch { return null; }
}

function writeCache(key, data) {
  try {
    const s = JSON.stringify({ data, ts: Date.now() });
    if (s.length < 400_000) localStorage.setItem(key, s);
  } catch { /* quota — skip caching */ }
}

/**
 * api(path, opts) — JSON client.
 * opts: method, body (object), params (object), auth (bool, default true), idemKey.
 */
export async function api(path, { method = 'GET', body, params, auth = true, idemKey, noCache, guestToken } = {}) {
  const url = new URL(`${API_BASE_URL}${path}`);
  if (params) {
    for (const [k, v] of Object.entries(params)) {
      if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, String(v));
    }
  }
  const isForm = typeof FormData !== 'undefined' && body instanceof FormData;
  const headers = { Accept: 'application/json' };
  if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json';
  if (auth && accessToken) headers.Authorization = `Bearer ${accessToken}`;
  if (guestToken) headers['X-Guest-Token'] = guestToken;
  if (idemKey) headers['Idempotency-Key'] = idemKey;
  const payload = body === undefined ? undefined : (isForm ? body : JSON.stringify(body));

  const cacheable = method === 'GET' && auth === false && !noCache && CACHEABLE_GET.test(path);
  const ckey = cacheable ? cacheKey(url) : null;
  const cttl = cacheable ? cacheTtl(path) : null;

  let res;
  try {
    res = await fetch(url, {
      method,
      headers,
      credentials: 'include',
      body: payload,
      signal: requestSignal(REQUEST_TIMEOUT_MS),
    });
  } catch (e) {
    if (ckey) {
      const cached = readCache(ckey, cttl);
      if (cached != null) {
        if (typeof cached === 'object') cached.__cachedAt = JSON.parse(localStorage.getItem(ckey)).ts;
        return cached;
      }
    }
    throw new ApiError(0, 'OFFLINE', 'No connection to the server. Check your network and try again.');
  }

  if (res.status === 401 && auth) {
    const refreshed = await tryRefresh();
    if (refreshed) {
      headers.Authorization = `Bearer ${accessToken}`;
      res = await fetch(url, { method, headers, credentials: 'include', body: payload, signal: requestSignal(REQUEST_TIMEOUT_MS) });
    } else {
      accessToken = null;
      if (onSessionExpired) onSessionExpired();
      throw new ApiError(401, 'UNAUTHENTICATED', 'Session expired. Please sign in again.');
    }
  }

  if (res.status === 204) return null;
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    throw new ApiError(res.status, data?.code, data?.message || data?.detail || `HTTP ${res.status}`, data);
  }
  if (ckey && data != null) writeCache(ckey, data);
  return data;
}

export function newIdempotencyKey() {
  return crypto.randomUUID();
}
