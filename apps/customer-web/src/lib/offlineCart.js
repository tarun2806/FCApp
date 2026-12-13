// Offline cart overlay — localStorage-backed pending changes.
// Cart mutations are set-quantity semantics (PUT /cart/items/{variantId} {quantity}
// or DELETE for removal), so overlay entries replay idempotently on reconnect.
// A local cart is NOT an order and reserves NO inventory.

const K_OVERLAY = 'f2c.cartOverlay.v1';
const K_SNAPSHOT = 'f2c.cartSnapshot.v1';

export function variantKey(item) {
  return item?.variantId != null ? `v${item.variantId}` : `p${item?.productId}`;
}

export function loadOverlay() {
  try {
    const raw = localStorage.getItem(K_OVERLAY);
    if (!raw) return { storeId: null, items: {} };
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== 'object' || typeof parsed.items !== 'object' || Array.isArray(parsed.items)) {
      return { storeId: null, items: {} };
    }
    return parsed;
  } catch {
    return { storeId: null, items: {} };
  }
}

export function saveOverlay(overlay) {
  try {
    if (!overlay || !Object.keys(overlay.items || {}).length) localStorage.removeItem(K_OVERLAY);
    else localStorage.setItem(K_OVERLAY, JSON.stringify(overlay));
  } catch { /* storage full/blocked — overlay stays in memory only */ }
}

export function overlayCount(overlay) {
  return Object.keys(overlay?.items || {}).length;
}

/**
 * Record an offline quantity change. quantity<=0 is a pending REMOVAL op.
 * Ops without a variantId cannot be replayed (API is variant-keyed) — ignored.
 */
export function applyOverlayOp(overlay, { productId, variantId, quantity, name, unitPrice, storeId }) {
  if (variantId == null) return overlay;
  const next = { storeId: overlay.storeId ?? storeId ?? null, items: { ...(overlay.items || {}) } };
  const key = `v${variantId}`;
  if (quantity <= 0) {
    // Only meaningful if the item exists server-side or was previously added offline.
    next.items[key] = {
      productId, variantId, quantity: 0,
      name: name || next.items[key]?.name || null,
      unitPrice: unitPrice ?? next.items[key]?.unitPrice ?? null,
      storeId: storeId ?? next.storeId,
    };
  } else {
    next.items[key] = {
      productId, variantId, quantity,
      name: name || next.items[key]?.name || null,
      unitPrice: unitPrice ?? next.items[key]?.unitPrice ?? null,
      storeId: storeId ?? next.storeId,
    };
  }
  return next;
}

/**
 * Merge overlay onto the last-known server cart for display while offline.
 * quantity<=0 ops hide the server item; additions appear flagged offlinePending.
 */
export function mergeOverlayForDisplay(cart, overlay) {
  if (!cart || !overlay || !Object.keys(overlay.items || {}).length) return cart;
  const ops = overlay.items;
  const items = (cart.items || [])
    .filter((i) => !(ops[variantKey(i)] && ops[variantKey(i)].quantity <= 0))
    .map((i) => {
      const op = ops[variantKey(i)];
      return op && op.quantity > 0 ? { ...i, quantity: op.quantity, offlinePending: true } : i;
    });
  const known = new Set((cart.items || []).map(variantKey));
  const additions = Object.entries(ops)
    .filter(([k, op]) => op.quantity > 0 && !known.has(k))
    .map(([, op]) => ({
      productId: op.productId, variantId: op.variantId, quantity: op.quantity,
      productName: op.name, unitPrice: op.unitPrice, offlinePending: true,
    }));
  return { ...cart, items: [...items, ...additions], offlinePending: true };
}

export function saveSnapshot(cart) {
  try {
    if (cart) localStorage.setItem(K_SNAPSHOT, JSON.stringify({ cart, ts: Date.now() }));
  } catch { /* ignore */ }
}

export function loadSnapshot() {
  try {
    const raw = localStorage.getItem(K_SNAPSHOT);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

/** True for fetch-level failures (offline, DNS, timeout) — not HTTP errors. */
export function isNetworkError(e) {
  return e instanceof TypeError || e?.name === 'TypeError' || e?.name === 'AbortError'
    || e?.code === 'OFFLINE' || e?.status === 0;
}
