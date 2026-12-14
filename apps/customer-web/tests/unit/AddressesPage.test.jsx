import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import AddressesPage from '../../src/pages/AddressesPage.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { AuthProvider } from '../../src/lib/auth.jsx';
import { resetSessionGate, setAccessToken } from '../../src/lib/api.js';

// MapLibre needs WebGL + layout; stub the map/marker APIs the picker uses.
vi.mock('maplibre-gl', () => {
  const map = { remove: vi.fn(), getZoom: vi.fn(() => 13), flyTo: vi.fn(), jumpTo: vi.fn(), on: vi.fn() };
  const marker = {
    setLngLat: vi.fn().mockReturnThis(),
    addTo: vi.fn().mockReturnThis(),
    on: vi.fn().mockReturnThis(),
    getLngLat: vi.fn(() => ({ lat: 12.97, lng: 77.59 })),
  };
  return {
    Map: class { constructor() { return map; } },
    Marker: class { constructor() { return marker; } },
    setWorkerUrl: vi.fn(),
  };
});

const json = (data, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

const fetchMock = vi.fn();

const SAVED = [
  { id: 11, label: 'Home', contactName: 'Asha', contactPhone: '9800000001',
    line1: '22 Service Rd', area: 'HSR Layout', city: 'Bengaluru', state: 'Karnataka', pincode: '560102',
    latitude: 12.9116, longitude: 77.6474, isDefault: true },
  { id: 12, label: 'Work', contactName: 'Asha', contactPhone: '9800000001',
    line1: '9 Park St', area: 'Koramangala', city: 'Bengaluru', state: 'Karnataka', pincode: '560034',
    latitude: null, longitude: null, isDefault: false },
];

beforeEach(() => {
  fetchMock.mockReset();
  sessionStorage.clear();
  localStorage.clear();
  setAccessToken(null);
  resetSessionGate();
  vi.stubGlobal('fetch', fetchMock);
  fetchMock.mockImplementation((url, opts = {}) => {
    const u = String(url);
    if (u.includes('/auth/refresh')) return json({ accessToken: 't', user: { id: 1, userType: 'CUSTOMER', phone: '+919800000001', fullName: 'Asha' } });
    if (opts.method === 'POST' && u.includes('/addresses')) return json({ id: 99, ...JSON.parse(opts.body) }, 201);
    if (opts.method === 'PUT' && u.includes('/addresses')) return json({});
    if (u.includes('/addresses')) return json({ content: SAVED });
    if (u.includes('/geo/search')) {
      return json({ query: 'q', results: [{ id: 'r', label: 'HSR Layout, Bengaluru',
        latitude: 12.9116, longitude: 77.6474 }] });
    }
    return json({});
  });
});

afterEach(cleanup);

function Harness() {
  return (
    <MemoryRouter initialEntries={['/account/addresses']}>
      <ToastProvider>
        <AuthProvider>
          <AddressesPage />
        </AuthProvider>
      </ToastProvider>
    </MemoryRouter>
  );
}

const fillRequired = () => {
  fireEvent.click(screen.getByRole('button', { name: 'Someone else' }));
  const set = (re, value) => fireEvent.change(screen.getByLabelText(re), { target: { value } });
  set(/^Recipient name/, 'Ravi');
  set(/^Recipient phone/, '9800000002');
  set(/^Pincode/, '560102');
  fireEvent.change(screen.getByPlaceholderText('House no, street'), { target: { value: '22 Service Rd' } });
};

describe('AddressesPage', () => {
  it('lists saved addresses with an exact-pin indicator', async () => {
    render(<Harness />);
    expect(await screen.findByText(/22 Service Rd/)).toBeTruthy();
    // only the address with coordinates shows the pin indicator
    expect(screen.getAllByText(/Exact pin set/)).toHaveLength(1);
    expect(screen.getByText(/9 Park St/)).toBeTruthy();
  });

  it('new-address form offers all address types including Hotel', async () => {
    render(<Harness />);
    fireEvent.click(await screen.findByRole('button', { name: /\+ add address/i }));
    for (const t of ['Home', 'Work', 'Hotel', 'Other']) {
      expect(screen.getByRole('button', { name: t, exact: true })).toBeTruthy();
    }
    expect(screen.getByRole('button', { name: 'For myself' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Someone else' })).toBeTruthy();
  });

  it('selecting Hotel becomes the label and Someone else clears recipient fields', async () => {
    render(<Harness />);
    fireEvent.click(await screen.findByRole('button', { name: /\+ add address/i }));
    const hotel = screen.getByRole('button', { name: 'Hotel', exact: true });
    fireEvent.click(hotel);
    await waitFor(() => expect(hotel.className).toContain('bg-brand'));
    // pre-filled from the signed-in user, then cleared when switching modes
    expect(screen.getByLabelText(/^Your name/).value).toBe('Asha');
    fireEvent.click(screen.getByRole('button', { name: 'Someone else' }));
    expect(screen.getByLabelText(/^Recipient name/).value).toBe('');
  });

  it('saving geocodes the address and posts coordinates', async () => {
    render(<Harness />);
    fireEvent.click(await screen.findByRole('button', { name: /\+ add address/i }));
    fillRequired();
    const form = screen.getByText('Save address').closest('form');
    fireEvent.submit(form);
    await waitFor(() => {
      const call = fetchMock.mock.calls.find(([u, o]) => String(u).endsWith('/addresses') && o?.method === 'POST');
      expect(call).toBeTruthy();
      const body = JSON.parse(call[1].body);
      expect(body.latitude).toBeCloseTo(12.9116);
      expect(body.longitude).toBeCloseTo(77.6474);
      expect(body.label).toBe('Home');
    }, { timeout: 4000 });
    expect(await screen.findByText('Address saved')).toBeTruthy();
  });

  it('map pin picker stores exact coordinates on the form', async () => {
    Object.defineProperty(navigator, 'geolocation', {
      value: { getCurrentPosition: (ok) => ok({ coords: { latitude: 12.9352, longitude: 77.705, accuracy: 10 } }) },
      configurable: true,
    });
    render(<Harness />);
    fireEvent.click(await screen.findByRole('button', { name: /\+ add address/i }));
    fireEvent.click(await screen.findByRole('button', { name: /set exact location on map/i }));
    // MapPicker is lazy-loaded — allow extra time under parallel test load.
    fireEvent.click(await screen.findByRole('button', { name: /use my current location/i }, { timeout: 5000 }));
    const confirm = await screen.findByRole('button', { name: /use this location/i });
    await waitFor(() => expect(confirm.disabled).toBe(false));
    fireEvent.click(confirm);
    expect(await screen.findByText(/Location pinned/)).toBeTruthy();
    expect(await screen.findByRole('button', { name: /edit exact location on map/i })).toBeTruthy();
  });
});
