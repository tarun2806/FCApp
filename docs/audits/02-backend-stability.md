# Backend Stability Report — Phase 2

**Date:** 2026-12-01  
**Scope:** migration-chain verification, checkout/inventory concurrency, refresh-token rotation/reuse, coupon/support/notification/analytics contract triage.  
**Baseline:** `docs/audits/project/00-baseline-report.md` — full backend suite had 112 tests, 33 failures, 11 errors.

## Verified fixes

### Refresh-token rotation

- Root cause: the grace path treated every already-rotated retry as a new rotation, so concurrent losers could each receive HTTP 200 and a fresh successor token.
- Fix: rotation now stores the committed successor in a short-lived replay store only after the rotation transaction commits. A retry is eligible only when its request started after `availableAt`; requests already in flight when rotation committed are rejected with HTTP 401 (`TOKEN_INVALID`) without revoking the token family.
- Reuse detection remains: rotated-token reuse outside the grace window still revokes the family and returns HTTP 401 (`REFRESH_TOKEN_REUSE`). With `refresh-rotation-grace=0s`, strict reuse behavior is preserved.
- Regression added: `PhaseConcurrencyIntegrationTest.sequentialRefresh_oldTokenWithinGrace_replaysSameSuccessor` verifies a post-commit retry returns the same successor rather than minting another token.

### Checkout stock protection

- Focused rerun no longer reproduces overselling: `PhaseConcurrencyIntegrationTest.parallelCheckout_singleUnit_stock_neverOversells` passed.
- Inventory mutations use pessimistic row locks and checkout separates external gateway work from the inventory-locking transaction.

### Fresh-install migration failure

- `V0010__reference_data.sql` inserted into generated column `store_settings.store_scope`, which is invalid on fresh installs.
- Fixed by removing `store_scope` from the insert column list; Flyway applied V0001–V0022 successfully in Testcontainers during the focused run.

## Exact test evidence

| Command | Result |
|---|---|
| `mvn -q -DskipTests compile` | PASS |
| `mvn -q -Dtest=PhaseConcurrencyIntegrationTest,ConcurrencyIntegrationTest test` | PASS |
| `PhaseConcurrencyIntegrationTest` | 4 tests, 0 failures, 0 errors, 90.21 s |
| `ConcurrencyIntegrationTest` | 3 tests, 0 failures, 0 errors, 74.85 s |
| `Phase5gIntegrationTest` | 5 tests, 0 failures, 0 errors, 149.6 s |
| `EmailOtpIntegrationTest` | 7 tests, 0 failures, 0 errors, 97.98 s |
| `PhaseSecAIntegrationTest` | 6 tests, 0 failures, 0 errors, 51.31 s |
| `Phase5eIntegrationTest` | 8 tests, 0 failures, 0 errors, 82.74 s |
| `Phase5fIntegrationTest` | 6 tests, 0 failures, 0 errors, 98.42 s |
| customer-web `npm test -- --run` | 1/1 passed |
| customer-web `npm run build` | PASS |
| Flyway in Testcontainers | V0001–V0022 applied successfully |

## Contract verification notes

- Coupons: admin CRUD/validate/free-delivery and concurrent usage-limit paths pass; no coupon HTTP 500 reproduced.
- Notifications/devices: `/api/v1/notifications/devices` register/unregister contract passes.
- Support: ticket create/messages return 201 and lifecycle/ownership checks pass.
- Analytics: `/api/v1/admin/analytics/{sales,orders,inventory}` pass with customer 403 and outlet-scoped 403 coverage.
- Email OTP: full request/verify/token flow, reuse rejection, wrong-then-correct code, invalid input, unverified-email guard, and SMS default all pass.
- Request ID: `X-Request-Id` echo/generation/sanitization passes in `PhaseSecAIntegrationTest`.
- Login navigation: `LoginPage` redirects through `useEffect`; customer-web unit test and production build pass.
- Outlet authorization: order reject denies outlet-scoped staff (`Phase5e`); delivery quote now also denies outlet-scoped staff (`Phase5f` regression added).

## Remaining risks / not yet accepted

- The full backend suite has **not** been rerun after these fixes; the Phase 0 baseline still records 33 failures and 11 errors outside the focused concurrency scope.
- The local replay store is per-instance; the Redis variant exists for multi-instance deployments but was not integration-tested here.
- Replay stores the raw successor refresh token briefly for the grace window; this is an intentional tradeoff to recover aborted rotation responses and is TTL-bound.
- Historical migration checksum drift still requires explicit approval before any Flyway repair or production remediation.
- The full backend suite has not been rerun end-to-end after all focused fixes; focused suites listed above pass, but the Phase 0 baseline's unrelated failures remain unverified in aggregate.
