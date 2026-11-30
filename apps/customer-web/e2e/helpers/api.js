import { API } from './env.js';

/** Thin JSON fetch wrapper. Returns { status, json } — never throws on HTTP errors. */
export async function call(path, { method = 'GET', body, token, headers = {}, raw = false } = {}) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      ...(body !== undefined ? { 'content-type': 'application/json' } : {}),
      ...(token ? { authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { /* non-JSON */ }
  if (raw) return { status: res.status, json, text, headers: res.headers };
  return { status: res.status, json };
}

export const get = (path, opts = {}) => call(path, { ...opts, method: 'GET' });
export const post = (path, body, opts = {}) => call(path, { ...opts, method: 'POST', body });
export const put = (path, body, opts = {}) => call(path, { ...opts, method: 'PUT', body });
export const del = (path, opts = {}) => call(path, { ...opts, method: 'DELETE' });
export const patch = (path, body, opts = {}) => call(path, { ...opts, method: 'PATCH', body });

/** Assert helper for API-level tests. */
export function expectOk(res, what = 'request') {
  if (res.status < 200 || res.status >= 300) {
    throw new Error(`${what} failed: HTTP ${res.status} ${JSON.stringify(res.json)?.slice(0, 300)}`);
  }
  return res.json;
}
