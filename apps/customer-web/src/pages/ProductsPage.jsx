import { useSearchParams } from 'react-router-dom';

import { useAddToCart, useOutletProducts } from '../lib/products.js';
import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import { useStoreStatus } from '../lib/storeStatus.js';
import { useAuth } from '../lib/auth.jsx';
import { Link } from 'react-router-dom';
import { FadeIn } from '../components/animate.jsx';

const SORTS = [
  ['name', 'Name'],
  ['price,asc', 'Price: low to high'],
  ['price,desc', 'Price: high to low'],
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

  return (
    <div>
      <FadeIn className="mb-4 flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold tracking-tight">{q ? <>Results for “{q}”</> : 'All products'}</h1>
          <p className="text-xs text-muted">{total} items</p>
        </div>
        <div className="flex items-center gap-2">
          <select value={availability} onChange={(e) => setParam('availability', e.target.value, '')}
            className="h-9 rounded-md border border-line bg-white px-2 text-sm" aria-label="Availability">
            <option value="">All availability</option>
            <option value="IN_STOCK">In stock</option>
            <option value="LOW_STOCK">Low stock</option>
          </select>
          <select value={sort} onChange={(e) => setParam('sort', e.target.value, 'name')}
            className="h-9 rounded-md border border-line bg-white px-2 text-sm" aria-label="Sort">
            {SORTS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </div>
      </FadeIn>
      <OutletStatusNotice store={outlet} showChangeLocation={!!location?.storeId && location.storeId === storeId} />
      {state === 'loading' && <ProductGridSkeleton count={12} />}
      {state === 'error' && <ErrorCard error={error} onRetry={retry} />}
      {state === 'ready' && products.length === 0 && (
        <EmptyState title="No products found" body={q ? `Nothing matched "${q}". Try a different search or suggest it for our catalogue.` : 'No products available at your outlet yet.'}
          action={
            <div className="flex flex-wrap items-center justify-center gap-3">
              <Link to="/profile/suggest-products" className="rounded-lg bg-brand px-4 py-2 text-sm font-semibold text-white hover:bg-brand-dark">Suggest a product</Link>
              <Link to="/" className="text-sm font-medium text-brand hover:underline">Back to home</Link>
            </div>
          } />
      )}
      {state === 'ready' && products.length > 0 && (
        <>
          <ProductGrid products={products.map((p) => ({ ...p, storeId }))} onAdd={add} addingId={adding} />
          {totalPages > 1 && (
            <div className="mt-6 flex items-center justify-center gap-3">
              <button onClick={() => goPage(page - 1)} disabled={page <= 0}
                className="h-9 rounded-md border border-line bg-white px-4 text-sm font-semibold disabled:opacity-40">← Prev</button>
              <span className="text-sm text-muted">Page {page + 1} of {totalPages}</span>
              <button onClick={() => goPage(page + 1)} disabled={page + 1 >= totalPages}
                className="h-9 rounded-md border border-line bg-white px-4 text-sm font-semibold disabled:opacity-40">Next →</button>
            </div>
          )}
          <div className="mt-8 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-black/[0.06] bg-white px-5 py-4 text-sm shadow-xs">
            <span className="text-ink-soft">Looking for something we don't carry yet?</span>
            <Link to="/profile/suggest-products" className="font-semibold text-brand hover:underline">Suggest a product →</Link>
          </div>
        </>
      )}
    </div>
  );
}
