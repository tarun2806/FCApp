import { useEffect, useState } from 'react';

import { api } from './api.js';

/**
 * Fetch a store's public status (status + acceptsOrders) for the cart outlet.
 * Returns null while loading or when no storeId is known.
 */
export function useStoreStatus(storeId) {
  const [store, setStore] = useState(null);
  useEffect(() => {
    if (!storeId) { setStore(null); return; }
    let cancelled = false;
    api(`/stores/${storeId}`, { auth: false, noCache: true })
      .then((s) => { if (!cancelled) setStore(s); })
      .catch(() => { if (!cancelled) setStore(null); });
    return () => { cancelled = true; };
  }, [storeId]);
  return store;
}

/** Human-readable reason checkout is blocked, or null when the outlet can take orders. */
export function outletBlockedReason(store) {
  if (!store) return null;
  if (store.status && store.status !== 'ACTIVE') {
    if (store.status === 'PAUSED') return 'This outlet is temporarily paused.';
    if (store.status === 'CLOSED') return 'This outlet is closed.';
    return 'This outlet is not currently operating.';
  }
  if (store.acceptsOrders === false) {
    const back = store.expectedReopenAt
      ? ` Expected back ${new Date(store.expectedReopenAt).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}.`
      : '';
    return `Store currently offline — this store is not accepting orders right now. Please check back soon.${back}`;
  }
  return null;
}
