import { useEffect, useState } from 'react';

import { api } from './api.js';
import { resolveBrowseOutlet, locationSyncPatch, firstActiveStore, rememberBrowseOutlet } from './browseOutlet.js';
import { useAuth } from './auth.jsx';
import { useCart } from './cart.jsx';
import { useToast } from './toast.jsx';

/** Paged outlet product listing with store resolution (explicit > saved > discovery). */
export function useOutletProducts(params, enabled = true) {
  const { location, setLocation } = useAuth();
  const [storeId, setStoreId] = useState(location?.storeId || null);
  const [data, setData] = useState({ state: 'loading', products: [], total: 0, page: 0 });
  const [error, setError] = useState(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    if (!enabled) return;
    let cancelled = false;
    (async () => {
      setData((d) => ({ ...d, state: 'loading' }));
      try {
        let sid = params.storeId || null;
        if (!sid && location) {
          // Re-resolve the serving outlet on every load — a saved storeId is
          // only a hint and may be stale after admin status/coverage changes.
          const { pick, res } = await resolveBrowseOutlet(location);
          const patch = locationSyncPatch(location, res, pick);
          if (patch) setLocation({ ...location, ...patch });
          sid = pick?.storeId || null;
        }
        if (!sid) {
          sid = (await firstActiveStore())?.storeId || null;
        }
        if (!sid) { if (!cancelled) setData({ state: 'empty', products: [], total: 0, page: 0 }); return; }
        if (!cancelled) { setStoreId(sid); rememberBrowseOutlet(sid); }
        const res = await api(`/stores/${sid}/products`, { auth: false, params });
        if (cancelled) return;
        setData({ state: 'ready', products: res.content || [], total: res.totalElements ?? 0, page: res.number ?? 0 });
      } catch (e) {
        if (!cancelled) { setError(e); setData((d) => ({ ...d, state: 'error' })); }
      }
    })();
    return () => { cancelled = true; };
  }, [JSON.stringify(params), reload, storeId, location?.storeId, enabled]); // eslint-disable-line react-hooks/exhaustive-deps

  return { ...data, storeId, error, retry: () => setReload((r) => r + 1) };
}

/** Auth-gated add-to-cart with toast feedback and cart-context refresh. */
export function useAddToCart() {
  const { isAuthed } = useAuth();
  const { addItem, refreshContext } = useCart();
  const toast = useToast();
  const [adding, setAdding] = useState(null);

  const add = async (variant, qty = 1, productId = variant?.productId) => {
    if (!isAuthed) { toast.info('Please sign in to add items'); return false; }
    setAdding(variant.variantId);
    try {
      await addItem(variant.variantId, qty, { productId, name: variant.productName || variant.name, unitPrice: variant.unitPrice });
      await refreshContext();
      toast.toast('Added to cart');
      return true;
    } catch (e) {
      toast.error(e.message || 'Could not add item');
      return false;
    } finally { setAdding(null); }
  };
  return { add, adding };
}
