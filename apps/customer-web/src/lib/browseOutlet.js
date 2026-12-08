import { api, ApiError } from './api.js';

/**
 * Browse-outlet resolution for guests/anonymous browsing.
 * discoverStore() maps the saved location (coords only — pincode discovery
 * needs an addressId) to the recommended outlet; firstActiveStore() is the
 * display-only fallback that never sets the delivery location.
 *
 * Transient failures (network down, 5xx, timeouts) are rethrown so pages can
 * show a real error state — they must NOT be conflated with "no outlet serves
 * this area". Genuine non-serviceable results return null.
 */
function isTransient(e) {
  return e instanceof ApiError && (e.status === 0 || e.status >= 500);
}

export async function discoverStore(location) {
  if (!location?.latitude || !location?.longitude) return null;
  try {
    const res = await api('/store-discovery', {
      method: 'POST',
      auth: false,
      body: { latitude: location.latitude, longitude: location.longitude },
    });
    if (!res?.serviceable) return null;
    const outlet = (res.outlets || []).find((o) => o.storeId === res.recommendedStoreId) || res.outlets?.[0];
    return outlet ? { storeId: outlet.storeId, name: outlet.name, outlet } : null;
  } catch (e) {
    if (isTransient(e)) throw e;
    return null;
  }
}

/**
 * First ACTIVE outlet with a non-empty catalogue for browse-only display —
 * never sets the delivery location. Outlets are name-ordered; an outlet with
 * zero offered products would render an empty storefront, so skip those.
 * Online outlets (acceptsOrders) are preferred so the fallback browse
 * experience matches what a customer could actually order from; when every
 * outlet is offline the first catalogue is still returned with its operating
 * flags so the UI can show an honest "temporarily unavailable" notice.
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
  // Online outlets first; stable within each group.
  const ordered = [...arr.filter((x) => x.acceptsOrders !== false), ...arr.filter((x) => x.acceptsOrders === false)];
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
