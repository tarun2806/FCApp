import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { Alert, AppState } from 'react-native';

import { api } from './api';
import { useAuth } from './auth';
import { clearGuestToken, getGuestToken, readGuestToken } from './guestCart';
import {
  applyOverlayOp, isNetworkError, loadOverlay, loadSnapshot, mergeOverlayForDisplay,
  overlayCount, saveOverlay, saveSnapshot,
} from './offlineCart';

const CartContext = createContext(null);

export function CartProvider({ children }) {
  const { isAuthed, ready, addressId, setAddressId, location } = useAuth();
  const [cart, setCart] = useState(null);
  const [context, setContext] = useState(null);
  const [pendingSync, setPendingSync] = useState(0);
  const [syncing, setSyncing] = useState(false);
  const overlayRef = useRef({ storeId: null, items: {} });
  const hydrated = useRef(false);

  // Guests share the same /cart endpoints, scoped by an unguessable token.
  const guestToken = useCallback(async () => (isAuthed ? null : getGuestToken()), [isAuthed]);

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
    const gt = await guestToken();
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
  }, [isAuthed, guestToken]);

  /** After sign-in, fold any guest cart into the user's account (single-use). */
  const mergeGuestCart = useCallback(async () => {
    const token = await readGuestToken();
    if (!token) return;
    try {
      await api('/cart/merge', { method: 'POST', body: { guestToken: token } });
      await clearGuestToken();
    } catch { /* keep the token — retried on the next refresh */ }
  }, []);

  const refreshContext = useCallback(async () => {
    const gt = await guestToken();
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
  }, [isAuthed, guestToken, addressId, setAddressId, location, displayCart]);

  const refresh = useCallback(async () => {
    const gt = await guestToken();
    if (!isAuthed && !gt) { setCart(null); setContext(null); setPendingSync(0); return null; }
    try {
      if (isAuthed) await mergeGuestCart();
      // Guests must establish outlet context before replaying queued ops,
      // otherwise the server rejects them for a missing delivery context.
      if (!isAuthed) await refreshContext();
      await reconcile();
      const data = await api('/cart', gt ? { auth: false, guestToken: gt } : {});
      if (isAuthed) await saveSnapshot(data);
      displayCart(data);
      return data;
    } catch (e) {
      if (isNetworkError(e)) {
        // Guests have no account snapshot — show only their queued changes.
        const snap = isAuthed ? await loadSnapshot() : null;
        displayCart(snap?.cart || (isAuthed ? null : { items: [] }));
        return null;
      }
      return null;
    }
  }, [isAuthed, guestToken, mergeGuestCart, reconcile, refreshContext, displayCart]);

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
    const sub = AppState.addEventListener('change', (s) => { if (s === 'active') refresh(); });
    return () => sub.remove();
  }, [refresh]);

  /**
   * Offline-aware set-quantity. meta: {productId, name, unitPrice} for display.
   */
  const setQuantity = useCallback(async (variantId, quantity, meta = {}) => {
    const gt = await guestToken();
    try {
      // Cart mutations require a delivery context (address → serving outlet).
      // A direct product deep-link or fresh session may not have run outlet
      // selection yet — initialize it before hitting the API.
      if (cart?.storeId == null) {
        const ctx = await refreshContext();
        if (!ctx?.cart?.storeId) {
          throw new Error(isAuthed
            ? 'Please select a delivery address or store before updating your cart.'
            : 'Please select a delivery location before adding items to your cart.');
        }
      }
      const path = variantId != null ? `/cart/items/${variantId}`
        : meta.productId != null ? `/cart/items/product/${meta.productId}`
        : null;
      if (!path) throw new Error('Cannot update cart: missing product reference');
      const opts = gt ? { auth: false, guestToken: gt } : {};
      const updated = quantity <= 0
        ? await api(path, { method: 'DELETE', ...opts })
        : await api(path, { method: 'PUT', body: { quantity }, ...opts });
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
      const snap = isAuthed ? await loadSnapshot() : null;
      displayCart(snap?.cart || cart || { items: [] });
      Alert.alert('Saved offline', 'Will sync when you\'re back online. Prices and stock are not reserved yet.');
      return null;
    }
  }, [cart, displayCart, refreshContext, isAuthed, guestToken]);

  const removeItem = useCallback((variantId, meta = {}) => setQuantity(variantId, 0, meta), [setQuantity]);

  const notifyError = useCallback((e) => Alert.alert('Error', e.message || 'Something went wrong'), []);

  const value = useMemo(() => ({
    cart, context, refresh, refreshContext, setQuantity, removeItem, notifyError,
    pendingSync, syncing, reconcile,
  }), [cart, context, refresh, refreshContext, setQuantity, removeItem, notifyError, pendingSync, syncing, reconcile]);

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}

export function useCart() {
  const ctx = useContext(CartContext);
  if (!ctx) throw new Error('useCart outside CartProvider');
  return ctx;
}
