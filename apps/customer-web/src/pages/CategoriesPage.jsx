import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { EmptyState, ErrorCard, Skeleton } from '../components/ui.jsx';

const CATEGORY_EMOJI = {
  fruits: '🍎', vegetables: '🥦', flowers: '🌸', sprouts: '🌱',
  'masala-items': '🧂', 'masala': '🧂',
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
        <div className="mt-5 grid grid-cols-2 gap-3 sm:grid-cols-3">
          {categories.map((c) => (
            <Link key={c.id} to={`/c/${c.slug}`}
              className="flex flex-col items-center gap-2 rounded-md border border-line bg-white p-4 text-center shadow-card transition hover:border-brand">
              {c.imageUrl ? (
                <img src={c.imageUrl} alt={c.name} className="h-14 w-14 rounded-full object-cover" loading="lazy" />
              ) : (
                <span className="flex h-14 w-14 items-center justify-center rounded-full bg-brand-soft text-3xl" aria-hidden>
                  {CATEGORY_EMOJI[c.slug] || '🥬'}
                </span>
              )}
              <span className="text-sm font-semibold leading-tight">{c.name}</span>
              {c.productCount != null && <span className="text-xs text-muted">{c.productCount} items</span>}
            </Link>
          ))}
        </div>
      )}
    </div>
  );
}
