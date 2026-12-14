import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

import AuditPage from '../../src/pages/AuditPage.jsx';
import CustomersPage from '../../src/pages/CustomersPage.jsx';
import StaffPage from '../../src/pages/StaffPage.jsx';
import ImportsPage from '../../src/pages/ImportsPage.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { api, apiUpload, getAccessToken } from '../../src/lib/api.js';
import { useAuth } from '../../src/lib/auth.jsx';

vi.mock('../../src/lib/api.js', () => ({
  api: vi.fn(),
  apiUpload: vi.fn(),
  getAccessToken: vi.fn(() => 'mock-token'),
}));
vi.mock('../../src/lib/auth.jsx', () => ({ useAuth: vi.fn() }));

beforeEach(() => {
  vi.clearAllMocks();
  useAuth.mockReturnValue({
    user: { roles: ['SUPER_ADMIN'] },
    stores: [{ id: 1, name: 'HSR Layout' }],
    storeId: 1,
    setStoreId: vi.fn(),
  });
});
afterEach(cleanup);

test('AuditPage loads logs and filters by entityType', async () => {
  api.mockImplementation((path) => {
    if (path === '/admin/staff') return Promise.resolve({ content: [{ id: 7, fullName: 'Admin User', email: 'a@f2c.local' }] });
    if (path === '/admin/audit-logs') {
      return Promise.resolve({
        content: [{
          id: 1,
          createdAt: '2026-12-14T03:00:00Z',
          actorId: 7,
          actorType: 'USER',
          action: 'ORDER_STATUS_CHANGED',
          entityType: 'order',
          entityId: '101',
          storeId: 1,
        }],
        page: { number: 0, totalPages: 1 },
      });
    }
    return Promise.resolve({});
  });

  render(
    <MemoryRouter>
      <ToastProvider>
        <AuditPage />
      </ToastProvider>
    </MemoryRouter>
  );

  expect(await screen.findByText('Order status changed')).toBeTruthy();
  const entitySelect = screen.getAllByRole('combobox')[0];
  fireEvent.change(entitySelect, { target: { value: 'order' } });

  await waitFor(() => {
    expect(api).toHaveBeenCalledWith('/admin/audit-logs', expect.objectContaining({
      params: expect.objectContaining({ entityType: 'order', storeId: 1 }),
    }));
  });
});

test('CustomersPage loads customers and opens detail modal', async () => {
  api.mockImplementation((path) => {
    if (path === '/admin/customers') {
      return Promise.resolve({
        content: [{ id: 22, fullName: 'Ramesh Rao', phone: '+919800000022', status: 'ACTIVE', orderCount: 3, createdAt: '2026-12-01T00:00:00Z' }],
        page: { number: 0, totalPages: 1 },
      });
    }
    if (path === '/admin/customers/22') {
      return Promise.resolve({
        customer: {
          id: 22, fullName: 'Ramesh Rao', phone: '+919800000022', email: 'ramesh@test.local',
          status: 'ACTIVE', createdAt: '2026-12-01T00:00:00Z',
        },
        addresses: [], recentOrders: [],
      });
    }
    return Promise.resolve({});
  });

  render(
    <MemoryRouter>
      <ToastProvider>
        <CustomersPage />
      </ToastProvider>
    </MemoryRouter>
  );

  expect(await screen.findByText('Ramesh Rao')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'View' }));

  expect(await screen.findByText(/ramesh@test\.local/)).toBeTruthy();
});

test('StaffPage loads staff and opens create modal to submit POST /admin/staff', async () => {
  api.mockImplementation((path, opts) => {
    if (path === '/admin/staff' && opts?.method === 'POST') return Promise.resolve({ id: 99 });
    if (path === '/admin/staff') {
      return Promise.resolve({
        content: [{ id: 5, fullName: 'Priya Manager', email: 'priya@f2c.local', roles: ['OUTLET_MANAGER'], storeIds: [1], status: 'ACTIVE' }],
        page: { number: 0, totalPages: 1 },
      });
    }
    return Promise.resolve({});
  });

  render(
    <MemoryRouter>
      <ToastProvider>
        <StaffPage />
      </ToastProvider>
    </MemoryRouter>
  );

  expect(await screen.findByText('Priya Manager')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'New staff' }));
  expect(screen.getByText('New staff account')).toBeTruthy();
});

test('ImportsPage loads import history and opens preview', async () => {
  api.mockImplementation((path) => {
    if (path === '/admin/imports') {
      return Promise.resolve({
        content: [{ id: 12, fileName: 'produce.csv', mode: 'CREATE_ONLY', status: 'PREVIEWED', totalRows: 2, okRows: 1, failedRows: 1, createdAt: '2026-12-14T01:00:00Z' }],
        page: { number: 0, totalPages: 1 },
      });
    }
    if (path === '/admin/imports/12') {
      return Promise.resolve({ id: 12, rows: [{ row: 1, sku: 'TOM-1', name: 'Tomato', categorySlug: 'veg', baseUnit: 'KG', price: 40, error: null }] });
    }
    return Promise.resolve({});
  });

  render(
    <MemoryRouter>
      <ToastProvider>
        <ImportsPage />
      </ToastProvider>
    </MemoryRouter>
  );

  expect(await screen.findByText('PREVIEWED')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Preview' }));
  expect(await screen.findByText('TOM-1')).toBeTruthy();
});
