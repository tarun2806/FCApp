# F2C Automation Registry

**Baseline:** `main` at `b2e872769076dce074eb100cc728e55ee2a488f2` (14 December 2026).  
**Architecture:** Hybrid — Spring Boot owns business rules and durable state; n8n orchestrates external integrations and human-facing workflows.  
**Audit method:** Static source audit of the merged branch. *Implemented* means the trigger and behavior exist in code. *Partial* means domain/API support exists but a trigger, SLA, operational action, retry, or visibility is missing. *New* means no implementation was found in the reviewed source. This is not a claim that production credentials or providers are configured.

## Status summary

| Status | Count |
|---|---:|
| Implemented | 24 |
| Partial | 17 |
| New | 9 |
| **Total** | **50** |

## Architecture and safety rules

1. Order transitions, outlet ownership, pricing, stock reservation/release/consumption, payment state, refunds, delivery eligibility, authorization, and audit records stay in Spring Boot.
2. n8n is orchestration only: provider integrations, communications, scheduled reports, approval routing, and escalation. It may call authenticated F2C APIs; it must never connect to MySQL or issue SQL writes.
3. Domain events requiring durable asynchronous processing are written in the same transaction as the business change. Consumers must tolerate at-least-once delivery and be idempotent.
4. `DomainEvents` routes a configured event type to exactly one path: transactional outbox or legacy Spring application-event path. Never dispatch a type through both.
5. Do not retry uncertain payment/refund outcomes as though they failed. Reconcile with the provider first.
6. Supplier purchase orders, exceptional refunds, stock corrections, and customer substitutions must retain backend authorization and human approval.
7. Every automation needs event/workflow ID, aggregate ID, attempt count, outcome, retry time, and terminal-failure visibility. Never log OTPs, credentials, raw provider payloads, or unnecessary customer PII.

## Complete automation registry

