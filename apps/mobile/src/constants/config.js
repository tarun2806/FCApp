export const APP_NAME = process.env.EXPO_PUBLIC_APP_NAME || 'Farmers2Customers';

/**
 * API base URL resolution — explicit, validated, no silent wrong-target.
 *
 * Development (set in apps/mobile/.env — see .env.example):
 *   iOS simulator / physical device on same network:
 *     EXPO_PUBLIC_API_BASE_URL=http://<your-LAN-IP>:8082/api/v1
 *   Android emulator (10.0.2.2 maps to host loopback):
 *     EXPO_PUBLIC_API_BASE_URL=http://10.0.2.2:8082/api/v1
 *
 * Production builds MUST set EXPO_PUBLIC_API_BASE_URL explicitly — a
 * localhost/dev URL in a release build is a configuration error, not a
 * fallback. Validation runs lazily before the first request.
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
  return value.replace(/\/+$/, '');
}

export const API_BASE_URL = resolveApiBaseUrl(process.env.EXPO_PUBLIC_API_BASE_URL);

let warned = false;
export function assertApiConfig() {
  if (!warned && typeof __DEV__ !== 'undefined' && !__DEV__ && /localhost|127\.0\.0\.1|10\.0\.2\.2/.test(API_BASE_URL)) {
    warned = true;
    console.warn('[config] API_BASE_URL looks like a dev host in a production build:', API_BASE_URL);
  }
}
