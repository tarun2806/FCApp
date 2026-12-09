import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { AvailabilityBadge, canAdd, EmptyState, ErrorCard, Skeleton } from '../components/ui.jsx';
import CategoryFallbackIllustration from '../components/BotanicalArt.jsx';
import { Stagger, StaggerItem } from '../components/animate.jsx';
import { money, variantLabel } from '../lib/format.js';

export default function WishlistPage() {
  const { isAuthed, ready } = useAuth();
  const { addItem, refreshContext } = useCart();
  const toast = useToast();
  const [items, setItems] = useState([]);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(null);

  const load = () => {
    setState('loading'); setError(null);
    api('/wishlist')
      .then((data) => { setItems(data || []); setState('ready'); })
      .catch((e) => { setError(e); setState('error'); });
  };
  useEffect(() => { if (ready && isAuthed) load(); else if (ready) setState('ready'); }, [ready, isAuthed]); // eslint-disable-line

  if (!isAuthed) {
    return <EmptyState title="Sign in to see your wishlist" action={<Link to="/login?next=/wishlist" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Sign in</Link>} />;
  }

  const moveToCart = async (item) => {
    if (!item.variantId) { toast.error('This product has no orderable variant'); return; }
    setBusy(item.id);
    try {
      await addItem(item.variantId, 1, { productId: item.productId, name: item.productName, unitPrice: item.unitPrice });
      await refreshContext();
      await api(`/wishlist/items/${item.productId}`, { method: 'DELETE' });
      setItems((x) => x.filter((i) => i.id !== item.id));
      toast.toast('Moved to cart');
    } catch (e) { toast.error(e.message); }
    finally { setBusy(null); }
  };

  const remove = async (item) => {
    try {
      await api(`/wishlist/items/${item.productId}`, { method: 'DELETE' });
      setItems((x) => x.filter((i) => i.id !== item.id));
    } catch (e) { toast.error(e.message); }
  };

  return (
    <div>
      <h1 className="text-xl font-bold">Wishlist</h1>
      {state === 'loading' && <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">{Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-44" />)}</div>}
      {state === 'error' && <ErrorCard error={error} onRetry={load} />}
      {state === 'ready' && items.length === 0 && (
        <EmptyState title="Your wishlist is empty" body="Tap the heart on any product to save it here."
          action={<Link to="/products" className="rounded-md bg-brand px-4 py-2 text-sm font-semibold text-white">Browse products</Link>} />
      )}
      {items.length > 0 && (
        <Stagger className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
          {items.map((i) => (
            <StaggerItem key={i.id} className="min-w-0">
            <div className="flex h-full flex-col overflow-hidden rounded-xl border border-black/[0.06] bg-white shadow-xs transition hover:shadow-md">
              <Link to={`/p/${i.productSlug}`} className="block aspect-square overflow-hidden bg-gradient-to-br from-brand-soft/70 via-[#f3efe6] to-brand-soft/50">
                <CategoryFallbackIllustration product={{ name: i.productName, slug: i.productSlug }} className="h-full w-full" />
              </Link>
              <div className="flex flex-1 flex-col gap-1 p-2.5 sm:p-3">
                <Link to={`/p/${i.productSlug}`} className="line-clamp-2 text-sm font-semibold hover:text-brand">{i.productName}</Link>
                <p className="text-xs text-muted">{variantLabel(i.variantName, i.unit)}</p>
                <div className="mt-auto flex items-center justify-between pt-1">
                  <span className="font-tabular text-sm font-bold">{money(i.unitPrice)}</span>
                  <AvailabilityBadge status={i.availabilityStatus} availableQty={i.availableQty} />
                </div>
                <div className="mt-2 flex gap-2">
                  {i.variantId && canAdd(i.availabilityStatus) ? (
                    <button onClick={() => moveToCart(i)} disabled={busy === i.id}
                      className="h-8 flex-1 rounded-md bg-brand text-xs font-semibold text-white disabled:opacity-50">
                      {busy === i.id ? '…' : 'Move to cart'}
                    </button>
                  ) : <span className="flex-1" />}
                  <button onClick={() => remove(i)} className="h-8 rounded-md border border-line px-2 text-xs text-muted hover:text-danger" aria-label="Remove">✕</button>
                </div>
              </div>
            </div>
            </StaggerItem>
          ))}
        </Stagger>
      )}
    </div>
  );
}
