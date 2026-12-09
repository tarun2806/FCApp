# Guest Shopping & Cart Report

## Architecture (verified, not rewritten)

- `V0032__guest_carts.sql`: `carts.user_id` nullable + `guest_token VARCHAR(64)`
  unique. Applied on dev DB and every Testcontainers run.
- `CartController`: class-level auth removed; each endpoint resolves owner =
  JWT principal **or** `X-Guest-Token` header (strict UUID regex). Migration +
  `/cart/merge` remain `@PreAuthorize("isAuthenticated()")`.
- `CartService`: guest variants share stock+price validation with authed path;
  `mergeGuestCart()` adopts the guest cart or sums quantities clamped to
  outlet stock, skipping unavailable items; idempotent.
- `PUT /cart/context` for guests accepts `{storeId}` only; refuses outlet
  change with items in cart (409) — no silent repricing.
- SecurityConfig: `/api/v1/cart/**` permitAll at filter; controller enforces
  auth-or-token. **CORS now allows `X-Guest-Token`** (was a production bug).

## Audit checklist

| Requirement | Status |
|---|---|
| Secure token generation | `crypto.randomUUID()` client-side; server validates UUID format only |
| Tokens never logged | Verified — no token in logs/audit |
| Cross-guest isolation | Token equality lookup + unique constraint; 8/8 tests |
| Expiry | Guest carts carry 30-day expiry (Cart.forGuest) |
| Rate limiting | **Added this pass**: 300/h/IP unauthenticated bucket |
| Server-side pricing/stock | Shared validation path; checkout revalidates |
| No silent reprice on outlet change | 409 when cart has items |
| Duplicate add-to-cart safe | **Fixed (FIX-07)**: atomic upsert + FOR UPDATE re-read on `uk_cart_items`; concurrent-first-write test proves single row |
| Merge idempotent + stock-clamped | Tested (adopt/sum-clamp/repeat) |
| Order placement stays authenticated | `POST /orders` → 401 for guests (verified live earlier) |

## Tests

`GuestCartIntegrationTest` — **9/9 pass** (auth boundary, token isolation,
lifecycle, context rules, merge adopt/sum-clamp/idempotent, concurrent
first-writes).
