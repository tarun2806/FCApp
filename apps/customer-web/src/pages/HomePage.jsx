import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Clock, Leaf, Store } from 'lucide-react';

import { api } from '../lib/api.js';
import { resolveBrowseOutlet, locationSyncPatch, firstActiveStore, rememberBrowseOutlet } from '../lib/browseOutlet.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { ProductGrid, ProductGridSkeleton, CategoryRowSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import { Stagger, StaggerItem } from '../components/animate.jsx';
import CategoryFallbackIllustration from '../components/BotanicalArt.jsx';
import BannerCarousel from '../components/BannerCarousel.jsx';
import ProductRail from '../components/ProductRail.jsx';
import { useBrand } from '../components/Layout.jsx';
import { assetUrl, money } from '../lib/format.js';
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
  const [catsLoading, setCatsLoading] = useState(true);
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
        setCatsLoading(false);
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
      } finally {
        if (!cancelled) setCatsLoading(false);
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

      <HomeHero
        tagline={brand?.tagline}
        storeName={storeName}
        deliveryOutlet={deliveryOutlet}
        locationLabel={location?.label}
        products={products.map((p) => ({ ...p, storeId }))}
        loading={state === 'loading'}
      />

      {/* Outlet operating status — browsing stays available, ordering does not */}
      <OutletStatusNotice store={outlet} storeName={storeName}
        showChangeLocation={!!location?.storeId && location.storeId === storeId} />

      {/* Categories */}
      {catsLoading && <CategoryRowSkeleton />}
      {!catsLoading && categories.length > 0 && (
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="font-display text-xl font-bold tracking-tight">Shop by category</h2>
            <Link to="/categories" className="inline-flex items-center py-2 text-sm font-semibold text-brand hover:underline">View all</Link>
          </div>
          <Stagger className="-mx-4 flex gap-3 overflow-x-auto px-4 pb-2">
            {categories.map((c) => (
              <StaggerItem key={c.id} className="min-w-[108px] flex-1 basis-[108px] sm:min-w-[128px] sm:basis-[128px]">
              <Link to={`/c/${c.slug}`}
                className="flex h-full min-w-[108px] flex-1 basis-[108px] flex-col items-center gap-2.5 rounded-2xl border border-black/[0.04] bg-white px-3 py-4 text-center shadow-sm transition hover:-translate-y-0.5 hover:shadow-md sm:min-w-[128px] sm:basis-[128px]">
                <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-gradient-to-br from-brand-soft to-[#f6f4ea] text-[1.7rem]" aria-hidden>{CATEGORY_EMOJI[c.slug] || '🥬'}</span>
                <span className="line-clamp-2 font-display text-[13px] font-semibold leading-tight">{c.name}</span>
              </Link>
              </StaggerItem>
            ))}
          </Stagger>
        </section>
      )}

      {/* Products */}
      <section>
        <div className="mb-3 flex items-center justify-between">
          <h2 className="font-display text-xl font-bold tracking-tight">{storeName ? `Fresh today at ${storeName}` : 'Fresh today'}</h2>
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
      <Stagger className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        {[
          ['Picked fresh daily', 'Produce sourced and packed the same day.'],
          ['Transparent outlet', 'You always know which outlet serves your order.'],
          ['Easy refunds', 'Something wrong? Raise a ticket — we make it right.'],
        ].map(([t, d]) => (
          <StaggerItem key={t}>
          <div className="rounded-2xl border border-black/[0.04] bg-white p-5 shadow-sm">
            <p className="font-display font-semibold">{t}</p>
            <p className="mt-1.5 text-sm leading-relaxed text-ink-soft">{d}</p>
          </div>
          </StaggerItem>
        ))}
      </Stagger>
    </div>
  );
}

