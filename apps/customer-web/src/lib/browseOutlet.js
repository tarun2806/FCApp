import { api, ApiError } from './api.js';

/**
 * Browse-outlet resolution for guests/anonymous browsing.
 *
 * The backend database is the single source of truth for outlet operating
 * status. A saved `location.storeId` is a *hint*, never authoritative: every
 * resolution re-runs store discovery against the saved location's coordinates,
 * addressId or pincode so admin status/coverage changes propagate. An explicitly
 * chosen outlet is kept while it still serves the location; otherwise the
 * recommended (or nearest covering offline) outlet wins and the stored
 * location is updated — the outlet name shown in the UI always reflects the
 * outlet actually being browsed.
 *
 * Transient failures (network down, 5xx, timeouts) are rethrown so pages can
 * show a real error state — they must NOT be conflated with "no outlet serves
 * this area". Genuine non-serviceable results return a response with
 * serviceable=false.
 */
function isTransient(e) {
  return e instanceof ApiError && (e.status === 0 || e.status >= 500);
}

/**
 * The single discovery source for a saved location, in priority order:
 * coordinates > saved address > pincode. Returns null when the saved location
 * carries none of these (e.g. an outlet picked before coords were persisted).
 */
export function discoveryPayload(location) {
  if (!location) return null;
  if (location.latitude != null && location.longitude != null) {
    return { latitude: location.latitude, longitude: location.longitude };
  }
  if (location.addressId != null) return { addressId: location.addressId };
  if (location.pincode) return { pincode: location.pincode };
  return null;
}

/**
 * Run store discovery for the saved location. Returns the raw
 * StoreDiscoveryResponse, or null when there is no usable location source or
 * the request failed non-transiently (e.g. guest addressId → 401).
 */
export async function discoverStore(location) {
  const payload = discoveryPayload(location);
  if (!payload) return null;
  try {
    return await api('/store-discovery', { method: 'POST', auth: false, body: payload });
  } catch (e) {
    if (isTransient(e)) throw e;
    return null;
  }
}

/** storeIds that currently serve the discovered location (online or offline). */
export function servingStoreIds(res) {
  if (!res) return new Set();
  return new Set([
    ...(res.outlets || []).map((o) => o.storeId),
    ...(res.unavailableOutlets || []).map((o) => o.storeId),
  ]);
}

/**
 * Pick the outlet to browse from a discovery response: the recommended online
 * outlet when serviceable, otherwise the nearest covering outlet (which is
 * offline — the UI shows its operating status via useStoreStatus). Returns
 * { storeId, name, offline } or null when nothing serves the location.
 */
export function outletFromDiscovery(res) {
  if (!res) return null;
  if (res.serviceable && res.recommendedStoreId != null) {
    const outlet = (res.outlets || []).find((o) => o.storeId === res.recommendedStoreId) || res.outlets?.[0];
    return outlet ? { storeId: outlet.storeId, name: outlet.name, offline: false } : null;
  }
  const unavailable = [...(res.unavailableOutlets || [])]
    .sort((a, b) => (a.distanceKm ?? Infinity) - (b.distanceKm ?? Infinity));
  const nearest = unavailable[0];
  return nearest ? { storeId: nearest.storeId, name: nearest.name, offline: true } : null;
}

/**
 * Decide the browse outlet for a saved location:
 *  - re-runs discovery; an explicitly saved storeId is kept while it still
 *    serves the location (covers online AND covering-offline outlets),
 *  - otherwise the discovery pick wins,
 *  - returns { pick, res, needsSync } where needsSync tells the caller to
 *    persist the corrected outlet/coords back into the saved location.
 * Returns null pick when discovery proves nothing serves the location.
 */
