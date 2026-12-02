import { defineConfig, devices } from '@playwright/test';

/**
 * Admin-web e2e — covered primarily by the customer-web suite; this config
 * is for standalone admin smoke runs. `npm run test:e2e` (scripts/e2e.sh)
 * starts a disposable backend on :18082 and admin-web vite on :5298 and sets
 * E2E_BASE_URL accordingly.
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  retries: process.env.CI ? 1 : 0,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL || process.env.ADMIN_BASE_URL || 'http://localhost:5174',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
  ],
});
