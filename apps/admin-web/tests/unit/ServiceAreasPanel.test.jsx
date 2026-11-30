import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

import ServiceAreasPanel from '../../src/components/ServiceAreasPanel.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { api } from '../../src/lib/api.js';

vi.mock('../../src/lib/api.js', () => ({ api: vi.fn() }));

function renderPanel(canManage = true) {
  return render(
    <ToastProvider>
      <ServiceAreasPanel storeId={7} canManage={canManage} />
    </ToastProvider>,
  );
}

const AREA = {
  id: 11, storeId: 7, name: 'HSR Layout', pincode: '560102',
  latitude: null, longitude: null, radiusKm: 4.5, active: true,
  createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z',
};

function fillPincode(value) {
  fireEvent.change(screen.getByLabelText(/Pincode/), { target: { value } });
}

beforeEach(() => {
  api.mockReset();
});

afterEach(cleanup);

test('lists service areas for the outlet', async () => {
  api.mockResolvedValue([AREA]);
  renderPanel();
  expect(await screen.findByText('HSR Layout')).toBeTruthy();
  expect(screen.getByText('560102')).toBeTruthy();
  expect(api).toHaveBeenCalledWith('/admin/stores/7/service-areas',
    expect.objectContaining({ params: expect.anything() }));
});

test('shows empty state when outlet has no areas', async () => {
  api.mockResolvedValue([]);
  renderPanel();
  expect(await screen.findByText('No service areas')).toBeTruthy();
});

test('surfaces API failure', async () => {
  api.mockRejectedValue(new Error('Network down'));
  renderPanel();
  expect(await screen.findByText('Network down')).toBeTruthy();
});

test('hides mutation controls for read-only staff', async () => {
  api.mockResolvedValue([AREA]);
  renderPanel(false);
  await screen.findByText('HSR Layout');
  expect(screen.queryByText('Add service area')).toBeNull();
  expect(screen.queryByText('Edit')).toBeNull();
});

test('adds a service area with a valid pincode', async () => {
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'POST') return Promise.resolve({ ...AREA, id: 12 });
    return Promise.resolve([AREA]);
  });
  renderPanel();
  await screen.findByText('HSR Layout');

  fireEvent.click(screen.getByText('Add service area'));
  fireEvent.change(screen.getByPlaceholderText('e.g. HSR Layout'), { target: { value: 'Indiranagar' } });
  fillPincode('560038');
  fireEvent.click(screen.getByText('Add area'));

  await waitFor(() => expect(api).toHaveBeenCalledWith('/admin/stores/7/service-areas',
    expect.objectContaining({
      method: 'POST',
      body: expect.objectContaining({ name: 'Indiranagar', pincode: '560038', active: true }),
    })));
});

test('rejects invalid pincode client-side without calling API', async () => {
  api.mockResolvedValue([]);
  renderPanel();
  await screen.findByText('No service areas');

  fireEvent.click(screen.getByText('Add service area'));
  fillPincode('56003');
  fireEvent.click(screen.getByText('Add area'));

  expect(await screen.findByText('Pincode must be a 6-digit PIN code')).toBeTruthy();
  expect(api).not.toHaveBeenCalledWith('/admin/stores/7/service-areas',
    expect.objectContaining({ method: 'POST' }));
});

test('requires pincode or coordinates', async () => {
  api.mockResolvedValue([]);
  renderPanel();
  await screen.findByText('No service areas');

  fireEvent.click(screen.getByText('Add service area'));
  fireEvent.click(screen.getByText('Add area'));

  expect(await screen.findByText('Enter a pincode or a latitude+longitude pair')).toBeTruthy();
});

test('shows server error inside the form', async () => {
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'POST') return Promise.reject(new Error('A service area with pincode 560102 already exists'));
    return Promise.resolve([]);
  });
  renderPanel();
  await screen.findByText('No service areas');

  fireEvent.click(screen.getByText('Add service area'));
  fillPincode('560102');
  fireEvent.click(screen.getByText('Add area'));

  expect(await screen.findByText(/already exists/)).toBeTruthy();
});

test('deactivates an area via status endpoint', async () => {
  api.mockImplementation((path, opts) => {
    if (opts?.method === 'PUT' && path.endsWith('/status')) return Promise.resolve({ ...AREA, active: false });
    return Promise.resolve([AREA]);
  });
  renderPanel();
  await screen.findByText('HSR Layout');

  fireEvent.click(screen.getByText('Deactivate'));
  await waitFor(() => expect(api).toHaveBeenCalledWith('/admin/stores/7/service-areas/11/status',
    expect.objectContaining({ method: 'PUT', body: { active: false } })));
});
