import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { resolveBrowseOutlet, locationSyncPatch, firstActiveStore, rememberBrowseOutlet } from '../lib/browseOutlet.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import BannerCarousel from '../components/BannerCarousel.jsx';
import ProductRail from '../components/ProductRail.jsx';
import { useBrand } from '../components/Layout.jsx';
import { outletBlockedReason, useStoreStatus } from '../lib/storeStatus.js';

const CATEGORY_EMOJI = {
  fruits: '🍎', vegetables: '🥦', flowers: '🌸', sprouts: '🌱',
  'masala-items': '🧂', 'masala': '🧂',
};

export default function HomePage() {
  const { isAuthed, location, setLocation } = useAuth();
  const { addItem, refreshContext } = useCart();
  const toast = useToast();
  const brand = useBrand();
  const [categories, setCategories] = useState([]);
  const [products, setProducts] = useState([]);
  const [rails, setRails] = useState([]);
  const [storeId, setStoreId] = useState(null);
  const [storeName, setStoreName] = useState(null);
  const [deliveryOutlet, setDeliveryOutlet] = useState(false);
  const [state, setState] = useState('loading'); // loading | ready | error | empty
  const [error, setError] = useState(null);
  const [adding, setAdding] = useState(null);
  const outlet = useStoreStatus(storeId);
  const outletBlocked = outletBlockedReason(outlet);

  // Resolve browsing outlet: saved location's store, else recommended discovery, else first active store.
  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        let sid = null;
        let sname = null;
        let isDelivery = false;
        if (location) {
          // Re-resolve against live discovery on every visit — a saved
          // storeId is only a hint and may be stale (coverage/status changes).
          const { pick, res } = await resolveBrowseOutlet(location);
          const patch = locationSyncPatch(location, res, pick);
          if (patch) setLocation({ ...location, ...patch });
          if (pick) {
            sid = pick.storeId;
            sname = pick.name || location.outletName;
            isDelivery = true;
          } else if (res != null) {
            // Discovery ran and nothing serves this location — honest empty
            // state instead of silently browsing an unrelated outlet.
            setState('empty');
            return;
          }
          // res == null && !pick: saved location has no usable discovery
          // source — fall through to the browse-only outlet below.
        }
        if (!sid) {
          // No location at all: browse the first ACTIVE outlet's catalogue.
          // Display-only — does NOT set the delivery location.
          const pick = await firstActiveStore();
          sid = pick?.storeId || null;
          sname = pick?.name || null;
        }
        if (cancelled) return;
        if (!sid) { setState('empty'); return; }
        setStoreId(sid); setStoreName(sname); setDeliveryOutlet(isDelivery);
        rememberBrowseOutlet(sid);
        const [cats, prods] = await Promise.all([
          api('/categories', { auth: false }).catch(() => ({ content: [] })),
          api(`/stores/${sid}/products`, { auth: false, params: { size: 20, sort: 'name' } }),
        ]);
        if (cancelled) return;
        // GET /categories returns a bare array (category tree), not a page.
        const catList = Array.isArray(cats) ? cats : (cats.content || []);
        setCategories(catList.slice(0, 6));
        const list = prods.content || [];
        setProducts(list);
        setState(list.length ? 'ready' : 'empty');
        // Category rails: top categories with their own product fetch.
        const railCats = catList.slice(0, 3);
        const railData = await Promise.all(railCats.map(async (c) => {
          try {
            const r = await api(`/stores/${sid}/products`, { auth: false, params: { categoryId: c.id, size: 10, sort: 'name' } });
            return { ...c, items: r.content || [] };
          } catch { return { ...c, items: [] }; }
        }));
        if (!cancelled) setRails(railData.filter((r) => r.items.length > 0));
      } catch (e) {
        if (!cancelled) { setError(e); setState('error'); }
      }
    })();
    return () => { cancelled = true; };
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const handleAdd = async (variant) => {
    if (outletBlocked) { toast.error(outletBlocked); return; }
    if (!isAuthed) { toast.info('Please sign in to add items', { label: 'Sign in', onClick: () => {} }); return; }
    setAdding(variant.variantId);
    try {
      await addItem(variant.variantId, 1, { productId: variant.productId, name: variant.productName || variant.name, unitPrice: variant.unitPrice });
      await refreshContext();
      toast.toast('Added to cart');
    } catch (e) {
      toast.error(e.message || 'Could not add item');
    } finally { setAdding(null); }
  };

  return (
    <div className="flex flex-col gap-8 sm:gap-10">
      <BannerCarousel />

      {/* Hero */}
      <section className="overflow-hidden rounded-lg bg-brand px-5 py-8 text-white sm:px-10 sm:py-12">
        <h1 className="max-w-xl text-[1.7rem] font-bold leading-snug sm:text-4xl">{brand?.tagline || 'Fresh from Farmers to Your Home'}</h1>
        <p className="mt-2 max-w-md text-sm text-white/85">
          {deliveryOutlet && storeName ? `Delivering to you from ${storeName} outlet.` : 'Real farm produce, delivered to your door.'}
        </p>
        <Link to="/location" className="mt-5 inline-flex h-11 items-center rounded-md bg-white px-5 text-sm font-semibold text-brand hover:bg-brand-soft">
          {location?.label ? `Delivering to ${location.label}` : 'Set delivery location'}
        </Link>
      </section>

      {/* Outlet operating status — browsing stays available, ordering does not */}
      <OutletStatusNotice store={outlet} storeName={storeName}
        showChangeLocation={!!location?.storeId && location.storeId === storeId} />

      {/* Categories */}
      {categories.length > 0 && (
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-lg font-semibold">Shop by category</h2>
            <Link to="/categories" className="inline-flex items-center py-2 text-sm font-medium text-brand hover:underline">View all</Link>
          </div>
          <div className="-mx-4 flex gap-3 overflow-x-auto px-4 pb-2">
            {categories.map((c) => (
              <Link key={c.id} to={`/c/${c.slug}`}
                className="flex min-w-[104px] flex-1 basis-[104px] flex-col items-center gap-2 rounded-md border border-line bg-white p-3 text-center shadow-card hover:border-brand sm:min-w-[120px] sm:basis-[120px]">
                <span className="flex h-11 w-11 items-center justify-center rounded-full bg-brand-soft text-2xl" aria-hidden>{CATEGORY_EMOJI[c.slug] || '🥬'}</span>
                <span className="line-clamp-2 text-xs font-medium leading-tight">{c.name}</span>
              </Link>
            ))}
          </div>
        </section>
      )}

      {/* Products */}
      <section>
        <div className="mb-3 flex items-center justify-between">
          <h2 className="text-lg font-semibold">{storeName ? `Fresh today at ${storeName}` : 'Fresh today'}</h2>
          {storeId && <Link to={`/products?storeId=${storeId}`} className="inline-flex items-center py-2 text-sm font-medium text-brand hover:underline">See all</Link>}
        </div>
        {state === 'loading' && <ProductGridSkeleton />}
        {state === 'error' && <ErrorCard error={error} onRetry={() => window.location.reload()} />}
        {state === 'empty' && (
          <EmptyState title="We're setting up your area"
            body="We don't have an outlet serving your location yet. Check back soon or browse what's available."
            action={<Link to="/products" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Browse products</Link>} />
        )}
        {state === 'ready' && <ProductGrid products={products.map((p) => ({ ...p, storeId }))} onAdd={handleAdd} addingId={adding} />}
      </section>

      {/* Category product rails */}
      {rails.map((r) => (
        <ProductRail key={r.id} title={r.name} seeAllTo={`/c/${r.slug}`} products={r.items} onAdd={handleAdd} addingId={adding} storeId={storeId} />
      ))}

      {/* Trust row */}
      <section className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        {[
          ['Picked fresh daily', 'Produce sourced and packed the same day.'],
          ['Transparent outlet', 'You always know which outlet serves your order.'],
          ['Easy refunds', 'Something wrong? Raise a ticket — we make it right.'],
        ].map(([t, d]) => (
          <div key={t} className="rounded-md border border-line bg-white p-4 shadow-card">
            <p className="font-semibold">{t}</p>
            <p className="mt-1 text-sm text-ink-soft">{d}</p>
          </div>
        ))}
      </section>
    </div>
  );
}
