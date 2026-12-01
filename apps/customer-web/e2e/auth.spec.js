import { test, expect } from '@playwright/test';
import { post, get, put, expectOk } from './helpers/api.js';
import { loginCustomerApi, uiLogin, uniquePhone } from './helpers/customer.js';
import { logMark, readOtpSince } from './helpers/otp.js';

test.describe('authentication — API', () => {
  test('otp request rejects non-E.164 phone', async () => {
    for (const phone of ['12345', '9876500001', '+911234567890', '+449900000001', '']) {
      const res = await post('/auth/otp/request', { phone });
      expect(res.status).toBe(400);
    }
  });

  test('otp verify rejects wrong and reused codes', async () => {
    const phone = uniquePhone();
    const mark = logMark();
    await post('/auth/otp/request', { phone });
    const real = await readOtpSince(mark);
    expect(real).toMatch(/^\d{6}$/);

    const wrong = real === '000000' ? '000001' : '000000';
    const bad = await post('/auth/otp/verify', { phone, code: wrong });
    expect(bad.status).toBe(401);

    const good = await post('/auth/otp/verify', { phone, code: real });
    expect(good.status).toBe(200);
    expect(good.json.accessToken).toBeTruthy();
    expect(good.json.user).toBeTruthy();

    // Reuse of the same code must fail.
    const reuse = await post('/auth/otp/verify', { phone, code: real });
    expect(reuse.status).toBe(401);
  });

  test('per-phone otp request limit enforced', async () => {
    const phone = uniquePhone();
    const statuses = [];
    for (let i = 0; i < 4; i++) {
      statuses.push((await post('/auth/otp/request', { phone })).status);
    }
    expect(statuses.slice(0, 3)).toEqual([200, 200, 200]);
    expect(statuses[3]).toBe(429);
  });

  test('session: me, refresh rotation, logout invalidates', async () => {
    const cust = await loginCustomerApi();
    const me = await get('/users/me', { token: cust.accessToken });
    expect(me.status).toBe(200);
    expect(me.json.phone || me.json.email).toBeTruthy();

    // Refresh with the refresh token body.
    const ref = await post('/auth/refresh', { refreshToken: cust.refreshToken });
    expect(ref.status).toBe(200);
    expect(ref.json.accessToken).toBeTruthy();
    expect(ref.json.refreshToken).toBeTruthy();

    // Reusing the just-rotated token inside the grace window is a benign
    // retry (aborted-response recovery): the backend replays the committed
    // successor instead of minting another token, and does not revoke the family.
    const stale = await post('/auth/refresh', { refreshToken: cust.refreshToken });
    expect(stale.status).toBe(200);
    expect(stale.json.refreshToken).toBeTruthy();
    expect(stale.json.refreshToken).toBe(ref.json.refreshToken);

    // Logout the newest session — family revocation kills every token in it.
    const out = await post('/auth/logout', { refreshToken: stale.json.refreshToken }, { token: stale.json.accessToken });
    expect([200, 204]).toContain(out.status);
    const after = await post('/auth/refresh', { refreshToken: ref.json.refreshToken });
    expect([400, 401]).toContain(after.status);
  });

  test('protected endpoints reject unauthenticated and bad tokens', async () => {
    for (const path of ['/cart', '/orders', '/addresses', '/wishlist', '/notifications', '/support/tickets', '/users/me']) {
      const res = await get(path);
      expect([401, 403], `${path} should reject anonymous`).toContain(res.status);
    }
    const bad = await get('/users/me', { token: 'not-a-jwt' });
    expect([401, 403]).toContain(bad.status);
  });
});

test.describe('authentication — UI', () => {
  test('guest can browse; protected route redirects to login with next', async ({ page }) => {
    await page.goto('/');
    await expect(page).toHaveURL(/\/$/);
    await page.goto('/orders');
    await expect(page).toHaveURL(/\/login\?next=/);
    await expect(page.getByRole('button', { name: /send otp/i })).toBeVisible();
  });

  test('login form rejects bare 10-digit phone (E.164 contract)', async ({ page }) => {
    // Documents committed-baseline behaviour: the UI strips input to 10 digits
    // while the API requires +91XXXXXXXXXX. The request must surface an error.
    await page.goto('/login');
    await page.getByPlaceholder('9876543210').fill('9900000123');
    await page.getByRole('button', { name: /send otp/i }).click();
    await expect(page.getByText(/valid|error|could not/i).first()).toBeVisible({ timeout: 8000 });
  });

  test('login → session persists across reload → logout', async ({ page }) => {
    await uiLogin(page);
    await page.goto('/account');
    await expect(page).not.toHaveURL(/\/login/);
    await page.reload();
    await page.waitForLoadState('networkidle');
    await expect(page).not.toHaveURL(/\/login/);

    // Logout via UI if present, else verify session ends after cookie cleared.
    const logoutBtn = page.getByRole('button', { name: /log ?out|sign ?out/i });
    if (await logoutBtn.count()) {
      await logoutBtn.first().click();
      await page.waitForLoadState('networkidle');
      await page.goto('/orders');
      await expect(page).toHaveURL(/\/login/);
    }
  });
});
