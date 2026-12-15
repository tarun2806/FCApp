package com.farmers2customers.common.scheduler;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.farmers2customers.delivery.service.DeliveryDispatchService;
import com.farmers2customers.delivery.service.DeliveryOperationsService;
import com.farmers2customers.inventory.service.InventoryAutomationService;
import com.farmers2customers.inventory.service.InventoryService;
import com.farmers2customers.notification.service.CustomerEngagementService;
import com.farmers2customers.notification.service.NotificationService;
import com.farmers2customers.notification.service.OpsHealthService;
import com.farmers2customers.notification.service.OpsMonitoringService;
import com.farmers2customers.order.service.OrderAnomalyService;
import com.farmers2customers.order.service.OrderOperationsService;
import com.farmers2customers.order.service.OrderService;
import com.farmers2customers.payment.entity.FinanceAlert;
import com.farmers2customers.payment.repository.RefundRepository;
import com.farmers2customers.payment.service.CodSettlementService;
import com.farmers2customers.payment.service.FinanceAlertService;
import com.farmers2customers.payment.service.PaymentAnomalyService;
import com.farmers2customers.payment.service.PaymentService;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.service.OutletScheduleService;
import com.farmers2customers.support.service.OutletReportService;
import com.farmers2customers.support.service.SupportSlaService;

/**
 * Periodic maintenance jobs. Multi-instance safe: each job acquires a MySQL
 * named lock (GET_LOCK) on a dedicated physical JDBC connection outside the
 * job's transaction, executes its work inside a TransactionTemplate, and
 * releases the lock on that same connection in a finally block.
 */
@Component
public class SchedulerJobs {

    private static final Logger log = LoggerFactory.getLogger(SchedulerJobs.class);

    private final InventoryService inventoryService;
    private final NotificationService notificationService;
    private final PaymentService paymentService;
    private final RefundRepository refundRepository;
    private final DeliveryDispatchService deliveryDispatchService;
    private final OrderOperationsService orderOperationsService;
    private final InventoryAutomationService inventoryAutomationService;
    private final OutletScheduleService outletScheduleService;
    private final DeliveryOperationsService deliveryOperationsService;
    private final OrderService orderService;
    private final CodSettlementService codSettlementService;
    private final PaymentAnomalyService paymentAnomalyService;
    private final FinanceAlertService financeAlertService;
    private final StoreRepository storeRepository;
    private final CustomerEngagementService customerEngagementService;
    private final OpsHealthService opsHealthService;
    private final SupportSlaService supportSlaService;
    private final OutletReportService outletReportService;
    private final OpsMonitoringService opsMonitoringService;
    private final OrderAnomalyService orderAnomalyService;
    private final DataSource dataSource;
    private final TransactionTemplate txTemplate;
    private final long paymentTimeoutMinutes;

    public SchedulerJobs(InventoryService inventoryService, NotificationService notificationService,
                         PaymentService paymentService, RefundRepository refundRepository,
                         DeliveryDispatchService deliveryDispatchService,
                         OrderOperationsService orderOperationsService,
                         InventoryAutomationService inventoryAutomationService,
                         OutletScheduleService outletScheduleService,
                         DeliveryOperationsService deliveryOperationsService,
                         OrderService orderService,
                         CodSettlementService codSettlementService,
                         PaymentAnomalyService paymentAnomalyService,
                         FinanceAlertService financeAlertService,
                         StoreRepository storeRepository,
                         CustomerEngagementService customerEngagementService,
                         OpsHealthService opsHealthService,
                         SupportSlaService supportSlaService,
                         OutletReportService outletReportService,
                         OpsMonitoringService opsMonitoringService,
                         OrderAnomalyService orderAnomalyService,
                         DataSource dataSource, PlatformTransactionManager transactionManager,
                         @Value("${f2c.orders.payment-timeout-minutes:60}") long paymentTimeoutMinutes) {
        this.inventoryService = inventoryService;
        this.notificationService = notificationService;
        this.paymentService = paymentService;
        this.refundRepository = refundRepository;
        this.deliveryDispatchService = deliveryDispatchService;
        this.orderOperationsService = orderOperationsService;
        this.inventoryAutomationService = inventoryAutomationService;
        this.outletScheduleService = outletScheduleService;
        this.deliveryOperationsService = deliveryOperationsService;
        this.orderService = orderService;
        this.codSettlementService = codSettlementService;
        this.paymentAnomalyService = paymentAnomalyService;
        this.financeAlertService = financeAlertService;
        this.storeRepository = storeRepository;
        this.customerEngagementService = customerEngagementService;
        this.opsHealthService = opsHealthService;
        this.supportSlaService = supportSlaService;
        this.outletReportService = outletReportService;
        this.opsMonitoringService = opsMonitoringService;
        this.orderAnomalyService = orderAnomalyService;
        this.dataSource = dataSource;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.paymentTimeoutMinutes = paymentTimeoutMinutes;
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.reservation-expiry-delay-ms:60000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:30000}")
    public void expireStockReservations() {
        runWithNamedLock("f2c:job:stock-reservation-expiry", () -> {
            int expired = inventoryService.expireOverdue();
            if (expired > 0) log.info("Expired {} stock reservations", expired);
        });
    }

