import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { EmptyState, ErrorCard, Skeleton } from '../components/ui.jsx';
import { CATEGORY_FALLBACK, getCategoryLogo } from '../components/categories/categoryLogos.js';
import { Stagger, StaggerItem } from '../components/animate.jsx';

export default function CategoriesPage() {
  const [categories, setCategories] = useState([]);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);

  useEffect(() => {
    let cancelled = false;
    api('/categories', { auth: false })
      .then((r) => {
        if (cancelled) return;
        const list = r.content || r || [];
        setCategories(Array.isArray(list) ? list : []);
        setState('ready');
      })
      .catch((e) => { if (!cancelled) { setError(e); setState('error'); } });
    return () => { cancelled = true; };
  }, []);

  return (
    <div className="mx-auto max-w-2xl">
      <h1 className="text-xl font-bold sm:text-2xl">Categories</h1>
      <p className="mt-1 text-sm text-ink-soft">Browse fresh produce by category.</p>

      {state === 'loading' && (
        <div className="mt-5 grid grid-cols-2 gap-3 sm:grid-cols-3">
          {Array.from({ length: 6 }).map((_, i) => <Skeleton key={i} className="h-28" />)}
        </div>
      )}
      {state === 'error' && <div className="mt-5"><ErrorCard error={error} onRetry={() => window.location.reload()} /></div>}
      {state === 'ready' && categories.length === 0 && (
        <div className="mt-5"><EmptyState title="No categories yet" body="Categories will appear here once the catalogue is set up." /></div>
      )}
      {state === 'ready' && categories.length > 0 && (
        <Stagger className="mt-5 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {categories.map((c) => (
            <StaggerItem key={c.id}>
            <div className="group flex h-full flex-col rounded-xl border border-black/[0.06] bg-white p-4 shadow-xs transition hover:-translate-y-0.5 hover:border-brand/40 hover:shadow-md">
              <Link to={`/c/${c.slug}`} className="flex items-center gap-3">
                {getCategoryLogo(c) ? (
                  <img src={getCategoryLogo(c)} alt={c.name} className="h-14 w-14 rounded-2xl bg-[#f5f7f3] object-cover" loading="lazy" />
                ) : (
                  <span className="flex h-14 w-14 shrink-0 items-center justify-center rounded-2xl bg-[#f5f7f3] text-2xl" aria-hidden="true">
                    {CATEGORY_FALLBACK[c.slug] || '🧺'}
                  </span>
                )}
                <span className="text-sm font-semibold leading-tight group-hover:text-brand">{c.name}</span>
              </Link>
              {c.children?.length > 0 && (
                <div className="mt-3 flex flex-wrap gap-1.5 border-t border-line pt-3">
                  {c.children.map((s) => (
                    <Link key={s.id} to={`/c/${s.slug}`}
                      className="rounded-full border border-line px-2.5 py-1 text-xs text-ink-soft hover:border-brand hover:text-brand">
                      {s.name}
                    </Link>
                  ))}
                </div>
              )}
            </div>
            </StaggerItem>
          ))}
        </Stagger>
      )}
    </div>
  );
}
