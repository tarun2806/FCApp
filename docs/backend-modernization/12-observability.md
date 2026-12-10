# 12 — Observability & Operations

## Present (verified)

- **Request correlation**: `RequestIdFilter` + log pattern `%5p [requestId=%X{requestId:-}]`.
- **Actuator**: `health`, `metrics` exposed; Redis health opt-in
  (`F2C_REDIS_HEALTH_ENABLED`); `server.shutdown: graceful` + 30s drain.
- **Micrometer counters**: `f2c.payment.gateway.init.success|failure`.
- **Structured-ish logs**: SLF4J, warn/error on dispatch failures, webhook
  dead-letters, stuck refunds, scheduler outcomes.
- **Audit trail**: `audit_log` via `AuditService` on staff mutations
  (orders, stock, refunds, auth events).

## Gaps

- **O1:** Metrics coverage is thin — only payment init counters. Missing:
  order lifecycle transitions, dispatch attempts/failures, webhook
  processed/failed/dead, reservation expiry counts, scheduler job durations,
  HTTP latency histograms (Boot auto-timers exist for MVC if
  `management.metrics.web.server.request` enabled — verify), DB pool
  (Hikari metrics auto if micrometer registry present).
- **O2:** No tracing (OpenTelemetry) — acceptable per constraint (no
  disproportionate infra); requestId gives basic correlation. Document as
  deliberate.
- **O3:** Log aggregation/alerting is infra-side (CloudWatch assumed via
  Terraform) — not verifiable in repo; document required alerts:
  payment init failure rate, webhook DEAD count, stuck REQUESTED refunds,
  dispatch waterfall exhaustion (`log.warn "exhausted all providers"` —
  should become a metric+alert), scheduler lock contention, Redis down.
- **O4:** `/actuator/metrics` exposure — confirm ALB/auth boundary in prod
  (same as S2).
- **O5:** No business dashboards/metrics endpoint for ops (e.g., stuck
  orders count) — the admin UI partially covers; a `/admin/ops/health`
  summary could help but is optional.

## Secrets in logs

Verified: OTP codes only via `F2C_DEV_OTP` (dev), tokens never logged,
webhook payloads stored but not logged, audit `details` JSON sanitized
(`replace("\"","'")` on reason). PASS.
