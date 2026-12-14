# F2C Automation Event Catalog

Events persisted to `event_outbox` and eligible for n8n delivery. Only types listed in `F2C_OUTBOX_TYPES` are persisted; only the intersection with `F2C_N8N_EVENT_TYPES` reaches n8n.

## Current events

| eventType | Producer | Payload (domain record) | Consumers | n8n use |
|---|---|---|---|---|
| `OrderStatusChangedEvent` | `AdminOrderService`, `OrderService` (customer cancel) | `{orderId, storeId, fromStatus, toStatus}` | `DeliveryDispatchOutboxConsumer` (dispatch + booking sync), `N8nWebhookOutboxConsumer` (when enabled) | Status notifications, delay escalation (DEL-27), reports |
| `OrderPlacedEvent` | `CheckoutService.placeInTransaction` | order placement record | legacy post-commit listeners (notifications) | Welcome/ops alerts — add to outbox types only after consumer idempotency verified |
| `OrderDeliveredEvent` | delivery completion path | delivery record | legacy listeners | Feedback follow-up (CRM-43) |
| `CustomerRegisteredEvent` | registration service | customer record | legacy listeners | Welcome workflow (CRM-39) |
| `SupportReplyEvent` | `TicketService` | ticket/message refs | legacy listeners | Unread/reply notifications (OPS-47) |

## Envelope

See `automation-architecture.md` — schema v1 fields: `deliveryId`, `eventId`, `eventType`, `schemaVersion`, `aggregateType`, `aggregateId`, `occurredAt`, `correlationId`, `causationId`, `payload`.

## Adding a new event type (checklist)

1. Create the domain event record under `common/event/` or the owning module.
2. Emit via `DomainEvents` inside the business transaction.
3. Add the simple class name to `F2C_OUTBOX_TYPES` **only if** every consumer is idempotent.
4. Register an `OutboxConsumer` for internal handling, or add the type to `F2C_N8N_EVENT_TYPES` for external fan-out (or both — multi-consumer fan-out is supported).
5. Document it in this catalog; add a dedupe/idempotency test.
6. Email/notification event types stay off the outbox until provider-send idempotency keys exist.

## PII note

Payloads may contain customer names, phones, addresses, order contents. n8n workflows must minimize retention, never log payloads wholesale, and route communications through approved channels only.
