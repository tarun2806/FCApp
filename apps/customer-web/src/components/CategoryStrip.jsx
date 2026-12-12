import { Link } from 'react-router-dom';
import { CATEGORY_FALLBACK, getCategoryLogo } from './categories/categoryLogos.js';

export default function CategoryStrip({ categories = [], activeSlug = null, title = 'Shop by category' }) {
  if (!categories || categories.length === 0) return null;

  return (
    <section aria-label={title}>
      <div className="mb-3 flex items-center justify-between">
        <h2 className="font-display text-lg font-bold tracking-tight text-ink sm:text-xl">{title}</h2>
        <Link to="/categories" className="text-xs font-semibold text-brand hover:underline">
          View all
        </Link>
      </div>
      <div className="grid grid-cols-3 gap-2.5 sm:grid-cols-4 md:grid-cols-7">
        {categories.map((c) => {
          const logo = getCategoryLogo(c);
          const active = activeSlug === c.slug;
          return (
            <Link
              key={c.id}
              to={`/c/${c.slug}`}
              className={`group flex flex-col items-center gap-2 rounded-2xl border p-3 text-center transition ${
                active
                  ? 'border-brand bg-brand-soft/60 shadow-xs'
                  : 'border-black/[0.06] bg-white hover:border-brand/40 hover:shadow-sm'
              }`}
            >
              <div className="flex h-16 w-16 items-center justify-center overflow-hidden rounded-full bg-[#f5f7f3] p-1.5 ring-1 ring-black/[0.05] transition group-hover:scale-105 sm:h-20 sm:w-20">
                {logo ? (
                  <img
                    src={logo}
                    alt={c.name}
                    loading="lazy"
                    className="h-full w-full rounded-full object-cover"
                  />
                ) : (
                  <span className="text-3xl" aria-hidden="true">
                    {CATEGORY_FALLBACK[c.slug] || '🧺'}
                  </span>
                )}
              </div>
              <span className={`line-clamp-2 text-xs font-semibold leading-tight ${
                active ? 'text-brand-dark' : 'text-ink'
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
