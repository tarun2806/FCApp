# n8n Workflow Standards — F2C

## Naming

`F2C-<DOMAIN>-<NN>-<slug>` e.g. `F2C-ORD-02-ack-sla-escalation`, `F2C-INV-13-low-stock-alert`, `F2C-OPS-48-daily-outlet-report`.

## Ownership & activation

- Every workflow has a named owner (team/person) recorded in the workflow description.
- Active/inactive state is an operational decision; deactivate during incidents, reactivate after fix. Record changes in the ops log.
- Critical workflows (payments, refunds, stock) require a second reviewer to activate.

## Input contract

All F2C-originated workflows receive the **AutomationEnvelope** (schema v1):

```json
{
  "deliveryId": "uuid — idempotency key, dedupe on this",
  "eventId": "uuid",
  "eventType": "OrderStatusChangedEvent",
  "schemaVersion": 1,
  "aggregateType": "Order",
  "aggregateId": "42",
  "occurredAt": "2026-12-12T03:00:00Z",
  "correlationId": null,
  "causationId": null,
  "payload": { "...": "domain event record — may contain PII" }
}
```

Headers: `X-F2C-Delivery-Id`, `X-F2C-Event-Id`, `X-F2C-Event-Type`, `X-F2C-Timestamp`, `X-F2C-Signature` (`sha256=` HMAC), `X-F2C-Schema-Version`.

## Required workflow structure

1. **Webhook** (raw body) → **Verify signature + timestamp** (see n8n-setup.md) → **Dedupe on deliveryId** → **Switch on eventType**.
2. **Error branch** → Error Workflow → ops alert. Never swallow errors silently.
3. **Backend calls** → authenticated REST (`Authorization: Bearer <service JWT>`), outlet-scoped endpoints for outlet data. Respect API idempotency keys where provided.
4. **No direct DB writes.** No price/qty computation that overrides backend authority — n8n routes and notifies; Spring Boot decides.

## Retry & duplicate handling

- Backend retries with backoff up to 8 attempts; expect duplicates — dedupe is mandatory, not optional.
- For long-running work, acknowledge the webhook first, then process asynchronously.
- n8n node retries: enable only for idempotent operations; cap attempts (≤3) with exponential backoff.

## Credential management

- Per-environment credentials; no shared secrets across dev/staging/prod.
- Rotate `F2C_N8N_SIGNING_SECRET` by updating both sides; in-flight retries with the old secret will fail signature checks — coordinate rotation during low traffic.

## Environments

Keep three separate n8n instances (or strictly separated folders + credentials): dev, staging, prod. Workflow JSON exports use placeholders (`{{$env.VAR}}`, credential references) — never literal secrets.
