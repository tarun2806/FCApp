import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi, beforeEach } from 'vitest';

import App from '../../src/app/App.jsx';

const json = (data, ok = true, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

describe('App shell', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ message: 'no session' }, false, 401);
      if (u.includes('/brand')) return json({ brandName: 'Farmers2Customers', tagline: 'Fresh from Farmers to Your Home.' });
      if (u.includes('/store-discovery')) return json({ serviceable: false, outlets: [], recommendedStoreId: null });
      if (u.includes('/categories')) return json({ content: [] });
      if (u.includes('/products')) return json({ content: [], totalElements: 0 });
      return json({});
    }));
  });

  it('renders the homepage and brand', async () => {
    render(<App />);
    // Homepage redesign (ec4fff0) uses section h2s, no h1 — assert brand + render.
    expect((await screen.findAllByText(/Farmers2Customers/)).length).toBeGreaterThan(0);
    expect((await screen.findAllByRole('heading', { level: 2 })).length).toBeGreaterThan(0);
  });
});
