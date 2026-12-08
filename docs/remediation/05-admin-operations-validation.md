# 05 — Admin & Outlet Operations Validation

**Date:** 2026-12-07 · **HEAD:** `95f898c`

## Executed this session

| Check | Result |
|---|---|
| `npm test` (vitest) | **20/20 PASS** (api 7, apiCacheInvalidation 3, ServiceAreasPanel 9, App 1) |
| `npm run build` | **PASS** — `dist/assets/index-*.js` 471 kB (135 kB gzip) |
| Playwright E2E via `scripts/e2e.sh` | **7/7 PASS** — unauthenticated redirect, narrow viewport, single refresh on boot, layout at all target viewports, mobile drawer, tables/forms on mobile, logout |

## Coverage reality check

The admin E2E suite is **shell/smoke-level**: it verifies auth gating, responsive layout, navigation, and session handling — it does **not** exercise operational mutations (product create, inventory adjust, order transitions, refunds, staff management, CSV import) through the UI. Those paths are covered at API level by the backend suite (`OrderLifecycleIntegrationTest`, `InventorySchedulerAuditIntegrationTest`, `PaymentDeliveryIntegrationTest`, `CouponsNotificationsSupportAnalyticsIntegrationTest`, `CartMigrationInventoryWishlistIntegrationTest`) and admin-web unit tests, but **no UI-driven operational E2E exists**.

## Verified at API/backend level (114-test suite)

- Order lifecycle: transitions, outlet-scoped admin reject (403 cross-outlet), ownership.
- Inventory: pessimistic locking, reservations, adjustments, audit records, low-stock scheduler.
- Payments/refunds: admin list/reconcile, refund authorization (SUPER_ADMIN/BUSINESS_OWNER only), idempotency.
- Catalogue admin: product/category/variant CRUD, per-outlet availability & prices, image upload (local/S3), CSV import with preview + validation.
- Staff: creation, role assignment, outlet assignment, deactivation; role→nav mapping in `lib/roles.js`.
- Analytics: sales/orders/inventory endpoints with outlet scoping (customer → 403, scoped manager → 403 cross-outlet).
- Service areas: `ServiceAreasPanel` unit-tested (9 tests).

## Outlet isolation

Enforced server-side via `OutletScopeService` (orders, delivery, analytics, catalog, service areas, inventory) — frontend hiding is not the control. Cross-outlet access returns 403 in tests. **Exception:** support tickets and payment/finance reads are global — see docs 03 APR-005 decision pending.

## Defects found this session

None in admin-web code. Gap is **test coverage**, not a defect: recommend adding Playwright operational specs (product create, stock adjust, order processing, refund authz, staff scoping, CSV import) — listed as remaining work, not fabricated as done.

**Status: VERIFIED for build/unit/smoke-E2E; PARTIAL for operational UI E2E (documented gap).**
