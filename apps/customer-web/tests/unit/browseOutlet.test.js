import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import {
  discoverStore, firstActiveStore, outletFromDiscovery,
  resolveBrowseOutlet, locationSyncPatch, discoveryPayload, servingStoreIds,
  rememberBrowseOutlet,
} from '../../src/lib/browseOutlet.js';
import { outletBlockedReason } from '../../src/lib/storeStatus.js';

const jsonRes = (data, status = 200) => Promise.resolve(
  new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));
const offline = () => Promise.reject(new TypeError('fetch failed'));

// Route fetch mock by URL path.
const mockApi = (routes) => vi.fn((url) => {
  const u = String(url);
  for (const [match, handler] of routes) {
    if (u.includes(match)) return typeof handler === 'function' ? handler(u) : handler;
  }
  return jsonRes({});
});

const serviceableRes = (recommendedStoreId = 1, extra = {}) => ({
  serviceable: true,
  location: { latitude: 12.9, longitude: 77.6, resolvedAddress: null },
  outlets: [
    { storeId: 1, name: 'HSR', distanceKm: 1.2 },
    { storeId: 2, name: 'Deva', distanceKm: 3.4 },
  ],
  recommendedStoreId,
  unavailableOutlets: [],
  ...extra,
});

describe('discoveryPayload', () => {
  it('prefers coordinates, then addressId, then pincode', () => {
    expect(discoveryPayload({ latitude: 1, longitude: 2, addressId: 5, pincode: '560001' }))
      .toEqual({ latitude: 1, longitude: 2 });
    expect(discoveryPayload({ addressId: 5, pincode: '560001' })).toEqual({ addressId: 5 });
    expect(discoveryPayload({ pincode: '560001' })).toEqual({ pincode: '560001' });
    expect(discoveryPayload({ label: 'HSR' })).toBeNull();
    expect(discoveryPayload(null)).toBeNull();
  });
});

describe('discoverStore', () => {
  beforeEach(() => { localStorage.clear(); vi.unstubAllGlobals(); });
  afterEach(() => vi.unstubAllGlobals());

  it('returns the raw discovery response for a serviceable location', async () => {
    vi.stubGlobal('fetch', mockApi([
      ['/store-discovery', jsonRes(serviceableRes(2))],
    ]));
    const res = await discoverStore({ latitude: 12.9, longitude: 77.6 });
    expect(res.serviceable).toBe(true);
    expect(res.recommendedStoreId).toBe(2);
  });

  it('returns the response (not null) when the location is not serviceable', async () => {
    vi.stubGlobal('fetch', mockApi([
      ['/store-discovery', jsonRes({ serviceable: false, outlets: [], unavailableOutlets: [] })],
    ]));
    const res = await discoverStore({ latitude: 1, longitude: 1 });
    expect(res).not.toBeNull();
    expect(res.serviceable).toBe(false);
  });

  it('rethrows transient failures instead of faking "no outlet"', async () => {
    vi.stubGlobal('fetch', mockApi([['/store-discovery', offline]]));
    await expect(discoverStore({ latitude: 12.9, longitude: 77.6 }))
      .rejects.toMatchObject({ code: 'OFFLINE' });
  });

  it('returns null without a usable location source (no API call)', async () => {
    const f = mockApi([]);
    vi.stubGlobal('fetch', f);
    await expect(discoverStore(null)).resolves.toBeNull();
    await expect(discoverStore({ label: 'HSR' })).resolves.toBeNull();
    expect(f).not.toHaveBeenCalled();
  });
});

describe('outletFromDiscovery', () => {
  it('picks the recommended online outlet when serviceable', () => {
    expect(outletFromDiscovery(serviceableRes(2))).toEqual({ storeId: 2, name: 'Deva', offline: false });
  });

  it('picks the nearest covering offline outlet when nothing is online', () => {
    const res = {
      serviceable: false, outlets: [], recommendedStoreId: null,
      unavailableOutlets: [
        { storeId: 3, name: 'Far', distanceKm: 9 },
        { storeId: 1, name: 'Near', distanceKm: 1.5 },
      ],
    };
    expect(outletFromDiscovery(res)).toEqual({ storeId: 1, name: 'Near', offline: true });
  });

  it('returns null when nothing serves the location', () => {
    expect(outletFromDiscovery({ serviceable: false, outlets: [], unavailableOutlets: [] })).toBeNull();
    expect(outletFromDiscovery(null)).toBeNull();
  });
});

