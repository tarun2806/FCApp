# 14 — Performance & Capacity

## Static analysis findings (no load test run — see caveats)

- **N+1 already addressed** in hot list paths (`OrderService.list/summaries`
  batch store names, item counts, payments, delivery statuses — REL-05).
- Public catalogue reads: `OutletCatalogService.viewFor` per cart line at
  checkout — bounded by cart size; product listing pages use Spring Data
  pagination + capped page size.
- **Potential N+1:** `CheckoutService.compute()` calls `viewFor` per cart item
  plus per-item `productRepository`/`variantRepository`/`taxClassRepository`
  finds — acceptable for typical carts (<50 lines); flag if carts grow.
- `InventoryService.reserve()` re-fetches variant+product per line — same
  note.
- `OrderService.detailOf` does ~8 queries per order — fine for detail view.
- `reorder()` per-item `viewFor` — bounded.

## Missing measurement (Phase 14 requirement)

No load test exists. Before capacity claims, measure:
- `GET /catalog/products` (public, cached?) — check if catalogue GETs have
  any cache; likely none → DB hit per request. Consider Caffeine short-TTL
  for public catalogue (products change rarely) — candidate improvement.
- Checkout place under concurrent reservations (ConcurrencyIntegrationTest
  covers correctness, not throughput).
- Admin dashboard aggregate queries (`AnalyticsController`) — heaviest
  reads; verify indexes on `orders.placed_at`, `order_items.order_id`.

## Cheap wins (prioritized, no infra)

1. Caffeine cache for public catalogue/category reads (10-min TTL,
   invalidate on admin catalog mutation) — biggest read-path win.
2. Index verification via EXPLAIN on `orders(store_id,status,placed_at)`
   and `stock_reservations(status,expires_at)` — add migration ONLY if
   EXPLAIN shows scans.
3. `stock_movements`/`audit_log`/`webhook_events` retention jobs (DB2/DB3).

## Not done

- No JMH/microbench, no k6/Gatling suite, no JVM heap/GC baseline.
  Recommend a lightweight k6 script against the dev stack for the 5 hottest
  endpoints before release sign-off.
