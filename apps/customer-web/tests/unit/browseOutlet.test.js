import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { discoverStore, firstActiveStore } from '../../src/lib/browseOutlet.js';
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

describe('discoverStore', () => {
  beforeEach(() => { localStorage.clear(); vi.unstubAllGlobals(); });
  afterEach(() => vi.unstubAllGlobals());

  it('returns the recommended outlet for a serviceable location', async () => {
    vi.stubGlobal('fetch', mockApi([
      ['/store-discovery', jsonRes({
        serviceable: true, recommendedStoreId: 2,
        outlets: [
          { storeId: 1, name: 'HSR' },
          { storeId: 2, name: 'Deva', recommended: true },
        ],
      })],
    ]));
    const out = await discoverStore({ latitude: 12.9, longitude: 77.6 });
    expect(out.storeId).toBe(2);
    expect(out.name).toBe('Deva');
  });

  it('returns null when the location is genuinely not serviceable', async () => {
    vi.stubGlobal('fetch', mockApi([
      ['/store-discovery', jsonRes({ serviceable: false, outlets: [] })],
    ]));
    await expect(discoverStore({ latitude: 1, longitude: 1 })).resolves.toBeNull();
  });

  it('rethrows transient failures instead of faking "no outlet"', async () => {
    vi.stubGlobal('fetch', mockApi([['/store-discovery', offline]]));
    await expect(discoverStore({ latitude: 12.9, longitude: 77.6 }))
      .rejects.toMatchObject({ code: 'OFFLINE' });
  });

  it('returns null without coords (no API call)', async () => {
    const f = mockApi([]);
    vi.stubGlobal('fetch', f);
    await expect(discoverStore(null)).resolves.toBeNull();
    await expect(discoverStore({ label: 'HSR' })).resolves.toBeNull();
    expect(f).not.toHaveBeenCalled();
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
