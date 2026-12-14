import { Link } from 'react-router-dom';
import { CATEGORY_FALLBACK, getCategoryLogo } from './categories/categoryLogos.js';

export default function CategoryStrip({ categories = [], activeSlug = null, title = 'Shop by Category' }) {
  if (!categories || categories.length === 0) return null;

  return (
    <section aria-label={title}>
      <div className="mb-4 flex flex-wrap items-end justify-between gap-2">
        <div>
          <h2 className="font-display text-xl font-extrabold tracking-tight text-brand sm:text-2xl">{title}</h2>
          <p className="mt-0.5 text-xs text-muted sm:text-sm">Explore fresh picks and everyday essentials.</p>
        </div>
        <Link to="/categories" className="inline-flex items-center gap-1 text-xs font-bold text-brand hover:underline sm:text-sm">
          View All Categories →
        </Link>
      </div>
      <div className="-mx-4 flex snap-x snap-mandatory gap-2.5 overflow-x-auto px-4 pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden sm:mx-0 sm:grid sm:grid-cols-4 sm:gap-3 sm:px-0 sm:pb-0 lg:grid-cols-7">
        {categories.map((c) => {
          const logo = getCategoryLogo(c);
          const active = activeSlug === c.slug;
          return (
            <Link
              key={c.id}
              to={`/c/${c.slug}`}
              className={`group flex w-[104px] shrink-0 snap-start flex-col items-center gap-2 rounded-[14px] border p-2.5 text-center transition-all duration-200 sm:w-auto sm:gap-2.5 sm:p-3.5 ${
                active
                  ? 'border-purple bg-purple-soft/50 shadow-card'
                  : 'border-line bg-sand-light/60 hover:-translate-y-1 hover:border-brand/35 hover:bg-white hover:shadow-card'
              }`}
            >
              <div className="flex h-16 w-16 items-center justify-center overflow-hidden rounded-full bg-white p-1.5 ring-1 ring-line transition-transform duration-200 group-hover:scale-105 sm:h-20 sm:w-20">
                {logo ? (
                  <img
                    src={logo}
                    alt={c.name}
                    loading="lazy"
                    decoding="async"
                    className="h-full w-full rounded-full object-cover"
                  />
                ) : (
                  <span className="text-3xl" aria-hidden="true">
                    {CATEGORY_FALLBACK[c.slug] || '🧺'}
                  </span>
                )}
              </div>
              <span className={`line-clamp-2 font-display text-xs font-bold leading-tight ${
                active ? 'text-purple' : 'text-brand'
              }`}>
                {c.name}
              </span>
            </Link>
          );
        })}
      </div>
    </section>
  );
}
