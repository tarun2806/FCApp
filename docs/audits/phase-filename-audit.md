# Phase Filename Audit — Phase 0

**Date:** 2026-12-01  
**Scope:** filenames containing development-phase/temp markers across tracked files.  
**Method:** `git ls-files`, `fd` filename regex, content grep for `Phase[0-9]|Group[0-9]|Sprint|FinalUpdated|CopyOf|Temp|Old|New|Backup`, and manual classification.

## Result

- Production source filenames with phase markers: **0**
- Test filenames with phase markers: **0** after Phase 1 rename (**11 renamed** on 2026-12-01)
- Migration filenames with phase markers: **0** (migration names are versioned and immutable)
- Docs/scripts/config filenames with phase markers: **0**

Content matches for `New/Old/Temp/Phase` were reviewed as false positives or domain terms (e.g. cart migration, token lifecycle); they are not filename cleanup targets.

## Phase-named test files and proposed domain names

| Current file | Coverage observed | Proposed canonical name |
|---|---|---|
| `Phase5cIntegrationTest.java` | profile/me, addresses, discovery, admin store lifecycle, categories/products, outlet staff scope | `CustomerDiscoveryCatalogIntegrationTest.java` |
| `Phase5dIntegrationTest.java` | cart, cart migration, stock adjustments, wishlist | `CartMigrationInventoryWishlistIntegrationTest.java` |
| `Phase5eIntegrationTest.java` | quote/place COD, cancel, reorder, admin order queue/reject, ownership | `OrderLifecycleIntegrationTest.java` |
| `Phase5fIntegrationTest.java` | COD capture, Razorpay verify/webhook, refunds, delivery providers/webhooks | `PaymentDeliveryIntegrationTest.java` |
| `Phase5gIntegrationTest.java` | coupons, notifications/devices, support tickets, analytics | `CouponsNotificationsSupportAnalyticsIntegrationTest.java` |
| `Phase6aIntegrationTest.java` | audit logs, marketing consent, scheduler reservation expiry, stock concurrency, scheduler lock | `InventorySchedulerAuditIntegrationTest.java` |
| `Phase6aRateLimitTest.java` | OTP request rate limit 429/headers | `OtpRateLimitTest.java` |
| `PhaseConcurrencyIntegrationTest.java` | refresh rotation, grace replay, checkout oversell, coupon limit | `RefreshCheckoutConcurrencyIntegrationTest.java` |
| `PhaseSecAIntegrationTest.java` | staff login lockout, request-id, OTP throttle, pagination cap | `AuthSecurityIntegrationTest.java` |
| `PhaseTr1IntegrationTest.java` | service areas CRUD/validation/isolation/audit, pincode discovery | `ServiceAreaDiscoveryIntegrationTest.java` |
| `PhaseTr2IntegrationTest.java` | outlet INACTIVE status, discovery fallback, saved-address discovery | `OutletStatusDiscoveryIntegrationTest.java` |

## Additional finding

`ConcurrencyIntegrationTest.java` has **no phase marker** and overlaps `RefreshCheckoutConcurrencyIntegrationTest.java` (formerly `PhaseConcurrencyIntegrationTest.java`):

- `ConcurrencyIntegrationTest`: parallel refresh rotation, parallel checkout stock, parallel coupon limit; runs with `f2c.security.refresh-rotation-grace=0s`.
- `RefreshCheckoutConcurrencyIntegrationTest`: same three plus sequential grace-replay coverage under default grace config.

Decision: keep both for now; retiring the subset requires an explicit config-equivalence review.

## Phase 1 execution

- Executed `git mv` renames for all 11 phase-named backend test classes using the domain names in the table above.
- Updated class declarations and removed phase labels from test comments.
- Verification: `mvn -q -DskipTests test-compile` PASS; `mvn -q -Dtest=OtpRateLimitTest test` PASS (1/1).
- `ConcurrencyIntegrationTest.java` was **not** renamed or deleted: it has no phase marker and uses a different refresh-grace config, so it is retained pending an explicit equivalence review.

## Preservation notes

- Do **not** rename Flyway migrations; version history is immutable.
- Do **not** delete historical docs/tests solely for containing phase names.
- Backend test renames are low-risk but must be followed by a focused Maven run.
