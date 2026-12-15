import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import LocationPage from '../../src/pages/LocationPage.jsx';
import { CartProvider } from '../../src/lib/cart.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { AuthProvider } from '../../src/lib/auth.jsx';
import { resetSessionGate, setAccessToken } from '../../src/lib/api.js';

// MapLibre needs WebGL + layout; stub the map/marker APIs the picker uses
// and keep the registered 'click' handler so tests can simulate a pin drop.
const mapMocks = vi.hoisted(() => {
  const listeners = {};
  const map = {
    remove: vi.fn(),
    getZoom: vi.fn(() => 13),
    flyTo: vi.fn(),
    jumpTo: vi.fn(),
    setStyle: vi.fn(),
    on: vi.fn((evt, cb) => { listeners[evt] = cb; }),
  };
  const marker = {
    setLngLat: vi.fn().mockReturnThis(),
    addTo: vi.fn().mockReturnThis(),
    on: vi.fn().mockReturnThis(),
    getLngLat: vi.fn(() => ({ lat: 12.97, lng: 77.59 })),
  };
  return { map, marker, listeners };
});

vi.mock('maplibre-gl', () => ({
  Map: class { constructor() { return mapMocks.map; } },
  Marker: class { constructor() { return mapMocks.marker; } },
  setWorkerUrl: vi.fn(),
}));

