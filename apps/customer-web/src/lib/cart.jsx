import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';

import { api } from './api.js';
import { useAuth } from './auth.jsx';
import { useToast } from './toast.jsx';
import {
  applyOverlayOp, isNetworkError, loadOverlay, loadSnapshot, mergeOverlayForDisplay,
  overlayCount, saveOverlay, saveSnapshot,
} from './offlineCart.js';

const CartContext = createContext(null);

export function CartProvider({ children }) {
  const { isAuthed, ready, addressId, setAddressId } = useAuth();
  const [cart, setCart] = useState(null);
  const [context, setContext] = useState(null);
  const [loading, setLoading] = useState(false);
  const [pendingSync, setPendingSync] = useState(0);
  const [syncing, setSyncing] = useState(false);
  const toast = useToast();
  const overlayRef = useRef(loadOverlay());

  const displayCart = useCallback((serverCart) => {
    const merged = mergeOverlayForDisplay(serverCart, overlayRef.current);
    setCart(merged);
    setPendingSync(overlayCount(overlayRef.current));
    return merged;
  }, []);

  /** Item path: variant-keyed, or product-scoped for variantless products. */
  const itemPath = useCallback((variantId, meta = {}) => {
    if (variantId != null) return `/cart/items/${variantId}`;
    if (meta.productId != null) return `/cart/items/product/${meta.productId}`;
    throw new Error('Cannot update cart: missing product reference');
  }, []);

  /** Replay queued offline ops against the server. Idempotent set-quantity ops. */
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
        saveOverlay(overlay);
        overlayRef.current = overlay;
      } catch (e) {
        if (isNetworkError(e)) break; // still offline — keep remaining ops queued
        failed++;
        delete overlay.items[key]; // server rejected (e.g. variant gone) — drop, don't loop forever
        saveOverlay(overlay);
        overlayRef.current = overlay;
      }
    }
    setPendingSync(overlayCount(overlayRef.current));
    setSyncing(false);
    if (failed > 0) toast.error(`${failed} offline cart change(s) could not be applied — please review your cart.`);
  }, [isAuthed, toast]);

  const refresh = useCallback(async () => {
    if (!isAuthed) { setCart(null); setContext(null); setPendingSync(0); return null; }
    try {
      // Replay queued offline ops first so the fetch below returns post-sync state.
      await reconcile();
      const data = await api('/cart');
      saveSnapshot(data);
      displayCart(data);
      return data;
    } catch (e) {
      if (isNetworkError(e)) {
        // Serve last-known cart + pending offline changes, clearly flagged.
        const snap = loadSnapshot();
        displayCart(snap?.cart || null);
        return null;
      }
      if (e.status !== 404) toast.error(e.message);
      return null;
    }
  }, [isAuthed, toast, reconcile, displayCart]);

  const refreshContext = useCallback(async () => {
    if (!isAuthed) return null;
    const setCtx = (id) => api('/cart/context', { method: 'PUT', body: id ? { addressId: id } : {} });
    try {
      // Backend requires a delivery address to resolve the serving outlet.
      // Fall back to the customer's default/first saved address when none is selected.
      let id = addressId;
      if (!id) {
        const list = await api('/addresses').catch(() => null);
        const rows = list?.content || list || [];
        id = (rows.find((a) => a.isDefault) || rows[0])?.id || null;
        if (id) setAddressId(id);
      }
      const data = await setCtx(id);
      setContext(data);
      if (data?.cart) { saveSnapshot(data.cart); displayCart(data.cart); }
      return data;
    } catch (e) {
      if (isNetworkError(e)) return null;
      return null;
    }
  }, [isAuthed, addressId, setAddressId, displayCart]);

  useEffect(() => {
    if (ready) { refresh(); refreshContext(); }
    else { setCart(null); setContext(null); setPendingSync(0); }
  }, [ready, isAuthed, refresh, refreshContext]);

  // Auto-sync queued offline cart ops when the browser reports connectivity.
  useEffect(() => {
    if (!isAuthed) return;
    const onOnline = () => refresh();
    window.addEventListener('online', onOnline);
    return () => window.removeEventListener('online', onOnline);
  }, [isAuthed, refresh]);

  /**
   * Offline-aware mutation. meta: {productId, name, unitPrice} used to render
   * pending additions. Returns the cart view (server or merged-offline).
   */
  const mutate = useCallback(async (variantId, quantity, meta = {}) => {
    try {
      // Cart mutations require a delivery context (address → serving outlet).
      // A direct product URL or fresh session may not have run outlet
      // selection yet — initialize it before hitting the API.
      if (cart?.storeId == null) {
        const ctx = await refreshContext();
        if (!ctx?.cart?.storeId) {
          throw new Error('Please select a delivery address or store before updating your cart.');
        }
      }
      const path = itemPath(variantId, meta);
      const updated = quantity <= 0
        ? await api(path, { method: 'DELETE' })
        : await api(path, { method: 'PUT', body: { quantity } });
      setCart(displayCart(updated));
      return updated;
    } catch (e) {
      if (!isNetworkError(e)) throw e;
      // Queue the change locally — replayed idempotently on reconnect.
      const op = { variantId, productId: meta.productId, quantity };
      overlayRef.current = applyOverlayOp(overlayRef.current, {
        ...op, name: meta.name, unitPrice: meta.unitPrice, storeId: cart?.storeId,
      });
      saveOverlay(overlayRef.current);
      setPendingSync(overlayCount(overlayRef.current));
      const snap = loadSnapshot();
      displayCart(snap?.cart || cart);
      toast.info('Saved offline — will sync when you\'re back online.');
      return null;
    }
  }, [cart, displayCart, toast, itemPath, refreshContext]);

  const addItem = useCallback((variantId, quantity = 1, meta) => mutate(variantId, quantity, meta), [mutate]);
  const setQuantity = useCallback((variantId, quantity, meta) => mutate(variantId, quantity, meta), [mutate]);
  const removeItem = useCallback((variantId, meta) => mutate(variantId, 0, meta), [mutate]);

  const value = useMemo(() => ({
    cart, context, loading, refresh, refreshContext, addItem, setQuantity, removeItem,
    pendingSync, syncing, reconcile,
    itemCount: cart?.items?.reduce((s, i) => s + Number(i.quantity), 0) || 0,
  }), [cart, context, loading, refresh, refreshContext, addItem, setQuantity, removeItem, pendingSync, syncing, reconcile]);

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}

export function useCart() {
  const ctx = useContext(CartContext);
  if (!ctx) throw new Error('useCart outside CartProvider');
  return ctx;
}
