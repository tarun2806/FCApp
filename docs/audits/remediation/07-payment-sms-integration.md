# 07 — Payment & SMS Integration Report

**Date:** 2026-12-07 · **HEAD:** `95f898c`

## Razorpay — code level: VERIFIED; live sandbox: BLOCKED

Verified in source this session:

- `payment/gateway/RazorpayGateway.java` — order creation, checkout signature verification (`HmacSHA256` of `providerOrderId|providerPaymentId`, `MessageDigest.isEqual` constant-time compare, lines ~113-114), webhook signature verification over raw body (lines ~144-149).
- `payment/service/PaymentService.java` — `handleRazorpayWebhook`: 256 KB payload cap → signature verify → JSON parse → `webhook_events` insert-first dedup (`WebhookDedupService`) → apply `payment.captured`/`payment.failed` idempotently → failure recorded with backoff in separate TX. Client-verify path rejects non-INITIATED/AUTHORIZED states; CAPTURED replay is idempotent.
- `order/service/CheckoutService.java` — checkout requires `Idempotency-Key`; unique-key race replays winner's order; online payment init failure is recoverable via idempotent replay.
- `payment/service/RefundService.java` — idempotency keys, over-refund rejection, offline channels (UPI/BANK/STORE_CREDIT) marked processed, audit entries; refund execution restricted to SUPER_ADMIN/BUSINESS_OWNER.
- `F2C_PAYMENTS_ONLINE_ENABLED=false` default — honest gate until credentials exist.

**This session's fix:** Terraform now passes `F2C_RAZORPAY_KEY_ID/KEY_SECRET/WEBHOOK_SECRET` and derives `F2C_PAYMENTS_ONLINE_ENABLED` via Secrets Manager (previously impossible to enable in deployed envs).

**BLOCKED on:** Razorpay account + API keys + webhook secret (client must provide sandbox then production credentials). Never trust client callbacks — backend verifies signatures; this is correctly implemented.

## SMS OTP — code level: PARTIAL; provider: BLOCKED

- `auth/service/OtpSender.java` is a transport interface. Implementations: `LoggingOtpSender` (dev/test), `UnavailableOtpSender` (staging/prod → honest 503). **No real SMS provider adapter exists** (no MSG91/Twilio/Gupshup/etc. implementation).
- OTP itself is fully implemented: `OtpService` supports `CHANNEL_SMS` (E.164 Indian mobile validation) and `CHANNEL_EMAIL`; hashed codes, TTL, attempt limits, throttling, enumeration-safe responses — all covered by passing tests.
- Terraform previously hardcoded `F2C_SMS_PROVIDER=unavailable`; now driven by `sms_provider`/`sms_sender_id`/`sms_dlt_template_id`/`sms_auth_key` variables → Secrets Manager → ECS secrets (this session).

**BLOCKED on:** (a) choice of SMS provider, (b) DLT registration on that provider + approved sender ID and OTP template, (c) provider API credentials. Until then SMS OTP returns 503 by design; EMAIL OTP works via SES when `F2C_EMAIL_PROVIDER=ses`.

**Recommended next step (needs client decision):** pick provider (e.g. MSG91/Twilio/Gupshup — all support Indian DLT), then implement a small `OtpSender` adapter (~100 lines, same pattern as `SesEmailSender`). Do not invent credentials or DLT IDs.

## Payment failure recovery / COD

- Failed online payments: order remains, payment INITIATED/FAILED, client can resume via idempotent replay; `pendingPayment.js` (customer-web) + `checkoutKey.js` (mobile) persist attempt keys — covered by E2E `checkout.spec.js` (see docs 04).
- COD: `payment_method=COD` path skips gateway; reconciliation endpoints exist under admin payments; FINANCE_STAFF can reconcile.

**Status: CONDITIONALLY READY** — architecture and verification logic sound; live provider round-trips blocked on credentials/registration.