const json = (data, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

const fetchMock = vi.fn();

beforeEach(() => {
  fetchMock.mockReset();
  for (const k of Object.keys(mapMocks.listeners)) delete mapMocks.listeners[k];
  sessionStorage.clear();
  localStorage.clear();
  setAccessToken(null);
  resetSessionGate();
  vi.stubGlobal('fetch', fetchMock);
  fetchMock.mockImplementation((url) => {
    const u = String(url);
    if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
    if (u.includes('/geo/search')) {
      return json({ query: 'q', results: [
        { id: 'r1', label: 'Hongasandra, Bengaluru 560114', locality: 'Hongasandra', city: 'Bengaluru',
          state: 'Karnataka', pincode: '560114', latitude: 12.8974892, longitude: 77.6250869 },
      ] });
    }
    if (u.includes('/addresses')) return json({ content: [] });
    if (u.includes('/cart')) return json({ items: [] });
    if (u.includes('/store-discovery')) {
      return json({ serviceable: true, recommendedStoreId: 7,
        outlets: [{ storeId: 7, name: 'HSR Outlet', area: 'HSR Layout', deliveryFee: 20 }] });
    }
    return json({});
  });
});

afterEach(cleanup);

function Harness() {
  return (
    <MemoryRouter initialEntries={['/location']}>
      <ToastProvider>
        <AuthProvider>
          <CartProvider>
            <LocationPage />
          </CartProvider>
        </AuthProvider>
      </ToastProvider>
    </MemoryRouter>
  );
}

describe('LocationPage', () => {
  it('renders search-first entry points', async () => {
    render(<Harness />);
    expect(await screen.findByText('Choose your delivery location')).toBeTruthy();
    expect(screen.getByRole('combobox', { name: /search delivery location/i })).toBeTruthy();
    // page-level GPS entry + the map picker's own both offer current location
    expect(screen.getAllByRole('button', { name: /use my current location/i }).length).toBeGreaterThan(0);
    expect(screen.getByRole('button', { name: /enter address manually/i })).toBeTruthy();
  });

  it('searching shows backend suggestions and picking one runs discovery with coordinates', async () => {
    render(<Harness />);
    const input = await screen.findByRole('combobox', { name: /search delivery location/i });
    fireEvent.change(input, { target: { value: 'Hongasandra' } });
    const suggestion = await screen.findByText('Hongasandra, Bengaluru 560114', {}, { timeout: 4000 });
    fireEvent.click(suggestion);
    await waitFor(() => {
      const call = fetchMock.mock.calls.find(([u]) => String(u).includes('/store-discovery'));
      expect(call).toBeTruthy();
      expect(JSON.parse(call[1].body)).toEqual({ latitude: 12.8974892, longitude: 77.6250869 });
    }, { timeout: 4000 });
  });

  it('current-location button runs discovery with device coordinates', async () => {
    Object.defineProperty(navigator, 'geolocation', {
      value: { getCurrentPosition: (ok) => ok({ coords: { latitude: 12.9352, longitude: 77.705, accuracy: 10 } }) },
      configurable: true,
    });
    render(<Harness />);
    // [0] = the page-level button; the map picker renders its own too
    fireEvent.click(screen.getAllByRole('button', { name: /use my current location/i })[0]);
    await waitFor(() => {
      const call = fetchMock.mock.calls.find(([u]) => String(u).includes('/store-discovery'));
      expect(call).toBeTruthy();
      expect(JSON.parse(call[1].body)).toMatchObject({ latitude: 12.9352, longitude: 77.705 });
    });
  });

  it('manual panel toggles on and shows the address form', async () => {
    render(<Harness />);
    fireEvent.click(await screen.findByRole('button', { name: /enter address manually/i }));
    expect(await screen.findByText('Check delivery availability')).toBeTruthy();
    expect(screen.getByText('Address line')).toBeTruthy();
    // toggle back to the map
    fireEvent.click(screen.getByRole('button', { name: /pick on map instead/i }));
    await waitFor(() => expect(screen.queryByText('Check delivery availability')).toBeNull());
  });

  it('signed-in customers see saved addresses that run addressId discovery', async () => {
    fetchMock.mockImplementation((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ accessToken: 't', user: { id: 1, userType: 'CUSTOMER', phone: '+919800000001' } });
      if (u.includes('/addresses')) {
        return json({ content: [{ id: 5, label: 'Home', line1: '1st Main', area: 'HSR',
          city: 'Bengaluru', pincode: '560102', isDefault: true }] });
      }
      if (u.includes('/cart')) return json({ items: [] });
      if (u.includes('/store-discovery')) {
        return json({ serviceable: true, recommendedStoreId: 7,
          outlets: [{ storeId: 7, name: 'HSR Outlet', area: 'HSR Layout', deliveryFee: 20 }] });
      }
      return json({});
    });
    render(<Harness />);
    const chip = await screen.findByText(/1st Main/);
    fireEvent.click(chip.closest('button'));
    await waitFor(() => {
      const call = fetchMock.mock.calls.find(([u]) => String(u).includes('/store-discovery'));
      expect(call).toBeTruthy();
      expect(JSON.parse(call[1].body)).toEqual({ addressId: 5 });
    });
  });

  it('map pin confirm runs discovery and shows the outlet picker when serviceable', async () => {
    render(<Harness />);
    const confirmBtn = await screen.findByRole('button', { name: /confirm this location/i }, { timeout: 4000 });
    mapMocks.listeners.click?.({ lngLat: { lat: 12.9716, lng: 77.5946 } });
    await waitFor(() => expect(confirmBtn.disabled).toBe(false));
    fireEvent.click(confirmBtn);
    await waitFor(() => {
      const call = fetchMock.mock.calls.find(([u]) => String(u).includes('/store-discovery'));
      expect(call).toBeTruthy();
      expect(JSON.parse(call[1].body)).toEqual({ latitude: 12.9716, longitude: 77.5946 });
    });
    expect(await screen.findByText('We deliver to you')).toBeTruthy();
    expect(screen.getByText('HSR Outlet')).toBeTruthy();
  });

  it('map pin confirm that is not deliverable opens the editable address form', async () => {
    fetchMock.mockImplementation((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
      if (u.includes('/store-discovery')) {
        return json({ serviceable: false, recommendedStoreId: null, outlets: [], unavailableOutlets: [] });
      }
      if (u.includes('/addresses')) return json({ content: [] });
      if (u.includes('/cart')) return json({ items: [] });
      return json({});
    });
    render(<Harness />);
    const confirmBtn = await screen.findByRole('button', { name: /confirm this location/i }, { timeout: 4000 });
    mapMocks.listeners.click?.({ lngLat: { lat: 12.9716, lng: 77.5946 } });
    await waitFor(() => expect(confirmBtn.disabled).toBe(false));
    fireEvent.click(confirmBtn);
    // "We don't deliver to this address yet" result + the manual form takes over
    expect(await screen.findByText(/don't deliver to this address yet/i)).toBeTruthy();
    expect(await screen.findByText('Check delivery availability')).toBeTruthy();
    expect(screen.getByText('Address line')).toBeTruthy();
  });
});
