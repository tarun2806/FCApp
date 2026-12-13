// Offline cart overlay — AsyncStorage-backed pending changes.
// Mirrors the customer-web overlay: set-quantity semantics replay idempotently.
// A local cart is NOT an order and reserves NO inventory.

import AsyncStorage from '@react-native-async-storage/async-storage';

const K_OVERLAY = 'f2c.cartOverlay.v1';
const K_SNAPSHOT = 'f2c.cartSnapshot.v1';

export function variantKey(item) {
  return item?.variantId != null ? `v${item.variantId}` : `p${item?.productId}`;
}

export async function loadOverlay() {
  try {
    const raw = await AsyncStorage.getItem(K_OVERLAY);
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

export async function saveOverlay(overlay) {
  try {
    if (!overlay || !Object.keys(overlay.items || {}).length) await AsyncStorage.removeItem(K_OVERLAY);
    else await AsyncStorage.setItem(K_OVERLAY, JSON.stringify(overlay));
  } catch { /* storage failure — overlay stays in memory only */ }
}

export function overlayCount(overlay) {
  return Object.keys(overlay?.items || {}).length;
}

/** Record an offline quantity change. quantity<=0 = pending removal. variantId required. */
export function applyOverlayOp(overlay, { productId, variantId, quantity, name, unitPrice, storeId }) {
  if (variantId == null) return overlay;
  const next = { storeId: overlay.storeId ?? storeId ?? null, items: { ...(overlay.items || {}) } };
  const key = `v${variantId}`;
  next.items[key] = {
    productId, variantId, quantity,
    name: name || next.items[key]?.name || null,
    unitPrice: unitPrice ?? next.items[key]?.unitPrice ?? null,
    storeId: storeId ?? next.storeId,
  };
  return next;
}

/** Merge overlay onto last-known server cart for offline display. */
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

export async function saveSnapshot(cart) {
  try {
    if (cart) await AsyncStorage.setItem(K_SNAPSHOT, JSON.stringify({ cart, ts: Date.now() }));
  } catch { /* ignore */ }
}

const SNAPSHOT_TTL_MS = 24 * 60 * 60 * 1000;

export async function loadSnapshot() {
  try {
    const raw = await AsyncStorage.getItem(K_SNAPSHOT);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== 'object' || !parsed.cart) return null;
    if (typeof parsed.ts === 'number' && Date.now() - parsed.ts > SNAPSHOT_TTL_MS) return null;
    return parsed;
  } catch {
    return null;
  }
}

/** RN fetch network failures surface as TypeError; AbortError for timeouts. */
export function isNetworkError(e) {
  return e instanceof TypeError || e?.name === 'TypeError' || e?.name === 'AbortError'
    || e?.code === 'OFFLINE' || e?.status === 0;
}
