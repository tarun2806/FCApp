import { useSearchParams } from 'react-router-dom';

import { useAddToCart, useOutletProducts } from '../lib/products.js';
import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard } from '../components/ui.jsx';
import { Link } from 'react-router-dom';

export default function ProductsPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get('q') || '';
  const page = Math.max(0, Number(params.get('page') || 0));
  const { products, state, error, storeId, retry, total } = useOutletProducts({
    q: q || undefined, page, size: 24,
  });
  const { add, adding } = useAddToCart();
  const totalPages = Math.ceil((total || 0) / 24);
  const goPage = (p) => {
    const next = new URLSearchParams(params);
    if (p > 0) next.set('page', String(p)); else next.delete('page');
    setParams(next);
  };

  return (
    <div>
      <h1 className="text-xl font-bold">{q ? `Results for "${q}"` : 'All products'}</h1>
      <p className="mb-4 text-xs text-muted">{total} items</p>
      {state === 'loading' && <ProductGridSkeleton count={12} />}
      {state === 'error' && <ErrorCard error={error} onRetry={retry} />}
      {state === 'ready' && products.length === 0 && (
        <EmptyState title="No products found" body={q ? `Nothing matched "${q}". Try a different search.` : 'No products available at your outlet yet.'}
          action={<Link to="/" className="text-brand font-medium hover:underline">Back to home</Link>} />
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
        </>
      )}
    </div>
  );
}
