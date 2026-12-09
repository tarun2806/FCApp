# Payment Integration Readiness (Razorpay)

## Verified controls

| # | Check | Status |
|---|---|---|
| 1 | Order creation | `RazorpayGateway.createOrder` → POST /v1/orders, amount in paise, receipt `f2c-p<id>`; bounded 3s/10s timeouts |
| 2 | Client-confirm signature | `verifyRazorpay` → HMAC-SHA256 `order_id\|payment_id` vs key secret, constant-time compare; ownership check (404 on foreign payment); idempotent replay on CAPTURED; status guard |
| 3 | Webhook signature | `verifyWebhookSignature` HMAC-SHA256 raw body vs webhook secret — verified **before** dedup/processing |
| 4 | Duplicate webhook protection | `WebhookDedupService` insert-first on unique `(provider, provider_event_id)`; race-safe via REQUIRES_NEW + DataIntegrityViolation → duplicate |
| 5 | Idempotent payment updates | `applyRazorpayEvent` only transitions non-terminal statuses; CAPTURED/FAILED guards |
| 6 | Failed payments | `payment.failed` → FAILED + PaymentTransaction FAILED row; client verify rejects non-INITIATED/AUTHORIZED |
| 7 | Abandoned checkout | Payment stays INITIATED; `flagRefundIfNeeded`/cancel paths cancel uncaptured payments in `releaseForOrder` |
| 8 | Refund initiation | `RefundService.initiate` — Idempotency-Key unique, role-gated (SUPER_ADMIN/BUSINESS_OWNER), over-refund rejected vs order total |
| 9 | Refund settlement | Provider refund call + transaction ledger rows |
| 10 | COD collection | `captureCodOnDelivery` on DELIVERED transition only |
| 11 | Reconciliation | `AdminPaymentService.codReconciliation`, `fetchOrderStatus` provider poll (errors → skip, non-fatal) |
| 12 | Order/payment consistency | Single Payment per order latest-wins reads; release paths cancel uncaptured only |

## Safety posture

- `F2C_PAYMENTS_ONLINE_ENABLED=false` default — online checkout stays off.
- Client-side "success" callbacks are never trusted: only HMAC-verified
  signatures (client verify or webhook) can mark CAPTURED.
- Webhook payload capped (`MAX_WEBHOOK_PAYLOAD_BYTES`); FAILED events persist
  in a separate TX and are retried by `reprocessFailedWebhooks` sweep.

## Blocker

Live verification requires real `F2C_RAZORPAY_KEY_ID`, `F2C_RAZORPAY_KEY_SECRET`,
`F2C_RAZORPAY_WEBHOOK_SECRET` + webhook endpoint registration. Adapter logic is
covered by `PaymentDeliveryIntegrationTest` (signature paths exercised with
configured test doubles where applicable). **Do not enable in prod without
credentials + approval.**
