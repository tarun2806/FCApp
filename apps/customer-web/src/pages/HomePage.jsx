import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Clock, Leaf, Store } from 'lucide-react';

import { api } from '../lib/api.js';
import { resolveBrowseOutlet, locationSyncPatch, firstActiveStore, rememberBrowseOutlet } from '../lib/browseOutlet.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import { Stagger, StaggerItem } from '../components/animate.jsx';
import CategoryFallbackIllustration from '../components/BotanicalArt.jsx';
import BannerCarousel from '../components/BannerCarousel.jsx';
import ProductRail from '../components/ProductRail.jsx';
import { useBrand } from '../components/Layout.jsx';
import { assetUrl } from '../lib/format.js';
import { outletBlockedReason, useStoreStatus } from '../lib/storeStatus.js';

export default function HomePage() {
  const { isAuthed, location, setLocation } = useAuth();
  const { addItem, refreshContext } = useCart();
  const toast = useToast();
  const brand = useBrand();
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

  const reqIdRef = useRef(0);
  const locationKey = location
    ? `${location.addressId ?? ''}|${location.pincode ?? ''}|${location.latitude ?? ''}|${location.longitude ?? ''}|${location.storeId ?? ''}`
    : 'none';

  // Resolve browsing outlet: saved location's store, else recommended discovery, else first active store.
  useEffect(() => {
    let cancelled = false;
    const reqId = ++reqIdRef.current;
    const stale = () => cancelled || reqId !== reqIdRef.current;
    setState('loading');
    setError(null);
    (async () => {
      try {
        let sid = null;
        let sname = null;
        let isDelivery = false;
        if (location) {
          // Re-resolve against live discovery on every visit or location change —
          // a saved storeId is only a hint and may be stale (coverage/status changes).
          const { pick, res } = await resolveBrowseOutlet(location);
          if (stale()) return;
          const patch = locationSyncPatch(location, res, pick);
          if (patch) setLocation({ ...location, ...patch });
          if (pick) {
            sid = pick.storeId;
            sname = pick.name || location.outletName;
            isDelivery = true;
          } else if (res != null) {
            // Discovery ran and nothing serves this location — honest empty
            // state instead of silently browsing an unrelated outlet.
            setStoreId(null); setStoreName(null); setDeliveryOutlet(false);
            setProducts([]); setRails([]);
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
          if (stale()) return;
          sid = pick?.storeId || null;
          sname = pick?.name || null;
        }
        if (stale()) return;
        if (!sid) {
          setStoreId(null); setStoreName(null); setDeliveryOutlet(false);
          setProducts([]); setRails([]);
          setState('empty');
          return;
        }
        setStoreId(sid); setStoreName(sname); setDeliveryOutlet(isDelivery);
        rememberBrowseOutlet(sid);
        const [cats, prods] = await Promise.all([
          api('/categories', { auth: false }).catch(() => ({ content: [] })),
          api(`/stores/${sid}/products`, { auth: false, params: { size: 20, sort: 'name' } }),
        ]);
        if (stale()) return;
        // GET /categories returns a bare array (category tree), not a page.
        const catList = Array.isArray(cats) ? cats : (cats.content || []);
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
        if (!stale()) setRails(railData.filter((r) => r.items.length > 0));
      } catch (e) {
        if (!stale()) { setError(e); setState('error'); }
      }
    })();
    return () => { cancelled = true; };
  }, [locationKey]); // eslint-disable-line react-hooks/exhaustive-deps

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
    <div className="flex flex-col gap-6 sm:gap-8">
      <BannerCarousel />

      <HomeHero
        tagline={brand?.tagline}
        storeName={storeName}
        deliveryOutlet={deliveryOutlet}
        locationLabel={location?.label}
      />

      {/* Outlet operating status — browsing stays available, ordering does not */}
      <OutletStatusNotice store={outlet} storeName={storeName}
        showChangeLocation={!!location?.storeId && location.storeId === storeId} />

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

function HomeHero({ tagline, storeName, deliveryOutlet, locationLabel }) {
  return (
    <section className="overflow-hidden rounded-2xl bg-gradient-to-r from-[#10281c] via-[#153525] to-[#1b432e] px-5 py-6 text-white shadow-md sm:px-8 sm:py-7">
      <div className="flex flex-col justify-between gap-5 lg:flex-row lg:items-center">
        <div className="max-w-xl">
          <p className="text-[11px] font-semibold uppercase tracking-[0.18em] text-[#9ddead]">
            {storeName ? `Packed fresh at ${storeName}` : 'Picked this morning'}
          </p>
          <h1 className="mt-1.5 font-display text-2xl font-extrabold leading-tight tracking-tight text-white sm:text-3xl">
            {tagline || 'Fresh from Farmers to Your Home'}
          </h1>
          <p className="mt-2 text-sm leading-relaxed text-white/75">
            {deliveryOutlet && storeName
              ? `Farm produce from ${storeName} outlet, packed same day and delivered in 30–45 minutes.`
              : 'Fruits, vegetables, flowers and everyday groceries — packed same day across Bengaluru.'}
          </p>
          <div className="mt-4 flex flex-wrap items-center gap-2.5">
            <Link to="/products"
              className="inline-flex h-10 items-center gap-1.5 rounded-full bg-white px-5 text-sm font-bold text-[#10281c] transition-colors hover:bg-[#e7f4ec]">
              Shop today's harvest <ArrowRight size={15} />
            </Link>
            <Link to="/categories"
              className="inline-flex h-10 items-center rounded-full border border-white/25 px-4 text-sm font-semibold text-white transition-colors hover:bg-white/10">
              Browse categories
            </Link>
          </div>
        </div>

        <dl className="grid shrink-0 grid-cols-3 gap-3 rounded-xl border border-white/10 bg-white/[0.06] px-4 py-3.5 sm:gap-5 sm:px-5 lg:w-[390px]">
          <div>
            <dt className="flex items-center gap-1 text-[10px] font-semibold uppercase tracking-wide text-white/55"><Clock size={11} /> Delivery</dt>
            <dd className="mt-1 font-display text-sm font-bold">30–45 min</dd>
          </div>
          <div>
            <dt className="flex items-center gap-1 text-[10px] font-semibold uppercase tracking-wide text-white/55"><Leaf size={11} /> Packed</dt>
            <dd className="mt-1 font-display text-sm font-bold">Same day</dd>
          </div>
          <div className="min-w-0">
            <dt className="flex items-center gap-1 text-[10px] font-semibold uppercase tracking-wide text-white/55"><Store size={11} /> Serving</dt>
            <dd className="mt-1 truncate font-display text-sm font-bold">{locationLabel || storeName || 'Bengaluru'}</dd>
          </div>
        </dl>
      </div>
    </section>
  );
}
