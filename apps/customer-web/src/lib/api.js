import { API_BASE_URL } from '../constants/config.js';

let accessToken = null;
let onSessionExpired = null;

export function setAccessToken(token) {
  accessToken = token;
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

let refreshing = null;
// Refresh lifecycle guards: /auth/refresh shares a tight per-IP rate-limit
// bucket with /auth/logout, so a dead session must not keep retrying.
let sessionDead = false;        // definitive failure (400/401/403) — latched until next login
let refreshBlockedUntil = 0;    // 429 cooldown honoring Retry-After
let expiredNotified = false;
let refreshTransient = false;   // last refresh attempt failed transiently (network/5xx)

const REQUEST_TIMEOUT_MS = 30_000;
const REFRESH_TIMEOUT_MS = 15_000;

// Client-side timeout so a hung connection cannot leave `refreshing` pending
// forever (which would keep the app on its boot spinner indefinitely).
function requestSignal(timeoutMs) {
  return typeof AbortSignal !== 'undefined' && AbortSignal.timeout
    ? AbortSignal.timeout(timeoutMs) : undefined;
}

function notifySessionExpired() {
  if (expiredNotified) return;
  expiredNotified = true;
  accessToken = null;
  if (onSessionExpired) onSessionExpired();
}

// Called after a successful login/boot refresh so a previously dead session
// can attempt refresh again.
export function resetSessionGate() {
  sessionDead = false;
  refreshBlockedUntil = 0;
  expiredNotified = false;
  refreshTransient = false;
}

export function isRefreshRateLimited() {
  return !sessionDead && Date.now() < refreshBlockedUntil;
}

// True when the most recent refresh attempt failed for a transient reason
// (network error, timeout, 5xx) rather than a definitive auth rejection.
export function isRefreshTransient() {
  return !sessionDead && !isRefreshRateLimited() && refreshTransient;
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// One refresh HTTP call. Returns a classified outcome so the caller can
// decide between retry, transient backoff and definitive session death.
async function refreshOnce() {
  const res = await fetch(`${API_BASE_URL}/auth/refresh`, {
    method: 'POST',
    credentials: 'include',
    headers: { 'Content-Type': 'application/json', 'X-Client-Platform': 'web' },
    body: '{}',
    signal: requestSignal(REFRESH_TIMEOUT_MS),
  });
  const text = await res.text().catch(() => '');
  if (res.status === 429) {
    const retryAfter = Number(res.headers.get('Retry-After'));
    refreshBlockedUntil = Date.now()
      + (Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter * 1000 : 60_000);
    return { kind: 'rate-limited' };
  }
  if (!res.ok) {
    // 400 = no refresh credential presented; 401/403 = rejected. Anything
    // else (5xx, unexpected) is transient: keep the session.
    if (res.status === 400 || res.status === 401 || res.status === 403) {
      return { kind: 'rejected', status: res.status };
    }
    refreshTransient = true;
    return { kind: 'transient' };
  }
  const data = text ? JSON.parse(text) : null;
  if (data?.user?.userType && data.user.userType !== 'CUSTOMER') {
    return { kind: 'rejected', status: 401 };
  }
  accessToken = data?.accessToken || null;
  expiredNotified = false;
  return { kind: 'ok', data };
}

// Cross-tab single-flight key for navigator.locks — every customer tab shares
// the same f2c_refresh cookie, so only one rotation should be in flight per
// browser profile. Without Web Locks the module-level `refreshing` promise
// still dedupes calls within this tab.
const REFRESH_LOCK_NAME = 'f2c.customer.auth.refresh';
const REFRESH_RETRY_DELAY_MS = 400;

async function tryRefresh() {
  if (sessionDead || Date.now() < refreshBlockedUntil) return null;
  if (!refreshing) {
    refreshTransient = false;
    refreshing = (async () => {
      const run = async () => {
        for (let attempt = 0; attempt < 2; attempt++) {
          if (attempt > 0) await sleep(REFRESH_RETRY_DELAY_MS);
          let out;
          try {
            out = await refreshOnce();
          } catch {
            refreshTransient = true;
            return null;
          }
          if (out.kind === 'ok') return out.data;
          if (out.kind !== 'rejected') return null; // rate-limited or transient
          // A rejection can be an in-flight rotation loser: the backend
          // commits one rotation per refresh token and replays the committed
          // successor to requests that arrive after the commit. Retrying
          // once after a short delay turns that 401 into a successful
          // replay instead of a false session death. A genuinely revoked
          // token simply rejects again and is latched below.
          if (attempt === 0 && out.status !== 400) continue;
          sessionDead = true;
          return null;
        }
        return null;
      };
      try {
        if (typeof navigator !== 'undefined' && navigator.locks?.request) {
          return await navigator.locks.request(REFRESH_LOCK_NAME, run);
        }
        return await run();
      } catch {
        refreshTransient = true;
        return null;
      }
    })().finally(() => { refreshing = null; });
  }
  return refreshing;
}

// Single-flight session refresh — auth boot and 401 retries share one rotation.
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
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== 'object' || typeof parsed.ts !== 'number') return null;
    if (Date.now() - parsed.ts > (ttlMs ?? STATIC_TTL_MS)) return null;
    return parsed;
  } catch { return null; }
}