    /**
     * Delivery SLA reaper: cancels bookings that never got a rider within
     * f2c.delivery.rider-assignment-sla-minutes and cascades the order to the
     * next provider in the priority waterfall.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.delivery-dispatch-delay-ms:60000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:60000}")
    public void reapStaleDeliveryAssignments() {
        runWithNamedLock("f2c:job:delivery-dispatch-sla", () -> {
            int reaped = deliveryDispatchService.reapStaleAssignments();
            if (reaped > 0) log.info("Reaped {} stale delivery assignments", reaped);
        });
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.delivery-dispatch-sweep-delay-ms:120000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:90000}")
    public void redispatchStuckOrders() {
        runWithNamedLock("f2c:job:delivery-dispatch-sweep", () -> {
            int n = deliveryDispatchService.redispatchStuckOrders();
            if (n > 0) log.info("Dispatch sweep recovered {} order(s)", n);
        });
    }

    /**
     * Order-ops SLA sweeps (ORD-02 acknowledgement, ORD-03 preparation).
     * Exactly-once per (order, kind) via order_ops_alerts; outlet staff get an
     * in-app + push alert. Unpaid ONLINE orders are skipped — they belong to
     * the payment-timeout path, not the fulfilment queue.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.order-ops-delay-ms:60000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:45000}")
    public void sweepOrderOperationsSla() {
        runWithNamedLock("f2c:job:order-ops-sla", () -> {
            int ack = orderOperationsService.alertOverdueAcknowledgements();
            int prep = orderOperationsService.alertOverduePreparation();
            int sub = orderOperationsService.expireSubstitutionDecisions();
            if (ack + prep + sub > 0) {
                log.info("Order-ops SLA sweep alerted {} ack + {} prep breach(es), expired {} substitution decision(s)",
                        ack, prep, sub);
            }
        });
    }

    /**
     * Inventory automation sweep (INV-13/17/18/20): low-stock alerts,
     * near-expiry/expired batch alerts, abnormal-depletion detection.
     * Per-store, deduped by unique alert keys; review-only — never mutates
     * stock quantities.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.inventory-automation-delay-ms:300000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:60000}")
    public void sweepInventoryAutomation() {
        runWithNamedLock("f2c:job:inventory-automation", () -> {
            int total = 0;
            for (var store : storeRepository.findAll()) {
                Long storeId = store.getId();
                total += inventoryAutomationService.sweepLowStock(storeId);
                total += inventoryAutomationService.sweepExpiry(storeId);
                total += inventoryAutomationService.sweepDepletion(storeId);
            }
            if (total > 0) log.info("Inventory automation sweep raised {} alert(s)", total);
        });
    }

    /**
     * DEL-21/22 — scheduled outlet open/close. Opt-in per outlet via the
     * {@code auto_schedule=true} store setting; manual staff overrides hold
     * until the next schedule boundary.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.outlet-schedule-delay-ms:60000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:45000}")
    public void sweepOutletOperatingSchedule() {
        runWithNamedLock("f2c:job:outlet-schedule", () -> {
            int n = outletScheduleService.sweepOperatingSchedule();
            if (n > 0) log.info("Operating-schedule sweep applied {} transition(s)", n);
        });
    }

    /**
     * DEL-27 — delivery-delay escalation: bookings past ETA + grace raise a
     * deduped DELIVERY_DELAY ops alert and notify staff + customer.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.delivery-ops-delay-ms:120000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:75000}")
    public void sweepDeliveryOperations() {
        runWithNamedLock("f2c:job:delivery-ops", () -> {
            int n = deliveryOperationsService.sweepDeliveryDelays();
            if (n > 0) log.info("Delivery-delay sweep alerted {} order(s)", n);
        });
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.notification-dispatch-delay-ms:30000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:45000}")
    public void dispatchDueNotifications() {
        runWithNamedLock("f2c:job:notification-dispatch", () -> {
            int sent = notificationService.dispatchDue();
            if (sent > 0) log.info("Dispatched {} scheduled notifications", sent);
        });
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.webhook-retry-delay-ms:300000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:75000}")
    public void retryFailedWebhooks() {
        runWithNamedLock("f2c:job:webhook-retry", paymentService::reprocessFailedWebhooks);
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.payment-reconcile-delay-ms:900000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:120000}")
    public void reconcileStalePayments() {
        runWithNamedLock("f2c:job:payment-reconcile", () -> {
            // Payments INITIATED >30min get a provider-state check; a missed
            // payment.captured webhook is healed, open orders are untouched.
            int healed = paymentService.reconcileStalePayments(Instant.now().minusSeconds(1800));
            if (healed > 0) log.info("Reconciled {} stale payments", healed);
            // REL/PAY-35: gateway refunds stuck REQUESTED >15min mean an
            // uncertain provider outcome — never auto-retried (double-refund
            // risk); raise a durable finance alert for manual reconciliation.
            var stuck = refundRepository.findTop50ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                    "REQUESTED", Instant.now().minusSeconds(900));
            for (var r : stuck) {
                financeAlertService.raise(FinanceAlert.KIND_REFUND_STUCK,
                        "REFUND_STUCK:" + r.getId(), "REFUND", String.valueOf(r.getId()), null,
                        "Refund " + r.getId() + " (order " + r.getOrderId() + ", ₹"
                                + r.getAmount() + ") stuck REQUESTED since " + r.getCreatedAt()
                                + " — reconcile with provider before retrying");
            }
            if (!stuck.isEmpty()) {
                log.error("{} refund(s) stuck in REQUESTED state — finance alerts raised: {}",
                        stuck.size(), stuck.stream().map(r -> r.getId()).toList());
            }
        });
    }

    /**
     * ORD-06 — pending-payment timeout: ONLINE payments unpaid past
     * f2c.orders.payment-timeout-minutes get their PLACED order cancelled,
     * reservations released and the customer notified. Provider-paid orders
     * are skipped (reconcile captures them).
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.payment-timeout-delay-ms:300000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:120000}")
    public void sweepPaymentTimeouts() {
        runWithNamedLock("f2c:job:payment-timeout", () -> {
            int n = orderService.expireUnpaidOrders(
                    Instant.now().minusSeconds(paymentTimeoutMinutes * 60));
            if (n > 0) log.info("Payment-timeout sweep expired {} unpaid order(s)", n);
        });
    }

    /**
     * PAY-38 — payment/fraud anomaly rules → deduped finance alerts.
     * Review-only; never mutates payments.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.payment-anomaly-delay-ms:900000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:180000}")
    public void sweepPaymentAnomalies() {
        runWithNamedLock("f2c:job:payment-anomaly", () -> {
            int n = paymentAnomalyService.sweepPaymentAnomalies();
            if (n > 0) log.info("Payment-anomaly sweep raised {} alert(s)", n);
        });
    }

    /**
     * PAY-36 — opens OPEN COD settlement drafts for yesterday (IST) per store
     * with COD captures. Finance settles via /admin/finance/cod-settlements.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.cod-settlement-delay-ms:3600000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:240000}")
    public void sweepCodSettlements() {
        runWithNamedLock("f2c:job:cod-settlement", () -> {
            int n = codSettlementService.openDailyDrafts();
            if (n > 0) log.info("COD settlement sweep opened {} draft(s)", n);
        });
    }

    /**
     * CRM-41/42 — consent-aware engagement: abandoned-cart reminders and
     * reorder reminders. Exactly-once per touch via crm_touches.dedupe_key;
     * quiet hours defer sends to the next allowed instant.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.crm-engagement-delay-ms:900000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:150000}")
    public void sweepCustomerEngagement() {
        runWithNamedLock("f2c:job:crm-engagement", () -> {
            int carts = customerEngagementService.sweepAbandonedCarts();
            int reorders = customerEngagementService.sweepReorderReminders();
            if (carts + reorders > 0) {
                log.info("CRM engagement sweep sent {} cart + {} reorder reminder(s)", carts, reorders);
            }
        });
    }

    /**
     * CRM-40/44 — platform health: OTP provider send failures and push
     * delivery degradation raise deduped ops alerts for operators.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.ops-health-delay-ms:900000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:180000}")
    public void sweepOpsHealth() {
        runWithNamedLock("f2c:job:ops-health", () -> {
            opsHealthService.sweepOtpSendHealth();
            opsHealthService.sweepPushHealth();
        });
    }

    /**
     * OPS-46 — support first-response/resolution SLA sweep. Breaches raise
     * deduped ops alerts and notify the support staff pool (once per ticket).
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.support-sla-delay-ms:900000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:210000}")
    public void sweepSupportSla() {
        runWithNamedLock("f2c:job:support-sla", () -> {
            int n = supportSlaService.sweepSupportSla();
            if (n > 0) log.info("Support SLA sweep raised {} alert(s)", n);
        });
    }

    /**
     * OPS-48 — daily outlet performance report (yesterday IST) pushed to each
     * ACTIVE store's staff. Cron-driven; per-store failures raise deduped
     * OUTLET_REPORT_FAILED ops alerts.
     */
    @Scheduled(cron = "${f2c.jobs.outlet-report-cron:0 30 21 * * *}",
            zone = "Asia/Kolkata")
    public void sweepDailyOutletReports() {
        runWithNamedLock("f2c:job:outlet-report", () -> {
            int n = outletReportService.sweepDailyOutletReports();
            if (n > 0) log.info("Daily outlet report sent for {} store(s)", n);
        });
    }

