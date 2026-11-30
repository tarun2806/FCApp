import { useCallback, useEffect, useRef, useState } from 'react';
import { Alert } from 'react-native';

import { api } from './api';
import { useAuth } from './auth';
import { useCart } from './cart';

/** Resolve a store id: explicit > saved location > discovery recommendation. */
export async function resolveStoreId(locationStoreId) {
  if (locationStoreId) return locationStoreId;
  const disc = await api('/store-discovery', { method: 'POST', auth: false, body: {} }).catch(() => null);
  return disc?.recommendedStoreId || disc?.outlets?.[0]?.storeId || null;
}

export function useOutletProducts(params, enabled = true) {
  const { location } = useAuth();
  const [storeId, setStoreId] = useState(location?.storeId || null);
  const [data, setData] = useState({ state: 'loading', products: [], total: 0, page: 0 });
  const [error, setError] = useState(null);
  const [reload, setReload] = useState(0);
  const key = JSON.stringify(params);

  useEffect(() => {
    if (!enabled) return;
    let cancelled = false;
    (async () => {
      setData((d) => ({ ...d, state: 'loading' }));
      try {
        const sid = await resolveStoreId(storeId || location?.storeId);
        if (!sid) { if (!cancelled) setData({ state: 'empty', products: [], total: 0, page: 0 }); return; }
        if (!cancelled) setStoreId(sid);
        const res = await api(`/stores/${sid}/products`, { auth: false, params: JSON.parse(key) });
        if (cancelled) return;
        setData({ state: 'ready', products: res.content || [], total: res.totalElements ?? 0, page: res.number ?? 0 });
      } catch (e) {
        if (!cancelled) { setError(e); setData((d) => ({ ...d, state: 'error' })); }
      }
    })();
    return () => { cancelled = true; };
  }, [key, reload, storeId, location?.storeId, enabled]);

  return { ...data, storeId, error, retry: () => setReload((r) => r + 1) };
}

export function useAddToCart() {
  const { isAuthed } = useAuth();
  const { refresh, refreshContext, setQuantity } = useCart();
  const [adding, setAdding] = useState(null);

  const add = useCallback(async (variant, qty = 1, onAdded) => {
    if (!isAuthed) { Alert.alert('Sign in required', 'Please sign in to add items to your cart.'); return false; }
    setAdding(variant.variantId);
    try {
      await setQuantity(variant.variantId, qty, {
        productId: variant.productId, name: variant.productName || variant.name,
        unitPrice: variant.unitPrice ?? variant.price,
      });
      await refreshContext();
      onAdded?.();
      return true;
    } catch (e) {
      Alert.alert('Could not add item', e.message || 'Please try again.');
      return false;
    } finally { setAdding(null); }
  }, [isAuthed, refreshContext, setQuantity]);

  return { add, adding, refresh };
}
