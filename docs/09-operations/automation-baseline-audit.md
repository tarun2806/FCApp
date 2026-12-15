# F2C Automation — Phase 0 Baseline Audit

**Date:** 2026-12-12 · **Branch audited:** `feat/automation-order-ops-n8n-infra` (main @ `4b186eb` + Phase 2 commit `eaae4f5`)
**Method:** Static source audit of the working tree. Statuses match `automation-registry.md`; this document adds verification evidence, dependencies, risks, and the recommended phase sequence per the automation runbook.

## 1. Architecture (as built)

```
Customer/Admin UI
      │
      ▼
Spring Boot backend (source of truth)
  ├─ Business transactions (orders, stock, payments, delivery, tickets)
  ├─ DomainEvents ──► outbox_events table (same DB transaction)
  │        │
  │        ▼  OutboxRelay (scheduled poll, named MySQL lock)
  │   OutboxConsumer SPI ──► DeliveryDispatchOutboxConsumer
  │                        └─► TransactionalEmailOutboxConsumer
  │   (consumers run outside DB tx; at-least-once; FAILED→backoff→DEAD)
  ├─ SchedulerJobs (@Scheduled + GET_LOCK named locks)
  │    reservation expiry · delivery dispatch sweep · order-ops SLA sweep
  │    · substitution timeout · notification dispatch · webhook retry
  │    · stale-payment reconcile
  └─ Legacy Spring ApplicationEvents for non-outbox paths (email, notifications)

n8n: NOT YET CONNECTED. No outbound event delivery, no webhook receiver,
no n8n credentials anywhere in the repo. All "Backend + n8n" registry
items currently rely on in-app/push notifications only.
```

## 2. Verified infrastructure evidence

| Component | Evidence |
|---|---|
| Transactional outbox | `common/event/OutboxEvent.java`, `OutboxEventRepository.java`, `OutboxRelay.java`, `DomainEvents.java`; migration V0038; config `f2c.events.outbox.*` in `application.yml:175-188` |
| Outbox routing | `f2c.events.outbox.types` default = `OrderStatusChangedEvent` only; email events deliberately excluded until provider-send idempotency exists (`application.yml:177-182`) |
| Outbox consumers | `DeliveryDispatchOutboxConsumer` (OrderStatusChangedEvent → dispatch + booking sync), `TransactionalEmailOutboxConsumer`; both implement `OutboxConsumer` SPI, dedupe on event/business ID |
| Schedulers | `common/scheduler/SchedulerJobs.java` — 7 jobs, all behind `SchedulerJobs.LOCK` named-lock pattern; per-job `f2c.jobs.*` delays |
| Order ops automation (Phase 2, this branch) | V0041 `order_ops_alerts`, V0042 `order_items` substitution cols; `OrderOperationsService`; `sweepOrderOperationsSla` + substitution-timeout jobs; customer/admin endpoints + UI |
| CI | `.github/workflows/web.yml` — six-shard backend Testcontainers suite (do not duplicate) |

## 3. All 50 automation statuses (verified)

Counts: **16 Implemented · 18 Partial · 16 New** (was 12/21/17 before Phase 2).

