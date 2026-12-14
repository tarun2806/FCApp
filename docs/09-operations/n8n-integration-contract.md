# F2C n8n Integration Contract

**Purpose:** Establish the hybrid architecture and security boundary before deploying workflows.

## 1. Ownership

| Concern | Authoritative owner |
|---|---|
| Orders, outlet assignment, pricing, coupons | Spring Boot |
| Stock, reservations, inventory movements | Spring Boot |
| Payment state, webhook verification, refunds, COD ledger | Spring Boot |
| Delivery eligibility, dispatch, booking state | Spring Boot |
| Customer/staff authorization and permissions | Spring Boot |
| Durable event identity and persistence | Spring Boot transactional outbox |
| External messages, provider integrations, scheduled reports, approval routing | n8n may orchestrate through authenticated APIs |
| Final approval and audit record | Backend API / authorized human |

n8n is not a second backend or source of truth.

## 2. Database and network restrictions

- **Never give n8n a MySQL credential or connection string.**
- Do not expose MySQL to the n8n container/network. Keep the database on the private backend network.
- No SQL, ORM, database, or generic DB nodes in F2C workflows.
- Do not read/write any F2C table, including `event_outbox`.
- n8n interacts with F2C only through purpose-built HTTPS endpoints and a least-privilege service identity.
- Backend-to-n8n webhooks require TLS, signature/secret authentication, bounded payloads, and replay protection.

## 3. Event flow

1. A Spring Boot domain service changes business state and emits an event in the same transaction.
2. `DomainEvents` writes configured types to `event_outbox`; the relay claims, retries, and records delivery.
3. A future dedicated outbox consumer may POST an allowlisted event envelope to an n8n webhook. n8n must not poll MySQL.
4. Envelopes should include `eventId`, `eventType`, `aggregateType`, `aggregateId`, `occurredAt`, `schemaVersion`, and only minimum approved payload fields.
5. n8n orchestrates external work and calls backend endpoints. The backend revalidates state, outlet scope, authorization, idempotency, and business rules.

**Current state:** Batch 1 enables durable backend dispatch for `OrderStatusChangedEvent`; it does not yet connect n8n. Add an n8n consumer only after its event contract and security review.

## 4. Commands n8n must never execute directly

Do not let n8n create/cancel/fulfil orders; reserve/release/consume/adjust stock; select an outlet; capture/refund/change a payment; book/cancel delivery; change user roles/consent/account state; or approve supplier POs/stock corrections without a backend approval record.

Instead, n8n can request backend commands such as sending an approved notification, creating a draft reorder recommendation, or recording an authorized approval. Backend policy and persistence remain authoritative.

## 5. Reliability requirements

Every production workflow must use stable backend `eventId` as its idempotency key, ignore already-completed IDs, set bounded timeouts and exponential retries, route exhausted failures to a visible error workflow/operations queue, and include workflow/schema versions. Never retry unknown payment/refund outcomes; request backend reconciliation instead. Record outcomes without unnecessary customer PII and respect notification consent, preferences, and quiet hours.

Workflow retry is not permission to repeat a business command. The backend endpoint independently enforces idempotency.

## 6. Security and privacy

- Store tokens/provider keys in n8n Credentials or approved secret storage, never in exported workflow JSON, source control, execution notes, or plaintext config.
- Use dedicated service identities and narrow endpoint scopes; rotate credentials.
- Protect editor access and the encryption key; restrict public webhook exposure.
- Redact OTPs, auth tokens, payment data, addresses, phone numbers, emails, and raw provider bodies from logs.
- Define execution-data retention and deletion. Human approvals must be attributable and recorded by the backend.

## 7. Operational standards

- Name workflows `F2C-{DOMAIN}-{NN}-{TRIGGER}` (example: `F2C-OPS-01-DAILY-OUTLET-REPORT`).
- Version workflow exports without credentials; document trigger, input schema, API scopes, retries, owner, and rollback.
- Attach an error workflow to every production workflow.
- Start with regular single-instance execution; do not enable queue mode/Redis workers until measured volume requires it.
- Monitor failed executions, latency, queue depth, backend API errors, and repeated idempotency conflicts.
- Keep n8n on a private network segment with outbound internet only where required and no route to MySQL.

## 8. Go-live gate

A workflow is not production-ready until backend contract, authentication, least privilege, idempotency, retry/timeout behavior, duplicate delivery, error workflow, audit trail, retention, operator runbook, and rollback have been tested.
