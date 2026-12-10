import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import HomePage from '../../src/pages/HomePage.jsx';
import { AuthProvider, useAuth } from '../../src/lib/auth.jsx';
import { CartProvider } from '../../src/lib/cart.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { LoginModalProvider } from '../../src/lib/loginModal.jsx';
import { LocationSheetProvider } from '../../src/lib/locationSheet.jsx';
import { resetSessionGate, setAccessToken } from '../../src/lib/api.js';

const json = (data, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

function LocationSwitcher() {
  const { setLocation } = useAuth();
  return (
    <div>
      <button onClick={() => setLocation({ pincode: '560001', latitude: 12.97, longitude: 77.59, label: 'MG Road', storeId: 1, outletName: 'Indiranagar' })}>
        switch-loc-1
      </button>
      <button onClick={() => setLocation({ pincode: '560102', latitude: 12.91, longitude: 77.64, label: 'HSR Layout', storeId: 2, outletName: 'Devarachikkanahalli' })}>
        switch-loc-2
      </button>
    </div>
  );
}

function Harness() {
  return (
    <MemoryRouter initialEntries={['/']}>
      <ToastProvider>
        <AuthProvider>
          <LoginModalProvider>
            <CartProvider>
              <LocationSheetProvider>
                <LocationSwitcher />
                <HomePage />
              </LocationSheetProvider>
            </CartProvider>
          </LoginModalProvider>
        </AuthProvider>
      </ToastProvider>
    </MemoryRouter>
  );
}

afterEach(cleanup);

describe('HomePage location refresh', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    setAccessToken(null);
    resetSessionGate();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  it('re-resolves outlet and products when delivery location changes while mounted', async () => {
    localStorage.setItem('f2c.location', JSON.stringify({
      pincode: '560001', latitude: 12.97, longitude: 77.59, label: 'MG Road', storeId: 1, outletName: 'Indiranagar',
    }));

    fetchMock.mockImplementation((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
      if (u.includes('/store-discovery')) {
        return json({
          serviceable: true,
          recommendedStoreId: 1,
          outlets: [{ storeId: 1, name: 'Indiranagar' }],
        });
      }
      if (u.includes('/stores/1/products')) {
        return json({ content: [{ productId: 10, slug: 'mango', name: 'Alphonso Mango', variants: [{ variantId: 101, unitPrice: 120, availabilityStatus: 'IN_STOCK' }] }] });
      }
      if (u.includes('/stores/2/products')) {
        return json({ content: [{ productId: 20, slug: 'tomato', name: 'Nati Tomato', variants: [{ variantId: 201, unitPrice: 40, availabilityStatus: 'IN_STOCK' }] }] });
      }
      if (u.includes('/stores/')) return json({ operatingStatus: 'OPEN', acceptsOrders: true });
      if (u.includes('/categories')) return json([]);
      return json({});
    });

    render(<Harness />);
    expect(await screen.findByText('Fresh today at Indiranagar')).toBeTruthy();
    expect(await screen.findByText('Alphonso Mango')).toBeTruthy();

    // Update mock for second location discovery
    fetchMock.mockImplementation((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
      if (u.includes('/store-discovery')) {
        return json({
          serviceable: true,
          recommendedStoreId: 2,
          outlets: [{ storeId: 2, name: 'Devarachikkanahalli' }],
        });
      }
      if (u.includes('/stores/2/products')) {
        return json({ content: [{ productId: 20, slug: 'tomato', name: 'Nati Tomato', variants: [{ variantId: 201, unitPrice: 40, availabilityStatus: 'IN_STOCK' }] }] });
      }
      if (u.includes('/stores/')) return json({ operatingStatus: 'OPEN', acceptsOrders: true });
      if (u.includes('/categories')) return json([]);
      return json({});
    });

    fireEvent.click(screen.getByText('switch-loc-2'));
    expect(await screen.findByText('Fresh today at Devarachikkanahalli')).toBeTruthy();
    expect(await screen.findByText('Nati Tomato')).toBeTruthy();
  });

  it('ignores stale async response when a newer location is selected', async () => {
    localStorage.setItem('f2c.location', JSON.stringify({
      pincode: '560001', latitude: 12.97, longitude: 77.59, label: 'MG Road', storeId: 1, outletName: 'Indiranagar',
    }));

    let resolveSlowDiscovery;
    let callNum = 0;

    fetchMock.mockImplementation((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
      if (u.includes('/store-discovery')) {
        callNum++;
        if (callNum === 1) {
          return new Promise((resolve) => {
            resolveSlowDiscovery = () => resolve(new Response(JSON.stringify({
              serviceable: true,
              recommendedStoreId: 1,
              outlets: [{ storeId: 1, name: 'SlowOutlet' }],
            }), { status: 200, headers: { 'Content-Type': 'application/json' } }));
          });
        }
        return json({ serviceable: true, recommendedStoreId: 2, outlets: [{ storeId: 2, name: 'FastOutlet' }] });
      }
      if (u.includes('/stores/2/products')) {
        return json({ content: [{ productId: 20, slug: 'beans', name: 'Fresh Beans', variants: [{ variantId: 201, unitPrice: 50, availabilityStatus: 'IN_STOCK' }] }] });
      }
      if (u.includes('/stores/')) return json({ operatingStatus: 'OPEN', acceptsOrders: true });
      if (u.includes('/categories')) return json([]);
      return json({});
    });

    render(<Harness />);
    await waitFor(() => expect(resolveSlowDiscovery).toBeTypeOf('function'));

    // Switch to location 2 BEFORE location 1's discovery resolves
    fireEvent.click(screen.getByText('switch-loc-2'));
    expect(await screen.findByText('Fresh today at FastOutlet')).toBeTruthy();

    // Now resolve the stale first discovery — must NOT overwrite FastOutlet!
    resolveSlowDiscovery();
    await waitFor(() => expect(screen.getByText('Fresh today at FastOutlet')).toBeTruthy());
    expect(screen.queryByText('Fresh today at SlowOutlet')).toBeNull();
  });
});
