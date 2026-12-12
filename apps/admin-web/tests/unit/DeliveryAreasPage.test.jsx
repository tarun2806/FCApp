import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

import DeliveryAreasPage from '../../src/pages/DeliveryAreasPage.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { api } from '../../src/lib/api.js';

vi.mock('../../src/lib/api.js', () => ({ api: vi.fn() }));

// jsdom has no Leaflet/DOM layout — stub the map and expose draw controls.
vi.mock('../../src/components/DeliveryZoneMap.jsx', () => ({
  default: ({ onVertex, onFinishDraw, drawing, testMode, onTestPoint, center, storeMarker }) => (
    <div data-testid="zone-map"
      data-center={JSON.stringify(center)}
      data-marker={JSON.stringify(storeMarker)}>
      {drawing && (
        <>
          <button type="button" onClick={() => [77.5, 77.6, 77.55].forEach((lng, i) =>
            onVertex({ lat: 12.9 + i * 0.01, lng }))}>add-3-vertices</button>
          <button type="button" onClick={onFinishDraw}>finish-draw</button>
        </>
      )}
      {testMode && (
        <button type="button" onClick={() => onTestPoint({ lat: 12.91, lng: 77.61 })}>pick-test-point</button>
      )}
    </div>
  ),
}));

const STORES = [
  { id: 1, name: 'HSR Layout', status: 'ACTIVE', latitude: 12.9116, longitude: 77.6474, locationConfirmed: true },
  { id: 2, name: 'Devarachikkanahalli', status: 'ACTIVE', latitude: 12.91, longitude: 77.62, locationConfirmed: true },
];

vi.mock('../../src/lib/auth.jsx', () => ({
  useAuth: () => ({
    user: { roles: ['SUPER_ADMIN'] },
    storeId: 2,
    stores: STORES,
    setStoreId: vi.fn(),
  }),
}));

const ZONE = {
  id: 9, storeId: 2, name: 'Deva Core', boundaryType: 'POLYGON',
  boundary: '{"type":"Polygon","coordinates":[[[77.5,12.9],[77.6,12.9],[77.55,12.95],[77.5,12.9]]]}',
  active: true, priority: 1,
  createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z',
};

function renderPage() {
  return render(
    <MemoryRouter>
      <ToastProvider>
        <DeliveryAreasPage />
      </ToastProvider>
    </MemoryRouter>,
  );
}

async function drawAndName(name = 'Deva Core') {
  fireEvent.click(await screen.findByText('+ Draw new zone'));
  fireEvent.click(screen.getByText('add-3-vertices'));
  fireEvent.click(screen.getByText('finish-draw'));
  fireEvent.change(screen.getByPlaceholderText(/HSR Layout core/), { target: { value: name } });
}

beforeEach(() => {
  api.mockReset();
  STORES.forEach((s) => { s.locationConfirmed = true; s.latitude = s.id === 1 ? 12.9116 : 12.91; s.longitude = s.id === 1 ? 77.6474 : 77.62; });
});
afterEach(cleanup);

test('confirmed location centers the map on the outlet marker', async () => {
  api.mockResolvedValue([]);
  renderPage();
  const map = await screen.findByTestId('zone-map');
  expect(JSON.parse(map.dataset.center)).toEqual([12.91, 77.62]);
  expect(JSON.parse(map.dataset.marker)).toEqual([12.91, 77.62]);
  expect(screen.queryByText(/provisional|no physical location/)).toBeNull();
});

test('unconfirmed location warns and never marks the outlet position', async () => {
  STORES[1].locationConfirmed = false;
  api.mockResolvedValue([]);
  renderPage();
  const map = await screen.findByTestId('zone-map');
  // no confirmed coords -> map gets no outlet center/marker (neutral viewport upstream)
  expect(map.dataset.center).toBe('null');
  expect(map.dataset.marker).toBe('null');
  expect(await screen.findByText(/location is provisional/)).toBeTruthy();
  const link = screen.getByText('Set outlet location');
  expect(link.getAttribute('href')).toBe('/stores/2');
});

