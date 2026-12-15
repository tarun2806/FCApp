import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import LocationSheet from '../../src/components/LocationSheet.jsx';
import { CartProvider } from '../../src/lib/cart.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { AuthProvider } from '../../src/lib/auth.jsx';
import { resetSessionGate, setAccessToken } from '../../src/lib/api.js';

const json = (data, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

function PathProbe() {
  const loc = useLocation();
  return <div data-testid="path">{loc.pathname}</div>;
}

function Harness({ authed = false, onClose = () => {} }) {
  return (
    <MemoryRouter initialEntries={['/']}>
      <ToastProvider>
        <AuthProvider>
          <CartProvider>
            <LocationSheet open onClose={onClose} />
            <PathProbe />
          </CartProvider>
        </AuthProvider>
      </ToastProvider>
    </MemoryRouter>
  );
}

afterEach(cleanup);

const fetchMock = vi.fn();

beforeEach(() => {
  fetchMock.mockReset();
  sessionStorage.clear();
  localStorage.clear();
  setAccessToken(null);
  resetSessionGate();
  vi.stubGlobal('fetch', fetchMock);
  fetchMock.mockImplementation((url) => {
    const u = String(url);
    if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
    if (u.includes('/addresses')) return json({ content: [] });
    if (u.includes('/cart')) return json({ items: [] });
    if (u.includes('/store-discovery')) {
      return json({ serviceable: true, recommendedStoreId: 7,
        outlets: [{ storeId: 7, name: 'HSR Outlet', area: 'HSR Layout', deliveryFee: 20 }] });
    }
    return json({});
  });
});

describe('LocationSheet', () => {
  it('renders all location options', async () => {
    render(<Harness />);
    expect(await screen.findByText('Set your delivery location')).toBeTruthy();
    expect(screen.getByText('Use my Current Location')).toBeTruthy();
    expect(screen.getByText('Request address from a friend')).toBeTruthy();
    expect(screen.getByText('Search your Location')).toBeTruthy();
  });

  it('close button and Escape both dismiss', async () => {
    const onClose = vi.fn();
    render(<Harness onClose={onClose} />);
    await screen.findByText('Set your delivery location');
    fireEvent.click(screen.getByRole('button', { name: /close/i }));
    expect(onClose).toHaveBeenCalled();
    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it('Search your Location navigates to /location', async () => {
    render(<Harness />);
    await screen.findByText('Set your delivery location');
    fireEvent.click(screen.getByText('Search your Location'));
    await waitFor(() => expect(screen.getByTestId('path').textContent).toBe('/location'));
  });

  it('GPS success runs store discovery with coordinates', async () => {
    Object.defineProperty(navigator, 'geolocation', {
      value: { getCurrentPosition: (ok) => ok({ coords: { latitude: 12.9, longitude: 77.6, accuracy: 15 } }) },
      configurable: true,
    });
    const onClose = vi.fn();
    render(<Harness onClose={onClose} />);
    await screen.findByText('Set your delivery location');
    fireEvent.click(screen.getByRole('button', { name: /enable/i }));
    await waitFor(() => {
      const call = fetchMock.mock.calls.find(([u]) => String(u).includes('/store-discovery'));
      expect(call).toBeTruthy();
      expect(JSON.parse(call[1].body)).toMatchObject({ latitude: 12.9, longitude: 77.6 });
    });
    await waitFor(() => expect(onClose).toHaveBeenCalled());
  });

  it('GPS denied shows guidance and does not call discovery', async () => {
    Object.defineProperty(navigator, 'geolocation', {
      value: { getCurrentPosition: (_ok, err) => err({ code: 1 }) },
      configurable: true,
    });
    render(<Harness />);
    await screen.findByText('Set your delivery location');
    fireEvent.click(screen.getByRole('button', { name: /enable/i }));
    await screen.findByText(/declined/i);
    expect(fetchMock.mock.calls.some(([u]) => String(u).includes('/store-discovery'))).toBe(false);
  });

  it('shows saved addresses for signed-in customers', async () => {
    fetchMock.mockImplementation((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ accessToken: 't', user: { id: 1, userType: 'CUSTOMER', phone: '+919800000001' } });
      if (u.includes('/addresses')) return json({ content: [{ id: 5, label: 'Home', line1: '1st Main', area: 'HSR', city: 'Bengaluru', pincode: '560102', isDefault: true }] });
      if (u.includes('/cart')) return json({ items: [] });
      return json({});
    });
    render(<Harness />);
    expect(await screen.findByText('Saved addresses')).toBeTruthy();
    expect(screen.getByText('Home')).toBeTruthy();
  });

  it('shows "store is offline" when covering outlets are not accepting orders', async () => {
    Object.defineProperty(navigator, 'geolocation', {
      value: { getCurrentPosition: (ok) => ok({ coords: { latitude: 12.9, longitude: 77.6, accuracy: 15 } }) },
      configurable: true,
    });
    fetchMock.mockImplementation((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
      if (u.includes('/store-discovery')) {
        return json({ serviceable: false, recommendedStoreId: null, outlets: [],
          unavailableOutlets: [{ storeId: 3, name: 'HSR Outlet', area: 'HSR Layout',
            reason: 'Outlet is not accepting orders — Kitchen closed; expected back soon' }] });
      }
      return json({});
    });
    render(<Harness />);
    await screen.findByText('Set your delivery location');
    fireEvent.click(screen.getByRole('button', { name: /enable/i }));
    expect(await screen.findByText(/store is offline/i)).toBeTruthy();
    expect(screen.getByText(/HSR Outlet/)).toBeTruthy();
  });

  it('shows "not deliverable" when no outlet covers the location', async () => {
    Object.defineProperty(navigator, 'geolocation', {
      value: { getCurrentPosition: (ok) => ok({ coords: { latitude: 12.9, longitude: 77.6, accuracy: 15 } }) },
      configurable: true,
    });
    fetchMock.mockImplementation((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
      if (u.includes('/store-discovery')) {
        return json({ serviceable: false, recommendedStoreId: null, outlets: [], unavailableOutlets: [] });
      }
      return json({});
    });
    render(<Harness />);
    await screen.findByText('Set your delivery location');
    fireEvent.click(screen.getByRole('button', { name: /enable/i }));
    expect(await screen.findByText(/not deliverable/i)).toBeTruthy();
  });
});
