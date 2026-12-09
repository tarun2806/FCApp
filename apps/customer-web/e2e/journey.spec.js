import { test, expect } from '@playwright/test';
import { fixtures } from './helpers/fixtures.js';
import { uiLogin, addrA } from './helpers/customer.js';
import { post, put, expectOk } from './helpers/api.js';

const fx = fixtures;

async function setLocation(page) {
  await page.goto('/');
  await page.evaluate(() => localStorage.setItem('f2c.location',
    JSON.stringify({ storeId: 1, outletName: 'HSR Layout', label: 'HSR Layout' })));
}

test.describe('golden journey — UI', () => {
  test('browse → product → add to cart → cart → checkout quote', async ({ page }) => {
    const { session } = await uiLogin(page);
    const token = session.accessToken;
    // Cart requires a delivery context (address) before items can be added.
    const addr = expectOk(await post('/addresses', addrA(), { token }), 'addr');
    await put('/cart/context', { addressId: addr.id }, { token });

    await setLocation(page);
    await page.reload({ waitUntil: 'networkidle' });

    // Home shows products
    await expect(page.getByText('E2E Tomato').first()).toBeVisible({ timeout: 10000 });

    // Product detail → select 1 kg variant → add to cart
    await page.goto('/p/e2e-tomato?storeId=1');
    await expect(page.getByText('E2E Tomato').first()).toBeVisible({ timeout: 10000 });
    await page.getByRole('button', { name: '1 kg' }).click();
    const addBtn = page.getByRole('button', { name: /add to cart/i }).first();
    await expect(addBtn).toBeVisible({ timeout: 8000 });
    await addBtn.click();
    await page.waitForTimeout(800);

    // Cart page shows the item
    await page.goto('/cart');
    await page.waitForLoadState('networkidle');
    await expect(page.getByText(/E2E Tomato/i).first()).toBeVisible({ timeout: 10000 });

    // Checkout renders (address already set as cart context)
    await page.goto('/checkout');
    await page.waitForLoadState('networkidle');
    await expect(page).not.toHaveURL(/\/login/);
  });
});
