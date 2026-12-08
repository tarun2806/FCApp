# 01 — Backend Stability Report

**Date:** 2026-12-07 · **HEAD:** `95f898c` · **Environment:** macOS, JDK 25, Maven 3.9.15, Docker Desktop 29.4.3 (Testcontainers MySQL 8.0.46, Ryuk)

## Test execution evidence

Command: `cd backend && mvn -q test` — executed 2026-12-07 ~15:05–15:13 IST.

| Metric | Result |
|---|---|
| Test classes executed | 16 (all current `backend/src/test` classes) |
| Tests run | **114** |
| Failures | **0** |
| Errors | **0** |
| Skipped | **0** |

Per-class results (fresh surefire reports, timestamps 15:06–15:13):

| Test class | Tests | F/E |
|---|---|---|
| CartMigrationInventoryWishlistIntegrationTest | 11 | 0/0 |
| AuthSecurityIntegrationTest | 6 | 0/0 |
| auth.EmailOtpIntegrationTest | 7 | 0/0 |
| auth.AuthFlowIntegrationTest | 23 | 0/0 |
| catalog.service.S3ImageStorageServiceTest | 3 | 0/0 |
| CouponsNotificationsSupportAnalyticsIntegrationTest | 5 | 0/0 |
| OutletStatusDiscoveryIntegrationTest | 4 | 0/0 |
| CustomerDiscoveryCatalogIntegrationTest | 12 | 0/0 |
| InventorySchedulerAuditIntegrationTest | 6 | 0/0 |
| OtpRateLimitTest | 1 | 0/0 |
| OrderLifecycleIntegrationTest | 8 | 0/0 |
| PaymentDeliveryIntegrationTest | 6 | 0/0 |
| DatabaseSchemaMigrationTest | 8 | 0/0 |
| ConcurrencyIntegrationTest | 3 | 0/0 |
| ServiceAreaDiscoveryIntegrationTest | 7 | 0/0 |
| RefreshCheckoutConcurrencyIntegrationTest | 4 | 0/0 |

Note: stale surefire `.txt` files for deleted Phase* classes remain in `target/` from 2026-12-01 runs; they are not part of the current suite (classes no longer exist in `src/test`).

## Failure categorization

No failures or errors occurred — nothing to categorize. The historical 33F/11E baseline (docs/audits/project/00-baseline-report.md) and subsequent 4-failure run were remediated in commits `3733f1d`, `52258f7`, `c4fbabb`, `95f898c` (migration-chain repair, endpoint contracts, refresh-rotation race, outlet scoping, coupon constraint).

## Critical-area verification (code + passing tests)

- **Auth/JWT**: RS256 verify, issuer/audience/expiry enforced (`JwtTokenProvider`); refresh rotation with commit-gated replay store; reuse → family revocation; grace window configurable (`F2C_REFRESH_ROTATION_GRACE`). Covered by `RefreshCheckoutConcurrencyIntegrationTest` (4) and `AuthFlowIntegrationTest` (23).
- **OTP**: BCrypt-hashed 6-digit codes, TTL, max attempts, single-use, per-destination request + per-key verify throttles; SMS + EMAIL channels; enumeration-safe responses. `OtpRateLimitTest`, `EmailOtpIntegrationTest`.
- **Checkout/inventory**: `Idempotency-Key` required; unique-key race replay; pessimistic `SELECT ... FOR UPDATE` inventory locking; coupon locked reads; overselling prevented — `ConcurrencyIntegrationTest`, `RefreshCheckoutConcurrencyIntegrationTest`, `OrderLifecycleIntegrationTest`.
- **Payments**: Razorpay order create, checkout signature verify (constant-time compare), webhook HMAC-SHA256 verify, 256 KB payload cap, `webhook_events` insert-first dedup, retry/backoff, refund idempotency + over-refund rejection, offline-channel refunds — `PaymentDeliveryIntegrationTest`.
- **Orders**: lifecycle transitions, ownership scoping (404 cross-user), outlet-scoped admin access — `OrderLifecycleIntegrationTest`.

## Application defects found this phase

None. No code changes were required in `backend/src`.

## Regression tests added

None required — existing suite already covers the remediated defects.

## Remaining risks

- Suite takes ~8 min; Testcontainers requires Docker. CI must provide a Docker-enabled runner.
- `PageImpl` serialization warning observed (Spring Data page serialization) — cosmetic, P3.
- Mockito self-attach warning on JDK 25 — cosmetic.

**Status: VERIFIED** — full backend suite green on current HEAD.
