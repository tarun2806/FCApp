import { defineConfig, devices } from '@playwright/test';

/**
 * E2E tests run against a disposable backend + database created per run by
 * `npm run test:e2e` (scripts/e2e.sh — see docs/development/e2e-testing-guide.md).
 * The script sets E2E_BASE_URL (customer-web vite on :5199) and E2E_API_URL
 * (backend on :18082); defaults below match that layout.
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
