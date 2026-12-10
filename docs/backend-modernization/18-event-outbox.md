# 18 — Transactional Outbox (Phase C implementation)

Status: **IMPLEMENTED** — flag-gated, disabled by default (`f2c.events.outbox.types` empty).

## 1. Problem (from 07-event-processing.md)

Domain events were published via `ApplicationEventPublisher` and consumed by
`@Async @TransactionalEventListener(AFTER_COMMIT)` listeners — entirely
in-memory. A JVM crash between business-commit and listener execution
permanently lost:

- `OrderPlacedEvent` → order-confirmation email
- `OrderStatusChangedEvent` → **delivery dispatch** (PACKED/READY_FOR_DISPATCH)
- `OrderDeliveredEvent` → delivery-feedback email
- `CustomerRegisteredEvent` → welcome email
- `SupportReplyEvent` → support-reply email

## 2. Design

```
business TX ──► DomainEvents.emit(event, aggType, aggId)
                    │  type ∈ f2c.events.outbox.types ?
                    ├─ no  → ApplicationEventPublisher (legacy path, unchanged)
                    └─ yes → INSERT event_outbox row  ◄── same TX, atomic
                                   │ commit
                                   ▼
                    OutboxRelay (scheduled, GET_LOCK f2c:job:event-outbox-relay)
                    1. claim TX: SELECT ... FOR UPDATE SKIP LOCKED (batch ≤ 50)
                       PENDING|FAILED & next_attempt_at<=now → PROCESSING, attempts++
                    2. commit claim  ← locks released BEFORE any external call
                    3. per event, no TX held: OutboxConsumer.consume(row)
                    4. finalize TX per event: PROCESSING→PROCESSED | FAILED(+backoff) | DEAD
```

Key properties:

- **Atomicity**: the outbox row is written by `DomainEvents.emit` inside the
  caller's transaction — commit persists event+state together; rollback leaves
  neither (verified by test).
- **At-least-once**: a crash between consumer success and the PROCESSED commit
  redelivers the event. Consumers must be idempotent (eventId / business keys).
- **No TX during external calls**: claim commits before `consume()` runs;
  each finalize is its own short TX. `DeliveryDispatchService
  .handleOrderStatusChanged` keeps its `REQUIRES_NEW` boundary.
- **Multi-instance safe**: scheduled entry pins a single physical JDBC
  connection (`autoCommit=true`, no open transaction) for `GET_LOCK` → relay →
  `RELEASE_LOCK` (`f2c:job:event-outbox-relay`); the claim query's `SKIP LOCKED`
  makes concurrent `processBatch()` calls disjoint even without the named lock.
- **No silent fallback on serialization failure**: if an outbox-enabled event
  fails JSON serialization, `DomainEvents.emit` throws `IllegalStateException`
  so the business transaction rolls back rather than dropping durability.
- **Normalized event-type config**: `f2c.events.outbox.types` trims whitespace,
  ignores empty tokens, and rejects duplicates at startup.
- **Ordering**: claims are `ORDER BY id` and delivery is sequential per relay
  cycle → per-aggregate order preserved for events emitted in order.
- **No double-handling during migration**: the flag is evaluated once, at
  publish time, inside the business TX. A listed type never reaches
  `ApplicationEventPublisher`; an unlisted type never touches the outbox.

## 3. Schema — V0038__event_outbox.sql

| column | purpose |
|---|---|
| `id` | bigint AI PK — claim ordering |
| `event_id` | UUID, UNIQUE — stable consumer dedupe key |
| `event_type` | simple record class name (`OrderPlacedEvent`) |
| `aggregate_type` / `aggregate_id` | e.g. `ORDER`/`F2C-2025-000123` |
| `payload` | JSON-serialized event record |
| `occurred_at` | event time (UTC) |
| `status` | PENDING→PROCESSING→PROCESSED/FAILED→DEAD (CHECK constraint) |
| `attempts`, `next_attempt_at` | retry bookkeeping |
| `processing_started_at` | stale-claim detection |
| `processed_at`, `last_error` (≤500 chars, no payload) | audit |
| `created_at`, `updated_at` | Hibernate-managed (repo convention) |

