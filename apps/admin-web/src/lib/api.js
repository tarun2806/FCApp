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
// Refresh lifecycle guards: /auth/refresh shares a tight per-IP rate-limit
// bucket with /auth/logout, so a dead session must not keep retrying.
let sessionDead = false;        // definitive failure (400/401/403) — latched until next login
let refreshBlockedUntil = 0;    // 429 cooldown honoring Retry-After
let expiredNotified = false;
let refreshTransient = false;   // last refresh attempt failed transiently (network/5xx)

const REQUEST_TIMEOUT_MS = 30_000;
const REFRESH_TIMEOUT_MS = 15_000;

// Combines the client-side timeout with an optional caller abort signal.
// Without a timeout a hung connection would leave `refreshing` pending
// forever and the app stuck on the boot spinner.
function requestSignal(timeoutMs, callerSignal) {
  const timeout = typeof AbortSignal !== 'undefined' && AbortSignal.timeout
    ? AbortSignal.timeout(timeoutMs) : null;
  if (!callerSignal) return timeout;
  if (!timeout) return callerSignal;
  return typeof AbortSignal.any === 'function' ? AbortSignal.any([timeout, callerSignal]) : callerSignal;
}

function notifySessionExpired() {
  if (expiredNotified) return;
  expiredNotified = true;
  accessToken = null;
  try { sessionStorage.setItem('f2c.admin.sessionExpired', '1'); } catch { /* storage unavailable */ }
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
    headers: { 'Content-Type': 'application/json', 'X-Client-Platform': 'web', 'X-Client-App': 'admin' },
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
  if (data?.user?.userType && data.user.userType !== 'STAFF') {
    return { kind: 'rejected', status: 401 };
  }
  accessToken = data?.accessToken || null;
  expiredNotified = false;
  return { kind: 'ok', data };
}

// Cross-tab single-flight key for navigator.locks — every admin tab shares
// the same f2c_refresh cookie, so only one rotation should be in flight per
// browser profile. Without Web Locks the module-level `refreshing` promise
// still dedupes calls within this tab.
const REFRESH_LOCK_NAME = 'f2c.admin.auth.refresh';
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

// Read-only offline cache for admin GETs (sessionStorage, 10 min TTL).
// Mutations are NEVER cached or queued — they fail fast with OFFLINE so the
// operator knows the action did not happen. Cached reads render under the
// connectivity banner's stale-data warning.
const CACHE_TTL_MS = 10 * 60 * 1000;

function readCache(key) {
  try {
    const raw = sessionStorage.getItem(key);
    if (!raw) return null;
    const { data, ts } = JSON.parse(raw);
    return typeof ts === 'number' && Date.now() - ts <= CACHE_TTL_MS ? data : null;
  } catch { return null; }
}

export function clearAdminCache() {
  try {
    const keys = [];
    for (let i = 0; i < sessionStorage.length; i += 1) {
      const k = sessionStorage.key(i);
      if (k && k.startsWith('f2c.adminCache.')) keys.push(k);
    }
    keys.forEach((k) => sessionStorage.removeItem(k));
  } catch { /* ignore storage errors */ }
}

function friendlyHttpMessage(status) {
  if (status === 401) return 'Session expired. Please sign in again.';
  if (status === 403) return 'You do not have permission to perform this action.';
  if (status === 404) return 'The requested record could not be found.';
  if (status === 409) return 'This record changed elsewhere. Refresh and try again.';
  if (status === 429) return 'Too many requests. Please wait a moment and try again.';
  if (status >= 500) return 'Server error. Please try again shortly.';
  return 'Could not complete your request. Please try again.';
}

function writeCache(key, data) {
  try {
    const s = JSON.stringify({ data, ts: Date.now() });
    if (s.length < 400_000) sessionStorage.setItem(key, s);
  } catch { /* quota — skip */ }
}

// Targeted invalidation: after a successful mutation, drop only the cached
// GET entries for the resource families the mutation can affect. Cache keys
// are `f2c.adminCache.<path><query>`; unmatched mutations clear the whole
// admin cache (still scoped to this app's own sessionStorage only).
const CACHE_INVALIDATION = [
  [/^\/admin\/products/, ['/admin/products', '/admin/stores', '/admin/analytics']],
  [/^\/admin\/categories/, ['/admin/categories', '/admin/products', '/admin/stores', '/admin/analytics']],
  [/^\/admin\/stores/, ['/admin/stores', '/admin/analytics']],
  [/^\/admin\/coupons/, ['/admin/coupons', '/admin/analytics']],
  [/^\/admin\/imports/, ['/admin/products', '/admin/stores', '/admin/analytics']],
  [/^\/admin\/(settings|brand|staff|support|audit-logs|delivery-providers|payments|refunds|reconciliation)/,
    ['/admin/settings', '/admin/brand', '/admin/staff', '/admin/support', '/admin/audit-logs', '/admin/delivery-providers', '/admin/payments', '/admin/refunds', '/admin/reconciliation']],
];

