import { call, expectOk, post, put, get } from './api.js';
import { ADMIN_EMAIL, ADMIN_PASSWORD, API, assertDisposableTarget } from './env.js';

let cachedToken = null;

export async function adminToken() {
  if (cachedToken) return cachedToken;
  const res = await post('/auth/staff/login', { email: ADMIN_EMAIL, password: ADMIN_PASSWORD });
  cachedToken = expectOk(res, 'admin login').accessToken;
  return cachedToken;
}

const admin = {
  get: (p) => get(`/admin${p}`, { token: cachedToken }),
  post: (p, b) => post(`/admin${p}`, b, { token: cachedToken }),
  put: (p, b) => put(`/admin${p}`, b, { token: cachedToken }),
  del: (p) => call(`/admin${p}`, { method: 'DELETE', token: cachedToken }),
};

export async function adminApi() {
  await adminToken();
  return admin;
}

let categoryCache = null;
async function categoryIdFor(a, slug) {
  if (!categoryCache) {
    const res = await a.get('/categories?all=true');
    const list = res.json || [];
    categoryCache = new Map(list.map((c) => [c.slug, c.id]));
  }
  const id = categoryCache.get(slug);
  if (!id) throw new Error(`E2E category not found: ${slug}`);
  return id;
}

// ---------- fixture seed ----------

const STORES = {
  A: 1, // HSR Layout
  B: 2, // Devarachikkanahalli
  INACTIVE: 3, // Mangammanapalya (stays DRAFT)
};

const AREA_A = { name: 'E2E HSR', pincode: '560102', latitude: 12.9116, longitude: 77.6474, radiusKm: 5, active: true };
const AREA_B = { name: 'E2E Deva', pincode: '560067', latitude: 12.9352, longitude: 77.7050, radiusKm: 5, active: true };

// Coordinate discovery matches the STORE's lat/lng + delivery_radius_km setting
// (service-area rows are the pincode path). Stores must carry coordinates.
const STORE_GEO = {
  [STORES.A]: { code: 'OUT-001', name: 'HSR Layout', area: 'HSR Layout', city: 'Bengaluru', state: 'Karnataka',
    latitude: 12.9116, longitude: 77.6474, deliveryRadiusKm: 5, pincode: '560102' },
  [STORES.B]: { code: 'OUT-002', name: 'Devarachikkanahalli', area: 'Devarachikkanahalli', city: 'Bengaluru', state: 'Karnataka',
    latitude: 12.9352, longitude: 77.7050, deliveryRadiusKm: 5, pincode: '560067' },
};

async function ensureStoreStatus(a, storeId, status) {
  await a.put(`/stores/${storeId}/status`, { status, acceptingOrders: status === 'ACTIVE' });
}

async function ensureStoreGeo(a, storeId) {
  // Coordinates only drive discovery once manually confirmed via the
  // map-picker endpoint — profile updates keep them provisional.
  const g = STORE_GEO[storeId];
  const res = await a.put(`/stores/${storeId}/location`, { latitude: g.latitude, longitude: g.longitude });
  expectOk(res, `store geo ${storeId}`);
}

async function ensureServiceArea(a, storeId, area) {
  const existing = await a.get(`/stores/${storeId}/service-areas?pincode=${area.pincode}`);
  const list = existing.json || [];
  if (list.some((x) => x.pincode === area.pincode)) return;
  const res = await a.post(`/stores/${storeId}/service-areas`, area);
  expectOk(res, `service area ${storeId}/${area.pincode}`);
}

async function findOrCreateProduct(a, input) {
  const list = await a.get(`/products?q=${encodeURIComponent(input.sku)}&size=20`);
  const found = (list.json?.content || []).find((p) => p.sku === input.sku);
  if (found) return found.id;
  const res = await a.post('/products', input);
  return expectOk(res, `create product ${input.sku}`).id;
}

async function findOrCreateVariant(a, productId, input) {
  const detail = await a.get(`/products/${productId}`);
  const variants = detail.json?.variants || detail.json?.product?.variants || [];
  const found = variants.find((v) => v.sku === input.sku);
  if (found) return found.id;
  const res = await a.post(`/products/${productId}/variants`, input);
  return expectOk(res, `create variant ${input.sku}`).id;
}

async function ensureOffered(a, storeId, productId) {
  await a.put(`/stores/${storeId}/products/${productId}/availability`, { available: true });
}