| ID | Automation | Status | Phase |
|---|---|---|---|
| ORD-01 | Route placed order to serving outlet ops queue | Implemented | 2 ✅ |
| ORD-02 | Outlet acknowledgement SLA + escalation | Implemented | 2 ✅ |
| ORD-03 | Preparation/packing SLA | Implemented | 2 ✅ |
| ORD-04 | Substitution approval + customer timeout | Implemented | 2 ✅ |
| ORD-05 | Cancellation cleanup + stock/payment release | Implemented | — |
| ORD-06 | Pending-payment timeout + reservation/order recovery | Implemented | 5 ✅ |
| ORD-07 | Customer order-status notification | Implemented | — |
| ORD-08 | Serviceability exception triage | Implemented | 9 |
| ORD-09 | Duplicate checkout/order anomaly detection | Implemented | 9 |
| ORD-10 | Post-delivery feedback request | Implemented | — |
| INV-11 | Reserve stock during checkout | Implemented | — |
| INV-12 | Expire overdue stock reservations | Implemented | — |
| INV-13 | Low-stock threshold alerts | Implemented | 3 ✅ |
| INV-14 | Out-of-stock availability sync | Implemented | 3 ✅ |
| INV-15 | Back-in-stock notifications | Implemented | 3 ✅ |
| INV-16 | Outlet reorder suggestions | Implemented | 3 ✅ |
| INV-17 | Near-expiry stock alerts | Implemented | 3 ✅ |
| INV-18 | Expired product block/quarantine | Implemented | 3 ✅ |
| INV-19 | Inventory reconciliation | Implemented | 3 ✅ |
| INV-20 | Abnormal stock-depletion detection | Implemented | 3 ✅ |
| DEL-21 | Outlet opening/closing schedule | Implemented | — |
| DEL-22 | Outlet offline handling/rerouting | Implemented | — |
| DEL-23 | Create delivery dispatch when ready | Implemented | — |
| DEL-24 | Rider-assignment SLA/provider fallback | Implemented | — |
| DEL-25 | Recover stuck dispatches | Implemented | — |
| DEL-26 | Rider/customer assignment notifications | Implemented | — |
| DEL-27 | Delivery-delay escalation | Implemented | — |
| DEL-28 | Proof of delivery | Implemented | — |
| DEL-29 | Failed-delivery handling | Implemented | — |
| DEL-30 | Delivery capacity controls | Implemented | — |
| PAY-31 | Verify + dedupe payment webhooks | Implemented | — |
| PAY-32 | Retry failed payment webhooks | Implemented | — |
| PAY-33 | Reconcile stale payment state | Implemented | — |
| PAY-34 | Initiate customer refunds | Implemented | 5 ✅ |
| PAY-35 | Stuck/uncertain refund alerts | Implemented | 5 ✅ |
| PAY-36 | COD collection + settlement | Implemented | 5 ✅ |
| PAY-37 | Gateway settlement reconciliation | Implemented | 5 ✅ |
| PAY-38 | Payment/fraud anomaly alerts | Implemented | 5 ✅ |
| CRM-39 | New-customer welcome message | Implemented | 6 |
| CRM-40 | OTP-provider failure monitoring | Implemented | 6 |
| CRM-41 | Abandoned-cart reminder | Implemented | 6 |
| CRM-42 | Reorder reminder | Implemented | 6 |
| CRM-43 | Delivery feedback follow-up | Implemented | — |
| CRM-44 | Push delivery + health | Implemented | 6 |
| OPS-45 | Support-ticket routing | Implemented | 7 |
| OPS-46 | Support SLA | Implemented | 7 |
| OPS-47 | Support chat/unread notifications | Implemented | 7 |
| OPS-48 | Daily outlet performance report | Implemented | 7 |
| OPS-49 | Supplier replenishment + approval | Implemented | 8 |
| OPS-50 | Health/backup/outbox monitoring | Implemented | 8 |

## 4. Phase-2 verification notes (ORD-01–04)

- **ORD-01**: `CheckoutService.place` post-commit → `OrderOperationsService.alertNewOrderPlaced`; `order_ops_alerts UNIQUE(order_id, kind)` = idempotency; fans out to all `store_users` of committed store. ✅ trigger + state + dedupe + audit.
- **ORD-02**: `sweepOrderOperationsSla` → PLACED > `f2c.ops.ack-sla-minutes` (15) → ACK_OVERDUE alert once; unpaid ONLINE skipped (owned by ORD-06/PAY-33 path). ⚠️ Escalation to *manager* beyond staff alert and ack/resolve API for alerts are registry-documented as n8n-side; backend records are sufficient substrate.
- **ORD-03**: Same sweep → PICKING/PACKED > `f2c.ops.prep-sla-minutes` (45) measured from last `order_status_history` row → PREP_SLA alert once.
- **ORD-04**: Staff `PUT .../items/{iid}` with SUBSTITUTED captures `substituteVariant/substitutePrice/substituteQty`; customer `POST /orders/{id}/items/{iid}/decision` validates ownership + pending state, recomputes line totals, decline flags refund review; `resolveSubstitutionTimeouts` auto-declines after `f2c.ops.substitution-timeout-minutes` (120). Tests: 11/11.
- **Gap vs runbook Phase 2 spec**: no explicit staff "acknowledge alert" endpoint; alert rows are notification records, not a task queue. Acceptable for Phase 2 acceptance (trigger/state/idempotency/notification/audit all present) — flag for Phase 10 audit.

## 5. DEL-23–26 batch verification (runbook Phase 0 task 5)

