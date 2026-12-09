# Production Readiness Remediation — Executive Summary

Date: 2026-12-09
Branch: `chore/production-readiness-remediation` (from `origin/feat/order-management` @ `a834a6e`)

## Branch reconciliation

| Item | State |
|---|---|
| `origin/main` | `6a3c215` |
| `origin/feat/order-management` | `a834a6e` (guest carts V0032, order mgmt, delivery status) |
| Address dedup `f99ed93` + V0033 | Existed **only locally** on `fix/duplicate-addresses`; reconciled via merge commit `21fc094` (clean — disjoint file sets) |
| Working tree | Preserved; all prior work intact |

## Findings fixed in this pass

| # | Severity | Finding | Fix |
|---|---|---|---|
| 1 | **High** | CORS `allowedHeaders` missing `X-Guest-Token` → browser preflight would reject every guest-cart call in production | Added header to `SecurityConfig` |
| 2 | **High** | `AdminOrderService.reject()` skipped audit log + customer notification (normal transitions had both) | Added `ORDER_STATUS_CHANGED` audit entry (`action:"reject"`) + `orderStatusChanged` notification; test asserts both |
| 3 | **Medium** | Customer-initiated order cancel had no audit entry | `OrderService.cancel()` now records `ORDER_STATUS_CHANGED` (`action:"customer_cancel"`) |
| 4 | **Medium** | `expectedReopenAt` (MySQL `datetime(6)`) rounded half-up to micros while API echoed raw nanos — flaky/incorrect round-trip contract | `parseInstant` normalizes to micros (round-half-up, verified against real MySQL 8.0); test asserts the contract |
| 4b | **Medium** | `scripts/e2e.sh` `mktemp -t f2c-e2e-backend` fails on GNU coreutils (CI) — "too few X's in template" | Explicit `XXXXXX` templates under `$TMPDIR` (works on macOS + Linux) |
| 5 | **Medium** | Guest cart endpoints (`/api/v1/cart/**` unauthenticated) had no rate limit | `RateLimitFilter` now throttles guest cart calls: 300/hour/IP (`guest-cart` bucket); authenticated calls unaffected |
| 6 | — | `App.test.jsx` `window is not defined` | **Not reproduced** — suite 72/72 green on Node 25; `tests/setup.js` already carries Node 22.4+/25 realm shims added for this class of issue |
| 7 | **High** | Cart/wishlist find-then-insert raced on `uk_carts_guest`/`uk_cart_items`/etc → duplicate-key **500s** under concurrent first-writes (seen live in E2E backend log) | Atomic `INSERT ... ON DUPLICATE KEY UPDATE` + `PESSIMISTIC_WRITE` re-read; concurrency test added (FIX-07) |
| 8 | **Medium** | `RateLimitFilter` matched `/api/v1/cart/` (trailing slash) — bare `/api/v1/cart` escaped the guest-cart bucket | Both forms matched; 429 test added (FIX-08) |

## Verified clean (no change needed)

- Guest cart: UUID capability tokens, server-side pricing/stock, merge idempotent + stock-clamped, 8/8 integration tests.
- Order workflow: validated transition table, stock release exactly-once (ACTIVE reservations only), refund flagging, delivery booking, notifications on transitions.
- Payments: Razorpay HMAC verify on client-confirm AND webhook; insert-first webhook dedup; FAILED-event retry sweep; refund idempotency-key replay + over-refund rejection; FINANCE_STAFF cannot refund; online payments disabled by default.
- Outlet isolation: `OutletScopeService` enforced in orders, outlet catalog/inventory, delivery, audit log, support tickets; extensive negative tests already exist.
- Flyway: 33 migrations apply cleanly on fresh Testcontainers MySQL every run; V0033 additive index only.

## Externally blocked (cannot complete without business input)

- **Live SMS delivery**: `Msg91OtpSender` adapter implemented + tested; needs `F2C_MSG91_AUTH_KEY`, DLT sender-id + template-id. Default remains honest 503.
- **Live Razorpay**: adapter verified by signature/unit logic + integration tests; needs real key-id/key-secret/webhook-secret.
- **Terraform apply / AWS state**: `terraform validate` passes; no apply performed (per restrictions).
- **Device testing**: Expo Android export succeeds; no physical device available.

See per-area reports in this directory.