async function setVariantPrice(a, storeId, variantId, price, mrp) {
  await a.put(`/stores/${storeId}/variants/${variantId}/price`, { sellingPrice: price, mrp });
}

async function inventoryIdFor(a, storeId, productId, variantId) {
  for (let page = 0; page < 20; page++) {
    const res = await a.get(`/stores/${storeId}/inventory?size=500&page=${page}`);
    const rows = res.json?.content || [];
    const row = rows.find((r) => r.productId === productId && (r.variantId ?? null) === (variantId ?? null));
    if (row) return row.id;
    if (!res.json || res.json.last || rows.length === 0) break;
  }
  throw new Error(`no inventory row store=${storeId} product=${productId} variant=${variantId}`);
}

async function adjustStock(a, storeId, productId, variantId, qty) {
  const invId = await inventoryIdFor(a, storeId, productId, variantId);
  const res = await a.post(`/stores/${storeId}/inventory/${invId}/adjustments`,
    { type: 'RECEIPT', quantityDelta: qty, reason: 'E2E seed stock' });
  expectOk(res, `adjust stock ${productId}/${variantId}`);
}

async function findOrCreateCoupon(a, input) {
  const res = await a.get('/coupons?size=100');
  const found = (res.json?.content || res.json || []).find?.((c) => c.code === input.code);
  if (found) return found.id;
  const created = await a.post('/coupons', input);
  return expectOk(created, `coupon ${input.code}`).id;
}

/**
 * Idempotent fixture seed. Returns the manifest consumed by tests.
 */
