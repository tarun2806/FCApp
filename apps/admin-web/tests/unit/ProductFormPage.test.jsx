import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';

import ProductFormPage from '../../src/pages/ProductFormPage.jsx';

const mocks = vi.hoisted(() => ({
  api: vi.fn(),
  toast: vi.fn(),
  toastError: vi.fn(),
}));

vi.mock('../../src/lib/api.js', () => ({
  api: (...args) => mocks.api(...args),
  apiUpload: vi.fn(),
}));

vi.mock('../../src/lib/toast.jsx', () => ({
  useToast: () => ({ toast: mocks.toast, error: mocks.toastError }),
}));

describe('ProductFormPage rich metadata clearing', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    cleanup();
  });

  it('sends empty strings (not null) when clearing rich metadata fields on PUT', async () => {
    mocks.api.mockImplementation((path, opts) => {
      if (path === '/admin/categories') return Promise.resolve([{ id: 1, name: 'Vegetables', children: [] }]);
      if (path === '/admin/products/10' && !opts?.method) {
        return Promise.resolve({
          product: {
            id: 10,
            categoryId: 1,
            sku: 'TOM-1',
            name: 'Tomato',
            nameKn: 'ಟೊಮ್ಯಾಟೊ',
            description: 'Fresh',
            baseUnit: 'KG',
            trackByVariant: true,
            active: true,
            brand: 'F2C Farms',
            badgeText: 'Farm Fresh',
            highlightsJson: JSON.stringify({ freshness: '24h' }),
          },
          variants: [],
          images: [],
        });
      }
      if (path === '/admin/products/10/price-comparison') return Promise.resolve([]);
      if (path === '/admin/products/10' && opts?.method === 'PUT') return Promise.resolve({ id: 10 });
      return Promise.resolve({});
    });

    render(
      <MemoryRouter initialEntries={['/products/10']}>
        <Routes>
          <Route path="/products/:id" element={<ProductFormPage />} />
        </Routes>
      </MemoryRouter>,
    );

    await waitFor(() => expect(screen.getByDisplayValue('F2C Farms')).toBeTruthy());

    fireEvent.change(screen.getByDisplayValue('F2C Farms'), { target: { value: '' } });
    fireEvent.change(screen.getByDisplayValue('Farm Fresh'), { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: /Save changes/i }));

    await waitFor(() => {
      const putCall = mocks.api.mock.calls.find(([p, o]) => p === '/admin/products/10' && o?.method === 'PUT');
      expect(putCall).toBeTruthy();
      expect(putCall[1].body.brand).toBe('');
      expect(putCall[1].body.badgeText).toBe('');
    });
  });
});
