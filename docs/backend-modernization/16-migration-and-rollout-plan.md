# 16 — Migration & Rollout Plan

## Phase A — Safe correctness fixes (no schema, low risk) — DO FIRST

| # | Change | Files | Risk | Rollback |
|---|---|---|---|---|
| A1 | Map `OptimisticLockException`/`ObjectOptimisticLockingFailureException` → 409 CONFLICT in `GlobalExceptionHandler` | 1 file + test | trivial | revert |
| A2 | Dispatch-recovery sweep: scheduled job — orders in PACKED/READY_FOR_DISPATCH older than N min (default 10) with no LIVE booking → `dispatchForOrder` (idempotent) | `SchedulerJobs`, `DeliveryDispatchService` (add `findStuckDispatchable`), maybe repo query | low — idempotent, GET_LOCK guarded | feature-flag `f2c.delivery.dispatch-sweep-enabled` default true; disable = revert |
| A3 | `capture()` under `findByIdForUpdate` (pessimistic) or conditional status UPDATE — closes double-CHARGE window (P2) | `PaymentService`, `PaymentRepository` (method exists) | low | revert |
| A4 | ArchUnit dependency rules test (common→nothing, no cycles) — starts enforcing M-rules before refactor | new test dep + 1 test class | none (test-only) | remove test |

## Phase B — Module boundary cleanup (medium)

| # | Change | Risk | Notes |
|---|---|---|---|
| B1 | Move `SchedulerJobs` → `application/jobs` (or per-module) + `SchedulerLock` component stays in common | low | mechanical move; update imports |
| B2 | `payment.api.PaymentFacade` — order modules depend on facade; payment keeps order entity reads (documented exception) OR introduce `order.api` read port | medium | biggest refactor; do behind tests |
| B3 | Break `auth↔user`: relocate `EmailVerificationService` token issuance or `UserProfileDto`/`ProfileAssembler` to user module | medium | pick direction after B2 pattern proven |
| B4 | Audit read-model: `AuditLogMapper`/`AdminAuditController` consume store/user DTOs | low-medium | or relocate endpoints |

## Phase C — Durable events (schema + relay)

| # | Change | Migration | Risk |
|---|---|---|---|
| C1 | `V0038__event_outbox.sql` — table + indexes `(published_at, id)`, `(aggregate_type, aggregate_id)` | additive, safe | low |
| C2 | `EventOutbox` entity + `OutboxWriter` (in-TX insert replacing/augmenting `publishEvent`) + relay job (SKIP LOCKED, backoff, DEAD) | code | medium — dual-publish risk during rollout: choose ONE path per event type; ship behind `f2c.events.outbox-enabled` flag |
| C3 | Migrate event types one at a time: OrderStatusChangedEvent first (delivery dispatch — highest value), then OrderPlaced/Delivered, CustomerRegistered, SupportReply | staged | medium |
| C4 | Retention job for published outbox rows (>30d) | low | low |

## Phase D — Performance/ops (measure first)

- D1: k6 baseline on top-5 endpoints → then Caffeine catalogue cache if justified.
- D2: EXPLAIN-driven index additions only where scans proven (new migrations).
- D3: Retention jobs for `stock_movements`, `audit_log`, `webhook_events` PROCESSED, `delivery_events`.
- D4: Enable `F2C_REDIS_HEALTH_ENABLED=true` + alerts in prod; Micrometer counters for dispatch/webhook/scheduler.

## Rollout order & gates

1. A-phase: single PR, all tests targeted, deploy anytime (no schema).
2. B-phase: per-item PRs; full auth/order/payment regression per AGENTS.md.
3. C-phase: behind flag; verify outbox drain in staging; enable per event type.
4. D-phase: measurement-driven; each item independently revertible.

## Rollback strategy

- All changes additive or flag-gated; DB changes are new migrations only
  (rollback = deploy previous image; new tables harmless if unused).
- Outbox flag `f2c.events.outbox-enabled=false` instantly reverts to
  in-memory events (documented degradation).
- No API contract changes anywhere in the plan → zero client coordination.