export async function seedFixtures() {
  await assertDisposableTarget();
  const a = await adminApi();

  await ensureStoreStatus(a, STORES.A, 'ACTIVE');
  await ensureStoreStatus(a, STORES.B, 'ACTIVE');
  await ensureStoreGeo(a, STORES.A);
  await ensureStoreGeo(a, STORES.B);
  await ensureServiceArea(a, STORES.A, AREA_A);
  await ensureServiceArea(a, STORES.B, AREA_B);

  const manifest = { stores: STORES, areas: { A: AREA_A, B: AREA_B }, products: {}, coupons: {} };

  // P1: SHARED multi-variant, offered at both outlets, different prices.
  const tomato = await findOrCreateProduct(a, {
    categoryId: await categoryIdFor(a, 'vegetables'), sku: 'E2E-TOMATO', name: 'E2E Tomato', description: 'E2E fixture',
    baseUnit: 'KG', stockTracking: 'SHARED', active: true,
  });
  const tomatoV1 = await findOrCreateVariant(a, tomato, {
    sku: 'E2E-TOMATO-250G', name: '250 g', unit: 'G', unitQuantity: 0.25, baseUnitQuantity: 0.25, sortOrder: 1, active: true,
  });
  const tomatoV2 = await findOrCreateVariant(a, tomato, {
    sku: 'E2E-TOMATO-1KG', name: '1 kg', unit: 'KG', unitQuantity: 1, baseUnitQuantity: 1, sortOrder: 2, active: true,
  });
  manifest.products.tomato = { id: tomato, variants: { '250g': tomatoV1, '1kg': tomatoV2 } };
  for (const sid of [STORES.A, STORES.B]) {
    await ensureOffered(a, sid, tomato);
    await setVariantPrice(a, sid, tomatoV1, sid === STORES.A ? 12 : 15, sid === STORES.A ? 18 : 22);
    await setVariantPrice(a, sid, tomatoV2, sid === STORES.A ? 40 : 45, sid === STORES.A ? 55 : 60);
    await adjustStock(a, sid, tomato, null, sid === STORES.A ? 100 : 50); // SHARED -> NULL pool (kg)
  }

  // P2: PER_VARIANT product, both outlets.
  const rice = await findOrCreateProduct(a, {
    categoryId: await categoryIdFor(a, 'masala-items'), sku: 'E2E-RICE', name: 'E2E Rice', description: 'E2E fixture',
    baseUnit: 'KG', stockTracking: 'PER_VARIANT', active: true,
  });
  const riceV1 = await findOrCreateVariant(a, rice, {
    sku: 'E2E-RICE-1KG', name: '1 kg', unit: 'KG', unitQuantity: 1, baseUnitQuantity: 1, sortOrder: 1, active: true,
  });
  const riceV2 = await findOrCreateVariant(a, rice, {
    sku: 'E2E-RICE-5KG', name: '5 kg', unit: 'KG', unitQuantity: 5, baseUnitQuantity: 5, sortOrder: 2, active: true,
  });
  manifest.products.rice = { id: rice, variants: { '1kg': riceV1, '5kg': riceV2 } };
  for (const sid of [STORES.A, STORES.B]) {
    await ensureOffered(a, sid, rice);
    await setVariantPrice(a, sid, riceV1, 60, 75);
    await setVariantPrice(a, sid, riceV2, 280, 340);
    await adjustStock(a, sid, rice, riceV1, 30);
    await adjustStock(a, sid, rice, riceV2, 10);
  }

  // P3: low stock (SHARED pool of 2 kg -> 8x 250g units).
  const spinach = await findOrCreateProduct(a, {
    categoryId: await categoryIdFor(a, 'vegetables'), sku: 'E2E-SPINACH', name: 'E2E Spinach', description: 'E2E fixture',
    baseUnit: 'KG', stockTracking: 'SHARED', active: true,
  });
  const spinachV1 = await findOrCreateVariant(a, spinach, {
    sku: 'E2E-SPINACH-250G', name: '250 g', unit: 'G', unitQuantity: 0.25, baseUnitQuantity: 0.25, sortOrder: 1, active: true,
  });
  manifest.products.spinach = { id: spinach, variants: { '250g': spinachV1 } };
  await ensureOffered(a, STORES.A, spinach);
  await setVariantPrice(a, STORES.A, spinachV1, 20, 28);
  await adjustStock(a, STORES.A, spinach, null, 2);

  // P4: out of stock but offered -> must remain visible as OUT_OF_STOCK.
  const broccoli = await findOrCreateProduct(a, {
    categoryId: await categoryIdFor(a, 'vegetables'), sku: 'E2E-BROCCOLI', name: 'E2E Broccoli', description: 'E2E fixture',
    baseUnit: 'PIECE', stockTracking: 'SHARED', active: true,
  });
  const broccoliV1 = await findOrCreateVariant(a, broccoli, {
    sku: 'E2E-BROCCOLI-1PC', name: '1 pc', unit: 'PIECE', unitQuantity: 1, baseUnitQuantity: 1, sortOrder: 1, active: true,
  });
  manifest.products.broccoli = { id: broccoli, variants: { '1pc': broccoliV1 } };
  await ensureOffered(a, STORES.A, broccoli);
  await setVariantPrice(a, STORES.A, broccoliV1, 35, 45);
  // stock left at 0

  // P5: offered only at outlet A (not B) -> appears in B's "unavailable" migration list.
  const mango = await findOrCreateProduct(a, {
    categoryId: await categoryIdFor(a, 'fruits'), sku: 'E2E-MANGO', name: 'E2E Mango', description: 'E2E fixture',
    baseUnit: 'KG', stockTracking: 'SHARED', active: true,
  });
  const mangoV1 = await findOrCreateVariant(a, mango, {
    sku: 'E2E-MANGO-1KG', name: '1 kg', unit: 'KG', unitQuantity: 1, baseUnitQuantity: 1, sortOrder: 1, active: true,
  });
  manifest.products.mango = { id: mango, variants: { '1kg': mangoV1 } };
  await ensureOffered(a, STORES.A, mango);
  await setVariantPrice(a, STORES.A, mangoV1, 60, 85);
  await adjustStock(a, STORES.A, mango, null, 20);

  // P6: inactive product -> must be excluded everywhere.
  const disabled = await findOrCreateProduct(a, {
    categoryId: await categoryIdFor(a, 'vegetables'), sku: 'E2E-DISABLED', name: 'E2E Disabled', description: 'E2E fixture',
    baseUnit: 'KG', stockTracking: 'SHARED', active: false,
  });
  manifest.products.disabled = { id: disabled };

  // Coupons
  manifest.coupons.valid = await findOrCreateCoupon(a, {
    code: 'E2E10', description: 'E2E 10% off', discountType: 'PERCENT', discountValue: 10,
    minOrderValue: 100, isActive: true,
  });
  manifest.coupons.expired = await findOrCreateCoupon(a, {
    code: 'E2EOLD', description: 'E2E expired', discountType: 'PERCENT', discountValue: 50,
    isActive: true, endsAt: '2020-01-01T00:00:00Z',
  });

  return manifest;
}