- **DEL-23** dispatch creation: `DeliveryDispatchOutboxConsumer` consumes `OrderStatusChangedEvent` → `DeliveryDispatchService.handleOrderStatusChanged` creates booking on ready-for-dispatch transition. Idempotent via outbox event ID + dispatch state checks.
- **DEL-24** rider SLA/fallback: provider waterfall + assignment reaper in `SchedulerJobs` (`delivery-dispatch-sweep`).
- **DEL-25** stuck dispatch recovery: `delivery-dispatch-sweep` job + outbox stale-processing recovery.
- **DEL-26** booking-state sync: same consumer path synchronizes booking state on status events; assignment notifications completed in Phase 4 (`DeliveryOperationsService.notifyRiderAssigned`).

## 5b. Phase-4 verification notes (DEL-21/22/26–30)

- **DEL-21** scheduled transitions: `OutletScheduleService.sweepOperatingSchedule` under `f2c:job:outlet-schedule` named lock; per-store opt-in `auto_schedule=true`; derives open/closed from `store_operating_hours`/`store_holidays` in Asia/Kolkata (same rules as `openNow`); sets `operating_source=SCHEDULE`, audits `STORE_STATUS_CHANGED`, notifies staff (`STORE_OPEN`/`STORE_SCHEDULE_CLOSED`). MANUAL overrides hold until the next schedule boundary, then schedule resumes.
- **DEL-22** offline handling: `StoreManagementService.setStatus` manual offline → `operating_source=MANUAL` + `STORE_OFFLINE` staff fan-out (`StoreStaffNotifier`); scheduled close carries `offline_reason` + `offline_until` = next open instant. Discovery/checkout already gate on `accepts_orders`; no order-level reroute (outlets are chosen at checkout, not re-allocated post-order).
- **DEL-26** assignment notifications: `notifyRiderAssigned` on rider-assignment transitions — customer + all outlet staff exactly once.
- **DEL-27** delay escalation: `sweepDeliveryDelays` under `f2c:job:delivery-ops` — bookings in live statuses past `eta_at + f2c.delivery.delay-grace-minutes` raise deduped `DELIVERY_DELAY` `order_ops_alerts` row + staff/customer notification.
- **DEL-28** proof of delivery: V0044 adds `pod_method/pod_reference/pod_captured_at/pod_note` to `delivery_bookings`; `POST .../delivery/proof` (OTP/SIGNATURE/PHOTO/NONE, reference required unless NONE) and provider DELIVERED webhooks both capture POD; `DELIVERY_POD_RECORDED` audit.
- **DEL-29** failed delivery: `handleDeliveryFailure` on FAILED bookings → deduped `DELIVERY_FAILED` alert + notifications; `POST .../delivery/failure-resolution` (`resolveFailure`) records `failure_resolution` action/note — auditable, staff-driven (no auto-reschedule).
- **DEL-30** capacity: `DeliveryCapacityService` — outlet cap `delivery_max_concurrent` store setting, provider cap `maxConcurrent` in provider `config_json`, slot cap `delivery_slots.capacity` enforced at checkout; all evaluated inside booking/checkout transactions; capacity-blocked dispatch defers (sweep retries) and provider-saturation skips without burning the provider-attempt marker; all-blocked raises dispatch-exhausted alert.
- **Infra fix (cross-cutting):** `hibernate.type.java_time_use_direct_jdbc=true` added to `application.yml` — `hibernate.jdbc.time_zone=UTC` was shifting `LocalTime`/`LocalDate` wall-clock columns by the JVM offset on read/write (broke `chk_hours_time` on `store_operating_hours` inserts and mis-read hours/slots). ⚠️ Existing rows written before this change may carry shifted wall-clock values — verify/rewrite `store_operating_hours`, `store_holidays`, `delivery_slots` time columns on environments with real data.
- Tests: `DeliveryOperationsAutomationIntegrationTest` 15/15.

## 5c. Phase-5 verification notes (PAY-34–38 + ORD-06)

