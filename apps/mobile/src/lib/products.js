import { useCallback, useEffect, useRef, useState } from 'react';
import { Alert } from 'react-native';

import { api } from './api';
import { useAuth } from './auth';
import { useCart } from './cart';

/**
 * Resolve a store id: explicit > saved location storeId > coordinate
 * discovery > first ACTIVE outlet with a non-empty catalogue (display-only,
 * never sets the delivery location). Mirrors customer-web browseOutlet.js.
 */
export async function resolveStoreId(locationStoreId, location) {
  if (locationStoreId) return locationStoreId;
  if (location?.latitude != null && location?.longitude != null) {
    try {
      const disc = await api('/store-discovery', {
        method: 'POST', auth: false, noCache: true,
        body: { latitude: location.latitude, longitude: location.longitude },
      });
      if (disc?.serviceable) {
        const outlet = (disc.outlets || []).find((o) => o.storeId === disc.recommendedStoreId) || disc.outlets?.[0];
        const sid = outlet?.storeId ?? outlet?.id;
        if (sid != null) return sid;
      }
    } catch { /* fall through to catalogue probe */ }
  }
  try {
    const list = await api('/stores', { auth: false, noCache: true });
    const arr = (Array.isArray(list) ? list : list?.content || [])
      .filter((x) => x.status === 'ACTIVE' || x.status == null);
    for (const s of arr.slice(0, 5)) {
      const sid = s.id ?? s.storeId;
      try {
        const prods = await api(`/stores/${sid}/products`, { auth: false, params: { size: 1 }, noCache: true });
        if ((prods?.totalElements ?? prods?.content?.length ?? 0) > 0) return sid;
      } catch { /* try next outlet */ }
    }
    const first = arr[0];
    return first ? (first.id ?? first.storeId) : null;
  } catch {
    return null;
  }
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
        const sid = await resolveStoreId(storeId || location?.storeId, location);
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

  const add = useCallback(async (variant, qty = 1, onAdded, productId = variant?.productId) => {
    if (!isAuthed) { Alert.alert('Sign in required', 'Please sign in to add items to your cart.'); return false; }
    setAdding(variant.variantId);
    try {
      await setQuantity(variant.variantId, qty, {
        productId, name: variant.productName || variant.name,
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
