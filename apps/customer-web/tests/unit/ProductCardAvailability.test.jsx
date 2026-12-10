import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { ProductCard, canAdd } from '../../src/components/ui.jsx';
import { AuthProvider } from '../../src/lib/auth.jsx';
import { CartProvider } from '../../src/lib/cart.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { LoginModalProvider } from '../../src/lib/loginModal.jsx';

vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(new Response('{}', { status: 401, headers: { 'Content-Type': 'application/json' } }))));

function wrap(ui) {
  return (
    <MemoryRouter>
      <ToastProvider>
        <AuthProvider>
          <LoginModalProvider>
            <CartProvider>{ui}</CartProvider>
          </LoginModalProvider>
        </AuthProvider>
      </ToastProvider>
    </MemoryRouter>
  );
}

afterEach(cleanup);

describe('ProductCard availability messaging', () => {
  it('distinguishes OUT_OF_STOCK, NOT_OFFERED, and INACTIVE labels', () => {
    const base = { productId: 1, slug: 'item', name: 'Test Item', storeId: 1 };

    render(wrap(
      <div>
        <ProductCard product={{ ...base, productId: 1, name: 'Item A', variants: [{ variantId: 11, unitPrice: 20, availabilityStatus: 'OUT_OF_STOCK' }] }} />
        <ProductCard product={{ ...base, productId: 2, name: 'Item B', variants: [{ variantId: 12, unitPrice: 20, availabilityStatus: 'NOT_OFFERED' }] }} />
        <ProductCard product={{ ...base, productId: 3, name: 'Item C', variants: [{ variantId: 13, unitPrice: 20, availabilityStatus: 'INACTIVE' }] }} />
      </div>
    ));

    expect(screen.getByText('Out of Stock')).toBeTruthy();
    expect(screen.getByText('Not offered at this outlet')).toBeTruthy();
    expect(screen.getByText('Unavailable')).toBeTruthy();
    expect(screen.getAllByRole('button', { name: /Notify me/i })).toHaveLength(3);
  });

  it('preserves canAdd eligibility and mixed-variant switching', () => {
    expect(canAdd('IN_STOCK')).toBe(true);
    expect(canAdd('LOW_STOCK')).toBe(true);
    expect(canAdd('OUT_OF_STOCK')).toBe(false);
    expect(canAdd('NOT_OFFERED')).toBe(false);
    expect(canAdd('INACTIVE')).toBe(false);

    const product = {
      productId: 9,
      slug: 'apple',
      name: 'Apple',
      storeId: 1,
      variants: [
        { variantId: 91, name: '500 g', unit: 'g', unitPrice: 80, availabilityStatus: 'IN_STOCK' },
        { variantId: 92, name: '1 kg', unit: 'kg', unitPrice: 150, availabilityStatus: 'OUT_OF_STOCK' },
      ],
    };
    const onAdd = vi.fn();
    render(wrap(<ProductCard product={product} onAdd={onAdd} />));

    // Default variant 500 g is IN_STOCK -> Add button enabled
    const addBtn = screen.getByRole('button', { name: /Add Apple to cart/i });
    fireEvent.click(addBtn);
    expect(onAdd).toHaveBeenCalledTimes(1);

    // Non-addable variant chip is disabled
    const outChip = screen.getByRole('button', { name: '1 kg' });
    expect(outChip.disabled).toBe(true);
  });
});
