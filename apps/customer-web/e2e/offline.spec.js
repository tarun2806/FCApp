import { test, expect } from '@playwright/test';
import { uiLogin, addrA } from './helpers/customer.js';
import { post, put, get, expectOk } from './helpers/api.js';
import { fixtures } from './helpers/fixtures.js';

const V = () => fixtures.products.tomato.variants;

async function setLocation(page) {
  const storeId = fixtures.stores.A;
  await page.goto('/');
  await page.evaluate((sid) => localStorage.setItem('f2c.location',
    JSON.stringify({ storeId: sid, outletName: 'HSR Layout', label: 'HSR Layout' })), storeId);
}

test.describe('offline experience', () => {
  test('catalogue remains browsable from cache while offline', async ({ page }) => {
    await setLocation(page);
    await page.reload({ waitUntil: 'networkidle' });
    // Warm the catalogue cache while online.
    await expect(page.getByText('E2E Tomato').first()).toBeVisible({ timeout: 15000 });

    // No reload: the SPA has no service worker, so a cold offline load fails.
    // The already-rendered session must keep showing cached content.
    await page.context().setOffline(true);

    // Offline banner appears and cached products still render.
    await expect(page.getByText(/offline/i).first()).toBeVisible({ timeout: 15000 });
    await expect(page.getByText('E2E Tomato').first()).toBeVisible({ timeout: 10000 });

    await page.context().setOffline(false);
  });

  test('offline cart change is queued, flagged, and synced on reconnect', async ({ page }) => {
    const { session } = await uiLogin(page);
    const token = session.accessToken;
    const addr = expectOk(await post('/addresses', addrA(), { token }), 'addr');
    await put('/cart/context', { addressId: addr.id }, { token });
    await put(`/cart/items/${V()['1kg']}`, { quantity: 2 }, { token });

    await setLocation(page);
    await page.goto('/cart');
    await page.waitForLoadState('networkidle');
    await expect(page.getByText(/E2E Tomato/i).first()).toBeVisible({ timeout: 10000 });

    // Go offline and change quantity — must queue locally, not error.
    await page.context().setOffline(true);
    await page.getByRole('button', { name: 'Increase quantity' }).first().click();
    await expect(page.getByText(/saved offline/i).first()).toBeVisible({ timeout: 10000 });
    await expect(page.getByText(/change\(s\) saved offline/i)).toBeVisible();
    await expect(page.getByText('PENDING').first()).toBeVisible();

    // Reconnect — queued op replays idempotently against the server.
    await page.context().setOffline(false);
    await page.reload({ waitUntil: 'networkidle' });
    await expect(page.getByText(/change\(s\) saved offline/i)).toHaveCount(0, { timeout: 15000 });

    const cart = expectOk(await get('/cart', { token }), 'cart after sync');
    const item = cart.items.find((i) => i.variantId === V()['1kg']);
    expect(item?.quantity).toBe(3);
  });
});
