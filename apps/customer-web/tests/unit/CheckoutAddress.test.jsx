import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import CheckoutPage from '../../src/pages/CheckoutPage.jsx';
import { CartProvider } from '../../src/lib/cart.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { AuthProvider } from '../../src/lib/auth.jsx';
import { resetSessionGate, setAccessToken } from '../../src/lib/api.js';

const json = (data, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

const fetchMock = vi.fn();

const ADDRESSES = [
  { id: 5, label: 'Home', contactName: 'Asha', contactPhone: '9800000001',
    line1: '22 Service Rd', area: 'HSR Layout', city: 'Bengaluru', state: 'Karnataka',
    pincode: '560102', isDefault: false },
  { id: 6, label: 'Work', contactName: 'Asha', contactPhone: '9800000001',
    line1: '9 Park St', area: 'Koramangala', city: 'Bengaluru', state: 'Karnataka',
    pincode: '560034', isDefault: true },
];

const QUOTE = { items: [], itemsSubtotal: 100, deliveryCharge: 20, taxTotal: 0, grandTotal: 120,
  eligible: true, paymentMethods: ['COD'], storeName: 'HSR Outlet' };

beforeEach(() => {
  fetchMock.mockReset();
  sessionStorage.clear();
  localStorage.clear();
  setAccessToken(null);
  resetSessionGate();
  vi.stubGlobal('fetch', fetchMock);
  fetchMock.mockImplementation((url, opts = {}) => {
    const u = String(url);
    const method = opts.method || 'GET';
    if (u.includes('/auth/refresh')) return json({ accessToken: 't', user: { id: 1, userType: 'CUSTOMER', phone: '+919800000001', fullName: 'Asha' } });
    if (u.includes('/checkout/quote')) return json(QUOTE);
    if (u.includes('/checkout/place')) return json({ orderNumber: 'F2C-1' });
    if (method === 'POST' && u.includes('/addresses')) return json({ id: 77, ...JSON.parse(opts.body) }, 201);
    if (u.includes('/addresses')) return json({ content: ADDRESSES });
    if (u.includes('/geo/search')) {
      return json({ query: 'q', results: [{ id: 'r', label: 'HSR Layout, Bengaluru',
        latitude: 12.9116, longitude: 77.6474 }] });
    }
    if (u.includes('/cart')) {
      return json({ storeId: 7, storeName: 'HSR Outlet',
        items: [{ variantId: 1, quantity: 2, price: 50, name: 'Tomatoes' }] });
    }
    return json({});
  });
});

afterEach(cleanup);

function Harness() {
  return (
    <MemoryRouter initialEntries={['/checkout']}>
      <ToastProvider>
        <AuthProvider>
          <CartProvider>
            <CheckoutPage />
          </CartProvider>
        </AuthProvider>
      </ToastProvider>
    </MemoryRouter>
  );
}

describe('Checkout address flow (G5)', () => {
  it('preselects the globally selected address over the server default', async () => {
    localStorage.setItem('f2c.addressId', '5');
    render(<Harness />);
    await screen.findByText('1. Delivery address');
    await waitFor(() => {
      const radios = screen.getAllByRole('radio').filter((r) => r.name === 'addr');
      expect(radios).toHaveLength(2);
      expect(radios[0].checked).toBe(true); // id 5 = globally selected
      expect(radios[1].checked).toBe(false); // id 6 = server default
    });
  });

  it('falls back to the default address when nothing is globally selected', async () => {
    render(<Harness />);
    await screen.findByText('1. Delivery address');
    await waitFor(() => {
      const radios = screen.getAllByRole('radio').filter((r) => r.name === 'addr');
      expect(radios[1].checked).toBe(true);
    });
  });

  it('inline new-address form geocodes and saves coordinates', async () => {
    render(<Harness />);
    await screen.findByText('1. Delivery address');
    fireEvent.click(screen.getByText('+ Add new address'));
    const set = (re, value) => fireEvent.change(screen.getByLabelText(re), { target: { value } });
    set(/^Contact name/, 'Ravi');
    set(/^Contact phone/, '9800000002');
    set(/^Pincode/, '560102');
    fireEvent.change(screen.getByLabelText(/^Address line/), { target: { value: '22 Service Rd' } });
    fireEvent.click(screen.getByText('Save address'));
    await waitFor(() => {
      const call = fetchMock.mock.calls.find(([u, o]) => String(u).includes('/addresses') && o?.method === 'POST');
      expect(call).toBeTruthy();
      const body = JSON.parse(call[1].body);
      expect(body.latitude).toBeCloseTo(12.9116);
      expect(body.longitude).toBeCloseTo(77.6474);
    }, { timeout: 4000 });
    // new address becomes the selected one
    await waitFor(() => {
      const radios = screen.getAllByRole('radio').filter((r) => r.name === 'addr');
      expect(radios).toHaveLength(3);
      expect(radios[2].checked).toBe(true);
    });
  });

  it('address type select offers Home/Work/Hotel/Other', async () => {
    render(<Harness />);
    await screen.findByText('1. Delivery address');
    fireEvent.click(screen.getByText('+ Add new address'));
    const select = screen.getByLabelText(/^Save as/);
    expect([...select.options].map((o) => o.value)).toEqual(['Home', 'Work', 'Hotel', 'Other']);
  });
});
