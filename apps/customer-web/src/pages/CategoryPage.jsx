import { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';

import { api } from '../lib/api.js';
import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import { useAddToCart, useOutletProducts } from '../lib/products.js';
import { useStoreStatus } from '../lib/storeStatus.js';
import { useAuth } from '../lib/auth.jsx';
import CategoryFallbackIllustration from '../components/BotanicalArt.jsx';
import { FadeIn } from '../components/animate.jsx';

export default function CategoryPage() {
  const { slug } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const page = Math.max(0, Number(searchParams.get('page') || 0));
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
      const flat = [];
      const walk = (list) => list?.forEach((c) => { flat.push(c); walk(c.children); });
      // GET /categories returns a bare array (category tree), not a page.
      walk(Array.isArray(r) ? r : (r.content || []));
      const found = flat.find((c) => c.slug === slug) || null;
      if (!cancelled) { setCategory(found); setCategoryId(found ? found.id : -1); }
    }).catch(() => {});
    return () => { cancelled = true; };
  }, [slug]);

  return (
    <div>
      <FadeIn className="mb-5 overflow-hidden rounded-2xl border border-black/[0.06] bg-gradient-to-br from-brand-soft/80 via-[#eef6ec] to-[#f6f1e4] p-5 shadow-xs">
        <div className="flex items-center gap-4">
          <CategoryFallbackIllustration categorySlug={category?.slug} categoryName={category?.name} className="h-16 w-16 shrink-0 rounded-2xl bg-white/70 sm:h-20 sm:w-20" />
          <div className="min-w-0">
            <nav className="text-xs text-muted"><Link to="/" className="inline-block py-1 hover:text-brand">Home</Link> / <Link to="/categories" className="inline-block py-1 hover:text-brand">Categories</Link> / <span>{category?.name || slug}</span></nav>
            <h1 className="text-xl font-bold tracking-tight sm:text-2xl">{category?.name || slug.replace(/-/g, ' ')}</h1>
            <p className="text-xs text-muted">{total} items</p>
          </div>
        </div>
        {category?.children?.length > 0 && (
          <div className="mt-3 flex flex-wrap gap-1.5">
            {category.children.map((c) => (
              <Link key={c.id} to={`/c/${c.slug}`}
                className="rounded-full border border-white/70 bg-white/80 px-3 py-1 text-xs font-medium text-ink-soft backdrop-blur hover:border-brand hover:text-brand">
                {c.name}
              </Link>
            ))}
          </div>
        )}
      </FadeIn>

      <div className="mb-4 flex flex-wrap items-center justify-end gap-2">
        <div className="flex items-center gap-2">
          <select value={availability} onChange={(e) => setAvailability(e.target.value)} className="h-9 rounded-md border border-line bg-white px-2 text-sm">
            <option value="">All availability</option>
            <option value="IN_STOCK">In stock</option>
            <option value="LOW_STOCK">Low stock</option>
          </select>
          <select value={sort} onChange={(e) => setSort(e.target.value)} className="h-9 rounded-md border border-line bg-white px-2 text-sm">
            <option value="name">Name</option>
            <option value="price,asc">Price ↑</option>
            <option value="price,desc">Price ↓</option>
          </select>
        </div>
      </div>

      <OutletStatusNotice store={outlet} showChangeLocation={!!location?.storeId && location.storeId === storeId} />
      {state === 'loading' && <ProductGridSkeleton />}
      {state === 'error' && <ErrorCard error={error} onRetry={retry} />}
      {state === 'empty' && <EmptyState title="Nothing here yet" body="This category has no products at your outlet yet." action={<Link to="/products" className="text-brand font-medium hover:underline">Browse all products</Link>} />}
      {state === 'ready' && products.length === 0 && (
        <EmptyState title="No products match" body="Try clearing filters or a different category." />
      )}
      {state === 'ready' && products.length > 0 && (
        <>
          <ProductGrid products={products.map((p) => ({ ...p, storeId }))} onAdd={add} addingId={adding} />
          {Math.ceil((total || 0) / 20) > 1 && (
            <div className="mt-6 flex items-center justify-center gap-3">
              <button onClick={() => setSearchParams((sp) => { const n = new URLSearchParams(sp); page > 0 ? n.set('page', String(page - 1)) : n.delete('page'); return n; })} disabled={page <= 0}
                className="h-9 rounded-md border border-line bg-white px-4 text-sm font-semibold disabled:opacity-40">← Prev</button>
              <span className="text-sm text-muted">Page {page + 1} of {Math.ceil(total / 20)}</span>
              <button onClick={() => setSearchParams((sp) => { const n = new URLSearchParams(sp); n.set('page', String(page + 1)); return n; })} disabled={page + 1 >= Math.ceil(total / 20)}
                className="h-9 rounded-md border border-line bg-white px-4 text-sm font-semibold disabled:opacity-40">Next →</button>
            </div>
          )}
          {total > products.length && page === 0 && (
            <p className="mt-4 text-center text-sm text-muted">Showing {products.length} of {total} — refine with search or filters.</p>
          )}
        </>
      )}
    </div>
  );
}