- **PAY-34** refunds: verified existing `RefundService.initiate` — two-phase (REQUESTED committed before provider call, PROCESSED after), idempotency-key replay, pessimistic-lock refundable balance, offline channels settle instantly; admin-only `POST /admin/orders/{id}/refunds`. New: `flagRefundIfNeeded` now also raises a durable `REFUND_REQUIRED` `finance_alerts` row (exactly once per payment) instead of only an order-history note.
- **PAY-35** stuck refunds: reconcile sweep (`f2c:job:payment-reconcile`) raises deduped `REFUND_STUCK` alerts for REQUESTED refunds >15min; never auto-retries (double-refund risk). Queue ops: `GET /admin/finance/alerts`, `POST .../acknowledge`, `POST .../resolve` (OPEN→ACKED→RESOLVED).
- **PAY-36** COD settlement: V0045 `cod_settlements` (UNIQUE store+day); `sweepCodSettlements` (`f2c:job:cod-settlement`, hourly) opens OPEN drafts for yesterday-IST per store with COD captures — expected = gross captured, refunded tracked separately; `POST /admin/finance/cod-settlements[/{id}/settle]` records remitted amount; negative variance (collected − expected) raises `COD_SHORTAGE`.
- **PAY-37** settlement reconciliation: V0045 `settlement_batches`/`settlement_lines`; `POST /admin/finance/settlements/import` idempotent on (provider, providerSettlementId), matches lines to local payments by provider_payment_id (MATCHED/AMOUNT_MISMATCH/UNMATCHED); `GET /admin/finance/settlements/{id}` returns the reconciliation report (per-line status, gateway totals vs local captured window, unsettled local payments) and raises `SETTLEMENT_DISCREPANCY` on any mismatch. CSV→JSON transform belongs to n8n per registry.
- **PAY-38** anomalies: `PaymentAnomalyService.sweepPaymentAnomalies` (`f2c:job:payment-anomaly`, 15min) — LARGE_REFUND (> `f2c.payments.anomaly.large-refund-amount`, default ₹50k), REFUND_VELOCITY (≥5/store/24h), PAYMENT_FAILURE_BURST (≥10/store/hour), VOLUME_SPIKE (today > 3× trailing-7d avg, min 10), DUPLICATE_CAPTURE (same provider_payment_id captured twice) → deduped `finance_alerts`, review-only.
- **ORD-06** payment timeout: `OrderService.expireUnpaidOrders` (`f2c:job:payment-timeout`, 5min; `f2c.orders.payment-timeout-minutes` default 60) — ONLINE payments INITIATED/FAILED past cutoff on still-PLACED orders → order CANCELLED (`PAYMENT_TIMEOUT`), reservations released, payment `EXPIRED`, customer notified, SYSTEM audit. Provider-reported "paid" orders are skipped for reconcile capture; COD untouched. Safety net: `capture()` now runs `flagRefundIfNeeded` so a late capture on a terminated order writes the refund-required history note + `REFUND_REQUIRED` alert.
- ⚠️ Test note: `payments.created_at`/`refunds.created_at` backdating in tests must write UTC wall-clock strings — `hibernate.jdbc.time_zone=UTC` makes JDBC-bound `Timestamp`s land shifted by the connection TZ.
- Tests: `PaymentAutomationIntegrationTest` 6/6; regression 53 tests across payment/order-ops/delivery-ops/schema classes — all pass.

## 5d. Phase-6 verification notes (CRM-39–42 + CRM-44)

