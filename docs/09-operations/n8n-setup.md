# n8n Setup — F2C Event Intake

## Topology

```
F2C backend ──HTTPS POST──► n8n Webhook node (/webhook/f2c-events)
                                │ verify signature + timestamp + dedupe
                                ▼
                          Switch on eventType → per-automation workflows
                                │
                                ▼
                     backend APIs (JWT service account) for any state change
                     notification providers (email/SMS/push) for comms
```

## Credential rules (mandatory)

1. **No MySQL/F2C database credentials in n8n.** No SQL, ORM, or DB nodes against F2C.
2. n8n may call F2C backend REST APIs only, with a dedicated service-account JWT (outlet-scoped where applicable).
3. The webhook signing secret lives in n8n credentials/env — never in workflow JSON exports committed to git.
4. Workflow exports in this repo must contain placeholders, not secrets.

## Webhook verification (Code node, first step of every intake workflow)

```javascript
// Input: headers + raw body string (use "Raw Body" webhook option)
const crypto = require('crypto');
const secret = $env.F2C_N8N_SIGNING_SECRET;           // or n8n credential
const ts = $json.headers['x-f2c-timestamp'];
const sig = $json.headers['x-f2c-signature'];         // "sha256=<hex>"
const body = $json.rawBody;                            // exact bytes received

// 1. Freshness — reject replays older than 5 minutes
if (Math.abs(Date.now()/1000 - Number(ts)) > 300) {
  return [{ json: { reject: 'stale_timestamp' } }];
}
// 2. Signature — HMAC(secret, ts + "." + rawBody)
const expected = 'sha256=' + crypto
  .createHmac('sha256', secret)
  .update(ts + '.' + body)
  .digest('hex');
const a = Buffer.from(sig || ''), b = Buffer.from(expected);
if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
  return [{ json: { reject: 'bad_signature' } }];
}
return [{ json: JSON.parse(body) }];
```

## Idempotency / dedupe

- Dedupe key: `deliveryId` (equals outbox `eventId`). Store processed IDs in n8n static data, Redis, or a small backend API — never in F2C MySQL.
- Outbox delivery is **at-least-once**: the same `deliveryId` WILL arrive again after backend retries. Treat duplicates as normal.
- Respond `200` quickly after durable acceptance; do long work asynchronously (n8n "Wait"/sub-workflow or respond-then-continue pattern) so backend retries don't pile up.

## Failure handling

- n8n workflow errors: attach the instance-level **Error Workflow** (n8n Settings → Error Workflow) that posts to the ops alert channel.
- Backend side: non-2xx from the webhook → outbox FAILED → exponential backoff → DEAD after 8 attempts → visible via `GET /api/v1/admin/automation/outbox?status=DEAD`.
- Manual recovery: fix the cause, then `POST /api/v1/admin/automation/outbox/{id}/retry`.

## Environments

| | dev | staging | prod |
|---|---|---|---|
| `F2C_N8N_ENABLED` | optional | true | true |
| Webhook URL | local n8n | staging n8n | prod n8n |
| Signing secret | dev-only secret | staging secret | prod secret (rotate independently) |
| Event types | all | all | curated per release |

Activate workflows only after the endpoint + secret are validated end-to-end (send a test `OrderStatusChangedEvent` and confirm signature verification + dedupe).
