# 05 — Payment Architecture Review

## Verified design (`PaymentService`, `RazorpayGateway`, `WebhookDedupService`, `RefundService`)

| Concern | Implementation | Verdict |
|---|---|---|
| Gateway abstraction | `PaymentGateway` interface; `RazorpayGateway` only impl; `gatewayFor(provider)` | PASS — replaceable |
| Order creation | post-commit `initializeGatewayOrder` (REQUIRES_NEW, idempotent, failure→`failureReason`) | PASS (SEC-04) |
| Client verify | `verifyRazorpay` — signature check, ownership check, idempotent CAPTURED replay, status guard | PASS |
| Webhook auth | `verifyWebhookSignature(rawBody, signature)` before parsing | PASS |
| Webhook dedup | `WebhookEvent` insert-first via `WebhookDedupService`; event-id or `event\|paymentId`/sha256 fallback | PASS |
| Payload bound | 256 KB cap (SEC-05) | PASS |
| Failed webhooks | status FAILED + `nextRetryAt` backoff + jitter; RECEIVED-stale >2 min swept; DEAD after max attempts + error log | PASS |
| Reconciliation | 15-min sweep: retry gateway-init for INITIATED-without-provider-order; fetch provider status for stale INITIATED; heal missed `payment.captured` | PASS |
| COD | `captureCodOnDelivery` on DELIVERED transition | PASS |
| Refund | `RefundService` + `refundRepository`; stuck REQUESTED >15 min logged ERROR for manual reconcile (never auto-retried — double-refund risk avoided); `flagRefundIfNeeded` writes history note | PASS |
| Partial refunds | `PARTIALLY_REFUNDED` status exists — verify `RefundService` math (see below) | PARTIAL — confirm |
| Feature flag | `f2c.payments.online-enabled` gates ONLINE method at quote+place | PASS |

## Gaps / notes

- **P1:** `applyRazorpayEvent` handles `payment.captured`/`payment.failed`
  only. `refund.*` webhook events are not consumed — refunds are initiated
  server-side via admin endpoint, so this is acceptable IF refund status is
  reconciled by polling `fetchOrderStatus` or admin action. Verify
  `RefundService` doesn't rely on webhooks.
- **P2:** `capture()` sets status unconditionally once guards pass; concurrent
  webhook + client-verify both calling `capture` on the same payment — the
  INITIATED/AUTHORIZED guard in `verifyRazorpay` + `!CAPTURED` check in
  `applyRazorpayEvent` narrow it, but there is no row lock on `payments` —
  two concurrent captures could both pass the status check and double-write
  `PaymentTransaction` CHARGE rows. Add `findWithLockById` or a conditional
  `UPDATE … WHERE status IN (…)` for `capture`. **Medium — recommend fix.**
- **P3:** `payment.failed` marks payment FAILED but leaves the ORDER in
  PLACED — customer can resume via `paymentResume` (FAILED allowed) or place
  a new order; reservations TTL-expire naturally. Acceptable; document.
- **P4:** No amount/currency cross-check between webhook entity and local
  payment (signature covers authenticity; amount mismatch would indicate
  provider-side anomaly). Low risk; add assertion in `applyRazorpayEvent`
  when `entity.amount` present.

## Metrics (already present)

`f2c.payment.gateway.init.success|failure` Micrometer counters;
webhook dead-letter ERROR logs; stuck-refund ERROR logs.
