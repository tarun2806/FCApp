# 17 — Final Readiness & Acceptance Classification

Audit completed 2026-12-10 against working tree (main @ e1e7012 + 123 WIP files).
Phase A fixes implemented and verified; Phases B–D proposed, awaiting approval.

## Requirement classification

| Requirement | Status | Evidence |
|---|---|---|
| Enforced module boundaries | **PARTIAL** | Rules defined (01/02); violations found: auth↔user, order↔payment cycles, common→domain inversion. No enforcement tests yet (A4 proposed) |
| No unintended circular dependencies | **FAIL→planned** | 2 confirmed package cycles + common inversion (02-M1/M2/M3). Java tolerates; breaks under Modulith/ArchUnit |
| Reliable order transitions | **PASS** | Explicit TRANSITIONS map + @Version + 409 mapping via ConcurrencyFailureException handler (verified in source — earlier G1 concern resolved) |
| No overselling under concurrent checkout | **PASS** | Atomic conditional UPDATE + row locks; `ConcurrencyIntegrationTest` + checkout suite green |
| Idempotent payment processing | **PASS** | Signature verify, dedup inbox, idempotency keys, post-commit init, reconcile sweep |
| Safe webhook handling | **PASS** | Raw-body signature verify, 256KB cap, insert-first dedup, backoff→DEAD, stuck-refund surfacing |
| No duplicate delivery dispatch | **PASS (was PARTIAL)** | Live-booking guard + attempted-provider set + persisted attempts; **gap D1 fixed this session** via `redispatchStuckOrders` sweep |
| Recoverable event processing | **PARTIAL** | AFTER_COMMIT listeners correct but in-memory — crash window loses events (07-E1). Outbox proposed (Phase C) |
| Customer/outlet data isolation | **PASS** | Filter-level role gate, outlet-scope cache w/ eviction, ownership checks |
| Safe Redis degradation | **PASS** | Fail-closed auth rate limits; fail-open replay (safe); local fallback; prod=redis |
| Observable operational failures | **PARTIAL** | requestId, audit, some counters/logs; metrics gaps listed (12-O1/O3) |
| Valid database migrations | **PASS** | Flyway validate + `DatabaseSchemaMigrationTest`; V0037 current; new work = new migrations only |
| No regression in customer/admin APIs | **PASS** | Zero contract changes proposed or made |
| No unnecessary infrastructure | **PASS** | MySQL outbox chosen over Kafka; no new infra added |

## Changes implemented this session (Phase A subset)

1. **Dispatch-recovery sweep** — `DeliveryDispatchService.redispatchStuckOrders()`
   + `OrderRepository.findTop50ByStatusInAndUpdatedAtBefore…` + scheduled job
   `SchedulerJobs.redispatchStuckOrders` (GET_LOCK `f2c:job:delivery-dispatch-sweep`,
   120s delay, flags `f2c.delivery.dispatch-sweep-enabled` /
   `dispatch-sweep-stale-minutes:10`). Heals orders stuck at
   PACKED/READY_FOR_DISPATCH whose AFTER_COMMIT dispatch event was lost.
2. **Capture race closed** — `PaymentService.capture()` now re-reads under
   `findByIdForUpdate` and no-ops if already CAPTURED; returns the locked
   entity so `verifyRazorpay` reports accurate status. Prevents duplicate
   CHARGE transaction rows when client-verify races a webhook.

## Test evidence

- `mvn compile` clean.
- `PaymentDeliveryIntegrationTest`: **6/6 PASS, 74.04s** (Testcontainers) —
  covers payment capture paths + delivery waterfall incl. provider-exhaustion.

## Prioritized remaining work (needs approval)

1. **C1–C3: MySQL event outbox** — highest-value remaining item (E1).
2. **B2/B3: payment facade + auth↔user cycle break** — boundary cleanup.
3. **A4: ArchUnit rules** — cheap enforcement of the agreed dependency rules.
4. **D1: k6 baseline → catalogue cache** — measure first.
5. **Retention jobs** for movements/audit/webhook/outbox tables.
6. Observability counters for dispatch/webhook/schedulers + prod alerts.

## Bottom line

The backend is **already substantially hardened** — most of the brief's
ambitions (atomic inventory, idempotent payments, webhook durability,
RBAC, rate limiting, scheduler safety) are implemented and tested. The two
real architectural gaps are **event durability** (in-memory pub/sub) and
**unenforced module boundaries** (2 package cycles + common inversion).
Both have concrete, low-infra plans above. Phase A fixes close the worst
operational hole (silent dispatch loss) without schema changes.
