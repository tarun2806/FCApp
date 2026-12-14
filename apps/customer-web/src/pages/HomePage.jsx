import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight } from 'lucide-react';

import { api } from '../lib/api.js';
import { resolveBrowseOutlet, locationSyncPatch, firstActiveStore, rememberBrowseOutlet } from '../lib/browseOutlet.js';
import { useAuth } from '../lib/auth.jsx';
import { useLocationSheet } from '../lib/locationSheet.jsx';
import { useAddToCart } from '../lib/products.js';
import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import BannerCarousel from '../components/BannerCarousel.jsx';
import CategoryStrip from '../components/CategoryStrip.jsx';
import { CATEGORY_FALLBACK, getCategoryLogo } from '../components/categories/categoryLogos.js';
import FloatingCartBar from '../components/products/FloatingCartBar.jsx';
import ProductRail from '../components/ProductRail.jsx';
import HomeHero from '../components/home/HomeHero.jsx';
import MobileHomeView from '../components/home/MobileHomeView.jsx';
import PromotionalBanner from '../components/home/PromotionalBanner.jsx';
import WhyChooseF2C from '../components/home/WhyChooseF2C.jsx';
import { outletBlockedReason, useStoreStatus } from '../lib/storeStatus.js';

function useIsDesktop() {
  const [desktop, setDesktop] = useState(() =>
    typeof window === 'undefined' ? true : window.innerWidth >= 768,
  );
  useEffect(() => {
    if (typeof window === 'undefined' || !window.matchMedia) return undefined;
    const mq = window.matchMedia('(min-width: 768px)');
    const update = () => setDesktop(mq.matches);
    update();
    mq.addEventListener?.('change', update);
    return () => mq.removeEventListener?.('change', update);
  }, []);
  return desktop;
}

export default function HomePage() {
  const isDesktop = useIsDesktop();
  const { location, setLocation } = useAuth();
  const { openLocation } = useLocationSheet();
  const { add, adding } = useAddToCart();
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
          api(`/stores/${sid}/products`, { auth: false, params: { size: 36, sort: 'name' } }),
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

  if (!isDesktop) {
    return (
      <MobileHomeView
        storeId={storeId}
        storeName={storeName}
        deliveryOutlet={deliveryOutlet}
        outlet={outlet}
        location={location}
        categories={categories}
        rails={rails}
        activeTab={activeTab}
        setActiveTab={setActiveTab}
        activeRail={activeRail}
        products={products}
        state={state}
        error={error}
        onAdd={handleAdd}
        addingId={adding}
      />
    );
  }

  return (
    <div className="flex flex-col gap-8 pb-16 sm:gap-10 md:pb-6">
      <HomeHero
        storeName={storeName}
        deliveryOutlet={deliveryOutlet}
        onCheckDelivery={openLocation}
      />

      <BannerCarousel />

      <OutletStatusNotice store={outlet} storeName={storeName}
        showChangeLocation={!!location?.storeId && location.storeId === storeId} />

      <CategoryStrip categories={categories} />

      {/* Interactive category tab strip + rail */}
      {rails.length > 0 && (
        <section className="rounded-[22px] border border-line bg-surface p-4 shadow-card sm:p-6">
          <div className="mb-3 flex items-baseline justify-between gap-2">
            <div>
              <h2 className="font-display text-xl font-extrabold tracking-tight text-brand sm:text-2xl">
                Fresh Picks for You
              </h2>
              <p className="text-xs text-muted sm:text-sm">Quality groceries selected for your everyday needs.</p>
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
                  className={`flex shrink-0 items-center gap-2 rounded-full border px-3.5 py-1.5 text-xs font-semibold transition ${
                    selected
                      ? 'border-purple bg-purple text-white shadow-xs'
                      : 'border-line bg-sand-light/60 text-brand hover:border-brand/40 hover:bg-sand-light'
                  }`}
                >
                  {logo ? (
                    <img src={logo} alt="" className="h-5 w-5 rounded-full object-cover" />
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

      {/* Outlet Products */}
      <section>
        <div className="mb-4 flex items-center justify-between">
          <div>
            <h2 className="font-display text-xl font-extrabold tracking-tight text-brand sm:text-2xl">
              {storeName ? `Fresh today at ${storeName}` : 'Explore More Groceries'}
            </h2>
            <p className="mt-0.5 text-xs text-muted sm:text-sm">Live outlet pricing and stock availability.</p>
          </div>
          {storeId && (
            <Link
              to={`/products?storeId=${storeId}`}
              className="inline-flex h-9 items-center gap-1.5 rounded-full border border-brand/25 bg-sand-light/70 px-4 text-xs font-bold text-brand transition hover:bg-brand hover:text-white sm:text-sm"
            >
              View All Products <ArrowRight size={14} />
            </Link>
          )}
        </div>
        {state === 'loading' && <ProductGridSkeleton />}
        {state === 'error' && <ErrorCard error={error} onRetry={() => window.location.reload()} />}
        {state === 'empty' && (
          <EmptyState title="We're setting up your area"
            body="We don't have an outlet serving your location yet. Check back soon or browse what's available."
            action={<Link to="/products" className="rounded-full bg-purple px-5 py-2.5 text-sm font-semibold text-white hover:bg-purple-hover">Browse products</Link>} />
        )}
        {state === 'ready' && (
          <>
            <ProductGrid products={products.map((p) => ({ ...p, storeId }))} onAdd={handleAdd} addingId={adding} />
            <div className="mt-6 flex justify-center">
              <Link
                to={storeId ? `/products?storeId=${storeId}` : '/products'}
                className="inline-flex h-11 items-center gap-2 rounded-full bg-purple px-7 text-sm font-bold text-white shadow-sm transition hover:-translate-y-0.5 hover:bg-purple-hover hover:shadow-md"
              >
                Explore All Products <ArrowRight size={16} />
              </Link>
            </div>
          </>
        )}
      </section>

      <PromotionalBanner />

      {/* All remaining category product rails so every category is visible */}
      {rails.filter((_, i) => i !== activeTab).map((r) => (
        <ProductRail key={r.id} title={r.name} seeAllTo={`/c/${r.slug}`} products={r.items} onAdd={handleAdd} addingId={adding} storeId={storeId} />
      ))}

      <WhyChooseF2C />

      <FloatingCartBar />
    </div>
  );
}
