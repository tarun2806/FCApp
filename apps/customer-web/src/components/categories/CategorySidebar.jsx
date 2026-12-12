import { Link } from 'react-router-dom';
import { LayoutGrid } from 'lucide-react';
import { CATEGORY_FALLBACK, getCategoryLogo } from './categoryLogos.js';

/**
 * Responsive category navigation:
 * - Desktop (`lg:`): clean sticky left sidebar with category logos, active indicator, and child links.
 * - Mobile (`<lg`): Zepto-inspired sticky left vertical category rail (`w-[76px] sm:w-[88px]`)
 *   paired with the scrollable 2-column product grid on the right.
 */
export default function CategorySidebar({
  categories = [],
  activeSlug = null,
  showAll = true,
  allActive = false,
  onSelect,
}) {
  const items = [
    ...(showAll ? [{ id: 'all', slug: '', name: 'All', isAll: true }] : []),
    ...categories,
  ];

  const renderThumb = (cat, sizeClass = 'h-10 w-10') => {
    if (cat.isAll) {
      return (
        <span className={`flex ${sizeClass} items-center justify-center rounded-xl bg-brand-soft text-brand`}>
          <LayoutGrid size={18} />
        </span>
      );
    }
    const logo = getCategoryLogo(cat);
    if (logo) {
      return (
        <img
          src={logo}
          alt={cat.name}
          loading="lazy"
          className={`${sizeClass} rounded-xl object-cover bg-[#f5f7f3]`}
        />
      );
    }
    return (
      <span className={`flex ${sizeClass} items-center justify-center rounded-xl bg-[#f5f7f3] text-xl`} aria-hidden="true">
        {CATEGORY_FALLBACK[cat.slug] || '🧺'}
      </span>
    );
  };

  return (
    <>
      {/* Mobile sticky vertical category rail */}
      <aside
        aria-label="Categories"
        className="w-[72px] shrink-0 rounded-xl border border-line bg-surface sm:w-[84px] lg:hidden"
      >
        <div className="sticky top-[104px] max-h-[calc(100dvh-7rem)] overflow-y-auto py-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
          {items.map((c) => {
            const active = c.isAll ? allActive : activeSlug === c.slug;
            const to = c.isAll ? '/products' : `/c/${c.slug}`;
            return (
              <Link
                key={c.id ?? c.slug}
                to={to}
                onClick={() => onSelect?.(c)}
                aria-current={active ? 'page' : undefined}
                className={`relative flex flex-col items-center gap-1 px-1.5 py-2.5 text-center transition-colors ${
                  active ? 'bg-brand-soft/60 text-brand-dark' : 'text-ink-soft hover:bg-stone-50'
                }`}
              >
                {active && (
                  <span className="absolute left-0 top-2 bottom-2 w-1 rounded-r-full bg-brand" aria-hidden="true" />
                )}
                <div className={`overflow-hidden rounded-xl p-0.5 transition ${active ? 'ring-2 ring-brand/30 bg-white' : ''}`}>
                  {renderThumb(c, 'h-11 w-11')}
                </div>
                <span className={`line-clamp-2 text-[11px] leading-tight ${active ? 'font-bold text-brand-dark' : 'font-medium'}`}>
                  {c.name}
                </span>
              </Link>
            );
          })}
        </div>
      </aside>

      {/* Desktop sticky category sidebar */}
      <aside
        aria-label="Categories"
        className="hidden w-60 shrink-0 lg:block"
      >
        <div className="sticky top-20 rounded-2xl border border-line bg-surface p-2.5 shadow-xs">
          <p className="px-2.5 pb-2 pt-1 text-[11px] font-bold uppercase tracking-wider text-muted">
            Categories
          </p>
          <nav className="max-h-[calc(100vh-10rem)] space-y-1 overflow-y-auto pr-0.5">
            {items.map((c) => {
              const active = c.isAll ? allActive : activeSlug === c.slug;
              const to = c.isAll ? '/products' : `/c/${c.slug}`;
              return (
                <div key={c.id ?? c.slug}>
                  <Link
                    to={to}
                    onClick={() => onSelect?.(c)}
                    aria-current={active ? 'page' : undefined}
                    className={`flex items-center gap-2.5 rounded-xl px-2.5 py-2 text-sm transition ${
                      active
                        ? 'bg-brand-soft font-semibold text-brand-dark'
                        : 'text-ink-soft hover:bg-stone-50 hover:text-ink'
                    }`}
                  >
                    {renderThumb(c, 'h-9 w-9 shrink-0')}
                    <span className="min-w-0 flex-1 truncate">{c.name}</span>
                    {active && <span className="h-2 w-2 shrink-0 rounded-full bg-brand" aria-hidden="true" />}
                  </Link>
                  {active && c.children?.length > 0 && (
                    <div className="ml-11 mt-1 space-y-0.5 border-l border-stone-200 pl-2.5">
                      {c.children.map((sub) => (
                        <Link
                          key={sub.id}
                          to={`/c/${sub.slug}`}
                          className={`block rounded-md px-2 py-1 text-xs transition ${
                            activeSlug === sub.slug
                              ? 'font-semibold text-brand'
                              : 'text-muted hover:text-ink'
                          }`}
                        >
                          {sub.name}
                        </Link>
                      ))}
                    </div>
                  )}
                </div>
              );
            })}
          </nav>
        </div>
      </aside>
    </>
  );
}
