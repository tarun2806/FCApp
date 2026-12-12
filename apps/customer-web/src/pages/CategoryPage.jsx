import { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';

import { api } from '../lib/api.js';
import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import CategorySidebar from '../components/categories/CategorySidebar.jsx';
import { getCategoryLogo, CATEGORY_FALLBACK } from '../components/categories/categoryLogos.js';
import FloatingCartBar from '../components/products/FloatingCartBar.jsx';
import { useAddToCart, useOutletProducts } from '../lib/products.js';
import { useStoreStatus } from '../lib/storeStatus.js';
import { useAuth } from '../lib/auth.jsx';

export default function CategoryPage() {
  const { slug } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const page = Math.max(0, Number(searchParams.get('page') || 0));
  const [categories, setCategories] = useState([]);
  const [category, setCategory] = useState(null);
  const [sort, setSort] = useState('name');
  const [availability, setAvailability] = useState('');
  const [categoryId, setCategoryId] = useState(undefined);
  const { products, state, error, storeId, retry, total } = useOutletProducts({
    categoryId, sort, availability: availability || undefined, page,
  }, categoryId !== undefined);
  const { add, adding } = useAddToCart();
  const { location } = useAuth();
  const outlet = useStoreStatus(storeId);

  useEffect(() => {
    let cancelled = false;
    api('/categories', { auth: false }).then((r) => {
      const tree = Array.isArray(r) ? r : (r.content || []);
      const flat = [];
      const walk = (list) => list?.forEach((c) => { flat.push(c); walk(c.children); });
      walk(tree);
      const found = flat.find((c) => c.slug === slug) || null;
      if (!cancelled) {
        setCategories(tree);
        setCategory(found);
        setCategoryId(found ? found.id : -1);
      }
    }).catch(() => {});
    return () => { cancelled = true; };
  }, [slug]);

  const logo = getCategoryLogo(category);
  const gridCols = 'grid-cols-2 gap-2.5 sm:grid-cols-3 sm:gap-3 lg:grid-cols-3 xl:grid-cols-4';

  return (
    <div className="pb-20 md:pb-6">
      <nav aria-label="Breadcrumb" className="mb-3 flex items-center gap-1.5 text-xs text-muted">
        <Link to="/" className="hover:text-brand">Home</Link>
        <span>/</span>
        <Link to="/categories" className="hover:text-brand">Categories</Link>
        <span>/</span>
        <span className="truncate font-medium text-ink">{category?.name || slug.replace(/-/g, ' ')}</span>
      </nav>

      <div className="flex items-start gap-2.5 sm:gap-4 lg:gap-6">
        <CategorySidebar categories={categories} activeSlug={slug} showAll />

        <div className="min-w-0 flex-1">
          <div className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-stone-200/80 bg-white p-3.5 shadow-xs sm:p-4">
            <div className="flex min-w-0 items-center gap-3">
              {logo ? (
                <img src={logo} alt={category?.name || slug} className="h-11 w-11 shrink-0 rounded-xl bg-[#f5f7f3] object-cover sm:h-12 sm:w-12" />
              ) : (
                <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-brand-soft text-2xl sm:h-12 sm:w-12">
                  {CATEGORY_FALLBACK[slug] || '🧺'}
                </span>
              )}
              <div className="min-w-0">
                <h1 className="truncate font-display text-lg font-bold tracking-tight text-ink sm:text-xl">
                  {category?.name || slug.replace(/-/g, ' ')}
                </h1>
                <p className="text-xs text-muted">{total} {total === 1 ? 'item' : 'items'}</p>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <select
                value={availability}
                onChange={(e) => setAvailability(e.target.value)}
                aria-label="Filter by availability"
                className="h-9 rounded-lg border border-line bg-stone-50 px-2.5 text-xs font-medium text-ink sm:text-sm"
              >
                <option value="">All availability</option>
                <option value="IN_STOCK">In stock</option>
                <option value="LOW_STOCK">Low stock</option>
              </select>
              <select
                value={sort}
                onChange={(e) => setSort(e.target.value)}
                aria-label="Sort products"
                className="h-9 rounded-lg border border-line bg-stone-50 px-2.5 text-xs font-medium text-ink sm:text-sm"
              >
                <option value="name">Name (A–Z)</option>
                <option value="price,asc">Price: Low to High</option>
                <option value="price,desc">Price: High to Low</option>
              </select>
            </div>

            {category?.children?.length > 0 && (
              <div className="flex w-full flex-wrap gap-1.5 border-t border-stone-100 pt-2.5">
                {category.children.map((c) => (
                  <Link
                    key={c.id}
                    to={`/c/${c.slug}`}
                    className="rounded-full border border-stone-200 bg-stone-50 px-3 py-1 text-xs font-medium text-ink-soft hover:border-brand hover:bg-brand-soft/50 hover:text-brand-dark"
                  >
                    {c.name}
                  </Link>
                ))}
              </div>
            )}
          </div>

          <OutletStatusNotice store={outlet} showChangeLocation={!!location?.storeId && location.storeId === storeId} />
          {state === 'loading' && <ProductGridSkeleton count={8} columnsClass={gridCols} />}
          {state === 'error' && <ErrorCard error={error} onRetry={retry} />}
          {state === 'empty' && (
            <EmptyState
              title="Nothing here yet"
              body="This category has no products at your outlet yet."
              action={<Link to="/products" className="font-medium text-brand hover:underline">Browse all products</Link>}
            />
          )}
          {state === 'ready' && products.length === 0 && (
            <EmptyState title="No products match" body="Try clearing filters or choosing a different category." />
          )}
          {state === 'ready' && products.length > 0 && (
            <>
              <ProductGrid
                products={products.map((p) => ({ ...p, storeId }))}
                onAdd={add}
                addingId={adding}
                columnsClass={gridCols}
              />
              {Math.ceil((total || 0) / 20) > 1 && (
                <div className="mt-6 flex items-center justify-center gap-3">
                  <button
                    onClick={() => setSearchParams((sp) => { const n = new URLSearchParams(sp); page > 0 ? n.set('page', String(page - 1)) : n.delete('page'); return n; })}
                    disabled={page <= 0}
                    className="h-9 rounded-lg border border-line bg-white px-4 text-sm font-semibold disabled:opacity-40"
                  >
                    ← Prev
                  </button>
                  <span className="text-sm text-muted">Page {page + 1} of {Math.ceil(total / 20)}</span>
                  <button
                    onClick={() => setSearchParams((sp) => { const n = new URLSearchParams(sp); n.set('page', String(page + 1)); return n; })}
                    disabled={page + 1 >= Math.ceil(total / 20)}
                    className="h-9 rounded-lg border border-line bg-white px-4 text-sm font-semibold disabled:opacity-40"
                  >
                    Next →
                  </button>
                </div>
              )}
              {total > products.length && page === 0 && (
                <p className="mt-4 text-center text-xs text-muted">Showing {products.length} of {total} — refine with search or filters.</p>
              )}
            </>
          )}
        </div>
      </div>
      <FloatingCartBar />
    </div>
  );
}