function HomeHero({ tagline, storeName, deliveryOutlet, locationLabel, products, loading }) {
  const list = products || [];
  const photos = list.filter((p) => p.imageUrl);
  const tiles = (photos.length >= 4 ? photos : [...photos, ...list.filter((p) => !p.imageUrl)]).slice(0, 4);
  return (
    <section className="overflow-hidden rounded-[28px] bg-[#10281c] text-white shadow-[0_20px_50px_rgba(16,40,28,0.18)]">
      <div className="grid lg:min-h-[440px] lg:grid-cols-[1.12fr_0.88fr]">
        <div className="flex flex-col justify-center px-6 py-10 sm:px-10 sm:py-12">
          <p className="text-[11px] font-semibold uppercase tracking-[0.22em] text-[#9ddead]">
            {storeName ? `Packed at ${storeName}` : 'Picked this morning'}
          </p>
          <h1 className="mt-3 max-w-xl font-display text-[2.15rem] font-extrabold leading-[1.02] tracking-tight text-white sm:text-5xl">
            {tagline || 'Fresh from Farmers to Your Home'}
          </h1>
          <p className="mt-4 max-w-md text-sm leading-relaxed text-white/72 sm:text-[15px]">
            {deliveryOutlet && storeName
              ? `Farm produce from the ${storeName} outlet, packed the same day and at your door in 30–45 minutes.`
              : 'Fruits, vegetables, flowers and everyday groceries — packed the same day and delivered across Bengaluru.'}
          </p>
          <div className="mt-7 flex flex-wrap items-center gap-3">
            <Link to="/products"
              className="inline-flex h-12 items-center gap-2 rounded-full bg-white px-6 text-sm font-bold text-[#10281c] transition-colors hover:bg-[#e7f4ec]">
              Shop today's harvest <ArrowRight size={16} />
            </Link>
            <Link to="/categories"
              className="inline-flex h-12 items-center rounded-full border border-white/20 px-5 text-sm font-semibold text-white transition-colors hover:bg-white/10">
              Browse categories
            </Link>
          </div>
          <dl className="mt-8 grid max-w-lg grid-cols-3 gap-3 border-t border-white/10 pt-5">
            <div>
              <dt className="flex items-center gap-1 text-[11px] font-semibold uppercase tracking-wide text-white/45"><Clock size={12} /> Delivery</dt>
              <dd className="mt-1 font-display text-sm font-bold">30–45 min</dd>
            </div>
            <div>
              <dt className="flex items-center gap-1 text-[11px] font-semibold uppercase tracking-wide text-white/45"><Leaf size={12} /> Packed</dt>
              <dd className="mt-1 font-display text-sm font-bold">Same day</dd>
            </div>
            <div className="min-w-0">
              <dt className="flex items-center gap-1 text-[11px] font-semibold uppercase tracking-wide text-white/45"><Store size={12} /> Serving</dt>
              <dd className="mt-1 truncate font-display text-sm font-bold">{locationLabel || storeName || 'Bengaluru'}</dd>
            </div>
          </dl>
        </div>

        <div className="grid grid-cols-2 gap-2.5 bg-[#173524] p-3 sm:gap-3 sm:p-5">
          {loading && tiles.length === 0 && Array.from({ length: 4 }).map((_, i) => (
            <div key={i} className="aspect-[4/5] animate-pulse rounded-2xl bg-white/10" />
          ))}
          {!loading && tiles.length === 0 && (
            <div className="col-span-2 flex min-h-48 items-center justify-center rounded-2xl border border-white/10 px-6 text-center text-sm text-white/70">
              Fresh produce for your area will show up here.
            </div>
          )}
          {tiles.map((p) => {
            const price = p.variants?.[0]?.unitPrice;
            return (
              <Link key={p.productId || p.slug} to={`/p/${p.slug}?storeId=${p.storeId ?? ''}`}
                className="group flex flex-col overflow-hidden rounded-2xl bg-white text-ink shadow-sm">
                <span className="relative block aspect-square overflow-hidden bg-[#e7f4ec]">
                  {p.imageUrl ? (
                    <img src={assetUrl(p.imageUrl)} alt="" className="h-full w-full object-cover transition duration-300 group-hover:scale-[1.04]" />
                  ) : (
                    <CategoryFallbackIllustration product={p} className="h-full w-full" />
                  )}
                </span>
                <span className="flex items-start justify-between gap-2 px-2.5 py-2.5">
                  <span className="line-clamp-2 text-[13px] font-semibold leading-tight">{p.name}</span>
                  {price != null && <span className="shrink-0 font-tabular text-xs font-bold">{money(price)}</span>}
                </span>
              </Link>
            );
          })}
        </div>
      </div>
    </section>
  );
}
