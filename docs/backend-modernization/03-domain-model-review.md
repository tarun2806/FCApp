# 03 — Domain Model & Business Rules Review

## Order aggregate (`order/entity/Order.java`)

- Status enum: `PLACED → CONFIRMED → PICKING → PACKED → READY_FOR_DISPATCH →
  OUT_FOR_DELIVERY → DELIVERED`, terminals `CANCELLED`/`FAILED`.
- `@Version` optimistic lock present — concurrent transitions can't silently
  double-apply; loser gets `OptimisticLockException` (see gap G1 below).
- `idempotency_key` UNIQUE — checkout replay safe.
- Immutable-ish: `placed()` factory; money fields set once at placement;
  status/timestamps mutated by services. Reasonable aggregate.
- Price/tax/discount **snapshotted** onto order + items at checkout — client
  cannot influence totals. Server revalidates cart, outlet status
  (`SELECT … FOR UPDATE` on store), coupon limits (row lock + locking reads),
  slot validity, min-order, and per-line outlet availability/price before
  placing. **Business rules are enforced server-side — PASS.**

## State machine (`AdminOrderService.TRANSITIONS`)

Explicit map; terminal states have no outgoing edges; customer cancel only
from `PLACED`; admin `reject()` forces `FAILED` from any non-terminal.
**VALID — PASS**, with two gaps:

- **G1 (verified):** no `OptimisticLockException`/`ObjectOptimisticLockingFailureException`
  handler in `GlobalExceptionHandler` → concurrent transitions surface as HTTP 500
  instead of 409. Small fix.
- **G2 (verified):** `OrderService.cancel()` and `AdminOrderService.transition()`
  check-then-act on `o.getStatus()` without a row lock; `@Version` catches the
  race at flush, but the *side effects* (reservation release, payment cancel,
  history row, notification) execute before the version check fails — they roll
  back with the TX, so correctness holds; only the error mapping is wrong (G1).
  A `findWithLockById` would make intent explicit and give a cleaner 409 path.

## Inventory model

`store_inventory` (on_hand, reserved) + `stock_reservations` (TTL, status
ACTIVE/RELEASED/CONSUMED/EXPIRED) + `stock_movements` ledger. Rules:
- available = on_hand − reserved; reservation never on cart-add (documented ADR).
- `reserve()` = atomic conditional UPDATE (`incrementReservedIfAvailable`) —
  oversell impossible even across instances. PASS.
- Pool-unit conversion for SHARED (non-variant-tracked) products handled.
- `adjust()` validates reason, non-negative on-hand, reserved ≤ on-hand. PASS.

## Payment entity

`Payment` (order_id, provider, method, amount, status, provider ids, paid_at,
failure_reason) + `PaymentTransaction` ledger + `WebhookEvent` inbox.
Status flow INITIATED/AUTHORIZED → CAPTURED | FAILED | CANCELLED |
REFUNDED/PARTIALLY_REFUNDED. Server-side signature verification; client never
trusted. PASS.

## Delivery model

`DeliveryBooking` per attempt (provider, status, provider_booking_id, eta,
failure_reason) + `DeliveryEvent` trail + `DeliveryProvider` config/priority.
Waterfall persists every attempt — full cascade audit trail. PASS.

## Concerns

- **Anemia, mild:** entities are mostly getters/setters; rules live in
  services. Acceptable for this size — the critical rules (pricing, stock,
  transitions) ARE centralized in `CheckoutService`/`InventoryService`/
  `AdminOrderService`. Do not over-engineer into rich aggregates now.
- `Order.status` stored as String (not enum column) — consistent with codebase
  convention; transitions validated in service. Acceptable.
- No domain events *inside* the aggregate — external `ApplicationEventPublisher`
  events used instead (see 07 durability gap).