| ID | Automation | Status | Execution owner | Existing evidence / remaining acceptance work |
|---|---|---|---|---|
| ORD-01 | Route placed order to serving outlet operations queue | **Implemented** | Backend | `CheckoutService.place` calls `OrderOperationsService.alertNewOrderPlaced` post-commit; every `store_users` member of the serving outlet gets an exactly-once in-app + push alert (`order_ops_alerts` NEW_ORDER dedupe). Staff see the order in the existing outlet-scoped admin queue. |
| ORD-02 | Outlet acknowledgement SLA and escalation | **Implemented** | Backend scheduler | `SchedulerJobs.sweepOrderOperationsSla` → `alertOverdueAcknowledgements`: PLACED orders older than `f2c.ops.ack-sla-minutes` (default 15) alert outlet staff once; unpaid ONLINE orders are skipped (payment-timeout path owns them). Dedupe via `order_ops_alerts (order_id, kind)` unique key. n8n escalation channel can consume the same alert rows later. |
| ORD-03 | Preparation and packing SLA | **Implemented** | Backend scheduler | Same sweep → `alertOverduePreparation`: orders in PICKING/PACKED longer than `f2c.ops.prep-sla-minutes` (default 45), measured from the last `order_status_history` transition into that stage, alert outlet staff once (PREP_SLA dedupe). |
| ORD-04 | Substitution approval/customer response timeout | **Implemented** | Backend + n8n notification | Staff `PUT /admin/stores/{id}/orders/{oid}/items/{iid}` with SUBSTITUTED/UNAVAILABLE captures substitute variant/price/qty on the item (V0042); customer notified. Customer `POST /orders/{id}/items/{iid}/decision` (approve/decline) adjusts price via `lineTotal` recompute and flags refund review on decline; scheduler sweep `resolveSubstitutionTimeouts` auto-declines expired exceptions after `f2c.ops.substitution-timeout-minutes`. Customer + admin UIs expose the proposal/decision. |
| ORD-05 | Cancellation cleanup and stock/payment release | **Implemented** | Backend | `OrderService.cancel` releases active reservations and cancels uncaptured payment; rejection also releases stock and flags captured funds for refund review. |
| ORD-06 | Pending-payment timeout and reservation/order recovery | **Implemented** | Backend scheduler | `OrderService.expireUnpaidOrders` under `f2c:job:payment-timeout`: ONLINE payments unpaid past `f2c.orders.payment-timeout-minutes` (60) get PLACED orders cancelled (`PAYMENT_TIMEOUT`), reservations released, payment `EXPIRED`, customer notified; provider-paid orders skipped; late captures flag `REFUND_REQUIRED`. COD untouched. |
| ORD-07 | Customer order-status notification | **Implemented** | Backend | `NotificationService.orderStatusChanged` creates in-app notification and push fan-out; called by customer cancellation and admin status transitions. |
| ORD-08 | Serviceability exception triage | **Implemented** | Backend | V0049 `serviceability_exceptions` queue; customer `POST /serviceability/exceptions` + automatic capture on checkout serviceability failure (deduped per user+address+store); `SERVICEABILITY_EXCEPTION` ops alert + store-staff notify; admin list/resolve/decline with actor+note. |
| ORD-09 | Duplicate checkout/order anomaly detection | **Implemented** | Backend scheduler | `OrderAnomalyService.sweepDuplicateOrders` under `f2c:job:order-anomaly`: same user+store+identical item multiset within `f2c.orders.duplicate-window-minutes` (30) → deduped `DUPLICATE_ORDER_SUSPECTED` ops alert; review-only, never auto-cancels. |
| ORD-10 | Post-delivery feedback request | **Implemented** | Backend | Per-order unique feedback row, expiring single-use link, eligibility check, and feedback submission are implemented. |
| INV-11 | Reserve stock during checkout | **Implemented** | Backend | `CheckoutService` calls `InventoryService.reserve` in the order transaction. |
| INV-12 | Expire overdue stock reservations | **Implemented** | Backend scheduler | `SchedulerJobs.expireStockReservations` runs `InventoryService.expireOverdue` under a MySQL named lock. |
| INV-13 | Low-stock threshold alerts | **Implemented** | Backend + n8n alert | `InventoryAutomationService.sweepLowStock` (scheduler `f2c:job:inventory-automation`): threshold from `store_inventory.low_stock_threshold`, dedupe via `inventory_alerts.dedupe_key`, auto-resolve re-arms on recovery, staff notified. |
| INV-14 | Automatically reflect out-of-stock availability | **Implemented** | Backend | Catalog availability and checkout reservation both derive from `available()` server-side; `reserve()` revalidates atomically — verified in OutletCatalogService + InventoryService. |
| INV-15 | Back-in-stock customer notifications | **Implemented** | Backend + n8n | `stock_subscriptions` + `/api/v1/stock-alerts` subscribe/unsubscribe; `stockout_at` transition in InventoryService triggers one notification per stockout cycle, unsubscribe-aware. |
| INV-16 | Outlet reorder suggestions | **Implemented** | Backend calculation + n8n approval | `GET /admin/stores/{id}/inventory/reorder-suggestions`: 30-day SALE velocity × lead days + safety stock − available; suggestions only, no PO creation. |
| INV-17 | Near-expiry stock alerts | **Implemented** | Backend scheduler + n8n | V0043 `inventory_batches` + `sweepExpiry`: warning window `f2c.inventory.expiry-warning-days`, NEAR_EXPIRY/EXPIRED_BATCH alerts deduped per batch. |
| INV-18 | Expired product block/quarantine | **Implemented** | Backend | `assertSellableBatches` enforced inside `InventoryService.reserve` — blocks checkout when all tracked batches expired/quarantined/depleted; quarantine/release endpoints; untracked items unaffected. |
| INV-19 | Inventory reconciliation/discrepancy review | **Implemented** | Backend + n8n report | V0043 `inventory_counts`/`inventory_count_lines`: create→record physical→review→apply; apply routes variances through audited `InventoryService.adjust` (RECEIPT/WASTAGE). |
| INV-20 | Abnormal stock-depletion detection | **Implemented** | Backend detection + n8n | `sweepDepletion`: today outflow vs trailing-window daily average (multiplier + absolute floor, configurable); daily-deduped review alerts only, never auto-adjusts. |
| DEL-21 | Outlet opening/closing schedule | **Implemented** | Backend scheduler | `OutletScheduleService.sweepOperatingSchedule` (`f2c:job:outlet-schedule`, named lock) derives desired accepts-orders from hours+holidays (Asia/Kolkata); opt-in `auto_schedule` store setting; flips `accepts_orders` at boundaries with `operating_source=SCHEDULE`, audit + staff notifications; manual overrides hold until next boundary. |
| DEL-22 | Outlet offline handling/customer rerouting | **Implemented** | Backend + n8n alert | Manual offline via `setStatus` sets `operating_source=MANUAL` + `STORE_OFFLINE` staff alert; schedule close sets `offline_reason` + `offline_until` (next open instant) + `STORE_SCHEDULE_CLOSED` alert; discovery/checkout already gate on `accepts_orders`. |
| DEL-23 | Create delivery dispatch when order is ready | **Implemented** | Backend + transactional outbox | `OrderStatusChangedEvent` triggers provider-priority dispatch on PACKED/READY_FOR_DISPATCH; live bookings guard duplicate booking. |
| DEL-24 | Rider-assignment SLA/provider fallback | **Implemented** | Backend scheduler | `reapStaleDeliveryAssignments` reaps stale bookings and cascades to the next provider. |
| DEL-25 | Recover stuck dispatches | **Implemented** | Backend scheduler | `redispatchStuckOrders` sweeps stuck orders; live bookings prevent repeat dispatch. |
| DEL-26 | Rider/customer assignment notifications | **Implemented** | Backend + notification service | `DeliveryOperationsService.notifyRiderAssigned` fires on rider assignment — customer + outlet staff notified exactly once (dedupe-guarded). |
| DEL-27 | Delivery-delay escalation | **Implemented** | Backend scheduler + n8n | `sweepDeliveryDelays` (`f2c:job:delivery-ops`, named lock): bookings past `eta_at` + `f2c.delivery.delay-grace-minutes` raise deduped `DELIVERY_DELAY` ops alert and notify staff + customer. |
| DEL-28 | Proof of delivery | **Implemented** | Backend + provider adapter | V0044 `pod_method/pod_reference/pod_captured_at/pod_note` on `delivery_bookings`; staff endpoint records OTP/SIGNATURE/PHOTO/NONE (reference required unless NONE); provider DELIVERED webhooks capture pod fields; `DELIVERY_POD_RECORDED` audit. |
| DEL-29 | Failed-delivery handling | **Implemented** | Backend + n8n alert | `handleDeliveryFailure` on FAILED bookings → deduped `DELIVERY_FAILED` alert + staff/customer notification with reason; admin failure-resolution records `failure_resolution` on the booking (audited). |
| DEL-30 | Delivery capacity controls | **Implemented** | Backend | `DeliveryCapacityService` enforces three transactional caps: outlet `delivery_max_concurrent` setting, provider `maxConcurrent` config, `delivery_slots.capacity` at checkout; deferred dispatch retried by stuck-order sweep; provider saturation skips without marking attempted; all-providers-blocked raises dispatch-exhausted alert. |
| PAY-31 | Verify and deduplicate payment webhooks | **Implemented** | Backend | Payment signature verification and webhook deduplication exist before state application. |
| PAY-32 | Retry failed payment webhooks | **Implemented** | Backend scheduler | `SchedulerJobs.retryFailedWebhooks` invokes bounded webhook reprocessing with retry scheduling. |
| PAY-33 | Reconcile stale payment state | **Implemented** | Backend scheduler | `reconcileStalePayments` inspects stale initiated/provider-order payment states. |
| PAY-34 | Initiate customer refunds | **Implemented** | Backend + finance approval | Two-phase `RefundService.initiate`: idempotency key, pessimistic-lock refundable-balance check, offline channels settle instantly, GATEWAY stays REQUESTED until provider confirms; admin-only endpoint; captured-then-terminated orders auto-flag `REFUND_REQUIRED` finance alert. |
| PAY-35 | Alert on stuck/uncertain refunds | **Implemented** | Backend scheduler + finance queue | V0045 `finance_alerts` work queue; reconcile sweep raises deduped `REFUND_STUCK` for REQUESTED refunds >15min; `flagRefundIfNeeded` raises `REFUND_REQUIRED`; acknowledge/resolve via `/admin/finance/alerts`. Never auto-retry uncertain refunds. |
| PAY-36 | COD collection and settlement | **Implemented** | Backend scheduler + finance workflow | V0045 `cod_settlements`; `sweepCodSettlements` opens daily OPEN drafts per store (expected = COD captured gross, refunded tracked); `settle` records remitted amount, variance, `COD_SHORTAGE` alert on shortage. |
| PAY-37 | Gateway settlement reconciliation | **Implemented** | Backend import + finance review | V0045 `settlement_batches`/`settlement_lines`; `POST /admin/finance/settlements/import` (idempotent per provider settlement id) matches lines to local payments; `GET /settlements/{id}` reconciles vs local captured window, lists unsettled payments, raises `SETTLEMENT_DISCREPANCY`. n8n report can consume the API. |
| PAY-38 | Payment/fraud anomaly alerts | **Implemented** | Backend scheduler + finance review | `PaymentAnomalyService.sweepPaymentAnomalies` under `f2c:job:payment-anomaly`: LARGE_REFUND, REFUND_VELOCITY, PAYMENT_FAILURE_BURST, VOLUME_SPIKE, DUPLICATE_CAPTURE → deduped `finance_alerts`; thresholds under `f2c.payments.anomaly.*`. Review-only. |
| CRM-39 | New-customer welcome message | **Implemented** | Backend | Verified-email welcome handler plus a durable, exactly-once in-app/push welcome (`crm_touches` dedupe `welcome-<userId>`) safe under legacy and future outbox redelivery. Email stays on the post-commit path (provider idempotency pending — see batch 1 note). |
| CRM-40 | OTP-provider failure monitoring | **Implemented** | Backend scheduler + ops queue | V0046 `otp_send_attempts` records every send (own TX, survives request rollback); `OpsHealthService.sweepOtpSendHealth` under `f2c:job:ops-health` raises deduped `OTP_SEND_DEGRADED` ops alerts past `f2c.ops.otp.*` thresholds; acknowledge/resolve via `/admin/ops/alerts`. |
| CRM-41 | Abandoned-cart reminder | **Implemented** | Backend scheduler | `CustomerEngagementService.sweepAbandonedCarts` under `f2c:job:crm-engagement`: ACTIVE user carts idle >`f2c.crm.abandoned-cart-minutes` (max age 72h), consent-gated (`marketingConsent`/`notifyPromotions`), outlet revalidation, quiet-hours deferral, exactly-once via `crm_touches`. |
| CRM-42 | Reorder reminder | **Implemented** | Backend scheduler | `sweepReorderReminders`: mean interval between CAPTURED payments on DELIVERED orders; fires when elapsed ≥ interval × `f2c.crm.reorder-interval-multiplier` (≤ `reorder-max-days`), same consent/quiet-hours/exactly-once rules; dedupe keyed on last order id so a new purchase re-arms. |
| CRM-43 | Delivery feedback follow-up | **Implemented** | Backend | Unique feedback row per order, eligibility check, secure expiring link, and SENT/SKIPPED/FAILED state exist. |
| CRM-44 | Push-notification delivery and health | **Implemented** | Backend scheduler + ops queue | Per-token failure hygiene (`failure_count`/`last_failure_at`, auto-deactivate at `f2c.push.dead-token-failures`), `f2c.push.delivered`/`f2c.push.failed` metrics, `sweepPushHealth` raises deduped `PUSH_DELIVERY_DEGRADED` on notification failure ratio or failing-token ratio past `f2c.ops.push.*`; provider delivery receipts remain provider-side (NoopPushSender in dev). |
| OPS-45 | Support-ticket routing | **Implemented** | Backend | `SupportRoutingService.routeOnCreate` inside `TicketService.create`: category/store-based auto-assignment to eligible staff with history note; unrouted tickets stay in the staff queue for manual triage. |
| OPS-46 | Support response/resolution SLA | **Implemented** | Backend scheduler | V0047 `first_reply_at`; `SupportSlaService.sweepSupportSla` (`f2c:job:support-sla`) raises deduped `ops_alerts` (`TICKET_FIRST_REPLY_SLA`/`TICKET_RESOLUTION_SLA`) past `f2c.support.*-sla-minutes`; first staff reply stamps and clears the breach. |
| OPS-47 | Support chat and unread-reply notifications | **Implemented** | Backend | Unread cursors + unread-summary endpoints on customer/admin support controllers; staff replies respect user notification prefs (new `notify_announcements` pref, PATCH `/users/me/notification-preferences`). |
| OPS-48 | Daily outlet performance report | **Implemented** | Backend scheduler | `OutletReportService` cron (`f2c.support.report-cron`) builds per-store ticket metrics and fans out `OUTLET_DAILY_REPORT` to outlet staff via `StoreStaffNotifier`. |
| OPS-49 | Supplier replenishment with manager approval | **Implemented** | Backend | V0048 `purchase_orders`/`purchase_order_items`; `PurchaseOrderService` + `AdminPurchaseOrderController` — draft (manual or from INV-16 reorder suggestions) → submit → manager approve/reject (OUTLET_MANAGER+) → receive posts stock via audited `InventoryService.adjust`; over-receipt rejected. |
| OPS-50 | Health, backup, and outbox-failure monitoring | **Implemented** | Backend scheduler | V0048 `ops_heartbeats`; `OpsMonitoringService.sweep` (`f2c:job:ops-monitoring`) raises deduped `OUTBOX_DEAD_LETTERED`/`OUTBOX_BACKLOG`/`HEARTBEAT_STALE` ops alerts; external jobs report via `POST /admin/ops/heartbeats/{name}`. Restore drills remain external. |