    /**
     * OPS-50 — outbox dead-letter/backlog and external-job heartbeat
     * staleness (backups etc.) -> deduped ops alerts.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.ops-monitoring-delay-ms:900000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:240000}")
    public void sweepOpsMonitoring() {
        runWithNamedLock("f2c:job:ops-monitoring", opsMonitoringService::sweep);
    }

    /**
     * ORD-09 — duplicate checkout/order anomaly sweep. Same customer, same
     * store, identical item set within the window → review-only ops alert.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.order-anomaly-delay-ms:900000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:270000}")
    public void sweepOrderAnomalies() {
        runWithNamedLock("f2c:job:order-anomaly", () -> {
            int n = orderAnomalyService.sweepDuplicateOrders();
            if (n > 0) log.info("Order anomaly sweep raised {} alert(s)", n);
        });
    }

    private void runWithNamedLock(String lockName, Runnable work) {
        try (Connection conn = dataSource.getConnection()) {
            boolean acquired = false;
            try (PreparedStatement ps = conn.prepareStatement("SELECT GET_LOCK(?, 0)")) {
                ps.setString(1, lockName);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        Object val = rs.getObject(1);
                        acquired = val != null && ((Number) val).intValue() == 1;
                    }
                }
            }
            if (!acquired) {
                return;
            }
            try {
                txTemplate.executeWithoutResult(status -> work.run());
            } finally {
                releaseLock(conn, lockName);
            }
        } catch (SQLException e) {
            log.warn("Failed to acquire scheduler lock {}: {}", lockName, e.getMessage());
        }
    }

    private void releaseLock(Connection conn, String lockName) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT RELEASE_LOCK(?)")) {
            ps.setString(1, lockName);
            ps.executeQuery();
        } catch (Exception e) {
            log.warn("Failed to release scheduler lock {}: {}", lockName, e.getMessage());
        }
    }
}
