# Admin metric definitions — 2026-12-02

Source: `AnalyticsService.inventory()` → `GET /admin/analytics/inventory`;
DashboardPage renders `stores[]` rows. All queries are outlet-scoped via
`visibleStores()` (SUPER_ADMIN/BUSINESS_OWNER/FINANCE_STAFF unrestricted;
others limited to assigned stores; explicit `storeId` param enforced).

## Definitions (exact)

| Metric | Definition | Source |
|---|---|---|
| `offeredSkus` | `count(store_products where is_offered=true)` **per row** — a product with NULL-variant row + N variant rows counts N+1 | `StoreProductRepository.offeredCounts` |
| `trackedSkus` | inventory rows per store (`store_inventory` count) | `StoreInventoryRepository.stockAggregate` |
| `unitsOnHand` | Σ `quantity_on_hand` | same |
| `unitsReserved` | Σ `quantity_reserved` | same |
| `outOfStockSkus` | inventory rows with `(on_hand - reserved) <= low_stock_threshold` | same |
| `lowStockSkus` | inventory rows with `0 < available <= threshold` (per query split) | same |

## Why offered-SKU rows ≠ distinct products

`store_products` has one row per (store, product, variant) **including** the
NULL-variant product-level row. E.g. Deva showed "6" for 2 products
(2 products × (NULL + 2 variants)). HSR "534" was ~529 products + variant rows.
This is a row count, not a SKU count — documented, not "fixed" to look better.

## Observed values (2026-12-02, post-cleanup)

- HSR: offered rows 528, tracked ~508, out-of-stock ~501, units on hand ~248 —
  consistent with 8 priced/stocked products + ~500 unpriced imported rows at 0.
- Deva: no offers/inventory → **no row emitted** → dashboard shows "—" (accurate;
  a store with zero catalogue has no metrics, not zero metrics).
- Manga (DRAFT): same — "—".
- Zero orders/revenue: `orders`/`sales` aggregates over last-7d window; only 2
  old dev orders exist (outside window) → zeros are correct.

## Treatment notes

- Inactive products: included in offered counts (offer rows exist regardless of
  `products.is_active`); catalogue API marks them INACTIVE.
- Missing prices: not counted anywhere in inventory metrics — price coverage is
  a separate gap (see catalogue-data-quality.md).
- Duplicate mappings: `store_products` unique per (store,product,variant);
  generated `variant_scope` column prevents dup rows.

## Improvement applied / recommended

Dashboard could add distinct-product, priced-count, in-stock-count,
unpriced-count, missing-image-count per outlet. Recommended as a follow-up —
requires extending `stockAggregate`/`offeredCounts` queries; not silently
merged into existing numbers.
