import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAddToCart, useOutletProducts } from '../lib/products.js';
import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import CategorySidebar from '../components/categories/CategorySidebar.jsx';
import FloatingCartBar from '../components/products/FloatingCartBar.jsx';
import { useStoreStatus } from '../lib/storeStatus.js';
import { useAuth } from '../lib/auth.jsx';

const SORTS = [
  ['name', 'Name (A–Z)'],
  ['price,asc', 'Price: Low to High'],
  ['price,desc', 'Price: High to Low'],
];

export default function ProductsPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get('q') || '';
  const page = Math.max(0, Number(params.get('page') || 0));
  const sort = params.get('sort') || 'name';
  const availability = params.get('availability') || '';
  const { products, state, error, storeId, retry, total } = useOutletProducts({
    q: q || undefined, page, size: 24, sort, availability: availability || undefined,
  });
  const { add, adding } = useAddToCart();
  const { location } = useAuth();
  const outlet = useStoreStatus(storeId);
  const [categories, setCategories] = useState([]);

  useEffect(() => {
    let cancelled = false;
    api('/categories', { auth: false })
      .then((r) => { if (!cancelled) setCategories(Array.isArray(r) ? r : (r.content || [])); })
      .catch(() => {});
    return () => { cancelled = true; };
  }, []);

  const totalPages = Math.ceil((total || 0) / 24);
  const setParam = (key, value, fallback) => {
    const next = new URLSearchParams(params);
    if (value && value !== fallback) next.set(key, value); else next.delete(key);
    next.delete('page');
    setParams(next);
  };
  const goPage = (p) => {
    const next = new URLSearchParams(params);
    if (p > 0) next.set('page', String(p)); else next.delete('page');
    setParams(next);
  };

  const gridCols = 'grid-cols-2 gap-2.5 sm:grid-cols-3 sm:gap-3 lg:grid-cols-3 xl:grid-cols-4';

  return (
    <div className="pb-20 md:pb-6">
      <nav aria-label="Breadcrumb" className="mb-3 flex items-center gap-1.5 text-xs text-muted">
        <Link to="/" className="hover:text-brand">Home</Link>
        <span>/</span>
        <span className="font-medium text-ink">{q ? `Search: ${q}` : 'All products'}</span>
      </nav>

      <div className="flex items-start gap-2.5 sm:gap-4 lg:gap-6">
        <CategorySidebar categories={categories} showAll allActive={!q} />

        <div className="min-w-0 flex-1">
          <div className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-stone-200/80 bg-white p-3.5 shadow-xs sm:p-4">
            <div className="min-w-0">
              <h1 className="truncate font-display text-lg font-bold tracking-tight text-ink sm:text-xl">
                {q ? <>Results for “{q}”</> : 'All products'}
              </h1>
              <p className="text-xs text-muted">{total} {total === 1 ? 'item' : 'items'}</p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <select
                value={availability}
                onChange={(e) => setParam('availability', e.target.value, '')}
                className="h-9 rounded-lg border border-line bg-stone-50 px-2.5 text-xs font-medium text-ink sm:text-sm"
                aria-label="Availability"
              >
                <option value="">All availability</option>
                <option value="IN_STOCK">In stock</option>
                <option value="LOW_STOCK">Low stock</option>
              </select>
              <select
                value={sort}
                onChange={(e) => setParam('sort', e.target.value, 'name')}
                className="h-9 rounded-lg border border-line bg-stone-50 px-2.5 text-xs font-medium text-ink sm:text-sm"
                aria-label="Sort"
              >
                {SORTS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
              </select>
            </div>
          </div>

          <OutletStatusNotice store={outlet} showChangeLocation={!!location?.storeId && location.storeId === storeId} />
          {state === 'loading' && <ProductGridSkeleton count={12} columnsClass={gridCols} />}
          {state === 'error' && <ErrorCard error={error} onRetry={retry} />}
          {state === 'ready' && products.length === 0 && (
            <EmptyState
              title="No products found"
              body={q ? `Nothing matched "${q}". Try a different search or suggest it for our catalogue.` : 'No products available at your outlet yet.'}
              action={
                <div className="flex flex-wrap items-center justify-center gap-3">
                  <Link to="/profile/suggest-products" className="rounded-lg bg-brand px-4 py-2 text-sm font-semibold text-white hover:bg-brand-dark">Suggest a product</Link>
                  <Link to="/" className="text-sm font-medium text-brand hover:underline">Back to home</Link>
                </div>
              }
            />
          )}
          {state === 'ready' && products.length > 0 && (
            <>
              <ProductGrid
                products={products.map((p) => ({ ...p, storeId }))}
                onAdd={add}
                addingId={adding}
                columnsClass={gridCols}
              />
              {totalPages > 1 && (
                <div className="mt-6 flex items-center justify-center gap-3">
                  <button
                    onClick={() => goPage(page - 1)}
                    disabled={page <= 0}
                    className="h-9 rounded-lg border border-line bg-white px-4 text-sm font-semibold disabled:opacity-40"
                  >
                    ← Prev
                  </button>
                  <span className="text-sm text-muted">Page {page + 1} of {totalPages}</span>
                  <button
                    onClick={() => goPage(page + 1)}
                    disabled={page + 1 >= totalPages}
                    className="h-9 rounded-lg border border-line bg-white px-4 text-sm font-semibold disabled:opacity-40"
                  >
                    Next →
                  </button>
                </div>
              )}
              <div className="mt-8 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-black/[0.06] bg-white px-5 py-4 text-sm shadow-xs">
                <span className="text-ink-soft">Looking for something we don't carry yet?</span>
                <Link to="/profile/suggest-products" className="font-semibold text-brand hover:underline">Suggest a product →</Link>
              </div>
            </>
          )}
        </div>
      </div>
      <FloatingCartBar />
    </div>
  );
}
