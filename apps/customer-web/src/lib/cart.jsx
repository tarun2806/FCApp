import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';

import { api, ApiError } from './api.js';
import { useAuth } from './auth.jsx';
import { clearGuestToken, getGuestToken, readGuestToken } from './guestCart.js';
import { useToast } from './toast.jsx';
import {
  applyOverlayOp, isNetworkError, loadOverlay, loadSnapshot, mergeOverlayForDisplay,
  overlayCount, saveOverlay, saveSnapshot,
} from './offlineCart.js';

const CartContext = createContext(null);

export function CartProvider({ children }) {
  const { isAuthed, ready, addressId, setAddressId, location } = useAuth();
  const [cart, setCart] = useState(null);
  const [context, setContext] = useState(null);
  const [loading, setLoading] = useState(false);
  const [pendingSync, setPendingSync] = useState(0);
  const [syncing, setSyncing] = useState(false);
  const toast = useToast();
  const overlayRef = useRef(loadOverlay());

  // Guests share the same /cart endpoints, scoped by an unguessable token.
  const guestToken = useCallback(() => (isAuthed ? null : getGuestToken()), [isAuthed]);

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
    const gt = guestToken();
    if (!ops.length || (!isAuthed && !gt)) return;
    setSyncing(true);
    let failed = 0;
    for (const [key, op] of ops) {
      try {
        const path = op.variantId != null ? `/cart/items/${op.variantId}`
          : `/cart/items/product/${op.productId}`;
        const opts = gt ? { auth: false, guestToken: gt } : {};
        if (op.quantity > 0) {
          await api(path, { method: 'PUT', body: { quantity: op.quantity }, ...opts });
        } else {
          await api(path, { method: 'DELETE', ...opts });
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
  }, [isAuthed, guestToken, toast]);

  /** After sign-in, fold any guest cart into the user's account (single-use). */
  const mergeGuestCart = useCallback(async () => {
    const token = readGuestToken();
    if (!token) return;
    try {
      await api('/cart/merge', { method: 'POST', body: { guestToken: token } });
      clearGuestToken();
    } catch { /* keep the token — retried on the next refresh */ }
  }, []);

  const refreshContext = useCallback(async () => {
    const gt = guestToken();
    if (!isAuthed && !gt) return null;
    try {
      if (!isAuthed) {
        // Guests pick an outlet directly (store discovery is public); there is
        // no saved-address lookup. Without a selected location there is no
        // browsing outlet and cart mutations will ask for one.
        const storeId = location?.storeId ?? null;
        if (!storeId) { setContext(null); return null; }
        const data = await api('/cart/context', {
          method: 'PUT', auth: false, guestToken: gt, body: { storeId },
        });
        setContext(data);
        if (data?.cart) displayCart(data.cart);
        return data;
      }
      const setCtx = (id) => api('/cart/context', { method: 'PUT', body: { addressId: id } });
      // Backend requires a delivery address to resolve the serving outlet.
      // Fall back to the customer's default/first saved address when none is selected
      // or if a previously saved addressId is stale (404).
      let id = addressId;
      if (!id) {
        const list = await api('/addresses').catch(() => null);
        const rows = list?.content || list || [];
        id = (rows.find((a) => a.isDefault) || rows[0])?.id || null;
        if (id) setAddressId(id);
      }
      if (!id) { setContext(null); return null; }
      let data;
      try {
        data = await setCtx(id);
      } catch (err) {
        if (err instanceof ApiError && err.status === 404) {
          setAddressId(null);
          const list = await api('/addresses').catch(() => null);
          const rows = list?.content || list || [];
          const fallbackId = (rows.find((a) => a.isDefault) || rows[0])?.id || null;
          if (!fallbackId || fallbackId === id) { setContext(null); return null; }
          setAddressId(fallbackId);
          data = await setCtx(fallbackId);
        } else {
          throw err;
        }
      }
      setContext(data);
      if (data?.cart) { saveSnapshot(data.cart); displayCart(data.cart); }
      return data;
    } catch (e) {
      if (isNetworkError(e)) return null;
      return null;
    }
  }, [isAuthed, guestToken, addressId, setAddressId, location, displayCart]);

  const refresh = useCallback(async () => {
    if (!ready) { setCart(null); setContext(null); setPendingSync(0); return null; }
    const gt = guestToken();
    if (!isAuthed && !gt) { setCart(null); setContext(null); setPendingSync(0); return null; }
    try {
      if (isAuthed) await mergeGuestCart();
      // Guests must establish outlet context before replaying queued ops,
      // otherwise the server rejects them for a missing delivery context.
      if (!isAuthed) await refreshContext();
      await reconcile();
      const data = await api('/cart', gt ? { auth: false, guestToken: gt } : {});
      if (isAuthed) saveSnapshot(data);
      displayCart(data);
      return data;
    } catch (e) {
      if (isNetworkError(e)) {
        // Serve last-known cart + pending offline changes, clearly flagged.
        // Guests have no account snapshot — show only their queued changes.
        const snap = isAuthed ? loadSnapshot() : null;
        displayCart(snap?.cart || (isAuthed ? null : { items: [] }));
        return null;
      }
      if (e.status !== 404) toast.error(e.message);
      return null;
    }
  }, [ready, isAuthed, guestToken, mergeGuestCart, reconcile, refreshContext, displayCart, toast]);

  useEffect(() => {
    if (ready) { refresh(); refreshContext(); }
    else { setCart(null); setContext(null); setPendingSync(0); }
  }, [ready, isAuthed, refresh, refreshContext]);

  // Auto-sync queued offline cart ops when the browser reports connectivity.
  useEffect(() => {
    if (!isAuthed && !readGuestToken()) return;
    const onOnline = () => refresh();
    window.addEventListener('online', onOnline);
    return () => window.removeEventListener('online', onOnline);
  }, [isAuthed, refresh]);

  /**
   * Offline-aware mutation. meta: {productId, name, unitPrice} used to render
   * pending additions. Returns the cart view (server or merged-offline).
   */
  const mutate = useCallback(async (variantId, quantity, meta = {}) => {
    const gt = guestToken();
    try {
      // Cart mutations require a delivery context (address → serving outlet).
      // A direct product URL or fresh session may not have run outlet
      // selection yet — initialize it before hitting the API.
      if (cart?.storeId == null) {
        const ctx = await refreshContext();
        if (!ctx?.cart?.storeId) {
          throw new Error(isAuthed
            ? 'Please select a delivery address or store before updating your cart.'
            : 'Please select a delivery location before adding items to your cart.');
        }
      }
      const path = itemPath(variantId, meta);
      const opts = gt ? { auth: false, guestToken: gt } : {};
      const updated = quantity <= 0
        ? await api(path, { method: 'DELETE', ...opts })
        : await api(path, { method: 'PUT', body: { quantity }, ...opts });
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
      const snap = isAuthed ? loadSnapshot() : null;
      displayCart(snap?.cart || cart || { items: [] });
      toast.info('Saved offline — will sync when you\'re back online.');
      return null;
    }
  }, [cart, displayCart, toast, itemPath, refreshContext, isAuthed, guestToken]);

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
