# Backend Fixes

## FIX-01 — CORS blocked guest-cart header (High)

- **Root cause:** `SecurityConfig.corsConfigurationSource()` allowed headers
  `Authorization, Content-Type, Accept, X-Request-Id, Idempotency-Key` but not
  `X-Guest-Token`. Browser preflights for every guest cart call would fail in
  production even though curl/tests passed.
- **Files:** `backend/src/main/java/com/farmers2customers/common/security/SecurityConfig.java`
- **Fix:** added `X-Guest-Token` to `allowedHeaders`.
- **Evidence:** code inspection; guest cart relies on this header end-to-end.

## FIX-02 — Reject path missing audit + notification (High)

- **Root cause:** `AdminOrderService.transition()` records an
  `ORDER_STATUS_CHANGED` audit entry and calls
  `notificationService.orderStatusChanged`, but `reject()` — the
  reject-with-reason path to FAILED — did neither. Customers got no
  notification and the action was absent from the audit trail.
- **Files:** `backend/src/main/java/com/farmers2customers/order/service/AdminOrderService.java`
- **Fix:** reject() now records the same audit action with
  `{"from":..,"to":"FAILED","action":"reject"}` and sends the customer an
  ORDER_STATUS notification (`"Rejected: <reason>"`). Reason remains in
  `order_status_history.note` and `orders.cancel_reason`; audit details stay
  free of unescaped user text.
- **Test evidence:** `OrderLifecycleIntegrationTest#adminReject_releasesStock_andScopedStaffBlocked`
  now asserts an ORDER_STATUS_CHANGED audit row containing `reject` and an
  ORDER_STATUS notification titled `... FAILED` for the customer — **1/1 pass**.

## FIX-03 — Customer cancel missing audit entry (Medium)

- **Root cause:** `OrderService.cancel()` (customer-initiated) wrote history +
  notification but no audit row.
- **Files:** `backend/src/main/java/com/farmers2customers/order/service/OrderService.java`
  (AuditService injected)
- **Fix:** records `ORDER_STATUS_CHANGED` with `action:"customer_cancel"`.

## FIX-04 — `expectedReopenAt` timestamp precision contract (Medium)

- **Root cause:** `stores.offline_until` is MySQL `datetime(6)` — microsecond
  precision, **round-half-up** on write (verified empirically against
  mysql:8.0: `.123456789`→`.123457`, `.9999999`→next second `.000000`). The API
  accepted nanosecond `Instant`s and echoed the DB-rounded value, so
  `expectedReopenAt` could differ from what the client sent — the historical
  CI flake in `offline_toggle_recordsReasonReopenTime_andHistory`.
- **Files:**
  `backend/.../store/controller/StoreAdminController.java` (`parseInstant` now
  rounds half-up to micros, matching MySQL),
  `backend/.../OutletOperatingStatusIntegrationTest.java` (asserts the
  normalized value explicitly).
- **Evidence:** probe container `mysql:8.0` insert test; test class **6/6 pass**.

## FIX-05 — e2e.sh mktemp portability (Medium, CI)

- **Root cause:** `mktemp -t f2c-e2e-backend` relies on BSD mktemp behavior;
  GNU coreutils (ubuntu-latest CI) requires ≥3 X's →
  `mktemp: too few X's in template`.
- **Files:** `scripts/e2e.sh`
- **Fix:** `mktemp "${TMPDIR:-/tmp}/f2c-e2e-backend.XXXXXX"` etc. Process
  cleanup (port kill, schema drop, MVN_PID kill), readiness polling on
  `/environment` env=e2e, and vite readiness checks were already correct.

## FIX-06 — Guest cart had no rate limit (Medium)

- **Root cause:** `RateLimitFilter` only covered `/api/v1/auth/**`; the
  unauthenticated `/api/v1/cart/**` surface (X-Guest-Token capability) was
  unthrottled.
- **Files:** `backend/.../common/security/RateLimitFilter.java`
- **Fix:** requests to `/api/v1/cart/` **without** an `Authorization` header
  now consume a `guest-cart` bucket: 300 req/hour/IP, same 429 +
  RateLimit-* headers contract. Authenticated cart traffic unchanged.
  Filter logic refactored into shared `allow()` helper.

## FIX-07 — Cart/wishlist first-write races → duplicate-key 500s (High)

- **Root cause:** `getOrCreate*` / `defaultWishlist` / cart-item and
  wishlist-item writes all used find-then-`save()`. Two concurrent first
  requests both saw "absent", both inserted, and the loser hit
  `uk_carts_guest` / `uk_carts_user` / `uk_cart_items` /
  `uk_wishlists_*` → `DataIntegrityViolationException` → 500 (the failed
  INSERT also marks the shared tx rollback-only, so catching inside the
  service cannot recover). Observed live: E2E backend log shows
  `Duplicate entry ... for key 'carts.uk_carts_guest'` → unhandled
  exception → HTTP 500.
- **Files:** `CartRepository`, `CartItemRepository`, `WishlistRepository`,
  `WishlistItemRepository`, `CartService`, `WishlistService`,
  `OrderService.reorder`.
- **Fix:** atomic `INSERT ... ON DUPLICATE KEY UPDATE` upserts
  (`insertIfAbsent` / `insertOrUpdateQuantity`) followed by
  `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) re-reads. Locking reads
  are *current* reads in InnoDB, so they see a concurrently committed row
  that the tx's repeatable-read snapshot cannot — no exception path, no
  rollback-only poisoning, managed entity returned. `reorder()` uses the
  same cart upsert.
- **Test evidence:** new
  `GuestCartIntegrationTest#guestCart_concurrentFirstRequests_shareOneCartAndItem`
  (12 parallel context writes + 8 parallel same-variant adds per round ×3)
  — **9/9 pass**; CartMigration 12/12, OrderLifecycle 9/9,
  RefreshCheckoutConcurrency 4/4, Concurrency 3/3, PaymentDelivery 6/6,
  Coupons 6/6, AddressDedup 10/10 — all green on final code.

## FIX-08 — Rate limiter missed the bare `/api/v1/cart` path (Medium)

- **Root cause:** `RateLimitFilter` matched `CART_PREFIX = "/api/v1/cart/"`
  (trailing slash) but `CartController` is mapped at `/api/v1/cart` —
  requests to the exact path escaped the guest-cart bucket (caught by the
  new `guestCart_rateLimited_returns429` test).
- **Files:** `RateLimitFilter.java`, `OtpRateLimitTest.java`
- **Fix:** match both `/api/v1/cart` and `/api/v1/cart/`; test asserts 429.
- **Test evidence:** `OtpRateLimitTest` **2/2 pass** (Testcontainers).

## Non-issues confirmed

- `hasRole('ADMIN')` in `AdminCatalogController` references a non-existent
  role — dead but harmless (can only deny, never grant). Left as-is; cleanup
  optional.
- V0019/V0023 are duplicate `store_status_inactive` migrations (same ALTER).
  Both apply cleanly in sequence; already applied everywhere — not modified
  per "never modify applied migrations".