test('missing coordinates warn with a link to set the location', async () => {
  STORES[1].latitude = null;
  STORES[1].longitude = null;
  STORES[1].locationConfirmed = false;
  api.mockResolvedValue([]);
  renderPage();
  expect(await screen.findByText(/no physical location set/)).toBeTruthy();
  expect(screen.getByText('Set outlet location').getAttribute('href')).toBe('/stores/2');
});

test('lists zones for the selected outlet', async () => {
  api.mockResolvedValue([ZONE]);
  renderPage();
  expect(await screen.findByText('Deva Core')).toBeTruthy();
  expect(screen.getByText('Zones (1)')).toBeTruthy();
  expect(api).toHaveBeenCalledWith('/admin/stores/2/delivery-zones');
});

test('creates a zone and shows success toast + refreshed list', async () => {
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'POST') return Promise.resolve({ ...ZONE, id: 10 });
    return Promise.resolve([ZONE]);
  });
  renderPage();
  await screen.findByText('Deva Core');

  await drawAndName('New Zone');
  fireEvent.click(screen.getByText('Create zone'));

  await waitFor(() => expect(api).toHaveBeenCalledWith('/admin/stores/2/delivery-zones',
    expect.objectContaining({
      method: 'POST',
      body: expect.objectContaining({
        name: 'New Zone', active: true,
        boundary: expect.stringContaining('"Polygon"'),
      }),
    })));
  expect(await screen.findByText('Delivery zone created')).toBeTruthy();
});

test('blocks save with empty zone name', async () => {
  api.mockResolvedValue([]);
  renderPage();
  await screen.findByText('No zones yet');

  fireEvent.click(screen.getByText('+ Draw new zone'));
  fireEvent.click(screen.getByText('add-3-vertices'));
  fireEvent.click(screen.getByText('finish-draw'));
  fireEvent.click(screen.getByText('Create zone'));

  expect(await screen.findByText('Give the zone a name.')).toBeTruthy();
  expect(api).not.toHaveBeenCalledWith('/admin/stores/2/delivery-zones',
    expect.objectContaining({ method: 'POST' }));
});

test('surfaces API failure without success toast', async () => {
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'POST') return Promise.reject(new Error('Polygon boundary intersects itself'));
    return Promise.resolve([]);
  });
  renderPage();
  await screen.findByText('No zones yet');

  await drawAndName();
  fireEvent.click(screen.getByText('Create zone'));

  expect(await screen.findByText('Polygon boundary intersects itself')).toBeTruthy();
  expect(screen.queryByText('Delivery zone created')).toBeNull();
});

test('auto-assigns next priority and shows priority helper text', async () => {
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'POST' && path.endsWith('/delivery-zones')) {
      return Promise.resolve({ ...ZONE, id: 10 });
    }
    return Promise.resolve([{ ...ZONE, priority: 3 }]);
  });
  renderPage();
  await screen.findByText('Deva Core');

  await drawAndName('Next Pri');
  expect(screen.getByText(/Lower numbers mean higher priority/)).toBeTruthy();
  const priInput = screen.getByLabelText(/Zone priority/);
  expect(priInput.value).toBe('4'); // max existing (3) + 1

  fireEvent.click(screen.getByText('Create zone'));
  await waitFor(() => expect(api).toHaveBeenCalledWith('/admin/stores/2/delivery-zones',
    expect.objectContaining({
      method: 'POST',
      body: expect.objectContaining({ name: 'Next Pri', priority: 4 }),
    })));
});

test('rejects non-positive priority before saving', async () => {
  api.mockResolvedValue([]);
  renderPage();
  await screen.findByText('No zones yet');

  await drawAndName('Bad Pri');
  fireEvent.change(screen.getByLabelText(/Zone priority/), { target: { value: '0' } });
  fireEvent.click(screen.getByText('Create zone'));

  expect(await screen.findByText('Priority must be a whole number of at least 1.')).toBeTruthy();
  expect(api).not.toHaveBeenCalledWith('/admin/stores/2/delivery-zones',
    expect.objectContaining({ method: 'POST' }));
});

