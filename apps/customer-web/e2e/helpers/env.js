/** Shared E2E environment — backend under test + seeded admin credentials. */
export const API = process.env.E2E_API_URL || 'http://localhost:18082/api/v1';
export const BASE_URL = process.env.E2E_BASE_URL || 'http://localhost:5199';
export const ADMIN_EMAIL = process.env.F2C_ADMIN_EMAIL || 'admin@farmers2customers.local';
export const ADMIN_PASSWORD = process.env.F2C_ADMIN_PASSWORD || 'admin-password';

/**
 * Fixture seeding writes real catalogue rows (products, prices, inventory,
 * coupons) through the admin API. It must only ever run against a backend
 * that explicitly identifies as disposable (GET /api/v1/environment →
 * env="e2e"). Port checks alone are NOT proof — a dev backend can share a
 * port convention. `npm run test:e2e` (scripts/e2e.sh) always provides such
 * a backend; F2C_E2E_ALLOW_SHARED_BACKEND=1 is the deliberate override.
 */
export async function assertDisposableTarget() {
  if (process.env.F2C_E2E_ALLOW_SHARED_BACKEND === '1') return;
  try {
    const res = await fetch(`${API}/environment`);
    const env = res.ok ? await res.json() : null;
    if (env?.env === 'e2e') return;
  } catch { /* fall through to failure */ }
  throw new Error(
    `Refusing to seed E2E fixtures into ${API} — backend did not identify as ` +
    'a disposable E2E environment (expected GET /environment → env="e2e"). ' +
    'Launch the E2E backend with -Df2c.env-label=e2e / F2C_ENV_LABEL=e2e, ' +
    'or set F2C_E2E_ALLOW_SHARED_BACKEND=1 to override deliberately.');
}
