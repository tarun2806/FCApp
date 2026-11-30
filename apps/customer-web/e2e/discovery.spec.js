import { test, expect } from '@playwright/test';
import { post, expectOk } from './helpers/api.js';
import { fixtures } from './helpers/fixtures.js';

const disc = (body) => post('/store-discovery', body);

test.describe('store discovery — API', () => {
  const fx = fixtures;

  test('pincode discovery returns correct outlet', async () => {
    const a = expectOk(await disc({ pincode: '560102' }), 'discovery A');
    expect(a.serviceable).toBe(true);
    expect(a.recommendedStoreId).toBe(fx.stores.A);

    const b = expectOk(await disc({ pincode: '560067' }), 'discovery B');
    expect(b.serviceable).toBe(true);
    expect(b.recommendedStoreId).toBe(fx.stores.B);
  });

  test('unserviceable and invalid pincodes', async () => {
    const unserviceable = expectOk(await disc({ pincode: '110001' }), 'unserviceable');
    expect(unserviceable.serviceable).toBe(false);

    // Malformed pincodes are not format-validated: treated as unserviceable (200).
    // Only a completely empty source set is rejected. Documented behaviour.
    for (const pincode of ['123', '1234567', 'abcdef']) {
      const res = await disc({ pincode });
      expect(res.status).toBe(200);
      expect(res.json.serviceable).toBe(false);
    }
    expect((await disc({ pincode: '' })).status).toBe(400);
  });

  test('coordinate discovery inside and outside radius', async () => {
    const inside = expectOk(await disc({ latitude: 12.9116, longitude: 77.6474 }), 'coords in');
    expect(inside.serviceable).toBe(true);
    expect(inside.recommendedStoreId).toBe(fx.stores.A);

    const outside = expectOk(await disc({ latitude: 13.5, longitude: 80.2 }), 'coords out');
    expect(outside.serviceable).toBe(false);
  });

  test('exactly-one-source validation', async () => {
    expect((await disc({})).status).toBe(400);
    expect((await disc({ pincode: '560102', latitude: 12.9, longitude: 77.6 })).status).toBe(400);
    expect((await disc({ latitude: 12.9 })).status).toBe(400); // missing longitude
  });

  test('inactive/draft outlet is never recommended', async () => {
    // Store 3 stays DRAFT; pincode discovery must never return it.
    const res = expectOk(await disc({ pincode: '560001' }), 'unknown pincode');
    const ids = (res.outlets || []).map((o) => o.storeId);
    expect(ids).not.toContain(fx.stores.INACTIVE);
  });
});

test.describe('discovery — UI', () => {
  test('location-less home browses the active outlet catalogue', async ({ page }) => {
    const errors = [];
    page.on('pageerror', (e) => errors.push(e.message));
    await page.goto('/');
    await page.waitForLoadState('domcontentloaded');
    // No location: homepage falls back to the first ACTIVE outlet's catalogue
    // for browsing (display-only — delivery location is never set silently).
    await expect(page.getByText('E2E Tomato').first()).toBeVisible({ timeout: 10000 });
    await expect(page.getByText(/setting up your area/i)).toHaveCount(0);
    expect(errors).toEqual([]);
  });

  test('location page renders pincode entry', async ({ page }) => {
    await page.goto('/location');
    await expect(page.getByText(/pincode|location|address/i).first()).toBeVisible();
  });
});
