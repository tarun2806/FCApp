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

/** First ACTIVE outlet for catalogue browsing — display only, no location set. */
export async function firstActiveStore() {
  try {
    const list = await api('/stores', { auth: false });
    const arr = Array.isArray(list) ? list : list?.content || [];
    const s = arr.find((x) => x.status === 'ACTIVE' || x.status == null) || arr[0];
    return s ? { storeId: s.id ?? s.storeId, name: s.name } : null;
  } catch {
    return null;
  }
}