## Batch 1 — order-to-delivery dispatch reliability

**Selected IDs:** ORD-07, DEL-23, DEL-24, DEL-25, and delivery-booking state synchronization within DEL-26.

- Enable `OrderStatusChangedEvent` as the default transactional-outbox type. The event is persisted in the same transaction as the order transition.
- Pass `F2C_OUTBOX_TYPES` into VPS Compose and document the safe default in `.env.example`.
- Reuse the existing dispatch consumer, provider waterfall, assignment reaper, and stuck-order sweep; do not create parallel dispatch logic.
- Add unit tests for the outbox-vs-legacy routing contract. Existing MySQL test `OutboxRelayIntegrationTest.orderStatusChangedEvent_dispatchesOnceAcrossRedelivery` verifies no duplicate provider booking on replay.
- Do **not** enable email event types by default yet. Current email sends lack an external idempotency key, so at-least-once redelivery can duplicate email.

### Batch 1 acceptance checks

1. A committed PACKED/READY_FOR_DISPATCH transition creates one `event_outbox` row.
2. The relay invokes `DeliveryDispatchOutboxConsumer`; its existing live-booking guard prevents duplicate bookings.
3. OUT_FOR_DELIVERY, DELIVERED, CANCELLED, and FAILED continue to synchronize/cancel the active booking through the same event consumer.
4. Assignment reaping and stuck-dispatch recovery continue under MySQL named locks.
5. Event types not listed in `F2C_OUTBOX_TYPES` remain on the legacy post-commit path.

