# Duplicate File / Implementation Audit — Phase 0

**Date:** 2026-12-01  
**Method:** SHA-256 identical-file grouping, basename grouping, and manual responsibility review. No source changes made.

## Inventory

- Tracked files inspected: **530**
- Directories inspected: **153**
- Applications: `apps/customer-web`, `apps/admin-web`, `apps/mobile`, `backend`
- Build/test baseline: backend `mvn -q test` 113 tests / 0 failures / 0 errors; customer build+unit+Playwright 31/31; admin build+unit+Playwright 7/7; mobile Expo Doctor 20/20, unit 5/5, Android JS export pass.

## Identical file groups

| Group | Files | Responsibility | Decision |
|---|---|---|---|
| DG-01 | `apps/admin-web/public/favicon.ico`, `apps/customer-web/public/favicon.ico` | static favicon | Keep per-app; no shared asset package yet |
| DG-02 | `apps/admin-web/src/app/App.jsx`, `apps/customer-web/src/app/App.jsx` | router/error-boundary shell | Keep per-app; identical scaffold but imports app-specific router/components |
| DG-03 | `apps/admin-web/src/constants/config.js`, `apps/customer-web/src/constants/config.js` | app name/API base env config | Keep per-app; mobile has its own config |
| DG-04 | `apps/admin-web/src/main.jsx`, `apps/customer-web/src/main.jsx` | Vite entry | Keep per-app |
| DG-05 | `apps/admin-web/tests/setup.js`, `apps/customer-web/tests/setup.js` | jsdom/Node test shims | Candidate for future shared test setup only if a workspace package is introduced; not worth migration now |

## Same-name / similar implementations

These are **parallel platform implementations**, not proven duplicates. They should remain separate unless a later equivalence review proves shared logic is safe.

| Area | Files | Notes |
|---|---|---|
| API client | `apps/{customer-web,admin-web,mobile}/src/lib/api.js`, `apps/customer-web/e2e/helpers/api.js` | App-specific auth/cache/offline behavior; e2e helper is test-only |
| Auth context | `apps/{customer-web,admin-web,mobile}/src/lib/auth.jsx` | Customer OTP vs staff password vs mobile SecureStore flows differ |
| Connectivity | `apps/{customer-web,admin-web,mobile}/src/lib/connectivity.js`, `ConnectivityBanner` | Similar UX, platform-specific implementation |
| Formatting | `apps/{customer-web,admin-web,mobile}/src/lib/format.js` | Likely similar currency/date helpers; candidate for review, not automatic merge |
| Cart/offline | `apps/customer-web/src/lib/{cart,offlineCart,products,storeStatus}.js` + mobile equivalents | Customer/mobile share domain concepts; admin intentionally lacks customer cart |
| UI primitives | `apps/{customer-web,admin-web,mobile}/src/components/ui.jsx` | Different design systems/needs; do not force one component system |
| Pages with same names | `CategoriesPage`, `LoginPage`, `OrderDetailPage`, `OrdersPage`, `ProductsPage`, `SupportPage` across customer/admin | Same route names, different role/domain behavior |

## Backend duplicate review

- No identical Java source duplicates found.
- `ConcurrencyIntegrationTest.java` overlaps `RefreshCheckoutConcurrencyIntegrationTest.java`, but is **retained intentionally for now**: it runs with `f2c.security.refresh-rotation-grace=0s`, while the renamed class covers default grace plus sequential grace-replay. Revisit consolidation only after an explicit equivalence/config review.
- `backend/src/test/java/com/farmers2customers/probe/ProbeController.java` exists under test sources; classify before any cleanup, do not delete without tracing usage.

## Production-source audit — Phase 1 continued

- Backend `common` package reviewed: `LocalRateLimiter`/`RedisRateLimiter` and `LocalLoginThrottle`/`RedisLoginThrottle` are intentional local/Redis implementations behind shared interfaces, not duplicates. `SecurityConfig`, `WebConfig`, and `GlobalExceptionHandler` are single canonical implementations.
- No duplicate Java basenames found in `backend/src/main/java`.
- Frontend/mobile `lib` files with similar names (`api`, `auth`, `cart`, `offlineCart`, `format`, `connectivity`, `products`, `storeStatus`, `ui`) are platform-specific implementations with different auth/storage/offline behavior; keep separate unless a later equivalence review proves safe sharing.
- Unused-file heuristic: customer-web/admin-web `src` trees reported **0** unreferenced candidates. Mobile heuristic was invalid due Expo entry/alias; manual import review shows `index.js → src/app/App.js → RootNavigator → screens/lib/components` reaches all mobile `src` files.
- **Defect fixed:** client order-status constants used `PREPARING` and omitted `READY_FOR_DISPATCH`, while backend `Order.Status` is `PLACED, CONFIRMED, PICKING, PACKED, READY_FOR_DISPATCH, OUT_FOR_DELIVERY, DELIVERED, CANCELLED, FAILED`. Customer-web/mobile/admin format constants and order filters were aligned; customer/mobile cancel UI now matches backend `PLACED`-only cancellation.

## Customer-web consolidation — Phase 2 batch 1

- `RazorpayCheckout.jsx` is the single canonical payment component; `CheckoutPage` stashes pending payment and `OrderConfirmedPage`/`OrderDetailPage` render recovery through it.
- Duplicated pending-payment sessionStorage key/JSON logic was consolidated into `src/lib/pendingPayment.js`.
- Feature-folder reorganization (`src/features/*`) was evaluated and deferred: current `pages` = route components, `lib` = shared infrastructure/hooks, `components` = shared UI already matches the app’s conventions and has no unreferenced files.

## Admin-web consolidation — Phase 3 batch 1

- `lib/roles.js` is now the single canonical source for assignable roles, all-outlet roles, and `isAllOutlet`.
- `lib/auth.jsx` is session/auth only; it no longer exports role permission helpers.
- `StaffPage.jsx` no longer keeps a local assignable-role list or local `isAllOutletRoles`.
- Other admin `lib` modules (`api`, `connectivity`, `format`, `toast`, `ui`) are single canonical implementations; no feature-folder move approved.

## Backend consolidation — Phase 4 batch 1

- `OutletScopeService` is the single canonical outlet-scope implementation (`isAllOutlet`, `storeIdsForUser`, `hasAccess`).
- Idempotency is intentionally domain-specific per aggregate (`orders.idempotency_key`, `payments`, `refunds`, cart migration, delivery booking); not consolidated into a generic helper because replay semantics differ.
- Removed dead duplicate authorization in `AdminPaymentController` and redundant repeated role literals in `@PreAuthorize` strings.
- `ProfileAssembler.storeIds` is profile-specific (all-outlet roles need all store IDs); not a duplicate of `OutletScopeService`.
- No package reorganization needed; backend is already organized by domain.

## Mobile consolidation — Phase 5 batch 1

- `lib/payments.js` is now the single canonical Razorpay backend-verification helper; `CheckoutScreen` and `OrderDetailScreen` no longer duplicate the `/payments/razorpay/verify` request body.
- `lib/razorpay.js` remains the native SDK wrapper only; `lib/checkoutKey.js` remains the persisted checkout-attempt idempotency helper.
- Mobile `lib`/`screens`/`components` parallels with web are platform-specific (SecureStore, AsyncStorage, React Navigation, native Razorpay); kept separate.

## Consolidation decisions for Phase 0

- No production source consolidation approved yet.
- Safe first batch: rename the 11 phase-named backend **test** classes to domain names; no API/schema/business changes.
- Defer cross-app shared packages; current apps are separate deployables with different auth/offline requirements.
