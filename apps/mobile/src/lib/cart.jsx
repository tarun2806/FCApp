import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { Alert, AppState } from 'react-native';

import { api } from './api';
import { useAuth } from './auth';
import {
  applyOverlayOp, isNetworkError, loadOverlay, loadSnapshot, mergeOverlayForDisplay,
  overlayCount, saveOverlay, saveSnapshot,
} from './offlineCart';

const CartContext = createContext(null);

export function CartProvider({ children }) {
  const { isAuthed, ready, addressId, setAddressId } = useAuth();
  const [cart, setCart] = useState(null);
  const [context, setContext] = useState(null);
  const [pendingSync, setPendingSync] = useState(0);
  const [syncing, setSyncing] = useState(false);
  const overlayRef = useRef({ storeId: null, items: {} });
  const hydrated = useRef(false);

  const displayCart = useCallback((serverCart) => {
    const merged = mergeOverlayForDisplay(serverCart, overlayRef.current);
    setCart(merged);
    setPendingSync(overlayCount(overlayRef.current));
    return merged;
  }, []);

  /** Replay queued offline ops. Idempotent set-quantity semantics. */
  const reconcile = useCallback(async () => {
    const overlay = overlayRef.current;
    const ops = Object.entries(overlay.items || {});
    if (!ops.length || !isAuthed) return;
    setSyncing(true);
    let failed = 0;
    for (const [key, op] of ops) {
      try {
        const path = op.variantId != null ? `/cart/items/${op.variantId}`
          : `/cart/items/product/${op.productId}`;
        if (op.quantity > 0) {
          await api(path, { method: 'PUT', body: { quantity: op.quantity } });
        } else {
          await api(path, { method: 'DELETE' });
        }
        delete overlay.items[key];
        await saveOverlay(overlay);
      } catch (e) {
        if (isNetworkError(e)) break;
        failed++;
        delete overlay.items[key];
        await saveOverlay(overlay);
      }
    }
    overlayRef.current = overlay;
    setPendingSync(overlayCount(overlay));
    setSyncing(false);
    if (failed > 0) Alert.alert('Cart sync', `${failed} offline change(s) could not be applied — please review your cart.`);
  }, [isAuthed]);

  const refresh = useCallback(async () => {
    if (!isAuthed) { setCart(null); setContext(null); setPendingSync(0); return null; }
    try {
      await reconcile();
      const data = await api('/cart');
      await saveSnapshot(data);
      displayCart(data);
      return data;
    } catch (e) {
      if (isNetworkError(e)) {
        const snap = await loadSnapshot();
        displayCart(snap?.cart || null);
        return null;
      }
      return null;
    }
  }, [isAuthed, reconcile, displayCart]);

  const refreshContext = useCallback(async () => {
    if (!isAuthed) return null;
    try {
      let id = addressId;
      if (!id) {
        const list = await api('/addresses').catch(() => null);
        const rows = list?.content || list || [];
        id = (rows.find((a) => a.isDefault) || rows[0])?.id || null;
        if (id) setAddressId(id);
      }
      const data = await api('/cart/context', { method: 'PUT', body: id ? { addressId: id } : {} });
      setContext(data);
      if (data?.cart) { await saveSnapshot(data.cart); displayCart(data.cart); }
      return data;
    } catch { return null; }
  }, [isAuthed, addressId, setAddressId, displayCart]);

  // Hydrate overlay once, then refresh on auth/ready and app foreground.
  useEffect(() => {
    if (hydrated.current) return;
    hydrated.current = true;
    loadOverlay().then((o) => { overlayRef.current = o; setPendingSync(overlayCount(o)); });
  }, []);

  useEffect(() => {
    if (ready) { refresh(); refreshContext(); }
    else { setCart(null); setContext(null); }
  }, [ready, isAuthed, refresh, refreshContext]);

  useEffect(() => {
    const sub = AppState.addEventListener('change', (s) => { if (s === 'active' && isAuthed) refresh(); });
    return () => sub.remove();
  }, [isAuthed, refresh]);

  /**
   * Offline-aware set-quantity. meta: {productId, name, unitPrice} for display.
   */
  const setQuantity = useCallback(async (variantId, quantity, meta = {}) => {
    try {
      // Cart mutations require a delivery context (address → serving outlet).
      // A direct product deep-link or fresh session may not have run outlet
      // selection yet — initialize it before hitting the API.
      if (cart?.storeId == null) {
        const ctx = await refreshContext();
        if (!ctx?.cart?.storeId) {
          throw new Error('Please select a delivery address or store before updating your cart.');
        }
      }
      const path = variantId != null ? `/cart/items/${variantId}`
        : meta.productId != null ? `/cart/items/product/${meta.productId}`
        : null;
      if (!path) throw new Error('Cannot update cart: missing product reference');
      const updated = quantity <= 0
        ? await api(path, { method: 'DELETE' })
        : await api(path, { method: 'PUT', body: { quantity } });
      displayCart(updated);
      return updated;
    } catch (e) {
      if (!isNetworkError(e)) throw e;
      overlayRef.current = applyOverlayOp(overlayRef.current, {
        variantId, productId: meta.productId, quantity,
        name: meta.name, unitPrice: meta.unitPrice, storeId: cart?.storeId,
      });
      await saveOverlay(overlayRef.current);
      setPendingSync(overlayCount(overlayRef.current));
      const snap = await loadSnapshot();
      displayCart(snap?.cart || cart);
      Alert.alert('Saved offline', 'Will sync when you\'re back online. Prices and stock are not reserved yet.');
      return null;
    }
  }, [cart, displayCart, refreshContext]);

  const notifyError = useCallback((e) => Alert.alert('Error', e.message || 'Something went wrong'), []);

  const value = useMemo(() => ({
    cart, context, refresh, refreshContext, setQuantity, notifyError,
    pendingSync, syncing, reconcile,
    itemCount: cart?.items?.reduce((s, i) => s + Number(i.quantity), 0) || 0,
  }), [cart, context, refresh, refreshContext, setQuantity, notifyError, pendingSync, syncing, reconcile]);

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}

export function useCart() {
  const ctx = useContext(CartContext);
  if (!ctx) throw new Error('useCart outside CartProvider');
  return ctx;
}
