package com.farmers2customers.common.scheduler;

import java.math.BigInteger;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.delivery.service.DeliveryDispatchService;
import com.farmers2customers.inventory.service.InventoryService;
import com.farmers2customers.notification.service.NotificationService;
import com.farmers2customers.payment.repository.RefundRepository;
import com.farmers2customers.payment.service.PaymentService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Periodic maintenance jobs. Multi-instance safe: each job runs inside a
 * transaction that first acquires a MySQL named lock (GET_LOCK) on its own
 * connection — only one application instance can hold a given lock, so
 * sibling ECS tasks skip rather than duplicate the work. The lock is
 * released in a finally block; if the connection dies, MySQL releases it.
 */
@Component
public class SchedulerJobs {

    private static final Logger log = LoggerFactory.getLogger(SchedulerJobs.class);

    private final InventoryService inventoryService;
    private final NotificationService notificationService;
    private final PaymentService paymentService;
    private final RefundRepository refundRepository;
    private final DeliveryDispatchService deliveryDispatchService;

    @PersistenceContext
    private EntityManager entityManager;

    public SchedulerJobs(InventoryService inventoryService, NotificationService notificationService,
                         PaymentService paymentService, RefundRepository refundRepository,
                         DeliveryDispatchService deliveryDispatchService) {
        this.inventoryService = inventoryService;
        this.notificationService = notificationService;
        this.paymentService = paymentService;
        this.refundRepository = refundRepository;
        this.deliveryDispatchService = deliveryDispatchService;
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.reservation-expiry-delay-ms:60000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:30000}")
    @Transactional
    public void expireStockReservations() {
        if (!tryLock("f2c:job:stock-reservation-expiry")) return;
        try {
            int expired = inventoryService.expireOverdue();
            if (expired > 0) log.info("Expired {} stock reservations", expired);
        } finally {
            releaseLock("f2c:job:stock-reservation-expiry");
        }
    }

    /**
     * Delivery SLA reaper: cancels bookings that never got a rider within
     * f2c.delivery.rider-assignment-sla-minutes and cascades the order to the
     * next provider in the priority waterfall.
     */
    @Scheduled(fixedDelayString = "${f2c.jobs.delivery-dispatch-delay-ms:60000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:60000}")
    @Transactional
    public void reapStaleDeliveryAssignments() {
        if (!tryLock("f2c:job:delivery-dispatch-sla")) return;
        try {
            int reaped = deliveryDispatchService.reapStaleAssignments();
            if (reaped > 0) log.info("Reaped {} stale delivery assignments", reaped);
        } finally {
            releaseLock("f2c:job:delivery-dispatch-sla");
        }
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.delivery-dispatch-sweep-delay-ms:120000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:90000}")
    @Transactional
    public void redispatchStuckOrders() {
        if (!tryLock("f2c:job:delivery-dispatch-sweep")) return;
        try {
            int n = deliveryDispatchService.redispatchStuckOrders();
            if (n > 0) log.info("Dispatch sweep recovered {} order(s)", n);
        } finally {
            releaseLock("f2c:job:delivery-dispatch-sweep");
        }
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.notification-dispatch-delay-ms:30000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:45000}")
    @Transactional
    public void dispatchDueNotifications() {
        if (!tryLock("f2c:job:notification-dispatch")) return;
        try {
            int sent = notificationService.dispatchDue();
            if (sent > 0) log.info("Dispatched {} scheduled notifications", sent);
        } finally {
            releaseLock("f2c:job:notification-dispatch");
        }
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.webhook-retry-delay-ms:300000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:75000}")
    @Transactional
    public void retryFailedWebhooks() {
        if (!tryLock("f2c:job:webhook-retry")) return;
        try {
            paymentService.reprocessFailedWebhooks();
        } finally {
            releaseLock("f2c:job:webhook-retry");
        }
    }

    @Scheduled(fixedDelayString = "${f2c.jobs.payment-reconcile-delay-ms:900000}",
            initialDelayString = "${f2c.jobs.initial-delay-ms:120000}")
    @Transactional
    public void reconcileStalePayments() {
        if (!tryLock("f2c:job:payment-reconcile")) return;
        try {
            // Payments INITIATED >30min get a provider-state check; a missed
            // payment.captured webhook is healed, open orders are untouched.
            int healed = paymentService.reconcileStalePayments(Instant.now().minusSeconds(1800));
            if (healed > 0) log.info("Reconciled {} stale payments", healed);
            // REL: gateway refunds stuck REQUESTED >15min mean an uncertain
            // provider outcome — never auto-retried (double-refund risk);
            // surface loudly for finance reconciliation instead.
            var stuck = refundRepository.findTop50ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                    "REQUESTED", Instant.now().minusSeconds(900));
            if (!stuck.isEmpty()) {
                log.error("{} refund(s) stuck in REQUESTED state — manual provider reconciliation required: {}",
                        stuck.size(), stuck.stream().map(r -> r.getId()).toList());
            }
        } finally {
            releaseLock("f2c:job:payment-reconcile");
        }
    }

    /** GET_LOCK on the transaction's connection; true when this instance won. */
    private boolean tryLock(String name) {
        Object result = entityManager
                .createNativeQuery("SELECT GET_LOCK(:name, 0)")
                .setParameter("name", name)
                .getSingleResult();
        return result != null && BigInteger.ONE.equals(new BigInteger(result.toString()));
    }

    private void releaseLock(String name) {
        try {
            entityManager.createNativeQuery("SELECT RELEASE_LOCK(:name)")
                    .setParameter("name", name)
                    .getSingleResult();
        } catch (Exception e) {
            log.warn("Failed to release scheduler lock {}: {}", name, e.getMessage());
        }
    }
}
