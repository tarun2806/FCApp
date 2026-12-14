import { Link } from 'react-router-dom';
import { ArrowRight, Leaf, MapPin, ShieldCheck, Truck } from 'lucide-react';

const HIGHLIGHTS = [
  { icon: Truck, title: 'Fast Delivery', desc: 'Within your service area' },
  { icon: Leaf, title: 'Farm Fresh', desc: 'Quality assured' },
  { icon: ShieldCheck, title: 'Safe & Hygienic', desc: 'Carefully packed' },
];

export default function HomeHero({ storeName, deliveryOutlet, onCheckDelivery }) {
  return (
    <section
      aria-label="Farmers2Customers Fresh Groceries"
      className="relative overflow-hidden rounded-[18px] border border-sand-dark/40 bg-gradient-to-br from-sand-light via-sand to-[#DFCFB0] px-4 py-4 shadow-card sm:rounded-[22px] sm:px-8 sm:py-6 lg:px-10 lg:py-7"
    >
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -right-20 -top-20 h-56 w-56 rounded-full bg-brand/[0.06]"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -bottom-16 right-1/3 h-40 w-40 rounded-full border-[14px] border-purple/10"
      />

      <div className="relative z-10 grid items-center gap-6 lg:grid-cols-[1.15fr_0.85fr] lg:gap-8">
        <div className="min-w-0">
          <span className="inline-flex items-center gap-2 rounded-full bg-purple px-3 py-0.5 text-[11px] font-semibold tracking-wide text-white shadow-xs">
            <span className="h-1.5 w-1.5 rounded-full bg-white/90" aria-hidden="true" />
            Fresh • Local • Sustainable
          </span>

          <h1 className="mt-2 font-display text-xl font-extrabold leading-[1.12] tracking-[-0.02em] text-brand sm:mt-3 sm:text-3xl lg:text-[2.25rem]">
            Farm Fresh Groceries at Your Doorstep
          </h1>

          <p className="mt-1.5 max-w-lg text-xs leading-relaxed text-ink-soft sm:mt-2.5 sm:text-sm">
            {deliveryOutlet && storeName
              ? `Handpicked fruits, vegetables, dairy, flowers and staples fulfilled fresh from ${storeName}.`
              : 'Handpicked fruits, vegetables, dairy, flowers and everyday staples delivered fresh to your home.'}
          </p>

          <div className="mt-3 flex flex-wrap items-center gap-2 sm:mt-4 sm:gap-2.5">
            <Link
              to="/products"
              className="inline-flex h-9 items-center gap-1.5 rounded-full bg-purple px-4 text-xs font-bold text-white shadow-sm transition-all duration-200 hover:-translate-y-0.5 hover:bg-purple-hover hover:shadow-md focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-purple sm:h-10 sm:gap-2 sm:px-5 sm:text-sm"
            >
              Shop Now
              <ArrowRight size={14} aria-hidden="true" />
            </Link>
            <button
              type="button"
              onClick={onCheckDelivery}
              className="inline-flex h-9 items-center gap-1.5 rounded-full border border-brand/35 bg-white/65 px-3.5 text-xs font-bold text-brand transition-colors hover:bg-brand hover:text-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand sm:h-10 sm:gap-2 sm:px-4 sm:text-sm"
            >
              <MapPin size={14} aria-hidden="true" />
              Check Delivery Area
            </button>
          </div>

          <dl className="mt-4 hidden grid-cols-3 gap-2 border-t border-brand/15 pt-4 sm:mt-5 sm:grid sm:gap-4">
            {HIGHLIGHTS.map(({ icon: Icon, title, desc }) => (
              <div key={title} className="flex items-center gap-2">
                <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-white/85 text-brand shadow-xs">
                  <Icon size={15} strokeWidth={2} aria-hidden="true" />
                </span>
                <div className="min-w-0">
                  <dt className="truncate font-display text-[11px] font-bold text-brand sm:text-xs">{title}</dt>
                  <dd className="hidden truncate text-[10px] text-ink-soft sm:block">{desc}</dd>
                </div>
              </div>
            ))}
          </dl>
        </div>

        <div className="relative mx-auto hidden w-full max-w-md sm:block lg:max-w-none">
          <div className="group relative aspect-[16/10] w-full overflow-hidden rounded-[18px] bg-sand shadow-md ring-1 ring-brand/10">
            <img
              src="/brand/hero-produce-basket.jpg"
              alt="Woven wooden basket overflowing with fresh tomatoes, carrots, leafy greens, bell peppers, and cabbage"
              loading="eager"
              fetchPriority="high"
              decoding="async"
              className="h-full w-full object-cover transition-transform duration-700 ease-out group-hover:scale-[1.02]"
            />
            <div className="pointer-events-none absolute inset-x-0 bottom-0 h-14 bg-gradient-to-t from-brand-dark/55 to-transparent" />
            <div className="absolute bottom-2.5 left-2.5 right-2.5 flex flex-wrap items-center justify-between gap-2">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-[#F5ECD9]/95 px-3 py-1 text-[11px] font-bold text-brand shadow-xs backdrop-blur-xs">
                <Leaf size={12} className="text-brand" aria-hidden="true" />
                From Local Farmers to Your Family
              </span>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
