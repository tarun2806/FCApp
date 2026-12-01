# Consolidation Log

**Status:** Phase 0 audit only — no source files moved, renamed, consolidated, or deleted.

| Date | Action | Files | Verification | Notes |
|---|---|---|---|---|
| 2026-12-01 | Audit | 530 tracked files | `git ls-files`, `fd`, SHA-256 grouping, basename grouping | See `phase-filename-audit.md` and `duplicate-file-audit.md` |

Phase 1 batch 1 (2026-12-01): renamed 11 backend test classes from phase names to domain names and removed phase labels from their comments.

- `Phase5cIntegrationTest` → `CustomerDiscoveryCatalogIntegrationTest`
- `Phase5dIntegrationTest` → `CartMigrationInventoryWishlistIntegrationTest`
- `Phase5eIntegrationTest` → `OrderLifecycleIntegrationTest`
- `Phase5fIntegrationTest` → `PaymentDeliveryIntegrationTest`
- `Phase5gIntegrationTest` → `CouponsNotificationsSupportAnalyticsIntegrationTest`
- `Phase6aIntegrationTest` → `InventorySchedulerAuditIntegrationTest`
- `Phase6aRateLimitTest` → `OtpRateLimitTest`
- `PhaseConcurrencyIntegrationTest` → `RefreshCheckoutConcurrencyIntegrationTest`
- `PhaseSecAIntegrationTest` → `AuthSecurityIntegrationTest`
- `PhaseTr1IntegrationTest` → `ServiceAreaDiscoveryIntegrationTest`
- `PhaseTr2IntegrationTest` → `OutletStatusDiscoveryIntegrationTest`

Verification: backend `test-compile` PASS; `OtpRateLimitTest` PASS (1/1). No production source, API, schema, or migration changes.

Phase 1 batch 2 (2026-12-01): production-source duplicate audit + order-status contract alignment.

- Audited backend `common` security/rate-limit implementations and frontend/mobile `lib` parallels; no safe cross-app consolidation approved yet.
- Fixed client order-status constants/filters to match backend (`PICKING`, `READY_FOR_DISPATCH`; removed invalid `PREPARING`).
- Fixed customer/mobile order-detail cancel eligibility to backend `PLACED`-only rule.
- Files touched: `apps/customer-web/src/lib/format.js`, `apps/customer-web/src/pages/OrdersPage.jsx`, `apps/customer-web/src/pages/OrderDetailPage.jsx`, `apps/mobile/src/lib/format.js`, `apps/mobile/src/screens/OrdersScreen.js`, `apps/mobile/src/screens/OrderDetailScreen.js`, `apps/admin-web/src/lib/format.js`.
- Verification: customer-web build+unit PASS; admin-web build+unit PASS; mobile unit 5/5 PASS; mobile Android export PASS.

Phase 2 batch 1 (2026-12-01): customer-web consolidation.

- Decision: keep current `src/pages` + `src/lib` + `src/components` structure; feature-folder move deferred because it would be large import churn without a proven duplicate payoff.
- Consolidated duplicated `f2c.pendingPayment` sessionStorage key/parse logic into canonical `apps/customer-web/src/lib/pendingPayment.js` (`savePendingPayment`, `loadPendingPayment`, `clearPendingPayment`).
- Updated `CheckoutPage.jsx` to save via helper and `RazorpayCheckout.jsx` to load/clear via helper; `RazorpayCheckout` remains the single canonical payment component.
- Verification: customer-web `npm run build` PASS; `npm test` 1/1 PASS.

Phase 3 batch 1 (2026-12-01): admin-web consolidation.

- Made `apps/admin-web/src/lib/roles.js` the canonical owner of role constants/helpers: exported `ASSIGNABLE_ROLES`, `ALL_OUTLET_ROLES`, and `isAllOutlet`.
- Removed duplicate `ALL_OUTLET_ROLES`/`isAllOutlet` from `lib/auth.jsx` and updated all imports to `lib/roles.js`.
- Removed duplicate `ASSIGNABLE_ROLES` and local `isAllOutletRoles` from `pages/StaffPage.jsx`; it now uses shared helpers.
- Verification: admin-web `npm run build` PASS; `npm test` 17/17 PASS.

Phase 4 batch 1 (2026-12-01): backend consolidation audit + safe cleanup.

- Confirmed `OutletScopeService` is the canonical outlet-scope helper; idempotency handling is domain-specific (orders/payments/refunds/cart migration/delivery), not duplicated.
- Removed redundant manual refund role check and unused `ApiException`/`ErrorCode` imports from `AdminPaymentController`; method `@PreAuthorize` already enforces `SUPER_ADMIN`/`BUSINESS_OWNER`.
- Deduped repeated `hasRole('BUSINESS_OWNER') or hasRole('BUSINESS_OWNER')` in `AdminOutletCatalogController` and `StoreAdminController`.
- No Java package moves; existing domain packages already match responsibilities.
- Verification: backend `mvn -q -DskipTests compile` PASS; `PaymentDeliveryIntegrationTest` 6/6 PASS.

Phase 5 batch 1 (2026-12-01): mobile consolidation.

- Added canonical `apps/mobile/src/lib/payments.js` with `verifyRazorpayPayment(payment, sdkResponse)` for backend signature verification.
- Updated `CheckoutScreen.js` and `OrderDetailScreen.js` to use the shared verifier; removed duplicated `/payments/razorpay/verify` request bodies.
- Kept platform-specific mobile libs separate (`api`, `auth`, `cart`, `offlineCart`, `checkoutKey`, `razorpay`, `connectivity`, `products`, `storeStatus`, `format`, `ui`); no feature-folder move.
- Verification: mobile `npm test` 5/5 PASS; `npm run export:android` PASS.

Phase 6 (2026-12-01): documentation/configuration cleanup.

- Added required canonical docs under `docs/architecture/`: `repository-structure.md`, `architecture-overview.md`, `customer-web-architecture.md`, `admin-web-architecture.md`, `mobile-architecture.md`, `backend-architecture.md`, `dependency-map.md`, `naming-conventions.md`.
- Existing detailed `system-architecture.md` and `ARCHITECTURE_DECISION_REGISTER.md` retained as authoritative deep references.
- No source/config behavior changes.

Phase 7/8 (2026-12-01): full regression + final cleanup.

- Full backend `mvn -q test`: 183 tests, 0 failures, 0 errors, 0 skipped.
- Protected paths diff empty: no Flyway migration, mobile native, infra, or database-design changes.
- Phase/temp filename and source-content scans clean; `git diff --check` clean.
- Web/mobile build/unit/export checks passed during per-phase batches; Playwright E2E not rerun in this final pass.
