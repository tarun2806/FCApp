import { describe, expect, it } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import ProductInformation from '../../src/components/products/ProductInformation.jsx';

describe('ProductInformation', () => {
  const sampleProduct = {
    description: 'Farm-fresh organic tomatoes harvested daily.',
    usageInstructions: 'Rinse before slicing.',
    ingredients: '100% Fresh Tomatoes',
    nutritionalInfo: '18 kcal per 100g, Vitamin C 14mg',
    healthBenefits: 'Rich in lycopene and antioxidants.',
    shelfLife: '4-5 days',
    storageType: 'Cool & dry or refrigerated',
    storageInstructions: 'Keep dry until washing.',
    originCountry: 'India (Karnataka)',
    sellerName: 'F2C Indiranagar Outlet',
  };

  it('renders overview by default and switches between Nutrition and Sourcing tabs', () => {
    render(<ProductInformation product={sampleProduct} defaultOpen />);

    expect(screen.getByText('Farm-fresh organic tomatoes harvested daily.')).toBeTruthy();

    fireEvent.click(screen.getByRole('tab', { name: /Nutrition & Benefits/i }));
    expect(screen.getByText('18 kcal per 100g, Vitamin C 14mg')).toBeTruthy();
    expect(screen.getByText('Rich in lycopene and antioxidants.')).toBeTruthy();

    fireEvent.click(screen.getByRole('tab', { name: /Sourcing & Storage/i }));
    expect(screen.getByText('4-5 days')).toBeTruthy();
    expect(screen.getByText('India (Karnataka)')).toBeTruthy();
  });
});
