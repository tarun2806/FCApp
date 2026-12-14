import { Link } from 'react-router-dom';
import { ArrowRight } from 'lucide-react';

export default function PromotionalBanner() {
  return (
    <section
      aria-label="Fresh choices promotion"
      className="overflow-hidden rounded-[22px] bg-brand text-white shadow-card"
    >
      <div className="grid items-stretch lg:grid-cols-[1.15fr_0.85fr]">
        <div className="flex flex-col justify-center bg-sand-light px-6 py-8 text-ink sm:px-10 sm:py-10">
          <span className="inline-flex w-fit items-center rounded-full bg-purple/12 px-3 py-1 text-[11px] font-bold uppercase tracking-wider text-purple">
            Everyday Essentials
          </span>
          <h2 className="mt-3 font-display text-2xl font-extrabold leading-tight tracking-tight text-brand sm:text-3xl">
            Fresh Choices. Better Everyday Living.
          </h2>
          <p className="mt-2.5 max-w-md text-sm leading-relaxed text-ink-soft sm:text-base">
            Discover the everyday groceries you need from your nearby F2C outlet.
          </p>
          <div className="mt-6">
            <Link
              to="/products"
              className="inline-flex h-11 items-center gap-2 rounded-full bg-purple px-6 text-sm font-bold text-white shadow-sm transition-all hover:-translate-y-0.5 hover:bg-purple-hover hover:shadow-md focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-purple"
            >
              Explore Products
              <ArrowRight size={16} aria-hidden="true" />
            </Link>
          </div>
        </div>

        <div className="relative min-h-[220px] bg-brand p-3 sm:p-4">
          <div className="h-full w-full overflow-hidden rounded-[16px] border border-white/15">
            <img
              src="/brand/promo-fresh-living.jpg"
              alt="Fresh seasonal fruits, vegetables, and whole spices arranged on a warm sand surface"
              loading="lazy"
              decoding="async"
              className="h-full w-full object-cover"
            />
          </div>
        </div>
      </div>
    </section>
  );
}