export async function resolveBrowseOutlet(location) {
  const res = await discoverStore(location);
  if (res == null) {
    // No usable discovery source — the saved storeId is all we have.
    if (location?.storeId) {
      return { pick: { storeId: location.storeId, name: location.outletName, offline: null }, res: null, needsSync: false };
    }
    return { pick: null, res: null, needsSync: false };
  }
  const serving = servingStoreIds(res);
  const online = new Set((res.outlets || []).map((o) => o.storeId));
  let pick;
  let needsSync = false;
  if (location?.storeId != null && serving.has(location.storeId) && online.has(location.storeId)) {
    // Saved outlet is online and still serves — keep the explicit choice.
    const o = (res.outlets || []).find((x) => x.storeId === location.storeId);
    pick = { storeId: location.storeId, name: o?.name || location.outletName, offline: false };
  } else if (location?.storeId != null && serving.has(location.storeId) && !res.serviceable) {
    // Saved outlet still serves but is offline, and NO online outlet serves
    // this location — keep it so the banner names the outlet the customer
    // actually chose/was browsing.
    const o = [...(res.outlets || []), ...(res.unavailableOutlets || [])]
      .find((x) => x.storeId === location.storeId);
    pick = { storeId: location.storeId, name: o?.name || location.outletName, offline: true };
  } else {
    // Saved outlet is gone, or offline while an online outlet serves — the
    // discovery pick (recommended online, else nearest covering offline) wins.
    pick = outletFromDiscovery(res);
    needsSync = pick != null && pick.storeId !== location?.storeId;
  }
  // Coordinates learned from discovery should be persisted even when the
  // outlet itself did not change (e.g. pincode-only guests).
  if (pick && !needsSync && res.location?.latitude != null
      && (location?.latitude == null || location?.longitude == null)) {
    needsSync = true;
  }
  return { pick, res, needsSync };
}

/**
 * localStorage patch for a resolved browse outlet — merges into the saved
 * location without dropping label/addressId/pincode. Returns null when the
 * saved location already matches.
 */
export function locationSyncPatch(location, res, pick) {
  if (!location || !pick) return null;
  const patch = {};
  if (location.storeId !== pick.storeId) {
    patch.storeId = pick.storeId;
    patch.outletName = pick.name;
  }
  if (res?.location?.latitude != null && res?.location?.longitude != null
      && (location.latitude == null || location.longitude == null)) {
    patch.latitude = res.location.latitude;
    patch.longitude = res.location.longitude;
  }
  return Object.keys(patch).length ? patch : null;
}

const LAST_OUTLET_KEY = 'f2c.browseOutlet';

/** Remember which outlet the customer is browsing (session-scoped). */
export function rememberBrowseOutlet(storeId) {
  try {
    if (storeId != null) sessionStorage.setItem(LAST_OUTLET_KEY, String(storeId));
  } catch { /* storage unavailable */ }
}

function lastBrowseOutletId() {
  try {
    const v = sessionStorage.getItem(LAST_OUTLET_KEY);
    const n = v == null ? NaN : Number(v);
    return Number.isInteger(n) && n > 0 ? n : null;
  } catch { return null; }
}

/**
 * First ACTIVE outlet with a non-empty catalogue for browse-only display —
 * never sets the delivery location. Outlets are name-ordered; an outlet with
 * zero offered products would render an empty storefront, so skip those.
 * Online outlets (acceptsOrders) are preferred so the fallback browse
 * experience matches what a customer could actually order from; when every
 * outlet is offline the last-browsed outlet is preferred (so the storefront
 * does not jump to an unrelated outlet), then name order.
 */
export async function firstActiveStore() {
  let list;
  try {
    list = await api('/stores', { auth: false, noCache: true });
  } catch (e) {
    if (isTransient(e)) throw e;
    return null;
  }
  const arr = (Array.isArray(list) ? list : list?.content || [])
    .filter((x) => x.status === 'ACTIVE' || x.status == null);
  // Online outlets first; within the offline group prefer the outlet the
  // customer was last browsing so an all-offline flip does not teleport the
  // storefront to an unrelated outlet.
  const sidOf = (s) => s.id ?? s.storeId;
  const lastId = lastBrowseOutletId();
  const offlineGroup = arr.filter((x) => x.acceptsOrders === false)
    .sort((a, b) => (sidOf(b) === lastId ? 1 : 0) - (sidOf(a) === lastId ? 1 : 0));
  const ordered = [...arr.filter((x) => x.acceptsOrders !== false), ...offlineGroup];
  const flags = (s) => ({
    storeId: s.id ?? s.storeId,
    name: s.name,
    acceptsOrders: s.acceptsOrders !== false,
    status: s.status || 'ACTIVE',
    openNow: s.openNow ?? null,
    expectedReopenAt: s.expectedReopenAt || null,
  });
  for (const s of ordered.slice(0, 5)) {
    const sid = s.id ?? s.storeId;
    try {
      const prods = await api(`/stores/${sid}/products`, { auth: false, params: { size: 1 } });
      if ((prods?.totalElements ?? prods?.content?.length ?? 0) > 0) {
        return flags(s);
      }
    } catch (e) {
      if (isTransient(e)) throw e;
      // try next outlet
    }
  }
  const fallback = ordered[0];
  return fallback ? flags(fallback) : null;
}
