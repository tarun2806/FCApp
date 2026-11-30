import { defineConfig, devices } from '@playwright/test';

/**
 * Admin-web e2e — covered primarily by the customer-web suite; this config
 * exists for standalone admin smoke runs. Requires backend on :18081 and
 * the admin dev/preview server (default :5174, preview :4174).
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
