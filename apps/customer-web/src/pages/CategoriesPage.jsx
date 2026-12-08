import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { EmptyState, ErrorCard, Skeleton } from '../components/ui.jsx';

const CATEGORY_EMOJI = {
  fruits: '🍎', vegetables: '🥦', 'leafy-vegetables': '🥬', flowers: '🌸', sprouts: '🌱',
  'dairy-products': '🥛', 'masala-items': '🧂', 'masala': '🧂',
};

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
        <div className="mt-5 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {categories.map((c) => (
            <div key={c.id} className="flex flex-col rounded-md border border-line bg-white p-4 shadow-card transition hover:border-brand">
              <Link to={`/c/${c.slug}`} className="flex items-center gap-3">
                {c.imageUrl ? (
                  <img src={c.imageUrl} alt={c.name} className="h-12 w-12 rounded-full object-cover" loading="lazy" />
                ) : (
                  <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full bg-brand-soft text-2xl" aria-hidden>
                    {CATEGORY_EMOJI[c.slug] || '🥬'}
                  </span>
                )}
                <span className="text-sm font-semibold leading-tight">{c.name}</span>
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
          ))}
        </div>
      )}
    </div>
  );
}
