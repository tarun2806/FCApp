# F2C Automation Architecture

**Status:** Phase 1 foundation · Spring Boot owns all business state · n8n is orchestration-only.

## Components

| Layer | Component | Responsibility |
|---|---|---|
| Source of truth | Spring Boot services | Orders, stock, payments, refunds, delivery, tickets, approvals — all state transitions, authz, idempotency, audit |
| Durable events | `event_outbox` table (V0038) + `DomainEvents` | Business events written in the same DB transaction as the change |
| Relay | `OutboxRelay` | Claims PENDING rows `FOR UPDATE SKIP LOCKED`, delivers at-least-once outside DB tx, exponential backoff (30 s → 30 min cap), `max-attempts` → DEAD, stale-PROCESSING recovery, bounded purge |
| Consumers | `OutboxConsumer` SPI | One or more consumers per event type (fan-out supported since Phase 1). Current: `DeliveryDispatchOutboxConsumer`, `TransactionalEmailOutboxConsumer` (email types stay off outbox until provider-send idempotency), `N8nWebhookOutboxConsumer` (when enabled) |
| Schedulers | `SchedulerJobs` | Named-lock (`GET_LOCK`) jobs: reservation expiry, dispatch sweep, order-ops SLA, substitution timeout, notification dispatch, webhook retry, payment reconcile |
| External orchestration | n8n | Receives signed event webhooks; sends notifications/reports/escalations; calls backend APIs for any state change. **Never** DB access, never direct writes |
| Ops visibility | `AdminAutomationController` | `GET /api/v1/admin/automation/outbox` (+`/summary`), `POST .../{id}/retry` — SUPER_ADMIN/BUSINESS_OWNER only, payloads never exposed |

## Event flow

```
Business tx ──► event_outbox (PENDING, same commit)
                     │
        OutboxRelay poll (5 s, named lock, SKIP LOCKED)
                     │
        claim → PROCESSING → consumers (outside tx)
                     │
        all succeed → PROCESSED
        any fail    → FAILED + backoff → retry → DEAD after max-attempts
                     │
        N8nWebhookOutboxConsumer → HTTPS POST signed envelope → n8n
                     │
        n8n → notifications / reports / approvals → backend APIs (JWT, outlet scope)
```

## Envelope (schema v1)

`deliveryId` (= outbox `eventId`, the idempotency key) · `eventId` · `eventType` · `schemaVersion` · `aggregateType` · `aggregateId` · `occurredAt` · `correlationId`/`causationId` (reserved, currently null — outbox does not track them yet) · `payload` (serialized domain record; may contain PII — receivers must not log wholesale).

## Security model

- **Signature:** `X-F2C-Signature: sha256=<hex HMAC-SHA256(secret, timestamp + "." + rawBody)>`; secret from `F2C_N8N_SIGNING_SECRET` env only.
- **Freshness:** `X-F2C-Timestamp` (epoch seconds); receivers reject outside a ±5 min window (replay protection).
- **Idempotency:** receivers dedupe on `X-F2C-Delivery-Id` (= `eventId`); outbox is at-least-once so duplicates are expected.
- **No DB access:** n8n has no MySQL credentials and no SQL/HTTP-DB nodes; all mutations via authenticated backend APIs.
- **Log redaction:** outbox `lastError` and relay logs strip bodies, tokens, emails, phones (`OutboxRelay.formatSafeError`, `OutboxEvent.truncate`).

## Configuration

| Env var | Default | Purpose |
|---|---|---|
| `F2C_OUTBOX_ENABLED` / `F2C_OUTBOX_TYPES` | true / `OrderStatusChangedEvent` | Which domain events are persisted |
| `F2C_N8N_ENABLED` | false | Master switch for webhook delivery |
| `F2C_N8N_WEBHOOK_URL` | — | n8n webhook endpoint (required when enabled) |
| `F2C_N8N_SIGNING_SECRET` | — | Shared HMAC secret (required when enabled) |
| `F2C_N8N_EVENT_TYPES` | `OrderStatusChangedEvent` | Comma-separated event types to forward (must also be in `F2C_OUTBOX_TYPES`) |
| `F2C_N8N_CONNECT_TIMEOUT_MS` / `F2C_N8N_READ_TIMEOUT_MS` | 3000 / 10000 | HTTP timeouts |
| `F2C_OUTBOX_*` | see `application.yml` | poll delay, batch, max attempts, stale minutes, retention |

## Failure & recovery

- n8n down/5xx/timeout → consumer throws → relay marks FAILED, exponential backoff, DEAD after `max-attempts` (default 8).
- DEAD events: `GET /api/v1/admin/automation/outbox?status=DEAD` → inspect `lastError` → `POST .../{id}/retry` requeues.
- Multi-consumer fan-out: if ANY consumer for a type fails, the row retries; all consumers must be idempotent.
