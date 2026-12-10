# 15 — Testing Strategy

## Current suite (30 classes — verified inventory)

Integration-heavy (Testcontainers MySQL 8; Redis via GenericContainer where
needed): auth flow/security, refresh concurrency + replay durability,
checkout/order lifecycle, payment+delivery, inventory scheduler, geo API,
RBAC/outlet isolation, guest carts, coupons/notifications/support/analytics,
schema migration, address/serviceability/delivery zones, store location,
outlet operating status, email OTP.

Unit: `GeoServiceTest`, `Msg91OtpSenderTest`, `S3ImageStorageServiceTest`,
`OtpRateLimitTest`.

## Assessment

- Coverage of **critical flows is strong**: order lifecycle,
  payment webhooks/refunds, inventory concurrency, auth rotation — the exact
  areas this audit targets.
- Gaps:
  - **T1:** No architecture/boundary tests (M5) — add ArchUnit rules.
  - **T2:** No test for lost AFTER_COMMIT event → stuck dispatch (D1) —
    add when outbox/sweep lands.
  - **T3:** `OptimisticLockException` → 409 mapping untested (with G1 fix).
  - **T4:** Concurrent `capture()` double-transaction guard (P2) — add test
    when locking fix lands.
  - **T5:** No load/perf tests (14).
  - **T6:** `ExternalProviderAdapter` failure-cascade path — verify
    `PaymentDeliveryIntegrationTest` covers provider-FAILED waterfall step;
    if not, add.

## Policy alignment (AGENTS.md)

- Selective runs honored: each integration class ~40–90 s (fresh
  Testcontainers MySQL); never run all 30 for a small change.
- New tests proposed above are targeted single-class additions.
- Do NOT reuse stale results; report durations per run.
