# Phase 5 — Admin Dashboard Experience Audit

**Date:** 2026-12-01  
**Scope:** admin-web routes, role-scoped navigation, API contract alignment, and operations workflows for orders, inventory, outlets, payments/refunds, delivery, support, staff, settings, imports, and analytics.  
**Method:** source inspection + focused contract verification + Playwright E2E smoke against an isolated local backend. Full operations E2E and exhaustive responsive screenshot matrix were **not** run.

## Result

- Admin-web unit tests: **PASS** — 17/17 (`api.test.js` 7, `ServiceAreasPanel.test.jsx` 9, `App.test.jsx` 1)
- Admin-web production build: **PASS** — Vite build successful
- Admin-web Playwright E2E smoke: **PASS** — **7/7** chromium tests against isolated `f2c_e2e` backend on `:18082` + preview on `:4174`
- Backend compile: **PASS**
- Full backend suite: **RUNNING** at time of writing; prior run exposed one stale migration-count assertion, now fixed and pending focused rerun

## Workflow audit summary

| Workflow | Evidence | Status |
|---|---|---|
| Auth/session/outlet scope | `auth.jsx` silent refresh, store list load, `isAllOutlet`, Layout outlet selector inspected; login/boot-refresh/logout covered by E2E | PASS code-level + Playwright E2E |
| Dashboard/reports | `/admin/analytics/{sales,orders,inventory}` mapped to `AnalyticsController`; dashboard render/viewport smoke covered by E2E | PASS code-level + Playwright smoke; reports NOT E2E |
| Stores/outlets/service areas/hours | Store admin endpoints and `ServiceAreasPanel` inspected | PASS code-level; E2E NOT RUN |
| Products/categories/imports | Admin catalog + import controller mappings inspected | PASS code-level; E2E NOT RUN |
| Inventory/availability/stock movements | Outlet catalog admin endpoints inspected | PASS code-level; E2E NOT RUN |
| Orders queue/detail/status/items/reject/delivery | Admin order + delivery controller mappings inspected | PASS code-level; E2E NOT RUN |
| Payments/refunds/COD reconciliation | Admin payment controller/service DTOs inspected; refund-channel defect fixed | PASS focused contract; E2E NOT RUN |
| Coupons | Admin coupon controller mapping inspected | PASS code-level; E2E NOT RUN |
| Support tickets | Admin support controller/service inspected; invalid status option fixed | PASS focused contract; E2E NOT RUN |
| Product suggestions | Admin suggestion controller mapping inspected | PASS code-level; E2E NOT RUN |
| Staff & permissions | Staff input/response and store-scoping inspected | PASS code-level; E2E NOT RUN |
| Settings/brand/audit logs | Store settings, brand, audit controller mappings inspected | PASS code-level; E2E NOT RUN |
| Mobile/responsive admin | Layout has desktop sidebar + mobile drawer, outlet selector, connectivity banner; Playwright viewport/drawer/table smoke passes at 320–1440px | PASS Playwright smoke; full screenshot matrix NOT RUN |

## Defects fixed

### ADM-P5-01 — Support queue offered an unsupported ticket status

**Before:** `SupportPage.jsx` included `WAITING_ON_CUSTOMER` in filter/status options, but `TicketService.STATUSES` only allows `OPEN`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`. Selecting it produced a backend 400.

**Fix:** removed `WAITING_ON_CUSTOMER` from the admin status list.

**Evidence:** `TicketService.STATUSES`; admin unit tests/build pass.

### ADM-P5-02 — Refund form sent invalid channel values

**Before:** refund modal defaulted to `ORIGINAL` and offered `WALLET`, but `RefundService` only accepts `GATEWAY`, `UPI`, `BANK`, `STORE_CREDIT`. Submitting the default produced HTTP 400.

**Fix:** default changed to `GATEWAY`; options changed to `GATEWAY` (Original payment method), `UPI`, `BANK`, `STORE_CREDIT`.

**Evidence:** `RefundService.OFFLINE_CHANNELS` + validation; admin unit tests/build pass.

### ADM-P5-03 — Silent refresh left the response body unread on non-OK

**Found by:** admin-web Playwright authenticated shell (same class of defect as customer-web WEB-P4-02).

**Fix:** `tryRefresh()` in `src/lib/api.js` now drains the response text before checking `res.ok`, preserving the existing 429 cooldown and definitive-failure latch.

**Evidence:** admin Playwright `boot issues at most one refresh request` PASS; admin unit tests 17/17 PASS; production build PASS.

### ADM-P5-04 — Admin layout overflowed narrow viewports

**Found by:** admin Playwright viewport sweep (`horizontal overflow at small-mobile`, later products page overflow).

**Fixes:**
- Dashboard grid cards got `min-w-0` so the 420px sales table cannot stretch the card past the viewport.
- Shared `PageHeader` actions wrapper changed from `shrink-0` to `min-w-0 flex-wrap … sm:shrink-0`, allowing action forms to shrink/wrap on mobile while staying compact on desktop.

**Evidence:** admin Playwright `layout fits every target viewport`, `mobile drawer opens, navigates and closes`, and `tables and forms are usable on mobile` PASS.

## Backend regression note

`DatabaseSchemaMigrationTest.flywayAppliedAllMigrations` still expected 22 migrations after `V0023` was added. Updated the assertion to 23. Focused rerun is pending because the clean full suite was already running when the fix was made.

## Remaining Phase 5 gaps

- Admin Playwright E2E smoke has been run: **7/7 PASS** (auth redirect/login, boot refresh, viewport overflow, drawer navigation, mobile table/form usability, logout). Full admin operations E2E (orders/inventory/payments/support mutations through the UI) was **not** run.
- Exhaustive responsive screenshot matrix and accessibility audit were **not** run; Playwright covered key breakpoints and overflow checks only.
- Role-by-role live authorization walkthrough was not run; authorization remains enforced server-side and covered by focused backend tests.
- Live delivery-provider/Razorpay behavior was not exercised.