describe('resolveBrowseOutlet', () => {
  beforeEach(() => { localStorage.clear(); vi.unstubAllGlobals(); });
  afterEach(() => vi.unstubAllGlobals());

  it('Scenario A: keeps the saved outlet while it still serves the location', async () => {
    vi.stubGlobal('fetch', mockApi([['/store-discovery', jsonRes(serviceableRes(1))]]));
    const { pick, needsSync } = await resolveBrowseOutlet({ storeId: 2, outletName: 'Deva', latitude: 12.9, longitude: 77.6 });
    expect(pick.storeId).toBe(2); // explicit choice preserved — still serving
    expect(needsSync).toBe(false);
  });

  it('Scenario E: switches to the recommended outlet when the saved one no longer serves', async () => {
    vi.stubGlobal('fetch', mockApi([['/store-discovery', jsonRes(serviceableRes(1))]]));
    const { pick, needsSync } = await resolveBrowseOutlet({ storeId: 9, outletName: 'Old', latitude: 12.9, longitude: 77.6 });
    expect(pick.storeId).toBe(1);
    expect(needsSync).toBe(true);
  });

  it('switches away from a saved OFFLINE outlet when an online outlet serves', async () => {
    // Saved outlet 2 covers the location but is offline; outlet 1 is online.
    vi.stubGlobal('fetch', mockApi([['/store-discovery', jsonRes({
      serviceable: true, recommendedStoreId: 1,
      outlets: [{ storeId: 1, name: 'HSR', distanceKm: 1 }],
      unavailableOutlets: [{ storeId: 2, name: 'Deva', distanceKm: 2, reason: 'offline' }],
    })]]));
    const { pick, needsSync } = await resolveBrowseOutlet({ storeId: 2, outletName: 'Deva', latitude: 12.9, longitude: 77.6 });
    expect(pick.storeId).toBe(1);
    expect(pick.offline).toBe(false);
    expect(needsSync).toBe(true);
  });

  it('keeps a saved outlet that serves the location but is offline', async () => {
    vi.stubGlobal('fetch', mockApi([['/store-discovery', jsonRes({
      serviceable: false, outlets: [], recommendedStoreId: null,
      unavailableOutlets: [{ storeId: 2, name: 'Deva', distanceKm: 2, reason: 'offline' }],
    })]]));
    const { pick } = await resolveBrowseOutlet({ storeId: 2, outletName: 'Deva', latitude: 12.9, longitude: 77.6 });
    expect(pick.storeId).toBe(2);
    expect(pick.offline).toBe(true);
  });

  it('falls back to the saved storeId when there is no discovery source', async () => {
    const f = mockApi([]);
    vi.stubGlobal('fetch', f);
    const { pick } = await resolveBrowseOutlet({ storeId: 4, outletName: 'Saved' });
    expect(pick.storeId).toBe(4);
    expect(f).not.toHaveBeenCalled();
  });

  it('returns null pick when discovery proves nothing serves the location', async () => {
    vi.stubGlobal('fetch', mockApi([['/store-discovery', jsonRes({
      serviceable: false, outlets: [], unavailableOutlets: [],
    })]]));
    const { pick } = await resolveBrowseOutlet({ storeId: 4, latitude: 1, longitude: 1 });
    expect(pick).toBeNull();
  });
});

describe('locationSyncPatch', () => {
  it('patches outlet identity and learned coordinates', () => {
    const patch = locationSyncPatch(
      { storeId: 9, outletName: 'Old', label: 'HSR', pincode: '560001' },
      { location: { latitude: 12.9, longitude: 77.6 } },
      { storeId: 1, name: 'HSR' },
    );
    expect(patch).toEqual({ storeId: 1, outletName: 'HSR', latitude: 12.9, longitude: 77.6 });
  });

  it('returns null when nothing changed', () => {
    expect(locationSyncPatch(
      { storeId: 1, outletName: 'HSR', latitude: 12.9, longitude: 77.6 },
      { location: { latitude: 12.9, longitude: 77.6 } },
      { storeId: 1, name: 'HSR' },
    )).toBeNull();
  });
});

