import { Link } from 'react-router-dom';
import { ArrowRight, CheckCircle2, LayoutGrid, Leaf, ShieldCheck, Truck } from 'lucide-react';

import { ProductGrid, ProductGridSkeleton, EmptyState, ErrorCard, OutletStatusNotice } from '../ui.jsx';
import BannerCarousel from '../BannerCarousel.jsx';
import { CATEGORY_FALLBACK, getCategoryLogo } from '../categories/categoryLogos.js';
import FloatingCartBar from '../products/FloatingCartBar.jsx';
import ProductRail from '../ProductRail.jsx';

export default function MobileHomeView({
  storeId,
  storeName,
  deliveryOutlet,
  outlet,
  location,
  categories,
  rails,
  activeTab,
  setActiveTab,
  activeRail,
  products,
  state,
  error,
  onAdd,
  addingId,
}) {
  return (
    <div className="flex flex-col gap-5 pb-20">
      {/* App-style compact hero banner with produce thumbnail */}
      <section
        aria-label="Farmers2Customers Fresh Groceries"
        className="overflow-hidden rounded-[18px] border border-sand-dark/35 bg-gradient-to-br from-sand-light via-sand to-[#DFCFB0] p-4 shadow-card"
      >
        <div className="flex items-center justify-between gap-3">
          <div className="min-w-0 flex-1">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-purple px-2.5 py-0.5 text-[10px] font-bold tracking-wide text-white">
              Fresh • Local • Daily
            </span>
            <h1 className="mt-2 font-display text-lg font-extrabold leading-tight tracking-tight text-brand">
              Farm Fresh Groceries at Your Doorstep
            </h1>
            <p className="mt-1 line-clamp-2 text-[11px] leading-snug text-ink-soft">
              {deliveryOutlet && storeName
                ? `Fulfilled fresh from ${storeName}.`
                : 'Handpicked produce, dairy, flowers & staples.'}
            </p>
            <Link
              to="/products"
              className="mt-3 inline-flex h-8 items-center gap-1.5 rounded-full bg-purple px-4 text-xs font-bold text-white shadow-xs transition hover:bg-purple-hover"
            >
              Shop Now <ArrowRight size={13} aria-hidden="true" />
            </Link>
          </div>
          <div className="h-24 w-24 shrink-0 overflow-hidden rounded-2xl border border-white/70 bg-sand shadow-sm">
            <img
              src="/brand/hero-produce-basket.jpg"
              alt="Fresh produce basket"
              loading="eager"
              fetchPriority="high"
              className="h-full w-full object-cover"
            />
          </div>
        </div>
      </section>

      <BannerCarousel />

      <OutletStatusNotice
        store={outlet}
        storeName={storeName}
        showChangeLocation={!!location?.storeId && location.storeId === storeId}
      />

      {/* App-style 4x2 Category Grid */}
      {categories.length > 0 && (
        <section aria-label="Shop by Category">
          <div className="mb-2.5 flex items-center justify-between">
            <h2 className="font-display text-base font-extrabold tracking-tight text-brand">
              Shop by Category
            </h2>
            <Link to="/categories" className="text-xs font-bold text-purple">
              View all →
            </Link>
          </div>
          <div className="grid grid-cols-4 gap-2">
            {categories.slice(0, 7).map((c) => {
              const logo = getCategoryLogo(c);
              return (
                <Link
                  key={c.id}
                  to={`/c/${c.slug}`}
                  className="flex flex-col items-center gap-1.5 rounded-2xl border border-line bg-sand-light/65 p-2 text-center transition active:scale-95"
                >
                  <div className="flex h-12 w-12 items-center justify-center overflow-hidden rounded-xl bg-white p-1 ring-1 ring-line">
                    {logo ? (
                      <img src={logo} alt={c.name} loading="lazy" className="h-full w-full rounded-lg object-cover" />
                    ) : (
                      <span className="text-xl" aria-hidden="true">{CATEGORY_FALLBACK[c.slug] || '🧺'}</span>
                    )}
                  </div>
                  <span className="line-clamp-2 text-[10px] font-bold leading-tight text-brand">
                    {c.name}
                  </span>
                </Link>
              );
            })}
            <Link
              to="/products"
              className="flex flex-col items-center justify-center gap-1.5 rounded-2xl border border-brand/20 bg-brand p-2 text-center text-white transition active:scale-95"
            >
              <span className="flex h-12 w-12 items-center justify-center rounded-xl bg-white/15">
                <LayoutGrid size={20} aria-hidden="true" />
              </span>
              <span className="text-[10px] font-bold leading-tight">All Items</span>
            </Link>
          </div>
        </section>
      )}

      {/* Fresh Picks interactive rail */}
      {rails.length > 0 && (
        <section className="rounded-[18px] border border-line bg-surface p-3.5 shadow-xs">
          <div className="mb-2.5 flex items-center justify-between">
            <h2 className="font-display text-base font-extrabold tracking-tight text-brand">
              Fresh Picks for You
            </h2>
            {activeRail && (
              <Link to={`/c/${activeRail.slug}`} className="text-xs font-bold text-brand">
                See all →
              </Link>
            )}
          </div>
          <div className="-mx-1 mb-3 flex gap-1.5 overflow-x-auto px-1 pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden" role="tablist" aria-label="Fresh picks categories">
            {rails.map((r, idx) => {
              const selected = idx === activeTab;
              return (
                <button
                  key={r.id}
                  type="button"
                  role="tab"
                  aria-selected={selected}
                  onClick={() => setActiveTab(idx)}
                  className={`shrink-0 rounded-full border px-3 py-1 text-[11px] font-semibold transition ${
                    selected
                      ? 'border-purple bg-purple text-white'
                      : 'border-line bg-sand-light/60 text-brand'
                  }`}
                >
                  {r.name}
                </button>
              );
            })}
          </div>
          {activeRail && (
            <ProductRail
              products={activeRail.items}
              onAdd={onAdd}
              addingId={addingId}
              storeId={storeId}
            />
          )}
        </section>
      )}

      {/* Main 2-column mobile product grid */}
      <section>
        <div className="mb-3 flex items-center justify-between gap-2">
          <h2 className="font-display text-base font-extrabold tracking-tight text-brand">
            {storeName ? `Fresh today at ${storeName}` : 'Fresh today'}
          </h2>
          {storeId && (
            <Link to={`/products?storeId=${storeId}`} className="text-xs font-bold text-purple">
              View All →
            </Link>
          )}
        </div>
        {state === 'loading' && <ProductGridSkeleton count={6} />}
        {state === 'error' && <ErrorCard error={error} onRetry={() => window.location.reload()} />}
        {state === 'empty' && (
          <EmptyState
            title="We're setting up your area"
            body="We don't have an outlet serving your location yet. Check back soon or browse what's available."
            action={<Link to="/products" className="rounded-full bg-purple px-5 py-2 text-xs font-semibold text-white">Browse products</Link>}
          />
        )}
        {state === 'ready' && (
          <>
            <ProductGrid
              products={products.slice(0, 12).map((p) => ({ ...p, storeId }))}
              onAdd={onAdd}
              addingId={addingId}
            />
            <div className="mt-4 flex justify-center">
              <Link
                to={storeId ? `/products?storeId=${storeId}` : '/products'}
                className="inline-flex h-10 w-full items-center justify-center gap-2 rounded-full bg-purple px-5 text-xs font-bold text-white shadow-xs"
              >
                Explore All Products <ArrowRight size={14} />
              </Link>
            </div>
          </>
        )}
      </section>

      {/* Remaining category rails */}
      {rails.filter((_, i) => i !== activeTab).map((r) => (
        <ProductRail
          key={r.id}
          title={r.name}
          seeAllTo={`/c/${r.slug}`}
          products={r.items}
          onAdd={onAdd}
          addingId={addingId}
          storeId={storeId}
        />
      ))}

      {/* Compact app trust strip */}
      <section aria-label="Why Farmers2Customers" className="rounded-[18px] bg-brand p-4 text-white">
        <h2 className="font-display text-sm font-extrabold text-white">Good Food Starts Close to Home</h2>
        <div className="mt-3 grid grid-cols-2 gap-2.5 text-[11px]">
          {[
            [Leaf, 'Daily Freshness'],
            [ShieldCheck, 'Hygienically Packed'],
            [CheckCircle2, 'Honest Pricing'],
            [Truck, 'Verified Delivery'],
          ].map(([Icon, label]) => (
            <div key={label} className="flex items-center gap-2 rounded-xl bg-white/10 px-2.5 py-2">
              <Icon size={14} className="shrink-0 text-sand" aria-hidden="true" />
              <span className="font-semibold text-sand-light">{label}</span>
            </div>
          ))}
        </div>
      </section>

      <FloatingCartBar />
    </div>
  );
}