Indexes: `uk_event_outbox_event_id`, `idx_outbox_pending(status,next_attempt_at,id)`
(claim scan), `idx_outbox_aggregate`, `idx_outbox_processing(status,processing_started_at)`
(stale sweep). InnoDB/utf8mb4_0900_ai_ci per convention.

## 4. Components

| class | role |
|---|---|
| `common/event/OutboxEvent` | JPA entity + state transitions |
| `common/event/OutboxEventRepository` | `findDueForUpdate` (SKIP LOCKED), `findStaleProcessingForUpdate`, `deleteProcessedBefore` |
| `common/event/OutboxConsumer` | SPI — `eventTypes()` + `consume(OutboxEvent)` |
| `common/event/DomainEvents` | single emit() entry; flag-routed outbox vs legacy publisher |
| `common/event/OutboxRelay` | scheduled relay: lock, claim, deliver, finalize, recover, purge |
| `notification/email/TransactionalEmailOutboxConsumer` | OrderPlaced/CustomerRegistered/SupportReply/OrderDelivered → existing `handle*` methods |
| `delivery/service/DeliveryDispatchOutboxConsumer` | OrderStatusChanged → `DeliveryDispatchService.handleOrderStatusChanged` |

Publish sites now call `domainEvents.emit(event, aggType, aggId)`:
`CheckoutService` (OrderPlaced), `AdminOrderService` ×2 (StatusChanged),
`OrderService.onDelivered` (Delivered), `UserAccountServiceImpl` ×2
(Registered), `TicketService` (SupportReply).

## 5. Event → consumer matrix

| event | consumer | side effect | idempotency |
|---|---|---|---|
| OrderPlacedEvent | TransactionalEmailOutboxConsumer | confirmation email | email resend on redelivery is acceptable; order immutable |
| OrderStatusChangedEvent | DeliveryDispatchOutboxConsumer | dispatch/cancel/sync booking | live-booking guard + persisted per-provider FAILED attempts + provider idempotency keys; sweep backstop |
| OrderDeliveredEvent | TransactionalEmailOutboxConsumer (DeliveryFeedbackEmailListener) | feedback email | resend acceptable |
| CustomerRegisteredEvent | TransactionalEmailOutboxConsumer | welcome email | resend acceptable |
| SupportReplyEvent | TransactionalEmailOutboxConsumer | reply email | resend acceptable |

## 6. Retry / recovery / dead-letter

- Backoff: `30s × 2^(attempt-1)` capped at 30 min; `max-attempts` default 8 → DEAD.
- FAILED rows are reclaimable once `next_attempt_at` elapses.
- PROCESSING rows older than `stale-processing-minutes` (default 5) are
  requeued by the relay sweep (or DEAD-lettered if attempts exhausted).
- No consumer registered for a type → immediate DEAD + ERROR log (config bug,
  never spins).
- Logs record event id/type/attempt/error-class only — never payloads (PII).
- Purge: PROCESSED rows older than `retention-days` (default 30) deleted in
  bounded batches of 500 per cycle; FAILED/DEAD retained for inspection.

## 7. Reconciliation with dispatch-recovery sweep

Two dispatch triggers now exist, deliberately:

1. **Outbox consumer** (primary, once `OrderStatusChangedEvent` is flagged):
   near-real-time dispatch on the status transition.
2. **`redispatchStuckOrders` sweep** (backstop, unchanged): PACKED/
   READY_FOR_DISPATCH orders >10 min with no live booking.

They cannot double-book: `dispatchForOrder` returns early when a LIVE booking
exists and skips providers with persisted attempts; provider adapters carry
their own idempotency (`providerBookingId` lookups). Verified by
`orderStatusChangedEvent_dispatchesOnceAcrossRedelivery`.

## 8. Rollout

Flags (all env-overridable, see `application.yml` → `f2c.events.outbox`):

