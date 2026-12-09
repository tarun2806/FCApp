# Order Management & Fulfillment Report

## State machine (backend-enforced)

`AdminOrderService.TRANSITIONS`:
PLACED→{CONFIRMED,CANCELLED,FAILED}, CONFIRMED→{PICKING,CANCELLED,FAILED},
PICKING→{PACKED,FAILED}, PACKED→{READY_FOR_DISPATCH,FAILED},
READY_FOR_DISPATCH→{OUT_FOR_DELIVERY,FAILED}, OUT_FOR_DELIVERY→{DELIVERED,FAILED},
terminals {DELIVERED,CANCELLED,FAILED} → {}.

No unrestricted dropdown anywhere; admin UI maps buttons 1:1 to this table.

## Consistency audit

| Concern | Status |
|---|---|
| Every transition audited | transition() + **reject() fixed this pass** + customer cancel fixed |
| Rejection records reason | `orders.cancel_reason` + history note `"Rejected: …"` |
| Customer notification | transition() + reject() now notify; cancel() notifies |
| Notification idempotency | Guaranteed by state machine — each from→to fires once; terminal states block repeats |
| Stock release exactly once | `releaseForOrder` only touches `ACTIVE` reservations; consume-on-deliver path separate |
| Refund not duplicated | `flagRefundIfNeeded` writes a history flag only; actual refunds via idempotency-keyed `RefundService` |
| Order-item snapshots immutable | Items written at checkout; admin edits only packedQuantity/fulfilmentStatus |
| Invalid transitions rejected | 409 CONFLICT |
| Delivery booking | AdminDeliveryController quote/book/cancel, outlet-scoped, provider-keyed idempotent book |

## Enrichment (prior commits, verified)

`OrderSummaryDto`/`OrderDetailDto` carry contact, payment method/status/amount,
item imageUrl, history fromStatus/changedByName, deliveryStatus/delivery info;
queue batch-loads payments+deliveries (no N+1); q/from/to/paymentStatus filters.

## Tests

`OrderLifecycleIntegrationTest` — **9/9 pass** including new reject
audit+notification assertions. Full lifecycle, invalid transitions,
cancellation, stock release, customer isolation, enrichment all covered.