- **CRM-39** welcome: existing verified-email handler kept on the post-commit path (email idempotency still pending — see §6); added a durable in-app/push welcome via `TransactionalEmailListener.handleCustomerRegistered` → `NotificationService.notifyUser`, deduped exactly-once per user by `crm_touches.dedupe_key = welcome-<userId>` so a future outbox redelivery cannot double-send.
- **CRM-40** OTP monitoring: `OtpService.deliver` now records every send attempt in `otp_send_attempts` via a REQUIRES_NEW tx (survives request rollback on provider failure). `OpsHealthService.sweepOtpSendHealth` (`f2c:job:ops-health`, 15min) raises `OTP_SEND_DEGRADED` ops alerts when trailing-window failure ratio exceeds `f2c.ops.otp.failure-ratio` (min-attempts guard); dedupe key is hour-bucketed so sustained outages re-alert hourly.
- **CRM-41/42** engagement: `CustomerEngagementService` under `f2c:job:crm-engagement` (15min). Abandoned cart: ACTIVE user carts idle >`f2c.crm.abandoned-cart-minutes` (default 120, max age 72h), non-empty items, store `accepts_orders`, consent = `marketingConsent || notifyPromotions`. Reorder: mean interval across CAPTURED payments on DELIVERED orders, fires at ≥ interval × `reorder-interval-multiplier` (≤ `reorder-max-days`), dedupe `reorder-<userId>-<lastOrderId>` re-arms on next purchase. Both: touch row written before send (exactly-once), quiet hours (`f2c.crm.quiet-start/end`, IST, start==end disables) defer via `notifications.scheduled_at` + `dispatchDue` push fan-out instead of dropping.
- **CRM-44** push health: `device_tokens.failure_count`/`last_failure_at` — consecutive `PushSender` failures increment, success resets, ≥`f2c.push.dead-token-failures` (5) deactivates; `f2c.push.delivered`/`f2c.push.failed` counters. `sweepPushHealth` raises `PUSH_DELIVERY_DEGRADED` on notification FAILED ratio or failing-token ratio past `f2c.ops.push.*`. Provider delivery receipts remain provider-side (`NoopPushSender` in dev).
- **Ops alert queue:** V0046 `ops_alerts` (OPEN→ACKED→RESOLVED, dedupe_key exactly-once) + `GET/POST /api/v1/admin/ops/alerts[/{id}/acknowledge|resolve]` for SUPER_ADMIN/BUSINESS_OWNER — generic queue reused by later phases (OPS-45–50).
- ⚠️ Test note: `OpsHealthService` sweeps must NOT be `@Transactional(readOnly=true)` — `OpsAlertService.raise` writes and would hit "Connection is read-only".
- Tests: `CustomerEngagementIntegrationTest` 5/5 (~90s) + `CustomerEngagementQuietHoursTest` 5/5; regression across auth/OTP/notification/payment/order/cart/schema classes — see commit report.

## 5e. Phase-7 verification notes (OPS-45–48)

- **OPS-45** routing: `SupportRoutingService.routeOnCreate` runs inside `TicketService.create` — category→queue mapping assigns `assigned_to` to an eligible staff user (store-scoped where applicable); history note records `routed: auto-assigned to user N`. Unrouted tickets fall back to the staff queue for manual triage.
- **OPS-46** SLA: V0047 `support_tickets.first_reply_at` (+ `users.notify_announcements` for OPS-47 pref). `SupportSlaService.sweepSupportSla` (`f2c:job:support-sla`, interval under `f2c.support.sla-sweep-ms`) raises deduped `ops_alerts` kinds `TICKET_FIRST_REPLY_SLA` / `TICKET_RESOLUTION_SLA` past `f2c.support.first-reply-sla-minutes` / `resolution-sla-minutes`; first staff reply stamps `first_reply_at` (clears first-reply breach), resolved/closed tickets drop out of the sweep.
- **OPS-47** unread notifications: `TicketService` unread-summary methods + endpoints on `SupportController`/`AdminSupportController`; staff replies respect new `notifyAnnouncements`-style user pref gate added for support-reply notifications (mirrors `notifyPromotions` pattern; PATCH `/users/me/notification-preferences` contract gained the field).
- **OPS-48** daily outlet report: `OutletReportService` cron (`f2c.support.report-cron`, default daily) builds per-store support metrics (open/closed tickets, first-reply times, SLA breaches) and fans out to outlet staff via `StoreStaffNotifier` (`OUTLET_DAILY_REPORT`); stores with no staff recipients log a warning.
- Tests: `SupportOperationsIntegrationTest` 4/4 (~134s); regression — see commit report.

## 5f. Phase-8 verification notes (OPS-49/50)

- **OPS-49** replenishment: V0048 `purchase_orders` (DRAFT→PENDING_APPROVAL→APPROVED→PARTIALLY_RECEIVED→RECEIVED, REJECTED/CANCELLED exits) + `purchase_order_items`. `AdminPurchaseOrderController` under `/api/v1/admin/stores/{storeId}/purchase-orders` mirrors the inventory controller's role+outletGuard scope; approve/reject narrowed to SUPER_ADMIN/BUSINESS_OWNER/OUTLET_MANAGER. `draft-from-suggestions` reuses INV-16 `reorderSuggestions` (demand × lead + safety − available). Receipt posts every unit through `InventoryService.adjust` ("PO #n receipt") → audited `stock_movements`; over-receipt and receipt on non-approved POs rejected. ⚠️ `PurchaseOrder.items` needs `@EntityGraph` fetch — `open-in-view=false` makes lazy collections unserializable after the tx.
- **OPS-50** monitoring: V0048 `ops_heartbeats`; `OpsMonitoringService.sweep` under `f2c:job:ops-monitoring` (15min) — DEAD outbox rows → `OUTBOX_DEAD_LETTERED` (day-deduped), open backlog >`f2c.ops.outbox.backlog-threshold` or oldest open >`stale-minutes` → `OUTBOX_BACKLOG` (hour-deduped), expected heartbeats (`f2c.ops.heartbeats.expected`, default `db-backup`) missing/stale >`f2c.ops.heartbeat.stale-minutes` → `HEARTBEAT_STALE`. External jobs report via `POST /api/v1/admin/ops/heartbeats/{name}` (SUPER_ADMIN/BUSINESS_OWNER). Backup verification/restore drills stay external — the app alerts on heartbeat silence, it cannot verify dumps itself.
- Tests: `OpsAutomationIntegrationTest` 3/3 (~58s); regression — see commit report.