describe('servingStoreIds', () => {
  it('unions online and unavailable outlets', () => {
    const s = servingStoreIds(serviceableRes(1, {
      unavailableOutlets: [{ storeId: 7, name: 'Off', reason: 'x' }],
    }));
    expect(s.has(1)).toBe(true);
    expect(s.has(2)).toBe(true);
    expect(s.has(7)).toBe(true);
    expect(s.has(9)).toBe(false);
  });
});

describe('firstActiveStore', () => {
  beforeEach(() => { localStorage.clear(); vi.unstubAllGlobals(); });
  afterEach(() => vi.unstubAllGlobals());

  const storesPayload = [
    { id: 1, name: 'Alpha', status: 'ACTIVE', acceptsOrders: false, expectedReopenAt: null },
    { id: 2, name: 'Beta', status: 'ACTIVE', acceptsOrders: true },
    { id: 3, name: 'Gamma', status: 'PAUSED', acceptsOrders: true },
  ];
  it('prefers an online outlet over an offline one', async () => {
    vi.stubGlobal('fetch', vi.fn((u) => {
      const s = String(u);
      if (s.includes('/products')) return jsonRes({ content: [{ id: 1 }], totalElements: 1 });
      if (s.includes('/stores')) return jsonRes(storesPayload);
      return jsonRes({});
    }));
    const out = await firstActiveStore();
    expect(out.storeId).toBe(2);
    expect(out.acceptsOrders).toBe(true);
  });

  it('returns the offline outlet with flags when all outlets are offline', async () => {
    const allOffline = storesPayload.map((s) => ({ ...s, acceptsOrders: false }));
    vi.stubGlobal('fetch', vi.fn((u) => {
      const s = String(u);
      if (s.includes('/products')) return jsonRes({ content: [{ id: 1 }], totalElements: 1 });
      if (s.includes('/stores')) return jsonRes(allOffline);
      return jsonRes({});
    }));
    const out = await firstActiveStore();
    expect(out.storeId).toBe(1); // Alpha — first name-ordered with catalogue
    expect(out.acceptsOrders).toBe(false);
  });

  it('prefers the last-browsed outlet when every outlet is offline', async () => {
    sessionStorage.clear();
    rememberBrowseOutlet(2); // Beta was being browsed before it went offline
    const allOffline = storesPayload.map((s) => ({ ...s, acceptsOrders: false }));
    vi.stubGlobal('fetch', vi.fn((u) => {
      const s = String(u);
      if (s.includes('/products')) return jsonRes({ content: [{ id: 1 }], totalElements: 1 });
      if (s.includes('/stores')) return jsonRes(allOffline);
      return jsonRes({});
    }));
    const out = await firstActiveStore();
    expect(out.storeId).toBe(2); // Beta — last browsed, not alphabetically-first Alpha
    expect(out.acceptsOrders).toBe(false);
  });

  it('rethrows transient catalogue failures', async () => {
    vi.stubGlobal('fetch', vi.fn((u) => {
      const s = String(u);
      if (s.includes('/stores')) return offline();
      return jsonRes({});
    }));
    await expect(firstActiveStore()).rejects.toMatchObject({ code: 'OFFLINE' });
  });
});

describe('outletBlockedReason', () => {
  it('returns null for a healthy outlet', () => {
    expect(outletBlockedReason({ status: 'ACTIVE', acceptsOrders: true })).toBeNull();
    expect(outletBlockedReason(null)).toBeNull();
  });

  it('explains offline, paused and closed outlets', () => {
    expect(outletBlockedReason({ status: 'ACTIVE', acceptsOrders: false }))
      .toMatch(/offline|not accepting orders/i);
    expect(outletBlockedReason({ status: 'PAUSED', acceptsOrders: true })).toMatch(/paused/i);
    expect(outletBlockedReason({ status: 'CLOSED', acceptsOrders: true })).toMatch(/closed/i);
  });

  it('includes expected reopen time when configured', () => {
    const reason = outletBlockedReason({
      status: 'ACTIVE', acceptsOrders: false,
      expectedReopenAt: '2030-01-01T10:00:00Z',
    });
    expect(reason).toContain('Expected back');
  });
});
