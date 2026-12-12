import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Clock, Leaf, Store } from 'lucide-react';

import { api } from '../lib/api.js';
import { resolveBrowseOutlet, locationSyncPatch, firstActiveStore, rememberBrowseOutlet } from '../lib/browseOutlet.js';
import { useAuth } from '../lib/auth.jsx';
import { useAddToCart } from '../lib/products.js';
import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import { Stagger, StaggerItem } from '../components/animate.jsx';
import BannerCarousel from '../components/BannerCarousel.jsx';
import CategoryStrip from '../components/CategoryStrip.jsx';
import { CATEGORY_FALLBACK, getCategoryLogo } from '../components/categories/categoryLogos.js';
import FloatingCartBar from '../components/products/FloatingCartBar.jsx';
import ProductRail from '../components/ProductRail.jsx';
import { useBrand } from '../components/Layout.jsx';
import { outletBlockedReason, useStoreStatus } from '../lib/storeStatus.js';

export default function HomePage() {
  const { location, setLocation } = useAuth();
  const { add, adding } = useAddToCart();
  const brand = useBrand();
  const [products, setProducts] = useState([]);
  const [categories, setCategories] = useState([]);
  const [rails, setRails] = useState([]);
  const [activeTab, setActiveTab] = useState(0);
  const [storeId, setStoreId] = useState(null);
  const [storeName, setStoreName] = useState(null);
  const [deliveryOutlet, setDeliveryOutlet] = useState(false);
  const [state, setState] = useState('loading'); // loading | ready | error | empty
  const [error, setError] = useState(null);
  const outlet = useStoreStatus(storeId);
  const outletBlocked = outletBlockedReason(outlet);

  const reqIdRef = useRef(0);
  const locationKey = location
    ? `${location.addressId ?? ''}|${location.pincode ?? ''}|${location.latitude ?? ''}|${location.longitude ?? ''}|${location.storeId ?? ''}`
    : 'none';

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
          const { pick, res } = await resolveBrowseOutlet(location);
          if (stale()) return;
          const patch = locationSyncPatch(location, res, pick);
          if (patch) setLocation({ ...location, ...patch });
          if (pick) {
            sid = pick.storeId;
            sname = pick.name || location.outletName;
            isDelivery = true;
          } else if (res != null) {
            setStoreId(null); setStoreName(null); setDeliveryOutlet(false);
            setProducts([]); setRails([]);
            setState('empty');
            return;
          }
        }
        if (!sid) {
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
        const catList = Array.isArray(cats) ? cats : (cats.content || []);
        setCategories(catList);
        const list = prods.content || [];
        setProducts(list);
        setState(list.length ? 'ready' : 'empty');

        const railData = await Promise.all(catList.slice(0, 7).map(async (c) => {
          try {
            const r = await api(`/stores/${sid}/products`, { auth: false, params: { categoryId: c.id, size: 10, sort: 'name' } });
            return { ...c, items: r.content || [] };
          } catch { return { ...c, items: [] }; }
        }));
        if (!stale()) {
          const nonEmpty = railData.filter((r) => r.items.length > 0);
          setRails(nonEmpty);
          setActiveTab(0);
        }
      } catch (e) {
        if (!stale()) { setError(e); setState('error'); }
      }
    })();
    return () => { cancelled = true; };
  }, [locationKey]); // eslint-disable-line react-hooks/exhaustive-deps

  const handleAdd = async (variant) => {
    if (outletBlocked) return;
    await add(variant, 1, variant.productId);
  };

  const activeRail = rails[Math.min(activeTab, Math.max(0, rails.length - 1))] || null;

  return (
    <div className="flex flex-col gap-6 pb-16 sm:gap-8 md:pb-4">
      <BannerCarousel />

      <HomeHero
        tagline={brand?.tagline}
        storeName={storeName}
        deliveryOutlet={deliveryOutlet}
        locationLabel={location?.label}
      />

      <OutletStatusNotice store={outlet} storeName={storeName}
        showChangeLocation={!!location?.storeId && location.storeId === storeId} />

      <CategoryStrip categories={categories} />

      {/* Interactive quick-commerce category tab strip + rail */}
      {rails.length > 0 && (
        <section className="rounded-2xl border border-line bg-surface p-4 shadow-xs sm:p-5">
          <div className="mb-3 flex items-baseline justify-between gap-2">
            <div>
              <h2 className="font-display text-lg font-extrabold tracking-tight text-brand-dark sm:text-xl">
                FRESH PICKS
              </h2>
              <p className="text-xs text-muted">Curated from your active outlet catalogue</p>
            </div>
            {activeRail && (
              <Link to={`/c/${activeRail.slug}`} className="inline-flex items-center gap-1 text-xs font-bold text-brand hover:underline sm:text-sm">
                See all <ArrowRight size={14} />
              </Link>
            )}
          </div>

          <div className="-mx-1 mb-4 flex gap-2 overflow-x-auto border-b border-line px-1 pb-2.5 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden" role="tablist" aria-label="Fresh picks categories">
            {rails.map((r, idx) => {
              const selected = idx === activeTab;
              const logo = getCategoryLogo(r);
              return (
                <button
                  key={r.id}
                  type="button"
                  role="tab"
                  aria-selected={selected}
                  onClick={() => setActiveTab(idx)}
                  className={`flex shrink-0 items-center gap-2 rounded-xl border px-3 py-1.5 text-xs font-semibold transition ${
                    selected
                      ? 'border-brand bg-brand-soft/70 text-brand-dark shadow-xs'
                      : 'border-line bg-canvas text-ink-soft hover:border-brand/40'
                  }`}
                >
                  {logo ? (
                    <img src={logo} alt="" className="h-6 w-6 rounded-full object-cover" />
                  ) : (
                    <span aria-hidden="true">{CATEGORY_FALLBACK[r.slug] || '🧺'}</span>
                  )}
                  <span>{r.name}</span>
                </button>
              );
            })}
          </div>

          {activeRail && (
            <ProductRail
              products={activeRail.items}
              onAdd={handleAdd}
              addingId={adding}
              storeId={storeId}
            />
          )}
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

      {/* Remaining Category product rails */}
      {rails.slice(0, 4).map((r) => (
        <ProductRail key={r.id} title={r.name} seeAllTo={`/c/${r.slug}`} products={r.items} onAdd={handleAdd} addingId={adding} storeId={storeId} />
      ))}

      {/* Trust row */}
      <Stagger className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        {[
          ['Farm-direct produce', 'Sourced from partner farms and fulfilled by your local outlet.'],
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

      <FloatingCartBar />
    </div>
  );
}

function HomeHero({ tagline, storeName, deliveryOutlet, locationLabel }) {
  return (
    <section className="overflow-hidden rounded-2xl bg-gradient-to-br from-brand-dark via-[#135A31] to-brand px-5 py-6 text-white shadow-md sm:px-8 sm:py-7">
      <div className="flex flex-col justify-between gap-5 lg:flex-row lg:items-center">
        <div className="max-w-xl">
          <p className="text-[11px] font-semibold uppercase tracking-[0.18em] text-brand-soft/90">
            {storeName ? `Serving from ${storeName}` : 'Local outlet produce'}
          </p>
          <h1 className="mt-1.5 font-display text-2xl font-extrabold leading-tight tracking-tight text-white sm:text-3xl">
            {tagline || 'Fresh from Farmers to Your Home'}
          </h1>
          <p className="mt-2 text-sm leading-relaxed text-white/80">
            {deliveryOutlet && storeName
              ? `Fruits, vegetables, dairy and essentials fulfilled directly from your ${storeName} outlet.`
              : 'Fruits, vegetables, dairy, flowers and everyday groceries fulfilled from local outlets.'}
          </p>
          <div className="mt-4 flex flex-wrap items-center gap-2.5">
            <Link to="/products"
              className="inline-flex h-10 items-center gap-1.5 rounded-full bg-white px-5 text-sm font-bold text-brand-dark transition-colors hover:bg-brand-soft">
              Shop catalogue <ArrowRight size={15} />
            </Link>
            <Link to="/categories"
              className="inline-flex h-10 items-center rounded-full border border-white/30 px-4 text-sm font-semibold text-white transition-colors hover:bg-white/10">
              Browse categories
            </Link>
          </div>
        </div>

        <dl className="grid shrink-0 grid-cols-3 gap-3 rounded-xl border border-white/15 bg-white/[0.08] px-4 py-3.5 sm:gap-5 sm:px-5 lg:w-[390px]">
          <div>
            <dt className="flex items-center gap-1 text-[10px] font-semibold uppercase tracking-wide text-white/65"><Clock size={11} /> Fulfillment</dt>
            <dd className="mt-1 font-display text-sm font-bold">{deliveryOutlet ? 'Outlet direct' : 'Local outlets'}</dd>
          </div>
          <div>
            <dt className="flex items-center gap-1 text-[10px] font-semibold uppercase tracking-wide text-white/65"><Leaf size={11} /> Pricing</dt>
            <dd className="mt-1 font-display text-sm font-bold">Outlet local</dd>
          </div>
          <div className="min-w-0">
            <dt className="flex items-center gap-1 text-[10px] font-semibold uppercase tracking-wide text-white/65"><Store size={11} /> Serving</dt>
            <dd className="mt-1 truncate font-display text-sm font-bold">{locationLabel || storeName || 'Bengaluru'}</dd>
          </div>
        </dl>
      </div>
    </section>
  );
}
