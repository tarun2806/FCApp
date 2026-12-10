import { expect, test } from '@playwright/test';

const EMAIL = process.env.F2C_ADMIN_EMAIL;
const PASSWORD = process.env.F2C_ADMIN_PASSWORD;
const HAS_CREDS = !!(EMAIL && PASSWORD);

async function login(page) {
  await page.goto('/login');
  await page.getByLabel('Email').fill(EMAIL);
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).toHaveURL(/\/$/, { timeout: 15_000 });
  await expect(page.getByRole('button', { name: 'Account menu' })).toBeVisible({ timeout: 15_000 });
}

// staff/login is rate-limited — keep this to a single login covering the
// whole picker lifecycle: open, failed search, successful search, manual
// click-to-place, confirm, badge, reload persistence.
test.describe('outlet location picker', () => {
  test.skip(!HAS_CREDS, 'Set F2C_ADMIN_EMAIL and F2C_ADMIN_PASSWORD to run authenticated specs');

  test('search failure keeps manual pick working; confirm persists across reload', async ({ page }) => {
    test.setTimeout(90_000);
    await login(page);

    // SPA-navigate: dashboard -> Outlets -> first outlet detail
    await page.getByRole('link', { name: 'Outlets' }).first().click();
    await expect(page).toHaveURL(/\/stores/);
    await page.getByRole('link', { name: /HSR Layout/ }).first().click();
    await expect(page).toHaveURL(/\/stores\/\d+/);

    // Profile tab shows saved coords + confirmed badge (fixture pre-confirms)
    const coordsLine = page.getByText(/Coordinates:/).first();
    await expect(coordsLine).toContainText('12.911600, 77.647400');
    await expect(page.getByText(/^Confirmed/).first()).toBeVisible();

    // Open the picker
    await page.getByRole('button', { name: /Reposition location|Set store location/ }).click();
    const dialog = page.getByRole('dialog');
    await expect(dialog).toBeVisible();
    await expect(dialog.getByText(/12\.911600, 77\.647400/)).toBeVisible();

    // 1) Provider failure -> typed message, manual interaction unaffected
    // (search goes through the backend geo proxy, not a public provider)
    await page.route('**/api/v1/geo/search*', (route) =>
      route.fulfill({ status: 503, contentType: 'application/json', body: '{}' }));
    await dialog.getByPlaceholder(/Search address/).fill('hsr layout');
    await dialog.getByRole('button', { name: 'Search' }).click();
    await expect(dialog.getByText(/unavailable right now/i)).toBeVisible();

    // 2) Manual click-to-place still works while search is down
    const before = await dialog.getByText(/Location:/).textContent();
    await dialog.locator('.leaflet-container').click({ position: { x: 200, y: 200 } });
    await expect(dialog.getByText(/Location:/)).not.toHaveText(before);

    // 3) Successful search picks a result and moves the marker
    await page.unroute('**/api/v1/geo/search*');
    await page.route('**/api/v1/geo/search*', (route) =>
      route.fulfill({
        status: 200, contentType: 'application/json',
        body: JSON.stringify({
          query: 'test market',
          results: [{
            id: 'p1', label: 'Test Market, Bengaluru',
            locality: 'Test Market', city: 'Bengaluru', state: 'Karnataka', pincode: '560068',
            latitude: 12.9340, longitude: 77.6800,
          }],
        }),
      }));
    await dialog.getByPlaceholder(/Search address/).fill('test market');
    await dialog.getByRole('button', { name: 'Search' }).click();
    await dialog.getByRole('button', { name: /Test Market, Bengaluru/ }).click();
    await expect(dialog.getByText(/12\.934000, 77\.680000/)).toBeVisible();

    // 4) Confirm persists via the authorized endpoint
    const putResp = page.waitForResponse(
      (r) => r.url().includes('/admin/stores/') && r.url().endsWith('/location') && r.request().method() === 'PUT');
    await dialog.getByRole('button', { name: 'Confirm location' }).click();
    const resp = await putResp;
    expect(resp.status()).toBe(200);
    await expect(dialog).toBeHidden();

    // 5) Badge stays confirmed; reload preserves coordinates
    await page.reload();
    await expect(page.getByText(/Coordinates:/).first()).toContainText('12.934000, 77.680000');
    await expect(page.getByText(/^Confirmed/).first()).toBeVisible();
  });
});
