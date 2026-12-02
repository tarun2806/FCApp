import { expect, test } from '@playwright/test';

const EMAIL = process.env.F2C_ADMIN_EMAIL;
const PASSWORD = process.env.F2C_ADMIN_PASSWORD;
const HAS_CREDS = !!(EMAIL && PASSWORD);

const VIEWPORTS = [
  { name: 'small-mobile', width: 320, height: 740 },
  { name: 'mobile', width: 360, height: 800 },
  { name: 'reference', width: 377, height: 697 },
  { name: 'mobile-lg', width: 390, height: 844 },
  { name: 'large-mobile', width: 430, height: 932 },
  { name: 'tablet', width: 768, height: 1024 },
  { name: 'desktop', width: 1280, height: 800 },
  { name: 'desktop-lg', width: 1440, height: 900 },
];

async function login(page) {
  await page.goto('/login');
  await page.getByLabel('Email').fill(EMAIL);
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).toHaveURL(/\/$/, { timeout: 15_000 });
  await expect(page.getByRole('button', { name: 'Account menu' })).toBeVisible({ timeout: 15_000 });
}

async function overflow(page) {
  return page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
}

test.describe('unauthenticated', () => {
  test('redirects to staff login without render-phase warnings', async ({ page }) => {
    const errors = [];
    page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()); });
    page.on('pageerror', (e) => errors.push(String(e)));
    await page.goto('/');
    await expect(page).toHaveURL(/\/login/);
    await expect(page.getByRole('heading', { name: /Admin/i })).toBeVisible();
    expect(errors.filter((e) => /Cannot update a component|RouterProvider/.test(e))).toEqual([]);
  });

  test('login page fits narrow viewport', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 740 });
    await page.goto('/login');
    await expect(page.getByLabel('Email')).toBeVisible();
    expect(await overflow(page)).toBeLessThanOrEqual(0);
  });
});

// NOTE: staff/login is rate-limited (5/min/IP) and /auth/refresh shares a
// 60/hr bucket — keep authenticated logins few and prefer SPA navigation
// (page.goto would force a reload that needs a refresh-token round-trip).
test.describe('authenticated shell', () => {
  test.skip(!HAS_CREDS, 'Set F2C_ADMIN_EMAIL and F2C_ADMIN_PASSWORD to run authenticated specs');
  test.describe.configure({ mode: 'serial' });

  test('boot issues at most one refresh request', async ({ page }) => {
    let refreshCalls = 0;
    page.on('request', (r) => { if (r.url().includes('/auth/refresh')) refreshCalls += 1; });
    await login(page);
    await page.waitForTimeout(1500);
    expect(refreshCalls).toBeLessThanOrEqual(1);
  });

  test('layout fits every target viewport', async ({ page }) => {
    test.setTimeout(120_000);
    await login(page); // lands on dashboard, already authenticated in-memory
    const menuBtn = page.getByRole('button', { name: 'Open menu' });
    const sidebar = page.locator('aside').first();

    for (const vp of VIEWPORTS) {
      await page.setViewportSize({ width: vp.width, height: vp.height });
      await page.waitForTimeout(400);

      expect(await overflow(page), `horizontal overflow at ${vp.name}`).toBeLessThanOrEqual(1);

      if (vp.width < 1024) {
        await expect(menuBtn, `hamburger missing at ${vp.name}`).toBeVisible();
        await expect(sidebar, `sidebar visible at ${vp.name}`).toBeHidden();
        await expect(page.getByText('Gross sales').first()).toBeVisible();
        await expect(page.getByText('Stock alerts')).toBeVisible();
        // Outlet cards/tables render outlet names without horizontal overflow.
        await expect(page.getByRole('heading', { name: 'Outlets' })).toBeVisible();
        await expect(page.getByRole('link', { name: /Layout|Mangammanapalya|Devarachikkanahalli/ }).first()).toBeVisible();
      } else {
        await expect(menuBtn).toBeHidden();
        await expect(sidebar).toBeVisible();
      }
    }
  });

  test('mobile drawer opens, navigates and closes', async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 });
    await login(page);
    await page.getByRole('button', { name: 'Open menu' }).click();
    const drawer = page.getByRole('dialog', { name: 'Navigation' });
    await expect(drawer).toBeVisible();
    // Escape dismisses.
    await page.keyboard.press('Escape');
    await expect(drawer).toBeHidden();
    // Reopen, navigate via SPA, drawer auto-closes.
    await page.getByRole('button', { name: 'Open menu' }).click();
    await drawer.getByRole('link', { name: 'Products' }).first().click();
    await expect(page).toHaveURL(/\/products/);
    await expect(drawer).toBeHidden();
    // Reopen and dismiss via backdrop click.
    await page.getByRole('button', { name: 'Open menu' }).click();
    await expect(drawer).toBeVisible();
    await page.mouse.click(370, 400);
    await expect(drawer).toBeHidden();
    // Return to dashboard via drawer for cleanliness.
    await page.getByRole('button', { name: 'Open menu' }).click();
    await drawer.getByRole('link', { name: 'Dashboard' }).first().click();
    await expect(page).toHaveURL(/\/$/);
  });

  test('tables and forms are usable on mobile', async ({ page }) => {
    await page.setViewportSize({ width: 377, height: 697 });
    await login(page);
    // SPA-navigate to Products via the drawer.
    await page.getByRole('button', { name: 'Open menu' }).click();
    const drawer = page.getByRole('dialog', { name: 'Navigation' });
    await drawer.getByRole('link', { name: 'Products' }).first().click();
    await expect(page).toHaveURL(/\/products/);
    await page.waitForTimeout(800);
    expect(await overflow(page), 'products overflow').toBeLessThanOrEqual(1);
    // Product form via in-app link.
    // Header and empty-state both render a "New product" CTA when the
    // catalogue is empty — either is a valid navigation target.
    await page.getByRole('link', { name: 'New product' }).first().click();
    await expect(page).toHaveURL(/\/products\/new/);
    await page.waitForTimeout(500);
    expect(await overflow(page), 'product form overflow').toBeLessThanOrEqual(1);
    await expect(page.getByLabel('Name', { exact: true })).toBeVisible();
  });

  test('logout returns to login', async ({ page }) => {
    await login(page);
    await page.getByRole('button', { name: 'Account menu' }).click();
    await page.getByRole('button', { name: 'Sign out' }).click();
    await expect(page).toHaveURL(/\/login/, { timeout: 10_000 });
  });
});
