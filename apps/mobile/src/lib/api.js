import AsyncStorage from '@react-native-async-storage/async-storage';

import { API_BASE_URL, assertApiConfig } from '../constants/config';

let accessToken = null;
let refreshToken = null;
let onSessionExpired = null;
let onRefreshToken = null;

export function setTokens(access, refresh) {
  accessToken = access || null;
  if (refresh !== undefined) refreshToken = refresh || null;
}
export function setRefreshTokenHandler(fn) { onRefreshToken = fn; }
export function getAccessToken() { return accessToken; }
export function getRefreshToken() { return refreshToken; }
export function setSessionExpiredHandler(fn) { onSessionExpired = fn; }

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

// Short-lived read cache for public catalogue GETs — offline browsing.
// Cached data may be stale; checkout always revalidates server-side.
const CACHEABLE_GET = /^\/(categories|stores\/\d+|products\/|store-discovery|brand)/;
// Mutable catalogue data gets a shorter offline-cache window; static reads keep 24h.
const MUTABLE_GET = /^\/(categories|stores\/\d+|products\/|store-discovery)/;
const MUTABLE_TTL_MS = 15 * 60 * 1000;
const STATIC_TTL_MS = 24 * 60 * 60 * 1000;
function cacheTtl(path) { return MUTABLE_GET.test(path) ? MUTABLE_TTL_MS : STATIC_TTL_MS; }

async function readCache(key, ttlMs) {
  try {
    const raw = await AsyncStorage.getItem(key);
    if (!raw) return null;
    const { data, ts } = JSON.parse(raw);
    return Date.now() - ts <= (ttlMs ?? STATIC_TTL_MS) ? { data, ts } : null;
  } catch { return null; }
}

async function writeCache(key, data) {
  try {
    const s = JSON.stringify({ data, ts: Date.now() });
    if (s.length < 400_000) await AsyncStorage.setItem(key, s);
  } catch { /* quota — skip */ }
}

let refreshing = null;

async function tryRefresh() {
  if (!refreshToken) return null;
  if (!refreshing) {
    refreshing = fetch(`${API_BASE_URL}/auth/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify({ refreshToken }),
    })
      .then(async (res) => {
        if (!res.ok) return null;
        const data = await res.json();
        accessToken = data.accessToken;
        if (data.refreshToken) refreshToken = data.refreshToken;
        // persist rotated refresh token via callback set by auth layer
        if (onRefreshToken) onRefreshToken(data.refreshToken);
        return data;
      })
      .catch(() => null)
      .finally(() => { refreshing = null; });
  }
  return refreshing;
}

// Single-flight session refresh — auth boot and 401 retries share one rotation.
export function refreshSession() {
  return tryRefresh();
}

/**
 * api(path, opts) — JSON client. opts: method, body, params, auth, idemKey.
 */
export async function api(path, { method = 'GET', body, params, auth = true, idemKey, noCache, guestToken } = {}) {
  assertApiConfig();
  const qs = params
    ? '?' + Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '')
        .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(String(v))}`).join('&')
    : '';
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (auth && accessToken) headers.Authorization = `Bearer ${accessToken}`;
  if (idemKey) headers['Idempotency-Key'] = idemKey;
  if (guestToken) headers['X-Guest-Token'] = guestToken;

  const doFetch = () => fetch(`${API_BASE_URL}${path}${qs}`, {
    method, headers, body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  const cacheable = method === 'GET' && !auth && !noCache && CACHEABLE_GET.test(path);
  const ckey = cacheable ? `f2c.catCache.${path}${qs}` : null;
  const cttl = cacheable ? cacheTtl(path) : null;

  let res;
  try {
    res = await doFetch();
  } catch (e) {
    if (ckey) {
      const hit = await readCache(ckey, cttl);
      if (hit) {
        if (hit.data && typeof hit.data === 'object') hit.data.__cachedAt = hit.ts;
        return hit.data;
      }
    }
    throw new ApiError(0, 'OFFLINE', 'No connection to the server. Check your network and try again.');
  }
  if (res.status === 401 && auth) {
    const refreshed = await tryRefresh();
    if (refreshed) {
      headers.Authorization = `Bearer ${accessToken}`;
      res = await doFetch();
    } else {
      accessToken = null;
      if (onSessionExpired) onSessionExpired();
      throw new ApiError(401, 'UNAUTHENTICATED', 'Session expired. Please sign in again.');
    }
  }

function friendlyHttpMessage(status) {
  if (status === 401) return 'Session expired. Please sign in again.';
  if (status === 403) return 'You do not have permission to perform this action.';
  if (status === 404) return 'The requested item could not be found.';
  if (status === 409) return 'This item changed elsewhere. Please refresh and try again.';
  if (status === 429) return 'Too many requests. Please wait a moment and try again.';
  if (status >= 500) return 'Something went wrong on our side. Please try again shortly.';
  return 'Could not complete your request. Please try again.';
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
  return data;
}

export function newIdempotencyKey() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
}