```
F2C_OUTBOX_ENABLED=true            # master switch for the relay
F2C_OUTBOX_TYPES=OrderStatusChangedEvent   # per-type CSV rollout flag
F2C_OUTBOX_POLL_MS / BATCH_SIZE / MAX_ATTEMPTS / STALE_MINUTES / RETENTION_DAYS
```

Recommended order:

1. Deploy with `F2C_OUTBOX_TYPES=` (empty) — zero behavior change.
2. Enable `CustomerRegisteredEvent` in staging → verify welcome emails.
3. Enable `OrderPlacedEvent`, `OrderDeliveredEvent`, `SupportReplyEvent`.
4. Enable `OrderStatusChangedEvent` last — watch `Auto-dispatched` logs and
   `delivery_bookings` for duplicates before prod.

**Rollback**: remove the type from `F2C_OUTBOX_TYPES` and restart. In-flight
outbox rows for that type have no consumer path issue — they remain in
`event_outbox` (FAILED→DEAD or PROCESSED). Rows already PROCESSED are done;
PENDING/FAILED rows for a now-unlisted type will DEAD-letter with "no consumer"
only if a consumer is missing — consumers are type-agnostic beans keyed by
`event_type`, so removing the flag does NOT remove the consumer; unlisted
 types simply stop being *written*. Already-persisted rows continue to be
delivered by the relay regardless of the flag (the flag gates writing, not
reading) — this is intentional: disabling a type must not strand committed
events. To fully halt delivery set `F2C_OUTBOX_ENABLED=false` (relay stops;
rows accumulate harmlessly and resume on re-enable).

## 9. Test evidence

`mvn test -Dtest='DomainEventsTest,OutboxRelayIntegrationTest'` —
**15/15 PASS** (~98 s IT + 2 s unit, Testcontainers MySQL 8.0.46):

| requirement | test |
|---|---|
| 1 rollback → no event | `rollback_leavesNoOutboxEvent` |
| 2 commit persists | `commit_persistsPendingOutboxEvent` |
| 3 crash durability | `committedEvent_survivesWithoutApplicationEventPublisher` |
| 4 concurrent claim | `concurrentClaims_neverOverlap` (two TXs, SKIP LOCKED disjoint) |
| 5 retry+backoff | `failingConsumer_retriesWithBackoff_thenSucceeds` |
| 6 DEAD | `exhaustedAttempts_eventBecomesDead` (8 attempts) |
| 7 stale PROCESSING | `staleProcessing_rowIsRequeued` |
| 8 dup delivery | `duplicateDelivery_doesNotDuplicateSideEffects` |
| 9 ordering | `eventsAreDeliveredInInsertionOrder` |
| 10 dispatch idempotency + sweep | `orderStatusChangedEvent_dispatchesOnceAcrossRedelivery` |
| 11 flags | `DomainEventsTest` ×4 + `unlistedEventType_isNotWrittenToOutbox` |
| 12 sweep regression | same test asserts `redispatchStuckOrders()==0` with live booking; `PaymentDeliveryIntegrationTest` re-run |

Regression (same run, post-change source): `PaymentDeliveryIntegrationTest`
**6/6 PASS (109 s)**, `OrderLifecycleIntegrationTest` **9/9 PASS (112 s)** —
confirms legacy event path, dispatch listener refactor, and capture lock are
unaffected with the outbox flag empty.

## 10. Remaining risks / runbook

- Email consumers are at-least-once → duplicate emails possible on redelivery
  (rare; crash-window only). If unacceptable, add a `notification_log`
  dedupe keyed on eventId later — not implemented (scope).
- `OrderStatusChangedEvent` carries no ordering key beyond row id; two rapid
  transitions emit two rows delivered in order — dispatch only acts on
  PACKED/READY_FOR_DISPATCH so intermediate states are no-ops.
- Ops: monitor `event_outbox` — `SELECT status, COUNT(*) ... GROUP BY status`;
  alert on DEAD > 0 or FAILED growing; `last_error` is sanitized (tokens,
  credentials, emails, phones, and JSON/HTML bodies redacted; ≤500 chars).
- Purge keeps table bounded; do not delete FAILED/DEAD manually without
  checking `last_error`.
