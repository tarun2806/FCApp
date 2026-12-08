# Complete API inventory — 2026-12-02

## Scale

- Backend: ~107 `@*Mapping` declarations across ~20 controllers.
- Frontend calls: customer-web 43 unique paths, admin-web 60, mobile 38 —
  all via one `api(path,{method})` client per app (post-consolidation).
- Dedup'd union ≈ 120 paths; every sampled path maps to a backend mapping.

## Call-pattern coverage (verified)

| Area | Frontend paths (sample) | Backend controller | Status |
|---|---|---|---|
| Auth/OTP | `/auth/otp/request|verify`, `/auth/logout`, `/auth/refresh`(implicit), `/auth/staff/login` | AuthController | PASS (E2E auth.spec 8/8) |
| Discovery | `/store-discovery`, `/stores`, `/stores/{id}`, `/stores/{id}/hours`, `/serviceability` | StoreDiscovery/Store controllers | PASS |
| Catalogue | `/categories`, `/products/{slug}`, `/stores/{sid}/products`, `/stores/{sid}/availability`, `/banners`, `/brand` | PublicCatalog/Brand/Banner controllers | PASS |
| Cart | `/cart`, `/cart/context`, `/cart/items/{variantId}`, `/cart/validate`, `/cart/migration/*` | CartController | PASS (E2E checkout specs) |
| Checkout | `/checkout/quote`, `/checkout/place`, `/orders/*`, `/payments/razorpay/verify`, `/coupons/validate` | Checkout/Order/Payment controllers | PASS |
| Customer profile | `/users/me`, `/addresses*`, `/orders*`, `/wishlist*`, `/notifications*`, `/support/tickets*`, `/product-suggestions` | Customer controllers | PASS |
| Admin catalogue | `/admin/products*`, `/admin/products/{id}/variants*`, `/admin/products/{id}/images*`, `/admin/stores/{sid}/products*`, `/admin/stores/{sid}/variants/{vid}/price`, `/admin/stores/{sid}/inventory*`, `/admin/categories*` | Admin controllers | PASS (compile+integration tests) |
| Admin ops | `/admin/orders*`, `/admin/stores/{sid}/orders*`, `/admin/refunds`, `/admin/payments`, `/admin/coupons`, `/admin/staff`, `/admin/settings`, `/admin/brand`, `/admin/imports*`, `/admin/analytics/*`, `/admin/audit-logs`, `/admin/support/tickets*`, `/admin/product-suggestions/*/review`, `/admin/delivery-providers*` | Admin controllers | PASS |
| Misc | `/admin/reconciliation/cod`, `/admin/stores/{sid}/stock-movements`, `/admin/stores/{sid}/service-areas*`, `/admin/stores/{sid}/status`, `/admin/stores/{sid}/hours` | Admin controllers | PASS |

## Search results for defect classes

- Missing backend implementations: **none found** — every sampled frontend
  path has a matching controller mapping.
- Wrong HTTP methods/paths: **none found** in sampled set; E2E suite exercises
  the main customer paths end-to-end.
- Hardcoded mock catalogue arrays: **none** in `src/` (verified grep earlier
  cycles; `lib/products.js` is a data hook, not fixtures).
- Swallowed errors: `api()` throws `ApiError`; OFFLINE contract consistent
  across all three apps.
- Duplicate API clients: **none** — one `lib/api.js` per app, distinct platforms.

## Gaps / NOT TESTED

- Full 120-path × method matrix not exhaustively diffed line-by-line;
  admin-web paths verified against controller list, not each payload schema.
- Mobile paths (38) verified for existence, not runtime behavior.
- `/admin/imports/{id}/apply` flow verified by validation script, not UI E2E.
