import { useCallback, useEffect, useRef, useState } from 'react';
import { Alert } from 'react-native';

import { api } from './api';
import { useAuth } from './auth';
import { useCart } from './cart';

/**
 * Resolve a store id for browsing. A saved storeId is only a hint — when the
 * location carries coordinates/addressId/pincode we re-run store discovery so
 * admin status and coverage changes propagate. A saved outlet is kept only
 * while it is online and still serves the location (or when nothing online
 * serves it); otherwise the recommended (or nearest covering offline)
 * outlet wins.
 * Falls back to first ACTIVE outlet with a non-empty catalogue
 * (display-only, never sets the delivery location). Mirrors
 * customer-web browseOutlet.js.
 */
function discoveryPayloadFor(location) {
  if (!location) return null;
  if (location.latitude != null && location.longitude != null) {
    return { latitude: location.latitude, longitude: location.longitude };
  }
  if (location.addressId != null) return { addressId: location.addressId };
  if (location.pincode) return { pincode: location.pincode };
  return null;
}

export async function resolveStoreId(locationStoreId, location) {
  const payload = discoveryPayloadFor(location);
  if (payload) {
    try {
      const disc = await api('/store-discovery', {
        method: 'POST', auth: false, noCache: true, body: payload,
      });
      const serving = new Set([...(disc?.outlets || []), ...(disc?.unavailableOutlets || [])]
        .map((o) => o.storeId ?? o.id));
      const online = new Set((disc?.outlets || []).map((o) => o.storeId ?? o.id));
      // Keep the saved outlet only while it is ONLINE and still serves — an
      // offline saved outlet yields to an online serving outlet, and only
      // stays when nothing online serves the location.
      if (locationStoreId != null && serving.has(locationStoreId)
          && (online.has(locationStoreId) || !disc?.serviceable)) {
        return locationStoreId;
      }
      if (disc?.serviceable) {
        const outlet = (disc.outlets || []).find((o) => o.storeId === disc.recommendedStoreId) || disc.outlets?.[0];
        const sid = outlet?.storeId ?? outlet?.id;
        if (sid != null) return sid;
      }
      const unavailable = [...(disc?.unavailableOutlets || [])]
        .sort((a, b) => (a.distanceKm ?? Infinity) - (b.distanceKm ?? Infinity));
      const nearest = unavailable[0];
      if (nearest) return nearest.storeId ?? nearest.id;
      return null; // discovery ran — nothing serves this location
    } catch (e) {
      // Transient failure: keep the saved outlet rather than an arbitrary one.
      if (locationStoreId != null) return locationStoreId;
    }
  }
  if (locationStoreId) return locationStoreId;
  try {
    const list = await api('/stores', { auth: false, noCache: true });
    const arr = (Array.isArray(list) ? list : list?.content || [])
      .filter((x) => x.status === 'ACTIVE' || x.status == null);
    // Online outlets first so an all-offline flip does not jump the storefront
    // to an unrelated outlet ahead of one that can actually take orders.
    const ordered = [...arr.filter((x) => x.acceptsOrders !== false), ...arr.filter((x) => x.acceptsOrders === false)];
    for (const s of ordered.slice(0, 5)) {
      const sid = s.id ?? s.storeId;
      try {
        const prods = await api(`/stores/${sid}/products`, { auth: false, params: { size: 1 }, noCache: true });
        if ((prods?.totalElements ?? prods?.content?.length ?? 0) > 0) return sid;
      } catch { /* try next outlet */ }
    }
    const first = ordered[0];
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
