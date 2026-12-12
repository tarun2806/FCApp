import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';

import CategorySidebar from '../../src/components/categories/CategorySidebar.jsx';
import ProductHighlights from '../../src/components/products/ProductHighlights.jsx';
import ProductKeyDetails from '../../src/components/products/ProductKeyDetails.jsx';
import ProductInformation from '../../src/components/products/ProductInformation.jsx';
import { ProductCard } from '../../src/components/ui.jsx';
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

describe('Redesigned product & category components', () => {
  it('renders selling price, MRP strikethrough, and ₹ OFF savings on ProductCard', () => {
    const product = {
      productId: 101,
      slug: 'orange-nagpur',
      name: 'Orange Nagpur',
      storeId: 1,
      variants: [
        { variantId: 1001, name: '500 g', unit: 'g', unitPrice: 104, mrp: 117, availabilityStatus: 'IN_STOCK' },
      ],
    };
    render(wrap(<ProductCard product={product} onAdd={vi.fn()} />));

    expect(screen.getByText('Orange Nagpur')).toBeTruthy();
    expect(screen.getByText('₹104.00')).toBeTruthy();
    expect(screen.getByText('₹117.00')).toBeTruthy();
    expect(screen.getByText('₹13 OFF')).toBeTruthy();
    expect(screen.getByRole('button', { name: /Add Orange Nagpur to cart/i })).toBeTruthy();
  });

  it('renders CategorySidebar with active indicator for selected category', () => {
    const categories = [
      { id: 1, slug: 'fruits', name: 'Fruits', children: [] },
      { id: 2, slug: 'vegetables', name: 'Vegetables', children: [] },
    ];
    render(
      <MemoryRouter>
        <CategorySidebar categories={categories} activeSlug="fruits" showAll />
      </MemoryRouter>,
    );

    const activeLinks = screen.getAllByRole('link', { name: /Fruits/i });
    expect(activeLinks.length).toBeGreaterThanOrEqual(1);
    expect(activeLinks.some((el) => el.getAttribute('aria-current') === 'page')).toBe(true);
  });

  it('renders ProductHighlights and expands extra rows on click', () => {
    const product = {
      productType: 'Fruit',
      dietaryPreference: 'Veg',
      originCountry: 'India',
      storageType: 'Cool & Dry',
      highlights: {
        goodFor: 'Immunity',
        topNutrients: 'Vitamin C',
        seasonality: 'Winter',
      },
    };
    render(<ProductHighlights product={product} />);

    expect(screen.getByText('Highlights')).toBeTruthy();
    expect(screen.getByText('Fruit')).toBeTruthy();
    const toggle = screen.getByRole('button', { name: /View more/i });
    fireEvent.click(toggle);
    expect(screen.getByText('Vitamin C')).toBeTruthy();
    expect(screen.getByRole('button', { name: /View less/i })).toBeTruthy();
  });

  it('renders ProductKeyDetails with available attributes and trust badges', () => {
    const product = {
      brand: 'F2C Fresh',
      originCountry: 'India',
      productType: 'Fruit',
      shelfLife: '5 days',
      sellerName: 'Farmers2Customers — HSR Layout',
    };
    const variant = { name: '500 g', unit: 'g' };
    render(<ProductKeyDetails product={product} variant={variant} />);

    expect(screen.getByText('F2C Fresh')).toBeTruthy();
    expect(screen.getByText('India')).toBeTruthy();
    expect(screen.getByText('5 days')).toBeTruthy();
    expect(screen.getByText('Outlet-verified fresh produce')).toBeTruthy();
  });

  it('expands ProductInformation and shows disclaimer', () => {
    const product = {
      description: 'Farm-fresh Nagpur oranges.',
      storageInstructions: 'Store in a cool, dry place.',
    };
    render(<ProductInformation product={product} />);

    expect(screen.queryByText('Farm-fresh Nagpur oranges.')).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: /Information/i }));
    expect(screen.getByText('Farm-fresh Nagpur oranges.')).toBeTruthy();
    expect(screen.getByText('Disclaimer')).toBeTruthy();
  });
});