test('test-point preview shows covering outlets and the selected one', async () => {
  const PREVIEW = {
    latitude: 12.91, longitude: 77.61, selectedStoreId: 2,
    message: "Covered by 2 outlet(s); 'Devarachikkanahalli' would be selected.",
    outlets: [
      { storeId: 1, storeName: 'HSR Layout', storeStatus: 'ACTIVE', acceptsOrders: true,
        distanceKm: 4.2, covered: true, openNow: null, unavailableReason: null, selected: false,
        matchingZones: [{ zoneId: 5, name: 'HSR Core', priority: 1, credited: true }] },
      { storeId: 2, storeName: 'Devarachikkanahalli', storeStatus: 'ACTIVE', acceptsOrders: true,
        distanceKm: 0.5, covered: true, openNow: null, unavailableReason: null, selected: true,
        matchingZones: [
          { zoneId: 8, name: 'Deva North', priority: 1, credited: false },
          { zoneId: 9, name: 'Deva South', priority: 2, credited: true },
        ] },
      { storeId: 3, storeName: 'Mangammanapalya', storeStatus: 'DRAFT', acceptsOrders: false,
        distanceKm: null, covered: false, openNow: null,
        unavailableReason: 'Outlet is draft', selected: false, matchingZones: [] },
    ],
  };
  api.mockImplementation((path, opts) => {
    if (path === '/admin/delivery-zones/preview') return Promise.resolve(PREVIEW);
    return Promise.resolve([ZONE]);
  });
  renderPage();
  await screen.findByText('Deva Core');

  fireEvent.click(screen.getByText('Test a point'));
  fireEvent.click(screen.getByText('pick-test-point'));

  expect(await screen.findByText(/Would be served by/)).toBeTruthy();
  expect(screen.getByText('Selected')).toBeTruthy();
  expect(api).toHaveBeenCalledWith('/admin/delivery-zones/preview',
    expect.objectContaining({ method: 'POST', body: { latitude: 12.91, longitude: 77.61 } }));
  // overlapping zones within the outlet are explained with priorities
  expect(screen.getByText(/2 overlapping zones/)).toBeTruthy();
  expect(screen.getByText(/priority 2/)).toBeTruthy();
  // non-covering outlet is named, not silently dropped
  expect(screen.getByText(/Not covering: Mangammanapalya/)).toBeTruthy();
});

test('warns when two active zones may overlap', async () => {
  api.mockResolvedValue([ZONE, { ...ZONE, id: 10, name: 'Deva East' }]);
  renderPage();
  await screen.findByText('Deva Core');
  expect(screen.getByText(/Possible overlap/)).toBeTruthy();
});

test('toggles zone active status via status endpoint', async () => {
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'PUT' && path.endsWith('/status')) return Promise.resolve({ ...ZONE, active: false });
    return Promise.resolve([ZONE]);
  });
  renderPage();
  await screen.findByText('Deva Core');

  fireEvent.click(screen.getByText('Disable'));
  await waitFor(() => expect(api).toHaveBeenCalledWith('/admin/stores/2/delivery-zones/9/status',
    expect.objectContaining({ method: 'PUT', body: { active: false } })));
});

