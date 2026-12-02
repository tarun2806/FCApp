# Outlet configuration report — 2026-12-01 (dev DB `f2c`)

Business review required before any activation. No outlets were changed.

## OUT-001 HSR Layout (store_id=1) — ACTIVE, accepts_orders=1

| Item | State |
|---|---|
| Coordinates | 12.9116, 77.6474 · pincode 560102 |
| Service areas | 1 active (560102, radius 5 km) |
| Operating hours | **none configured** (0 rows) |
| Holidays | none |
| Settings | delivery_fee=25, delivery_radius_km=5, min_order_value=0 |
| Assortment | 528 offered rows / 508 distinct products; only 8 priced+stocked (7 IN_STOCK, 1 LOW_STOCK); ~500 unpriced/unstocked catalogue-master rows |
| Catalog | real catalogue present but sellable subset is tiny until pricing import completes |

## OUT-002 Devarachikkanahalli (store_id=2) — ACTIVE, accepts_orders=1

| Item | State |
|---|---|
| Coordinates | 12.9352, 77.7050 · pincode 560067 |
| Service areas | 1 active (560067, radius 5 km) |
| Operating hours | **none configured** |
| Holidays | none |
| Settings | delivery_radius_km=5 only — **missing delivery_fee, min_order_value** |
| Assortment | **0 products** after E2E cleanup; no prices, no inventory |
| Catalog | empty — needs full assortment + pricing decision |

## OUT-003 Mangammanapalya (store_id=3) — DRAFT, accepts_orders=0

| Item | State |
|---|---|
| Coordinates | **none** (lat/lng NULL) |
| Pincode / address | **none** |
| Service areas | none |
| Operating hours | none |
| Settings | none |
| Assortment | none |

Admin dashboard shows "—" for this outlet because `AnalyticsService.inventory()`
emits rows only for stores with offers or inventory — accurate, not a bug.

## Cross-outlet gaps needing business input

1. Operating hours for outlets 1 & 2 (store is undiscoverable/closed without them per UI hints).
2. delivery_fee + min_order_value for outlet 2.
3. Full price/stock data per outlet (see `docs/database/import-templates/`).
4. Outlet 3: coordinates, address, service area, hours, assortment — then activation approval.
5. Whether the 500-product master catalogue should be offered at outlets 2/3.
