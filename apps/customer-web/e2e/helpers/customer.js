import { post, get, expectOk } from './api.js';
import { logMark, readOtpSince } from './otp.js';
import { API } from './env.js';

import crypto from 'node:crypto';

/** Unique E.164 test phone (+91 followed by 10 digits starting with 9).
 *  Random per call — Playwright isolates module state per spec file, so a
 *  module counter would collide across files and hit the per-phone OTP limit. */
export function uniquePhone() {
  return `+919${String(crypto.randomInt(0, 1_000_000_000)).padStart(9, '0')}`;
}

/** Full API-level OTP login. Returns { accessToken, refreshToken, user, phone }.
 *  Uses only the controlled LoggingOtpSender dev log — no bypass. */
export async function loginCustomerApi(phone = uniquePhone()) {
  const mark = logMark();
  const req = await post('/auth/otp/request', { phone });
  if (req.status !== 200) throw new Error(`otp request failed: ${req.status} ${JSON.stringify(req.json)}`);
  const code = await readOtpSince(mark);
  if (!code) throw new Error('OTP not found in backend log');
  const res = await post('/auth/otp/verify', { phone, code });
  const data = expectOk(res, 'otp verify');
  return { ...data, phone };
}

/** Establish an authenticated browser session via the real OTP verify endpoint
 *  (refresh cookie), then let the app's own /auth/refresh bootstrap the session.
 *  Used because the committed login UI cannot submit E.164 (see defect report). */
export async function uiLogin(page, phone = uniquePhone()) {
  const mark = logMark();
  await post('/auth/otp/request', { phone });
  const code = await readOtpSince(mark);
  if (!code) throw new Error('OTP not found in backend log');
  await page.goto('/login');
  const res = await page.evaluate(async ({ api, phone, code }) => {
    const r = await fetch(`${api}/auth/otp/verify`, {
      method: 'POST', credentials: 'include',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ phone, code }),
    });
    return { status: r.status, body: await r.json().catch(() => null) };
  }, { api: API, phone, code });
  if (res.status !== 200) throw new Error(`verify via page failed: ${res.status}`);
  await page.reload();
  await page.waitForLoadState('networkidle');
  return { phone, session: res.body }; // session.accessToken available for API setup
}

export function addressBody(overrides = {}) {
  return {
    label: 'Home', contactName: 'E2E Customer', contactPhone: '9876500001',
    line1: '12 E2E Test Street', area: 'HSR Layout', city: 'Bengaluru',
    state: 'Karnataka', pincode: '560102', ...overrides,
  };
}

export const addrA = (overrides = {}) => addressBody({ pincode: '560102', area: 'HSR Layout', ...overrides });
export const addrB = (overrides = {}) => addressBody({ pincode: '560067', area: 'Devarachikkanahalli', ...overrides });
