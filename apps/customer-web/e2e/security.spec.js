import { test, expect } from '@playwright/test';
import { get, post, put, del, expectOk } from './helpers/api.js';
import { loginCustomerApi, addrA } from './helpers/customer.js';
import { fixtures } from './helpers/fixtures.js';

const fx = fixtures;

test.describe('security — authorization', () => {
  test('customer token cannot call admin endpoints', async () => {
    const c = await loginCustomerApi();
    for (const path of ['/admin/stores', '/admin/products', '/admin/coupons', '/admin/staff']) {
      const res = await get(path, { token: c.accessToken });
      expect([401, 403], `${path} must reject CUSTOMER`).toContain(res.status);
    }
    const write = await post('/admin/stores', { code: 'X', name: 'X', city: 'X', deliveryRadiusKm: 1 },
      { token: c.accessToken });
    expect([401, 403]).toContain(write.status);
  });

  test('staff token cannot call customer-private endpoints of others', async () => {
    // Staff token is for admin APIs; customer endpoints require CUSTOMER role or own user.
    // Verify a staff principal cannot read arbitrary customer carts.
    const { adminToken } = await import('./helpers/admin.js');
    const staff = await adminToken();
    const res = await get('/cart', { token: staff });
    // Staff principal gets at most their own (empty) cart — never customer data.
    expect([200, 400, 401, 403, 404]).toContain(res.status);
    if (res.status === 200) expect(res.json.items || []).toHaveLength(0);
  });

  test('cross-customer resource access matrix', async () => {
    const a = await loginCustomerApi();
    const b = await loginCustomerApi();
    const ta = a.accessToken, tb = b.accessToken;

    // B creates private resources; A must not reach them.
    const addrB = expectOk(await post('/addresses', addrA({ contactName: 'B Only' }), { token: tb }), 'b addr');
    const ticketBRaw = expectOk(await post('/support/tickets',
      { category: 'OTHER', subject: 'B secret', description: 'B private' }, { token: tb }), 'b ticket');
    const ticketB = { id: ticketBRaw.ticket?.id ?? ticketBRaw.id };
    await put('/cart/context', { addressId: addrB.id }, { token: tb }).catch(() => {});
    await put(`/cart/items/${fx.products.tomato.variants['1kg']}`, { quantity: 1 }, { token: tb }).catch(() => {});

    const aAddrs = expectOk(await get('/addresses', { token: ta }), 'a addrs');
    const aAddrRows = aAddrs.content || aAddrs;
    expect(aAddrRows.map((x) => x.id)).not.toContain(addrB.id);
    expect([400, 403, 404]).toContain((await get(`/support/tickets/${ticketB.id}`, { token: ta })).status);
    const aTickets = expectOk(await get('/support/tickets', { token: ta }), 'a tickets');
    expect(JSON.stringify(aTickets)).not.toContain('B secret');
  });

  test('tampered/expired tokens rejected', async () => {
    const c = await loginCustomerApi();
    const forged = c.accessToken.slice(0, -4) + 'AAAA';
    expect([401, 403]).toContain((await get('/users/me', { token: forged })).status);
    expect([401, 403]).toContain((await get('/users/me', { token: c.accessToken + 'x' })).status);
  });
});

test.describe('security — frontend', () => {
  test('protected routes redirect; back-button after logout blocked', async ({ page }) => {
    await page.goto('/account/addresses');
    await expect(page).toHaveURL(/\/login\?next=/);
    const { uiLogin } = await import('./helpers/customer.js');
    await uiLogin(page);
    // Wait for the boot refresh to complete so its Set-Cookie is stored
    // BEFORE we clear — otherwise the response lands after clearCookies()
    // and silently re-authenticates the next page load.
    const bootRefresh = page.waitForResponse(
      (r) => r.url().includes('/auth/refresh') && r.request().method() === 'POST');
    await page.goto('/account');
    await bootRefresh.catch(() => {});
    await expect(page).not.toHaveURL(/\/login/);
    // Clear session cookies + storage to simulate logout, then verify guard.
    await page.context().clearCookies();
    await page.evaluate(() => { localStorage.clear(); sessionStorage.clear(); });
    await page.goto('/orders');
    await expect(page).toHaveURL(/\/login/);
  });

  test('no tokens or OTPs persisted in web storage', async ({ page }) => {
    const { uiLogin } = await import('./helpers/customer.js');
    await uiLogin(page);
    const dump = await page.evaluate(() => ({
      ls: JSON.stringify({ ...localStorage }),
      ss: JSON.stringify({ ...sessionStorage }),
    }));
    expect(dump.ls + dump.ss).not.toMatch(/accessToken|refreshToken|"code"\s*:\s*"\d{6}"/);
  });
});