function invalidateAfterMutation(path) {
  try {
    const prefixes = (CACHE_INVALIDATION.find(([re]) => re.test(path)) || [null, null])[1];
    const keys = [];
    for (let i = 0; i < sessionStorage.length; i++) {
      const k = sessionStorage.key(i);
      if (k && k.startsWith('f2c.adminCache.')) keys.push(k);
    }
    for (const k of keys) {
      const rest = k.slice('f2c.adminCache.'.length);
      const drop = prefixes ? prefixes.some((p) => rest.startsWith(p)) : true;
      if (drop) sessionStorage.removeItem(k);
    }
  } catch { /* storage unavailable — TTL still bounds staleness */ }
}

/**
 * api(path, opts) — JSON client.
 * opts: method, body (object), params (object), auth (bool, default true), idemKey.
 */
export async function api(path, { method = 'GET', body, params, auth = true, idemKey, signal, headers: extraHeaders } = {}) {
  const url = new URL(`${API_BASE_URL}${path}`);
  if (params) {
    for (const [k, v] of Object.entries(params)) {
      if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, String(v));
    }
  }
  const isForm = typeof FormData !== 'undefined' && body instanceof FormData;
  const headers = { Accept: 'application/json', 'X-Client-Platform': 'web', 'X-Client-App': 'admin', ...(extraHeaders || {}) };
  if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json';
  if (auth && accessToken) headers.Authorization = `Bearer ${accessToken}`;
  if (idemKey) headers['Idempotency-Key'] = idemKey;
  const payload = body === undefined ? undefined : (isForm ? body : JSON.stringify(body));

  const cacheable = method === 'GET';
  const ckey = cacheable ? `f2c.adminCache.${path}${url.search}` : null;

  let res;
  const reqSignal = requestSignal(REQUEST_TIMEOUT_MS, signal);
  try {
    res = await fetch(url, {
      method,
      headers,
      credentials: 'include',
      body: payload,
      signal: reqSignal,
    });
  } catch (e) {
    // Caller-initiated abort is not a connectivity failure — propagate it.
    if (e?.name === 'AbortError' && signal?.aborted) throw e;
    if (ckey) {
      const cached = readCache(ckey);
      if (cached != null) {
        if (cached && typeof cached === 'object') cached.__stale = true;
        return cached;
      }
    }
    throw new ApiError(0, 'OFFLINE', 'No connection to the server. Check your network and try again.');
  }

  if (res.status === 401 && auth) {
    const refreshed = await tryRefresh();
    if (refreshed) {
      headers.Authorization = `Bearer ${accessToken}`;
      res = await fetch(url, { method, headers, credentials: 'include', body: payload, signal: reqSignal });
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
    throw new ApiError(res.status, data?.code, data?.message || data?.detail || friendlyHttpMessage(res.status), data);
  }
  if (ckey && data != null) writeCache(ckey, data);
  else if (!cacheable) invalidateAfterMutation(path);
  return data;
}

export function newIdempotencyKey() {
  return crypto.randomUUID();
}

// multipart upload (api() is JSON-only)
export async function apiUpload(path, formData) {
  const res = await fetch(`${API_BASE_URL}${path}`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${getAccessToken()}` },
    credentials: 'include',
    body: formData,
  });
  const data = await res.json().catch(() => null);
  if (!res.ok) {
    const err = new ApiError(res.status, data?.code, data?.message || data?.detail || friendlyHttpMessage(res.status), data);
    throw err;
  }
  return data;
}

export async function downloadAdminCsv(path, filename, params) {
  const url = new URL(`${API_BASE_URL}${path}`);
  if (params) {
    for (const [k, v] of Object.entries(params)) {
      if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, String(v));
    }
  }
  const res = await fetch(url, {
    headers: { Authorization: `Bearer ${getAccessToken()}` },
    credentials: 'include',
  });
  if (!res.ok) {
    throw new ApiError(res.status, null, friendlyHttpMessage(res.status));
  }
  const blob = await res.blob();
  const href = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = href;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(href);
}
