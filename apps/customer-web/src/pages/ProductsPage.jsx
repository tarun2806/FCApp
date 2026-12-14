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

  const gridCols = 'grid-cols-2 gap-2.5 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5';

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
          <div className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-[18px] border border-sand-dark/35 bg-gradient-to-r from-sand-light via-sand/70 to-sand-light p-4 shadow-card sm:p-5">
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h1 className="truncate font-display text-xl font-extrabold tracking-tight text-brand sm:text-2xl">
                  {q ? <>Results for “{q}”</> : 'All Products'}
                </h1>
                <span className="rounded-full bg-purple/12 px-2.5 py-0.5 font-tabular text-xs font-bold text-purple">
                  {total} {total === 1 ? 'item' : 'items'}
                </span>
              </div>
              <p className="mt-0.5 text-xs text-ink-soft">
                Fresh produce, staples, flowers and dairy with live outlet pricing.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <div className="inline-flex rounded-full border border-line bg-white p-0.5 shadow-xs" role="group" aria-label="Availability filter">
                {[
                  ['', 'All'],
                  ['IN_STOCK', 'In stock'],
                  ['LOW_STOCK', 'Low stock'],
                ].map(([val, label]) => (
                  <button
                    key={val || 'all'}
                    type="button"
                    onClick={() => setParam('availability', val, '')}
                    className={`rounded-full px-3 py-1 text-xs font-semibold transition ${
                      availability === val
                        ? 'bg-brand text-white shadow-xs'
                        : 'text-ink-soft hover:text-brand'
                    }`}
                  >
                    {label}
                  </button>
                ))}
              </div>
              <select
                value={sort}
                onChange={(e) => setParam('sort', e.target.value, 'name')}
                className="h-9 rounded-full border border-line bg-white px-3.5 text-xs font-semibold text-brand shadow-xs sm:text-sm"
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
                <div className="mt-8 flex items-center justify-center gap-3">
                  <button
                    onClick={() => goPage(page - 1)}
                    disabled={page <= 0}
                    className="h-9 rounded-full border border-brand/25 bg-white px-5 text-xs font-bold text-brand shadow-xs transition hover:bg-brand hover:text-white disabled:opacity-40"
                  >
                    ← Prev
                  </button>
                  <span className="rounded-full bg-sand-light px-3.5 py-1.5 font-tabular text-xs font-bold text-brand">
                    Page {page + 1} of {totalPages}
                  </span>
                  <button
                    onClick={() => goPage(page + 1)}
                    disabled={page + 1 >= totalPages}
                    className="h-9 rounded-full border border-brand/25 bg-white px-5 text-xs font-bold text-brand shadow-xs transition hover:bg-brand hover:text-white disabled:opacity-40"
                  >
                    Next →
                  </button>
                </div>
              )}
              <div className="mt-8 flex flex-wrap items-center justify-between gap-3 rounded-[14px] border border-line bg-sand-light/60 px-5 py-4 text-sm shadow-xs">
                <span className="font-medium text-ink-soft">Looking for something we don't carry yet?</span>
                <Link to="/profile/suggest-products" className="font-bold text-purple hover:underline">Suggest a product →</Link>
              </div>
            </>
          )}
        </div>
      </div>
      <FloatingCartBar />
    </div>
  );
}
