import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

import App, { router } from '../../src/app/App.jsx';
import { resetSessionGate, setAccessToken } from '../../src/lib/api.js';

const refreshRejected = () => Promise.resolve(
  new Response('{}', { status: 400, headers: { 'Content-Type': 'application/json' } }),
);

beforeEach(async () => {
  sessionStorage.clear();
  setAccessToken(null);
  resetSessionGate();
  // The router is a module singleton — reset location between tests.
  await router.navigate('/');
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

test('redirects unauthenticated users to the staff login page', async () => {
  // Definitive refresh rejection (no refresh credential) -> login page.
  vi.stubGlobal('fetch', vi.fn(refreshRejected));
  render(<App />);
  expect(await screen.findByRole('heading', { level: 1 })).toBeTruthy();
  expect(screen.getByText(/Operations sign in/i)).toBeTruthy();
});

test('shows a retry screen when session restore fails transiently', async () => {
  // Network-level failure -> session may still be valid; bounded backoff
  // retries run first (~5.6s), then a retryable error screen — not login.
  vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new Error('offline'))));
  render(<App />);
  expect(await screen.findByText(/session could not be restored/i, {}, { timeout: 9000 })).toBeTruthy();
  expect(screen.queryByText(/Operations sign in/i)).toBeNull();
}, 15000);

test('redirects to login when the refresh cookie belongs to a customer session', async () => {
  // f2c_refresh is shared across apps on this host — a customer-web login
  // rotates it, so admin refresh can return a CUSTOMER profile. That is a
  // definitive non-admin session, not a transient failure.
  vi.stubGlobal('fetch', vi.fn((url) => {
    if (String(url).includes('/auth/refresh')) {
      return Promise.resolve(new Response(JSON.stringify({
        accessToken: 'cust-tok', expiresIn: 900,
        user: { id: 9, userType: 'CUSTOMER', fullName: 'Customer', roles: ['CUSTOMER'] },
      }), { status: 200, headers: { 'Content-Type': 'application/json' } }));
    }
    return Promise.resolve(new Response('{}', { status: 200, headers: { 'Content-Type': 'application/json' } }));
  }));
  render(<App />);
  expect(await screen.findByText(/Operations sign in/i)).toBeTruthy();
});

test('preserves the intended destination through the login redirect', async () => {
  vi.stubGlobal('fetch', vi.fn(refreshRejected));
  await router.navigate('/orders?status=OPEN');
  render(<App />);
  expect(await screen.findByText(/Operations sign in/i)).toBeTruthy();
  expect(router.state.location.pathname).toBe('/login');
  expect(router.state.location.search).toContain('next=');
  expect(decodeURIComponent(router.state.location.search)).toContain('/orders?status=OPEN');
});