function friendlyHttpMessage(status) {
  if (status === 401) return 'Please sign in to continue.';
  if (status === 403) return 'You do not have permission to perform this action.';
  if (status === 404) return 'The requested item could not be found.';
  if (status === 409) return 'This item was updated elsewhere. Please refresh and try again.';
  if (status === 429) return 'Too many requests. Please wait a moment and try again.';
  if (status >= 500) return 'Something went wrong on our side. Please try again shortly.';
  return 'Could not complete your request. Please try again.';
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
  const headers = { Accept: 'application/json', 'X-Client-Platform': 'web' };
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
      const entry = readCache(ckey, cttl);
      if (entry && entry.data != null) {
        if (typeof entry.data === 'object') entry.data.__cachedAt = entry.ts;
        return entry.data;
      }
    }
    throw new ApiError(0, 'OFFLINE', 'No connection to the server. Check your network and try again.');
  }

  if (res.status === 401 && auth) {
    const refreshed = await tryRefresh();
    if (refreshed) {
      headers.Authorization = `Bearer ${accessToken}`;
      res = await fetch(url, { method, headers, credentials: 'include', body: payload, signal: requestSignal(REQUEST_TIMEOUT_MS) });
      if (res.status === 401) {
        // Fresh token still rejected — the session is unusable.
        notifySessionExpired();
        throw new ApiError(401, 'UNAUTHENTICATED', 'Session expired. Please sign in again.');
      }
    } else if (isRefreshRateLimited()) {
      // Transient limiter response — keep the session, surface a retryable error.
      throw new ApiError(429, 'RATE_LIMITED', 'Too many requests. Please wait a moment and try again.');
    } else if (sessionDead) {
      notifySessionExpired();
      throw new ApiError(401, 'UNAUTHENTICATED', 'Session expired. Please sign in again.');
    } else {
      // Refresh failed transiently (network/5xx) — the session may still be
      // valid. Keep the user signed in and surface a retryable error.
      throw new ApiError(0, 'REFRESH_UNAVAILABLE',
        'Could not verify your session. Check your connection and try again.');
    }
  }

  if (res.status === 204) return null;
  const text = await res.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }
  if (!res.ok) {
    throw new ApiError(
      res.status,
      data?.code,
      data?.message || data?.detail || friendlyHttpMessage(res.status),
      data,
    );
  }
  if (ckey && data != null) writeCache(ckey, data);
  return data;
}

export function newIdempotencyKey() {
  return crypto.randomUUID();
}