## Remaining rollout batches

| Batch | Focus | IDs |
|---|---|---|
| 2 | Outlet acknowledgement, prep SLA, substitution approval | ORD-01–04 — all implemented (V0041 `order_ops_alerts`, V0042 `order_items` substitution columns, `OrderOperationsService`, `sweepOrderOperationsSla` + `resolveSubstitutionTimeouts`; customer/admin UIs wired) |
| 3 | Low stock, restock, expiry, reconciliation | INV-13–20 |
| 4 | Outlet schedule, offline handling, delivery capacity/proof/delay | DEL-21–22, DEL-26–30 — all implemented (V0044, `OutletScheduleService`, `DeliveryOperationsService`, `DeliveryCapacityService`; `DeliveryOperationsAutomationIntegrationTest` 15/15) |
| 5 | Refund, COD, settlement, anomaly controls + payment timeout | PAY-34–38, ORD-06 — all implemented (V0045 `finance_alerts`/`cod_settlements`/`settlement_batches`/`settlement_lines`, `FinanceAlertService`, `CodSettlementService`, `SettlementReconciliationService`, `PaymentAnomalyService`, `OrderService.expireUnpaidOrders`; `PaymentAutomationIntegrationTest` 6/6) |
| 6 | Customer lifecycle, consent-aware engagement, push health | CRM-39–42, CRM-44 — all implemented (V0046 `crm_touches`/`otp_send_attempts`/`ops_alerts` + `device_tokens` failure columns, `CustomerEngagementService`, `OpsHealthService`, `OpsAlertService`, `/admin/ops/alerts`; `CustomerEngagementIntegrationTest` 5/5 + quiet-hours unit 5/5) |
| 7 | Support triage/SLA and scheduled reporting | OPS-45–48 — all implemented (V0047 `first_reply_at`/`notify_announcements`, `SupportRoutingService`, `SupportSlaService`, `OutletReportService`; `SupportOperationsIntegrationTest` 4/4) |
| 8 | Supplier replenishment and operational observability | OPS-49–50 — all implemented (V0048 `purchase_orders`/`purchase_order_items`/`ops_heartbeats`, `PurchaseOrderService`, `OpsMonitoringService`, `/admin/ops/heartbeats/{name}`; `OpsAutomationIntegrationTest` 3/3) |
| 9 | Duplicate/order anomalies and cross-domain hardening | ORD-08–09 — all implemented (V0049 `serviceability_exceptions`, `ServiceabilityExceptionService`, `OrderAnomalyService`; `OrderAnomalyIntegrationTest` 3/3) |

Reclassify rows as code lands. A cron job, API endpoint, event record, or n8n workflow alone is not enough to mark an automation implemented; verify trigger, transaction/state transition, idempotency, retry, authorization, and operational visibility.
