import { useEffect, useState } from 'react';

import { api } from './api';

/** Public store status for the cart outlet (status + acceptsOrders). */
export function useStoreStatus(storeId) {
  const [store, setStore] = useState(null);
  useEffect(() => {
    if (!storeId) { setStore(null); return; }
    let cancelled = false;
    api(`/stores/${storeId}`, { auth: false })
      .then((s) => { if (!cancelled) setStore(s); })
      .catch(() => { if (!cancelled) setStore(null); });
    return () => { cancelled = true; };
  }, [storeId]);
  return store;
}

/** Human-readable checkout-block reason, or null when the outlet can take orders. */
export function outletBlockedReason(store) {
  if (!store) return null;
  if (store.status && store.status !== 'ACTIVE') {
    return store.status === 'PAUSED' ? 'This outlet is temporarily paused.'
      : store.status === 'CLOSED' ? 'This outlet is closed.'
      : 'This outlet is not currently operating.';
  }
  if (store.acceptsOrders === false) {
    const back = store.expectedReopenAt
      ? ` Expected back ${new Date(store.expectedReopenAt).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}.`
      : '';
    return `Store currently offline — this store is not accepting orders right now. Please check back soon.${back}`;
  }
  return null;
}
