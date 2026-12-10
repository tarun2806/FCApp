# 13 — Resilience & Failure Recovery

## Verified mechanisms

| Concern | Mechanism | Verdict |
|---|---|---|
| Graceful shutdown | `server.shutdown=graceful`, 30s lifecycle timeout, ALB drain note | PASS |
| Provider timeouts | Razorpay RestClient 3s connect/10s read (REL-02); geo 3s/5s | PASS |
| Provider call in TX | payments post-commit (SEC-04); delivery booking inside dispatch TX — acceptable today, flag for real adapters (D3) | PASS/PARTIAL |
| Retries | webhook FAILED→backoff→DEAD; payment reconcile sweep; gateway-init retry via replay+sweep; **no blind retries on non-idempotent calls** — refunds deliberately never auto-retried | PASS |
| Circuit breakers | none — justified at current scale (few providers, bounded timeouts, sweeps heal) | N/A acceptable |
| Multi-instance jobs | MySQL `GET_LOCK` per job; SKIP LOCKED reapers | PASS |
| Redis outage | rate-limit fail-closed on auth (SEC-06); replay store fails open (safe); local fallback config exists | PASS |
| DB outage | Hikari `connection-timeout` 30s; readiness via actuator health | PASS |
| Startup | Flyway validate+migrate on boot; ephemeral JWT keys dev-only | PASS |
| Idempotent recovery | checkout idempotency-key; refund idempotency-key; webhook dedup; payment resume endpoint; replay paths | PASS |

## Gaps

- **Res1:** `@Async` listeners have no retry/DLQ — covered by outbox
  recommendation (07-E1).
- **Res2:** No `@Retryable`/resilience4j anywhere — deliberate; timeouts +
  sweeps cover current providers. Revisit when real courier adapters land
  (they'll need timeouts + possibly CB per provider).
- **Res3:** `DeliveryDispatchService` catches all exceptions and only WARNs —
  a persistent dispatch failure (e.g., DB down inside listener) is silent
  except logs; add metric (O1) + the D1 recovery sweep.
- **Res4:** Thread pools: `@Async` default executor unbounded-ish
  (SimpleAsyncTaskExecutor per task?) — verify `AsyncConfig` exists or
  configure a bounded `ThreadPoolTaskExecutor` to prevent email/dispatch
  stampedes. **Check during implementation.**
- **Res5:** Request cancellation/timeout on MVC — no explicit servlet async
  timeout config; defaults fine for REST.
