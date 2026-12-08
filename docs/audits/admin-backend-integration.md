# Admin → backend integration trace — 2026-12-02

Method: traced each admin-web `api()` call → controller → service → repository.
All admin routes are authenticated + role/store-scoped (`visibleStores()` /
`@PreAuthorize` outlet checks). Mutations are never cached/queued client-side.

## Product management — PASS (with caveats)

| Op | Path | Backend | Notes |
|---|---|---|---|
| Create | `POST /admin/products` | AdminProductController → CatalogAdminService → ProductRepository | variant rows auto-created; store offer requires separate `/admin/stores/{sid}/products` |
| Edit | `PUT /admin/products/{id}` | same | name/desc/category/unit/is_active persisted |
| Variants | `POST/PUT/DELETE /admin/products/{id}/variants*` | same | unique SKU enforced |
| Images | `POST/DELETE /admin/products/{id}/images*` | ImageStorageService (local/S3) | file validation + `/uploads` handler fixed this cycle |
| Offer at outlet | `PUT /admin/stores/{sid}/products/{pid}/availability` | StoreProductRepository | is_offered flag |
| **Kannada name** | — | **no `name_kn` column on `products`** | **P2 — if admin UI exposes a Kannada-name field it is silently dropped. Verify UI; add column via new Flyway migration only if business requires.** |

## Pricing — PASS

- `PUT /admin/stores/{sid}/variants/{vid}/price` → `store_product_prices`
  (per store+variant); effective price = active price row else base price.
- Validation: positive amount enforced; E2E coupon/quote specs pass.

## Inventory — PASS

- `POST /admin/stores/{sid}/inventory/{iid}/adjustments` → stock_movements +
  store_inventory update in one tx; reservations honored at checkout
  (oversell protection covered by OrderLifecycle/concurrency tests).

## Categories — PASS

- `POST/PUT /admin/categories*` → categories table; display_order supported;
  customer `/categories` + category pages read live (24h client cache — see
  cache doc).

## Outlets — PASS

- `PUT /admin/stores/{sid}/status|hours`, service-areas CRUD, coordinates —
  all persisted; discovery `/store-discovery` reflects ACTIVE+configured only.

## Other admin ops — PASS

- Orders status/items/reject, refunds, payments+transactions, coupons,
  staff, settings, brand, imports preview/apply, analytics, audit-logs,
  support tickets, product-suggestion review, delivery quote/book/cancel,
  COD reconciliation — all mapped to controllers; outlet scoping enforced.

## Persistence integrity

- `@Transactional` on service mutations; FK constraints enforced; unique
  constraints on SKU/variant scope; no evidence of success-without-commit
  paths found. Integration tests (Testcontainers) cover order lifecycle,
  inventory adjustments, concurrency.

## NOT TESTED

- Every single admin endpoint exercised through UI (admin has no dedicated
  E2E suite — covered via API helpers in customer-web Playwright run).