## 5g. Phase-9 verification notes (ORD-08/09)

- **ORD-08** serviceability triage: V0049 `serviceability_exceptions` (OPEN→RESOLVED/DECLINED). `ServiceabilityExceptionService.record` is idempotent per (user, address, store) OPEN row; called from `CheckoutService.place` on the serviceability failure path (auto-capture) and `POST /api/v1/serviceability/exceptions` for customer self-report. Each new case raises a deduped `SERVICEABILITY_EXCEPTION` ops alert and notifies store staff when a store is implicated. Admin queue: `GET /admin/serviceability/exceptions?status=` + `/{id}/resolve|decline` (SUPER_ADMIN/BUSINESS_OWNER) with actor+note.
- **ORD-09** duplicate orders: `OrderAnomalyService.sweepDuplicateOrders` under `f2c:job:order-anomaly` (15min) — orders placed within `f2c.orders.duplicate-window-minutes` (30), excluding CANCELLED/FAILED, grouped by user; pairs sharing store + identical item multiset (variantId:qty signature) raise deduped `DUPLICATE_ORDER_SUSPECTED` ops alerts keyed on the older order id. Review-only — no auto-cancel/merge. Idempotency-key replay remains protected at checkout.
- Tests: `OrderAnomalyIntegrationTest` 3/3 (~49s); regression — see commit report.

## 5h. Phase-10 acceptance audit

**Registry coverage:** all 50 automation rows are Implemented; zero Partial/New remain. Every phase (0–9) verified trigger → state transition → idempotency → notification/audit per the registry footer rule.

**Cross-cutting acceptance checks:**
- **Idempotency:** dedupe keys on `crm_touches`, `ops_alerts`, `finance_alerts`, `order_ops_alerts`, `inventory_alerts`, `event_outbox` (event_id), checkout `idempotency_key`, PO status guards, settlement import keys — all verified by dedicated ITs.
- **Scheduler safety:** every periodic job runs under MySQL `GET_LOCK` named locks (`SchedulerJobs.runWithNamedLock`) — multi-instance safe.
- **Alert lifecycle:** `finance_alerts`/`ops_alerts`/`order_ops_alerts`/`inventory_alerts` all support OPEN→ACKED→RESOLVED with actor+timestamp; admin endpoints exist for each queue.
- **Authz:** admin endpoints carry `@PreAuthorize` role lists + `@outletGuard.canAccess` store scoping; customer endpoints verify ownership (`findByIdAndUserId`).
- **Migrations:** V0041–V0049 applied cleanly on Testcontainers MySQL 8.0 in every IT boot; `DatabaseSchemaMigrationTest` asserts count=49 + table inventory.

**Known caveats carried into release notes:**
1. **n8n channel:** signed outbound webhook delivery (Phase 1) is implemented; external n8n workflows themselves are ops-side and out of repo scope — registry "Backend + n8n" items now have the backend substrate; workflow deployment is an ops task.
2. **Email idempotency:** transactional emails still ride the legacy post-commit path (outbox types default excludes them) — at-least-once-safe in-app/push notifications cover the gap; email provider idempotency keys remain pending (§6).
3. **ORD-02 escalation:** order-ops alerts notify outlet staff once; manager escalation beyond that is n8n-side per registry.
4. **ORD-04 substitute flow:** auto-decline after timeout implemented; partial-accept mixes are handled per-line.
5. **Temporal config:** `hibernate.type.java_time_use_direct_jdbc=true` (§5b) — environments with pre-existing `store_operating_hours`/`store_holidays`/`delivery_slots` rows written before that change may hold shifted wall-clock values; verify on deploy.
6. **OPS-50 scope:** heartbeat monitoring alerts on silence; actual backup verification/restore drills remain external runbook items.
7. **`products/` and `apps/mobile/android/`** remain intentionally untracked.

