# 06 — Delivery Orchestration Review

## Architecture (verified)

- Canonical internal lifecycle = **order status machine**; bookings mirror it.
- `DeliveryProviderAdapter` interface: `code/quote/book/cancel/
  verifyAndParse`; provider specifics isolated per adapter; credentials stay in
  Secrets Manager, only non-secret `config_json` on `delivery_providers`.
- Provider rows have `priority` — waterfall order: OWN_FLEET(10) →
  SHIPROCKET_QUICK(20) → SHADOWFAX(30) → PORTER_ENTERPRISE(40).

## Dispatch flow (`DeliveryDispatchService`)

1. `OrderStatusChangedEvent` AFTER_COMMIT → `dispatchForOrder` on
   PACKED/READY_FOR_DISPATCH (gated by `f2c.delivery.auto-dispatch-enabled`).
2. Idempotent: skips when order not dispatchable or a LIVE booking exists;
   `attempted` provider set = all prior booking rows → no provider retried.
3. Each attempt persists a `DeliveryBooking` (FAILED attempts kept — full
   cascade trail in `DeliveryEvent`).
4. Provider `book()` throwing OR returning FAILED/failureReason → next
   provider in same pass; exceptions logged, never break order flow.
5. `OUT_FOR_DELIVERY` → booking RIDER_ASSIGNED; DELIVERED/CANCELLED/FAILED →
   booking closed/cancelled (provider `cancel()` attempted first).
6. SLA reaper (`reapStaleAssignments`, scheduled 60s, GET_LOCK): bookings
   awaiting rider > `rider-assignment-sla-minutes` (30m) → provider cancel →
   booking CANCELLED → `dispatchForOrder` cascades to next provider.

## Webhooks (`DeliveryService.handleWebhook`)

- Route `/api/v1/webhooks/delivery/{provider}` (permitAll, signature-verified).
- Adapter `verifyAndParse` → shared `WebhookDedupService`/`webhook_events`
  inbox (same dedup/retry machinery as payments) → applied to booking.
- Only adapters with `supportsWebhookVerification()` accept inbound events.

## Provider status

| Adapter | State |
|---|---|
| OwnFleet | Fully functional — instant BOOKED, quote from config |
| ShiprocketQuick / Shadowfax / PorterEnterprise | Extend `ExternalProviderAdapter`: honest FAILED ("not configured"/"not implemented") → waterfall cascades correctly |

## Gaps

- **D1 (verified, medium):** if the AFTER_COMMIT dispatch event is lost (JVM
  crash between commit and listener, or listener exception — it swallows all
  exceptions), an order at PACKED/READY_FOR_DISPATCH with **no booking** is
  never re-dispatched: the SLA reaper only scans existing bookings.
  Mitigation exists partially — admin can dispatch manually? Verify
  `AdminDeliveryController` exposes a dispatch endpoint (likely yes). Recommend
  a scheduled sweep: orders in (PACKED, READY_FOR_DISPATCH) older than N min
  with no LIVE booking → `dispatchForOrder`. Cheap, idempotent.
- **D2:** `attemptBook` provider `book()` has no explicit timeout — a hung
  carrier HTTP call (once implemented) would block the dispatch TX. When real
  adapters land, add connect/read timeouts (geo provider already has 3s/5s
  pattern to copy).
- **D3:** `reapStaleAssignments` calls `dispatchForOrder` inside the same TX
  after cancelling — provider HTTP calls inside a DB transaction. Acceptable
  today (bookings are quick/local), but real adapters should move provider
  calls post-commit like payments do (SEC-04 pattern).
- Own-fleet `cancel()` always returns true without side effects — correct
  (nothing remote to cancel).
