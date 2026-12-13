import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { X } from 'lucide-react';

import { api } from '../lib/api.js';
import { useAuth } from '../lib/auth.jsx';
import { useCart } from '../lib/cart.jsx';
import { useToast } from '../lib/toast.jsx';
import { AvailabilityBadge, canAdd, EmptyState, ErrorCard, Skeleton } from '../components/ui.jsx';
import CategoryFallbackIllustration from '../components/BotanicalArt.jsx';
import { Stagger, StaggerItem } from '../components/animate.jsx';
import { assetUrl, money, variantLabel } from '../lib/format.js';

export default function WishlistPage() {
  const { isAuthed, ready, location } = useAuth();
  const { cart, addItem, refreshContext } = useCart();
  const toast = useToast();
  const [items, setItems] = useState([]);
  const [state, setState] = useState('loading');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(null);
  const storeId = cart?.storeId || location?.storeId || null;

  const load = () => {
    setState('loading');
    setError(null);
    api('/wishlist', { params: storeId ? { storeId } : undefined })
      .then((data) => {
        setItems(Array.isArray(data) ? data : data?.content || []);
        setState('ready');
      })
      .catch((e) => {
        setError(e);
        setState('error');
      });
  };

  useEffect(() => {
    if (ready && isAuthed) load();
    else if (ready) setState('ready');
  }, [ready, isAuthed, storeId]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!isAuthed) {
    return (
      <EmptyState
        title="Sign in to see your wishlist"
        action={
          <Link to="/login?next=/wishlist" className="rounded-lg bg-brand px-4 py-2 text-sm font-semibold text-white">
            Sign in
          </Link>
        }
      />
    );
  }

  const moveToCart = async (item) => {
    if (!item.variantId) {
      toast.error('This product has no orderable variant');
      return;
    }
    setBusy(item.id);
    try {
      await addItem(item.variantId, 1, { productId: item.productId, name: item.productName, unitPrice: item.unitPrice });
      await refreshContext();
      await api(`/wishlist/items/${item.productId}`, { method: 'DELETE' });
      setItems((x) => x.filter((i) => i.id !== item.id));
      toast.toast('Moved to cart');
    } catch (e) {
      toast.error(e.message);
    } finally {
      setBusy(null);
    }
  };

  const remove = async (item) => {
    if (busy === item.id) return;
    setBusy(item.id);
    try {
      await api(`/wishlist/items/${item.productId}`, { method: 'DELETE' });
      setItems((x) => x.filter((i) => i.id !== item.id));
    } catch (e) {
      toast.error(e.message);
    } finally {
      setBusy((cur) => (cur === item.id ? null : cur));
    }
  };

  return (
    <div>
      <div className="flex items-baseline justify-between">
        <h1 className="font-display text-xl font-bold sm:text-2xl">Wishlist</h1>
        {items.length > 0 && <span className="text-xs text-muted">{items.length} saved</span>}
      </div>

      {state === 'loading' && (
        <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-56 rounded-2xl" />)}
        </div>
      )}
      {state === 'error' && <ErrorCard error={error} onRetry={load} />}
      {state === 'ready' && items.length === 0 && (
        <EmptyState
          title="Your wishlist is empty"
          body="Tap the heart on any product to save it here."
          action={
            <Link to="/products" className="rounded-lg bg-brand px-4 py-2 text-sm font-semibold text-white">
              Browse products
            </Link>
          }
        />
      )}
      {items.length > 0 && (
        <Stagger className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
          {items.map((i) => {
            const detailUrl = `/p/${i.productSlug}${storeId ? `?storeId=${storeId}` : ''}`;
            const savings = i.mrp && i.unitPrice && Number(i.mrp) > Number(i.unitPrice)
              ? Math.round(Number(i.mrp) - Number(i.unitPrice))
              : null;
            return (
              <StaggerItem key={i.id} className="min-w-0">
                <div className="flex h-full flex-col overflow-hidden rounded-2xl border border-stone-200/80 bg-white shadow-xs transition hover:shadow-md">
                  <Link to={detailUrl} className="block aspect-square overflow-hidden bg-[#f8faf7] p-2">
                    {i.imageUrl ? (
                      <img
                        src={assetUrl(i.imageUrl)}
                        alt={i.productName}
                        className="h-full w-full rounded-xl object-contain"
                        loading="lazy"
                      />
                    ) : (
                      <CategoryFallbackIllustration product={{ name: i.productName, slug: i.productSlug }} className="h-full w-full" />
                    )}
                  </Link>
                  <div className="flex flex-1 flex-col gap-1 p-2.5 sm:p-3">
                    <Link to={detailUrl} className="line-clamp-2 font-display text-sm font-semibold hover:text-brand">
                      {i.productName}
                    </Link>
                    {i.productNameKn && (
                      <p className="line-clamp-1 text-xs text-muted" lang="kn">{i.productNameKn}</p>
                    )}
                    <p className="text-xs text-muted">{variantLabel(i.variantName, i.unit)}</p>
                    <div className="mt-auto flex flex-wrap items-center justify-between gap-1.5 pt-1.5">
                      <div className="flex items-center gap-1.5">
                        {i.unitPrice != null && (
                          <span className="rounded-md bg-brand px-1.5 py-0.5 font-tabular text-xs font-bold text-white">
                            {money(i.unitPrice)}
                          </span>
                        )}
                        {i.mrp && Number(i.mrp) > Number(i.unitPrice) && (
                          <span className="font-tabular text-xs text-muted line-through">{money(i.mrp)}</span>
                        )}
                      </div>
                      {i.availabilityStatus && (
                        <AvailabilityBadge status={i.availabilityStatus} availableQty={i.availableQty} />
                      )}
                    </div>
                    {savings > 0 && (
                      <p className="font-tabular text-[11px] font-bold text-success">₹{savings} OFF</p>
                    )}
                    <div className="mt-2 flex gap-2">
                      {i.variantId && (!i.availabilityStatus || canAdd(i.availabilityStatus)) ? (
                        <button
                          type="button"
                          onClick={() => moveToCart(i)}
                          disabled={busy === i.id}
                          className="h-8 flex-1 rounded-lg bg-brand text-xs font-semibold text-white hover:bg-brand-dark disabled:opacity-50"
                        >
                          {busy === i.id ? '…' : 'Move to cart'}
                        </button>
                      ) : (
                        <span className="flex-1" />
                      )}
                      <button
                        type="button"
                        onClick={() => remove(i)}
                        disabled={busy === i.id}
                        className="inline-flex h-8 items-center justify-center rounded-lg border border-line px-2.5 text-xs text-muted hover:text-danger disabled:opacity-50"
                        aria-label={`Remove ${i.productName || 'item'} from wishlist`}
                      >
                        <X className="h-3.5 w-3.5" aria-hidden />
                      </button>
                    </div>
                  </div>
                </div>
              </StaggerItem>
            );
          })}
        </Stagger>
      )}
    </div>
  );
}