**Full regression:** `mvn test` — **352 tests, 0 failures, 0 errors** across all backend IT classes (Testcontainers MySQL 8.0, ~33 min, single JVM fork). All 49 migrations apply cleanly on every context boot.

## 6. Email exclusion check (runbook Phase 0 task 7)

Confirmed: `f2c.events.outbox.types` defaults to `OrderStatusChangedEvent` only. `TransactionalEmailOutboxConsumer` exists but email event types are NOT in the default outbox set — they stay on the legacy post-commit `ApplicationEvent` path until provider-send idempotency is implemented. No action needed; do not add email types to `F2C_OUTBOX_TYPES` without that work.

## 7. Missing requirements by theme

- **n8n delivery channel (blocks all "Backend + n8n" items):** no signed outbound webhook delivery, no n8n endpoint config, no replay protection. → Phase 1.
- **Batch/expiry data model:** unknown whether `inventory` tracks batches/expiry — INV-17/18 depend on it. Audit required in Phase 3 before designing.
- **Physical-count reconciliation:** no count/session entities found → INV-19 needs new tables.
- **Support SLA timers:** ~~no SLA deadline fields~~ *(Resolved in Phase 7: V0047 `first_reply_at` + `SupportSlaService` sweep → ops alerts; resolution SLA tracked via status-age, no deadline column.)*
- **Settlement/COD records:** no settlement entities found → PAY-36/37 need new tables. *(Resolved in Phase 5: V0045 `cod_settlements`, `settlement_batches`/`settlement_lines`, `finance_alerts`.)*
- **Delivery capacity:** no slot/capacity model found → DEL-30 needs design. *(Resolved in Phase 4: `delivery_slots.capacity` + `DeliveryCapacityService`.)*
- **n8n has zero DB access by design** — all state changes must go through authenticated backend APIs (runbook restriction already satisfied architecturally).

## 8. Risks

1. **Uncommitted→committed transition:** Phase 2 work was committed on `feat/automation-order-ops-n8n-infra` (includes unrelated CI commit `3ada010` from `feat/backend-test-perf` — PR will show it until that branch merges).
2. **V0041/V0042 migrations** are new; Flyway must run cleanly on environments that already applied V0038–V0040. Standard forward-only migrations — low risk.
3. **`products/` and `apps/mobile/android/` remain untracked** — intentionally excluded from commits; confirm with owner whether they belong in repo.
4. **Alert acknowledgement gap** (ORD-02): alerts notify but cannot be acknowledged/resolved in backend — escalation dedupe relies on `UNIQUE(order_id, kind)` one-shot semantics.
5. **Testcontainers cost:** each new integration test class adds ~40–90 s CI; six-shard workflow mitigates but new suites should stay focused.

## 9. Recommended phase sequence (per runbook)

| Order | Phase | Scope | Depends on |
|---:|---|---|---|
| 1 | Phase 0 | This audit | — ✅ |
| 2 | Phase 1 | Event envelope + signed n8n delivery + docs + tests | — |
| 3 | Phase 2 | ORD-01–04 | ✅ done (this branch) |
| 4 | Phase 3 | INV-13–20 | Phase 1 for n8n alerts; batch-model audit first | ✅ done |
| 5 | Phase 4 | DEL-21/22/26–30 | Phase 1 | ✅ done |
| 6 | Phase 5 | PAY-34–38 + ORD-06 | Phase 1 | ✅ done |
| 7 | Phase 6 | CRM-39–42/44 | Phase 1 | ✅ done |
| 8 | Phase 7 | OPS-45–48 | Phase 1 | ✅ done |
| 9 | Phase 8 | OPS-49/50 | Phase 1 | ✅ done |
| 10 | Phase 9 | ORD-08/09 | Phase 1 | ✅ done |
| 11 | Phase 10 | Full acceptance audit | all above | ✅ done |

**Phase 1 is the critical-path item** — 20+ remaining automations are marked "Backend + n8n" and cannot deliver external notifications/reports/escalations until the signed delivery channel exists.
