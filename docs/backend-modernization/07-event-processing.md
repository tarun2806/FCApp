# 07 — Durable Events & Asynchronous Processing

## Current mechanism (verified)

- Publishers: `ApplicationEventPublisher.publishEvent(...)` inside domain TXs
  (`CheckoutService`, `OrderService`, `AdminOrderService`,
  `UserAccountServiceImpl`, `TicketService`).
- Listeners: `@Async` + `@TransactionalEventListener(AFTER_COMMIT)` —
  `TransactionalEmailListener` (3 handlers), `DeliveryFeedbackEmailListener`,
  `DeliveryDispatchService.onOrderStatusChanged`.
- AFTER_COMMIT is correct (no events on rollback); `@Async` avoids blocking
  the request thread.

## Events inventory

| Event | Published in TX of | Listener(s) | Impact if lost |
|---|---|---|---|
| `OrderPlacedEvent` | checkout place | transactional email (order confirmation) | customer gets no confirmation email — **recoverable? no sweep** |
| `OrderStatusChangedEvent` | admin transition/reject | delivery dispatch, (email via notification service? — notificationService.orderStatusChanged is called synchronously, NOT via event) | **delivery never auto-dispatches** (gap D1) |
| `OrderDeliveredEvent` | `OrderService.onDelivered` | delivery feedback email | feedback email lost |
| `CustomerRegisteredEvent` | user registration | welcome email | welcome email lost |
| `SupportReplyEvent` | ticket reply | notification/email | customer not notified of reply |

Note: order-status *notifications* to the customer go through
`NotificationService.orderStatusChanged` **synchronously** in the same TX —
not event-dependent. The event listeners are email + delivery dispatch only.

## Finding E1 — Events are not durable (CONFIRMED, HIGH)

`ApplicationEventPublisher` is in-memory. Sequence: business TX commits →
AFTER_COMMIT listeners queued on the async executor → **JVM crash / deploy /
OOM in that window = event permanently lost**. There is no outbox table, no
retry for listener failure (an `@Async` listener exception is only logged by
the executor's error handler — check `AsyncConfig`/default handler), and no
replay.

Concrete losses:
- `OrderPlacedEvent` → confirmation email never sent.
- `OrderStatusChangedEvent` → delivery dispatch skipped → order stuck at
  PACKED/READY_FOR_DISPATCH with no booking (compounds D1).
- `SupportReplyEvent` → customer never notified.

## Finding E2 — Listener failure handling (PARTIAL)

`DeliveryDispatchService.onOrderStatusChanged` catches all exceptions and
logs WARN — safe but silent-ish; no metric. Email listeners: exceptions in
`@Async` AFTER_COMMIT listeners propagate to `SimpleAsyncUncaughtExceptionHandler`
(default: logs). No DLQ, no retry, no alert.

## Recommendation (MySQL outbox — no new infra)

1. `event_outbox` table: `id, aggregate_type, aggregate_id, event_type,
   payload JSON, occurred_at, published_at NULL, attempts, last_error`.
   Written **in the same TX** as the business change (replaces
   `publishEvent` calls or wraps them).
2. Publisher relay: scheduled job (GET_LOCK, reuse `SchedulerJobs` pattern)
   SELECT … FOR UPDATE SKIP LOCKED unpublished rows → publish to listeners →
   mark `published_at`; retry with backoff; DEAD after N attempts + ERROR log
   (mirror `WebhookEvent` machinery — proven pattern already in codebase).
3. Keep `@TransactionalEventListener` semantics by having the relay publish
   *after* marking, or simplify: listeners become plain `@EventListener`/
   `@Async` consumers of the relayed event.
4. Alternatively evaluate **Spring Modulith Event Publication Registry**
   (externalized event publication) — but it adds a dependency and still
   needs a durable store for JVM-crash safety; the hand-rolled outbox table
   reuses existing patterns and is ~200 LOC. Recommend hand-rolled for
   Boot 4.1.3 certainty.
5. Interim cheap fix (no schema): scheduled sweep for orders in
   PACKED/READY_FOR_DISPATCH older than X min with no LIVE booking →
   `dispatchForOrder` (fixes D1's worst case). Confirmation-email loss remains
   acceptable-ish (customer sees order in app) but outbox is the real fix.

## Stable IDs / correlation

Events carry orderId/userId but **no event ID or correlation ID**. `requestId`
exists in logs via `RequestIdFilter`. Outbox rows should carry `event_id`
(UUID) + optional `correlation_id` for tracing.
