import { api } from './api.js';

/**
 * Browse-outlet resolution for guests/anonymous browsing.
 * discoverStore() maps the saved location (coords only — pincode discovery
 * needs an addressId) to the recommended outlet; firstActiveStore() is the
 * display-only fallback that never sets the delivery location.
 */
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
  } catch {
    return null;
  }
}

/**
 * First ACTIVE outlet with a non-empty catalogue for browse-only display —
 * never sets the delivery location. Outlets are name-ordered; an outlet with
 * zero offered products would render an empty storefront, so skip those.
 */
export async function firstActiveStore() {
  try {
    const list = await api('/stores', { auth: false });
    const arr = (Array.isArray(list) ? list : list?.content || [])
      .filter((x) => x.status === 'ACTIVE' || x.status == null);
    const fallback = arr[0];
    for (const s of arr.slice(0, 5)) {
      const sid = s.id ?? s.storeId;
      try {
        const prods = await api(`/stores/${sid}/products`, { auth: false, params: { size: 1 } });
        if ((prods?.totalElements ?? prods?.content?.length ?? 0) > 0) {
          return { storeId: sid, name: s.name };
        }
      } catch { /* try next outlet */ }
    }
    return fallback ? { storeId: fallback.id ?? fallback.storeId, name: fallback.name } : null;
  } catch {
    return null;
  }
}
