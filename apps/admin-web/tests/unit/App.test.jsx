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
  expect(screen.getByText(/Staff sign in/i)).toBeTruthy();
});

test('shows a retry screen when session restore fails transiently', async () => {
  // Network-level failure -> session may still be valid; offer retry, not login.
  vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new Error('offline'))));
  render(<App />);
  expect(await screen.findByText(/session could not be restored/i, {}, { timeout: 4000 })).toBeTruthy();
  expect(screen.queryByText(/Staff sign in/i)).toBeNull();
});

test('preserves the intended destination through the login redirect', async () => {
  vi.stubGlobal('fetch', vi.fn(refreshRejected));
  await router.navigate('/orders?status=OPEN');
  render(<App />);
  expect(await screen.findByText(/Staff sign in/i)).toBeTruthy();
  expect(router.state.location.pathname).toBe('/login');
  expect(router.state.location.search).toContain('next=');
  expect(decodeURIComponent(router.state.location.search)).toContain('/orders?status=OPEN');
});
