import { defineConfig, devices } from '@playwright/test';

/**
 * E2E tests run against a dedicated disposable backend + database.
 * Point E2E_BASE_URL at the customer-web dev server and E2E_API_URL at the
 * backend under test (defaults match the local E2E environment on :5199/:18081).
 */
export default defineConfig({
  testDir: './e2e',
  globalSetup: './e2e/global-setup.js',
  timeout: 30_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  retries: process.env.CI ? 1 : 0,
  workers: 1,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env.E2E_BASE_URL || 'http://localhost:5199',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
  ],
});
