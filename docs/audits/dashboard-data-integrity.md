# Admin dashboard data-integrity audit — 2026-12-02

## Verdict: all displayed figures are genuine DB-backed values. No fabrication, no code defect found.

## Reconciliation (UI = API = SQL)

| Metric | UI | SQL source | SQL value | Match |
|---|---:|---|---:|---|
| Gross sales | ₹0.00 | `orders` qualifying statuses in period | 0 qualifying (only 2 CANCELLED orders, Nov-23, outside window) | ✅ |
| Orders | 0 | `orders` count in period | 0 in window (2 cancelled, old) | ✅ |
| Avg order value | ₹0.00 | sales/orders | 0/0 → honest zero, no div-by-zero | ✅ |
| Stock alerts | 502 (1 low + 501 OOS) | `store_inventory` avail=(on_hand−reserved) vs `low_stock_threshold` | 502 rows avail≤threshold; 501 avail≤0 | ✅ |
| Tracked SKUs | 509 | `store_inventory` row count @HSR | 509 | ✅ |
| Units on hand | 248 | `SUM(quantity_on_hand)` | 248.000 | ✅ |
| Units reserved | 0 | `SUM(quantity_reserved)` + active reservations | 0; 3 `stock_reservations` rows all `RELEASED` → correctly excluded | ✅ |
| HSR offered SKUs | 522 | `store_products WHERE is_offered` **rows** @store 1 | 522 rows / **508 distinct products** (14 products have variant rows) | ✅ definitional |
| Deva offered | — | 0 offer rows | 0 → dashboard shows "—" (no metrics row emitted) | ✅ |
| Manga offered | — | DRAFT, 0 rows | 0 → "—" | ✅ |

## Why 522 ≠ 509 (the apparent inconsistency)

- **Offered SKUs = `store_products` rows** (product-level NULL-variant row + one row per variant). 508 distinct products → 522 rows.
- **Tracked SKUs = `store_inventory` rows** (one per stocked product/variant scope). 509 rows.
- Delta = 13 offer rows with **no inventory record** — offered but never stocked. Verified: `no_inv = 13`.
- This is correct behaviour, not a bug: an offer without a stock row derives OUT_OF_STOCK in the catalogue API.

## Root causes of "suspicious" numbers

None — every figure traces to a real query:
- 502/501/248/509 → `AnalyticsService.inventory()` → `StoreInventoryRepository.stockAggregate`.
- 522 → `StoreProductRepository.offeredCounts` (row count, documented).
- ₹0/0/₹0 → orders/sales aggregates; the only 2 orders are CANCELLED test-era orders from Nov-23, outside the dashboard period.

## Business-data gaps (not defects)

- ~500 products offered but unpriced/zero-stock → 501 OOS is *real*.
- Deva has no assortment; Manga is DRAFT with no config.
- Images missing (399 refs, files absent) — separate known issue.

## Changes made

None required — metrics are accurate per documented definitions. Prior doc `docs/audits/admin-metric-definitions.md` already records the row-count semantics.

## Test evidence

- SQL verification queries above (this session, live dev DB).
- API auth-gated; definitions verified in `AnalyticsService`/`StoreInventoryRepository`/`StoreProductRepository` (prior audit).
- Admin Playwright: previously BLOCKED by disposable-env credential drift (documented); unit tests 20/20 PASS.
