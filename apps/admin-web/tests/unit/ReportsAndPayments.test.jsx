import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

import ReportsPage from '../../src/pages/ReportsPage.jsx';
import PaymentsPage from '../../src/pages/PaymentsPage.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { api } from '../../src/lib/api.js';
import { useAuth } from '../../src/lib/auth.jsx';

vi.mock('../../src/lib/api.js', () => ({
  api: vi.fn(),
  newIdempotencyKey: () => 'test-idem-key',
}));
vi.mock('../../src/lib/auth.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../src/components/charts.jsx', () => ({
  CompareBars: () => <div data-testid="compare-bars" />,
  RevenueAreaChart: () => <div data-testid="revenue-area" />,
  StatusBreakdown: () => <div data-testid="status-breakdown" />,
  useDailyRevenue: () => ({ data: [] }),
}));

beforeEach(() => {
  vi.clearAllMocks();
});
afterEach(cleanup);

test('ReportsPage renders SalesReport StatCards without ReferenceError', async () => {
  useAuth.mockReturnValue({
    user: { roles: ['SUPER_ADMIN'] },
    stores: [{ id: 1, name: 'HSR Layout' }],
    storeId: 1,
  });
  api.mockResolvedValue({
    combined: { orderCount: 14, grossSales: 4200, subtotal: 4000, discountAmount: 100, averageOrderValue: 300 },
    byStore: [{ storeId: 1, grossSales: 4200 }],
  });

  render(
    <MemoryRouter>
      <ToastProvider>
        <ReportsPage />
      </ToastProvider>
    </MemoryRouter>
  );

  expect(await screen.findByText('Gross sales')).toBeTruthy();
  expect(screen.getByText('14')).toBeTruthy();
  expect(screen.getByTestId('revenue-area')).toBeTruthy();
});

test('PaymentsPage reloads COD reconciliation when outlet storeId changes', async () => {
  const authState = {
    user: { roles: ['SUPER_ADMIN'] },
    stores: [{ id: 1, name: 'HSR' }, { id: 2, name: 'Koramangala' }],
    storeId: 1,
  };
  useAuth.mockImplementation(() => authState);
  api.mockImplementation((path) => {
    if (path === '/admin/payments') return Promise.resolve({ content: [] });
    if (path === '/admin/reconciliation/cod') {
      return Promise.resolve({ deliveredOrderCount: 2, expectedCodTotal: 500, capturedCodTotal: 500, outstandingCodTotal: 0 });
    }
    return Promise.resolve({ content: [] });
  });

  const { rerender } = render(
    <MemoryRouter>
      <ToastProvider>
        <PaymentsPage />
      </ToastProvider>
    </MemoryRouter>
  );

  fireEvent.click(screen.getByRole('button', { name: 'COD reconciliation' }));
  await waitFor(() => {
    expect(api).toHaveBeenCalledWith('/admin/reconciliation/cod', expect.objectContaining({
      params: expect.objectContaining({ storeId: 1 }),
    }));
  });

  authState.storeId = 2;
  rerender(
    <MemoryRouter>
      <ToastProvider>
        <PaymentsPage />
      </ToastProvider>
    </MemoryRouter>
  );

  await waitFor(() => {
    expect(api).toHaveBeenCalledWith('/admin/reconciliation/cod', expect.objectContaining({
      params: expect.objectContaining({ storeId: 2 }),
    }));
  });
});
