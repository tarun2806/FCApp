export const APP_NAME = process.env.EXPO_PUBLIC_APP_NAME || 'Farmers2Customers';
export const APP_ENV = (process.env.EXPO_PUBLIC_APP_ENV || (typeof __DEV__ !== 'undefined' && __DEV__ ? 'development' : 'production')).trim().toLowerCase();

/**
 * API base URL resolution — explicit, validated, no silent wrong-target.
 *
 * Development (set in apps/mobile/.env — see .env.example):
 *   Physical device on same network:
 *     EXPO_PUBLIC_API_BASE_URL=http://<your-LAN-IP>:8082/api/v1
 *   Android emulator (10.0.2.2 maps to host loopback):
 *     EXPO_PUBLIC_API_BASE_URL=http://10.0.2.2:8082/api/v1
 *
 * Production builds MUST set EXPO_PUBLIC_API_BASE_URL to an HTTPS public URL —
 * localhost, private LAN IPs, and plain HTTP are rejected in non-dev builds.
 */
const DEV_DEFAULT = 'http://localhost:8082/api/v1';

export function resolveApiBaseUrl(raw, { dev = typeof __DEV__ !== 'undefined' ? __DEV__ : true } = {}) {
  const value = (raw || '').trim();
  if (!value) {
    if (!dev) {
      throw new Error('EXPO_PUBLIC_API_BASE_URL is required for production builds.');
    }
    return DEV_DEFAULT;
  }
  let url;
  try { url = new URL(value); } catch {
    throw new Error(`EXPO_PUBLIC_API_BASE_URL is not a valid URL: ${value}`);
  }
  const isLocal = ['localhost', '127.0.0.1', '10.0.2.2', '::1'].includes(url.hostname)
    || url.hostname.endsWith('.local')
    || /^10\./.test(url.hostname) || /^192\.168\./.test(url.hostname)
    || /^172\.(1[6-9]|2\d|3[01])\./.test(url.hostname);
  if (!dev && isLocal) {
    throw new Error(`EXPO_PUBLIC_API_BASE_URL points at a local/dev host (${url.hostname}) in a non-dev build.`);
  }
  if (!dev && url.protocol !== 'https:') {
    throw new Error(`EXPO_PUBLIC_API_BASE_URL must use HTTPS in non-dev builds (received ${url.protocol}).`);
  }
  return value.replace(/\/+$/, '');
}

export const API_BASE_URL = resolveApiBaseUrl(process.env.EXPO_PUBLIC_API_BASE_URL);

let warned = false;
export function assertApiConfig() {
  if (!warned && typeof __DEV__ !== 'undefined' && !__DEV__ && (/localhost|127\.0\.0\.1|10\.0\.2\.2/.test(API_BASE_URL) || !API_BASE_URL.startsWith('https://'))) {
    warned = true;
    console.warn('[config] API_BASE_URL is not a valid production HTTPS host:', API_BASE_URL);
  }
}
