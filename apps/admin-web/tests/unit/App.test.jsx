import { render, screen } from '@testing-library/react';
import { expect, test, vi } from 'vitest';

import App from '../../src/app/App.jsx';

// No backend in tests — the silent refresh fails and the app shows login.
vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new Error('offline'))));

test('redirects unauthenticated users to the staff login page', async () => {
  render(<App />);
  expect(await screen.findByRole('heading', { level: 1 })).toBeTruthy();
  expect(screen.getByText(/Staff sign in/i)).toBeTruthy();
});
