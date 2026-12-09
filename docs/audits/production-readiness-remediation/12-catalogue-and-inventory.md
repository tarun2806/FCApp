# Catalogue & Inventory Integrity

## Business rules verified in code

- Products/variants/categories/prices are admin-managed via
  `AdminCatalogController` + `AdminOutletCatalogController` — no auto
  activation: `store_products` offer rows + `store_product_prices` are
  explicit per-outlet decisions; `V0010` seeds only launch outlets.
- `DevCatalogueSeeder` is `@Profile("dev")` only — synthetic stock/images
  can never reach staging/prod; **now also skipped when `f2c.env-label=e2e`**
  so E2E fixtures aren't buried (fixes 3 Playwright failures).
- Checkout (`CheckoutService`) rejects `NOT_OFFERED`/`INACTIVE` items,
  enforces stock (`availableQty`), requires ACTIVE store + valid delivery
  slot, validates coupon active — unavailable products cannot be purchased.
- Order items persist name/sku/price snapshots at checkout; admin item edits
  only touch packedQuantity/fulfilmentStatus — history immutable.
- Stock: reserve at checkout → release on cancel/reject (ACTIVE only,
  exactly once) → consume on DELIVERED; adjustments write stock-movement
  ledger rows (`adjustments_updateStock_andWriteLedger` test).

## Migration-seeded catalogue state

V0010: 5 launch categories, 3 stores (2 ACTIVE + 1 DRAFT), 4 inactive
delivery providers, pincode service areas + 5km radii. Later migrations add
categories → 18 total (asserted by `DatabaseSchemaMigrationTest`).

## Tests

`CataloguePricingIntegrationTest`, `CustomerDiscoveryCatalogIntegrationTest`
(12/12), `CartMigrationInventoryWishlistIntegrationTest` (incl. outlet-scope
enforcement), `OrderLifecycleIntegrationTest` (9/9) — all green.
