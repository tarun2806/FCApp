import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

import DeliveryAreasPage from '../../src/pages/DeliveryAreasPage.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { api } from '../../src/lib/api.js';

vi.mock('../../src/lib/api.js', () => ({ api: vi.fn() }));

// jsdom has no Leaflet/DOM layout — stub the map and expose draw controls.
vi.mock('../../src/components/DeliveryZoneMap.jsx', () => ({
  default: ({ onVertex, onFinishDraw, drawing }) => (
    <div data-testid="zone-map">
      {drawing && (
        <>
          <button type="button" onClick={() => [77.5, 77.6, 77.55].forEach((lng, i) =>
            onVertex({ lat: 12.9 + i * 0.01, lng }))}>add-3-vertices</button>
          <button type="button" onClick={onFinishDraw}>finish-draw</button>
        </>
      )}
    </div>
  ),
}));

const STORES = [
  { id: 1, name: 'HSR Layout', status: 'ACTIVE', latitude: 12.9116, longitude: 77.6474 },
  { id: 2, name: 'Devarachikkanahalli', status: 'ACTIVE', latitude: 12.91, longitude: 77.62 },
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
    <ToastProvider>
      <DeliveryAreasPage />
    </ToastProvider>,
  );
}

async function drawAndName(name = 'Deva Core') {
  fireEvent.click(await screen.findByText('+ Draw new zone'));
  fireEvent.click(screen.getByText('add-3-vertices'));
  fireEvent.click(screen.getByText('finish-draw'));
  fireEvent.change(screen.getByPlaceholderText(/HSR Layout core/), { target: { value: name } });
}

beforeEach(() => { api.mockReset(); });
afterEach(cleanup);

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
