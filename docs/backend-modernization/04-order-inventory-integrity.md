# 04 — Order Lifecycle & Inventory Integrity

## Lifecycle (verified end-to-end in source)

1. **Quote** `CheckoutService.quote()` — read-only recompute; issues list.
2. **Place** `CheckoutService.place()` — `NOT_SUPPORTED` outer; idempotency-key
   replay check; `ONLINE` flag gate; then ONE TX (`txTemplate`):
   - address ownership (`AddressService.requireOwned`)
   - cart `getOrCreate` + ACTIVE check
   - store `findWithLockById` FOR UPDATE → ACTIVE + acceptsOrders + openNow
   - `compute()` revalidation: outlet catalog status/price/qty per line,
     coupon validity, min order, slot validity
   - coupon row lock (`findWithLockByCodeIgnoreCase`) + locking re-count of
     redemptions (usage + per-user) — closes the TOCTOU on coupon limits
   - order + `PENDING-…` placeholder number → real `F2C-YYYY-NNNNNN` → items
     (snapshots) → history(PLACED) → Payment(INITIATED, idempotency `key:payment`)
   - per-line `inventoryService.reserve()` — atomic conditional UPDATE per row
   - coupon redemption row; cart items deleted; cart → CHECKED_OUT
   - `OrderPlacedEvent` published in-TX (delivered AFTER_COMMIT)
3. **Gateway init** AFTER commit (`REQUIRES_NEW`, idempotent, failure recorded
   as `failureReason`, retried by replay + 15-min reconcile sweep). SEC-04 —
   provider latency never holds inventory locks. PASS.
4. **Transitions** `AdminOrderService.transition()` — explicit TRANSITIONS map,
   @Version guard, timestamps, reservation consume on DELIVERED
   (`onDelivered` → `inventoryService.consume` + COD capture + event),
   release on CANCELLED/FAILED, refund flag, audit + notification.
5. **Customer cancel** — PLACED only; releases reservations, cancels uncaptured
   payment, flags refund if captured. PASS.
6. **Expiry** — reservations TTL 120 min; `expireOverdue()` reaper
   (SKIP LOCKED batches ≤100×20) releases stock. PASS.

## Concurrency analysis

| Risk | Mechanism | Verdict |
|---|---|---|
| Oversell | atomic `UPDATE … WHERE on_hand−reserved ≥ qty` per line, in order TX | PASS — no oversell window |
| Duplicate order | `idempotency_key` UNIQUE + replay path | PASS |
| Double transition | `@Version` + TRANSITIONS map | PASS (error mapping gap G1) |
| Coupon overrun | coupon row lock + locking redemption counts | PASS |
| Offline outlet order | store row lock + status/acceptsOrders/openNow | PASS |
| Stale cart price | prices re-read from outlet catalog at placement | PASS |
| Gateway call in TX | moved post-commit (SEC-04) | PASS |
| Reservation leak | TTL + SKIP LOCKED reaper | PASS |

## Gaps

- **G1:** `OptimisticLockException` unmapped → 500 not 409 (fix: handler).
- **G3 (minor):** `placeInTransaction` loops `reserve()` per line — each does
  product/variant lookups again (`variantRepository`, `productRepository`
  inside `reserve`). N+1-ish but bounded by cart size; acceptable.
- **G4:** `scheduledInstant()` uses slot start-time on *today* IST — a
  SCHEDULED order placed late evening could get a past `scheduled_for`.
  Low impact (informational field); verify intended semantics before changing.
- **G5:** No explicit test asserting "order from OFFLINE outlet rejected" —
  `OutletOperatingStatusIntegrationTest` likely covers; confirm coverage map
  in 15-testing-strategy.

## Isolation/locking decisions (documented)

- Default REPEATABLE READ; deliberate `FOR UPDATE`/`FOR UPDATE SKIP LOCKED`
  where check-then-act exists (store status, coupon, inventory rows,
  reservation reaper, cart `findByUserIdForUpdate`).
- No SERIALIZABLE; no distributed locks — MySQL row locks + unique keys +
  GET_LOCK (schedulers) suffice at this scale.