test('generates a 3 km road-distance zone around the confirmed outlet location and saves it', async () => {
  const pts = [
    { lat: 12.92, lng: 77.62 },
    { lat: 12.91, lng: 77.63 },
    { lat: 12.90, lng: 77.61 },
  ];
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'POST' && path === '/admin/delivery-zones/road-radius') {
      return Promise.resolve({ radiusKm: 3, mode: 'ROAD_NETWORK', points: pts });
    }
    if (opts?.method === 'POST' && path.endsWith('/delivery-zones')) {
      return Promise.resolve({ ...ZONE, id: 12, name: '3 km road zone' });
    }
    return Promise.resolve([]);
  });
  renderPage();
  fireEvent.click(await screen.findByText('+ Draw new zone'));
  fireEvent.click(screen.getByText('Within 3 km'));

  expect(await screen.findByDisplayValue('3 km road zone')).toBeTruthy();
  fireEvent.click(screen.getByText('Create zone'));

  await waitFor(() => {
    expect(api).toHaveBeenCalledWith('/admin/delivery-zones/road-radius', expect.objectContaining({
      method: 'POST',
      body: { latitude: 12.91, longitude: 77.62, radiusKm: 3 },
    }));
    const call = api.mock.calls.find((c) => c[0] === '/admin/stores/2/delivery-zones' && c[1]?.method === 'POST');
    expect(call).toBeTruthy();
    const poly = JSON.parse(call[1].body.boundary);
    expect(poly.type).toBe('Polygon');
    expect(poly.coordinates[0].length).toBe(4);
  });
});

test('edits an existing zone and updates via PUT', async () => {
  const pts = [
    { lat: 12.92, lng: 77.62 },
    { lat: 12.91, lng: 77.63 },
    { lat: 12.90, lng: 77.61 },
  ];
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'POST' && path === '/admin/delivery-zones/road-radius') {
      return Promise.resolve({ radiusKm: 5, mode: 'ROAD_NETWORK', points: pts });
    }
    if (opts?.method === 'PUT' && path.endsWith('/delivery-zones/9')) {
      return Promise.resolve({ ...ZONE, name: 'Deva Updated' });
    }
    return Promise.resolve([ZONE]);
  });
  renderPage();
  await screen.findByText('Deva Core');

  fireEvent.click(screen.getByText('Edit'));
  fireEvent.change(screen.getByPlaceholderText(/HSR Layout core/), { target: { value: 'Deva Updated' } });
  fireEvent.click(screen.getByText('Within 5 km'));
  await screen.findByText(/Road-network delivery area generated successfully/i);
  fireEvent.click(screen.getByText('Save changes'));

  await waitFor(() => expect(api).toHaveBeenCalledWith('/admin/stores/2/delivery-zones/9',
    expect.objectContaining({ method: 'PUT' })));
});

test('shows straight-line approximation warning when routing service is unavailable', async () => {
  const pts = [
    { lat: 12.92, lng: 77.62 },
    { lat: 12.91, lng: 77.63 },
    { lat: 12.90, lng: 77.61 },
  ];
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'POST' && path === '/admin/delivery-zones/road-radius') {
      return Promise.resolve({ radiusKm: 3, mode: 'STRAIGHT_LINE_FALLBACK', points: pts });
    }
    return Promise.resolve([]);
  });
  renderPage();
  fireEvent.click(await screen.findByText('+ Draw new zone'));
  fireEvent.click(screen.getByText('Within 3 km'));

  const alerts = await screen.findAllByText(/Routing service unavailable\. A straight-line approximation has been generated/i);
  expect(alerts.length).toBeGreaterThanOrEqual(1);
  expect(screen.getByDisplayValue('3 km approximate zone')).toBeTruthy();
});

test('preserves draft and does not fake a circle when road-radius API fails', async () => {
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'POST' && path === '/admin/delivery-zones/road-radius') {
      return Promise.reject(new Error('Unauthorized'));
    }
    return Promise.resolve([]);
  });
  renderPage();
  fireEvent.click(await screen.findByText('+ Draw new zone'));
  fireEvent.click(screen.getByText('add-3-vertices'));
  fireEvent.click(screen.getByText('finish-draw'));
  fireEvent.change(screen.getByPlaceholderText(/HSR Layout core/), { target: { value: 'Manual Draft' } });

  fireEvent.click(screen.getByText('Within 3 km'));
  expect(await screen.findByText('Unauthorized')).toBeTruthy();
  expect(screen.getByDisplayValue('Manual Draft')).toBeTruthy();
  expect(screen.queryByText(/3 km road zone/i)).toBeNull();
});
