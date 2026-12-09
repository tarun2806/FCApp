import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { motion } from 'motion/react';
import { ArrowRight, Clock, MapPin, ShoppingBasket } from 'lucide-react';

import { api } from '../lib/api.js';
import { resolveBrowseOutlet, locationSyncPatch, firstActiveStore, rememberBrowseOutlet } from '../lib/browseOutlet.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { ProductGrid, ProductGridSkeleton, CategoryRowSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../components/ui.jsx';
import { Stagger, StaggerItem } from '../components/animate.jsx';
import { HarvestScene } from '../components/BotanicalArt.jsx';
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

      {/* Editorial split hero */}
      <section className="relative overflow-hidden rounded-2xl border border-black/[0.05] bg-gradient-to-br from-[#eef7ec] via-[#f6f4ea] to-[#e9f1f6]">
        <div className="pointer-events-none absolute -right-16 -top-20 h-64 w-64 rounded-full bg-brand/10 blur-3xl" aria-hidden />
        <div className="pointer-events-none absolute -bottom-24 -left-10 h-56 w-56 rounded-full bg-accent/10 blur-3xl" aria-hidden />
        <div className="relative grid items-center gap-6 px-5 py-8 sm:px-8 sm:py-12 lg:grid-cols-[1.05fr_1fr] lg:gap-10">
          <motion.div
            initial={{ opacity: 0, y: 18 }} animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.55, ease: 'easeOut' }}
            className="flex flex-col items-start"
          >
            <span className="inline-flex items-center gap-1.5 rounded-full border border-brand/20 bg-white/70 px-3 py-1 text-[11px] font-semibold uppercase tracking-wide text-brand backdrop-blur-sm">
              <ShoppingBasket size={12} /> Picked fresh daily
            </span>
            <h1 className="mt-4 max-w-xl font-display text-[1.8rem] font-extrabold leading-[1.12] tracking-tight text-ink sm:text-4xl lg:text-[2.6rem]">
              {brand?.tagline || 'Fresh from Farmers to Your Home'}
            </h1>
            <p className="mt-3 max-w-md text-sm leading-relaxed text-ink-soft sm:text-base">
              {deliveryOutlet && storeName
                ? `Real farm produce, packed at ${storeName} outlet and at your door in minutes.`
                : 'Real farm produce, flowers and groceries — picked fresh and delivered fast.'}
            </p>

            {/* Glassmorphic delivery pill */}
            <Link to="/location"
              className="mt-5 inline-flex items-center gap-2 rounded-full border border-white/60 bg-white/70 px-4 py-2 text-xs font-semibold text-ink shadow-xs backdrop-blur-md transition-colors hover:bg-white">
              <MapPin size={14} className="text-brand" />
              <span className="max-w-[220px] truncate">
                {location?.label || location?.outletName ? `Delivering to ${location.label || location.outletName}` : 'Set delivery location'}
              </span>
              <span className="text-muted">•</span>
              <span className="inline-flex items-center gap-1 text-muted"><Clock size={12} /> 30–45 mins</span>
            </Link>

            <motion.div whileHover={{ y: -2 }} whileTap={{ scale: 0.97 }} className="mt-5">
              <Link to="/products"
                className="inline-flex h-12 items-center gap-2 rounded-full bg-brand px-6 text-sm font-bold text-white shadow-md shadow-brand/25 transition-colors hover:bg-brand-dark">
                Shop Today's Harvest <ArrowRight size={16} />
              </Link>
            </motion.div>
          </motion.div>

          <motion.div
            initial={{ opacity: 0, scale: 0.96 }} animate={{ opacity: 1, scale: 1 }}
            transition={{ duration: 0.6, delay: 0.12, ease: 'easeOut' }}
            className="relative"
          >
            <HarvestScene className="w-full rounded-2xl border border-black/[0.06] shadow-md" />
          </motion.div>
        </div>
      </section>

      {/* Outlet operating status — browsing stays available, ordering does not */}
      <OutletStatusNotice store={outlet} storeName={storeName}
        showChangeLocation={!!location?.storeId && location.storeId === storeId} />

      {/* Categories */}
      {catsLoading && <CategoryRowSkeleton />}
      {!catsLoading && categories.length > 0 && (
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-lg font-semibold">Shop by category</h2>
            <Link to="/categories" className="inline-flex items-center py-2 text-sm font-medium text-brand hover:underline">View all</Link>
          </div>
          <Stagger className="-mx-4 flex gap-3 overflow-x-auto px-4 pb-2">
            {categories.map((c) => (
              <StaggerItem key={c.id} className="min-w-[104px] flex-1 basis-[104px] sm:min-w-[120px] sm:basis-[120px]">
              <Link to={`/c/${c.slug}`}
                className="flex h-full min-w-[104px] flex-1 basis-[104px] flex-col items-center gap-2 rounded-md border border-line bg-white p-3 text-center shadow-card hover:border-brand sm:min-w-[120px] sm:basis-[120px]">
                <span className="flex h-11 w-11 items-center justify-center rounded-full bg-brand-soft text-2xl" aria-hidden>{CATEGORY_EMOJI[c.slug] || '🥬'}</span>
                <span className="line-clamp-2 text-xs font-medium leading-tight">{c.name}</span>
              </Link>
              </StaggerItem>
            ))}
          </Stagger>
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
      <Stagger className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        {[
          ['Picked fresh daily', 'Produce sourced and packed the same day.'],
          ['Transparent outlet', 'You always know which outlet serves your order.'],
          ['Easy refunds', 'Something wrong? Raise a ticket — we make it right.'],
        ].map(([t, d]) => (
          <StaggerItem key={t}>
          <div className="rounded-md border border-line bg-white p-4 shadow-card">
            <p className="font-semibold">{t}</p>
            <p className="mt-1 text-sm text-ink-soft">{d}</p>
          </div>
          </StaggerItem>
        ))}
      </Stagger>
    </div>
  );
}
