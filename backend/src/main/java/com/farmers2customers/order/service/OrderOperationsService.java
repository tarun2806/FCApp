package com.farmers2customers.order.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.notification.service.NotificationService;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderOpsAlert;
import com.farmers2customers.order.entity.OrderStatusHistory;
import com.farmers2customers.order.repository.OrderOpsAlertRepository;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.repository.OrderStatusHistoryRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreUserRepository;

/**
 * Order-operations automations (registry ORD-01/02/03):
 *
 * <ul>
 *   <li>{@link #alertNewOrderPlaced} — ORD-01: exactly-once in-app/push alert to
 *   every staff member of the serving outlet when a checkout commits. Called
 *   post-commit by {@code CheckoutService}; notification failures are logged,
 *   never propagated into the order path.</li>
 *   <li>{@link #alertOverdueAcknowledgements} — ORD-02: orders still PLACED past
 *   {@code f2c.ops.ack-sla-minutes} alert outlet staff once (deduped by
 *   {@code order_ops_alerts}).</li>
 *   <li>{@link #alertOverduePreparation} — ORD-03: orders sitting in PICKING or
 *   PACKED past {@code f2c.ops.prep-sla-minutes} (measured from the last status
 *   transition into that stage) alert outlet staff once.</li>
 * </ul>
 *
 * Idempotency: {@code order_ops_alerts (order_id, kind)} is the dedupe key —
 * check-then-insert under the scheduler's MySQL named lock; a concurrent
 * duplicate insert surfaces as a constraint violation which callers treat as
 * "already alerted".
 */
@Service
public class OrderOperationsService {

    private static final Logger log = LoggerFactory.getLogger(OrderOperationsService.class);

    private static final Set<String> PREP_STATUSES = Set.of("PICKING", "PACKED");

    private final OrderRepository orderRepository;
    private final OrderOpsAlertRepository alertRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final PaymentRepository paymentRepository;
    private final StoreUserRepository storeUserRepository;
    private final NotificationService notificationService;
    private final OrderService orderService;
    private final long ackSlaMinutes;
    private final long prepSlaMinutes;
    private final long substitutionTimeoutMinutes;

    public OrderOperationsService(OrderRepository orderRepository,
                                  OrderOpsAlertRepository alertRepository,
                                  OrderStatusHistoryRepository historyRepository,
                                  PaymentRepository paymentRepository,
                                  StoreUserRepository storeUserRepository,
                                  NotificationService notificationService,
                                  OrderService orderService,
                                  @Value("${f2c.ops.ack-sla-minutes:15}") long ackSlaMinutes,
                                  @Value("${f2c.ops.prep-sla-minutes:45}") long prepSlaMinutes,
                                  @Value("${f2c.ops.substitution-timeout-minutes:120}") long substitutionTimeoutMinutes) {
        this.orderRepository = orderRepository;
        this.alertRepository = alertRepository;
        this.historyRepository = historyRepository;
        this.paymentRepository = paymentRepository;
        this.storeUserRepository = storeUserRepository;
        this.notificationService = notificationService;
        this.orderService = orderService;
        this.ackSlaMinutes = ackSlaMinutes;
        this.prepSlaMinutes = prepSlaMinutes;
        this.substitutionTimeoutMinutes = substitutionTimeoutMinutes;
    }

    /**
     * ORD-01 — post-commit hook for a freshly placed order. Runs in its own
     * transaction so a failure here can never roll back or block checkout.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void alertNewOrderPlaced(Order order) {
        if (!recordAlert(order, OrderOpsAlert.KIND_NEW_ORDER,
                "new order awaiting outlet acknowledgement")) {
            return;
        }
        notifyStoreStaff(order.getStoreId(), "ORDER_NEW",
                "New order " + order.getOrderNumber(),
                "A new order is waiting for acknowledgement.",
                dataJson(order.getId(), order.getStoreId(), OrderOpsAlert.KIND_NEW_ORDER));
    }

    /** ORD-02 — sweep: PLACED orders older than the acknowledgement SLA. */
    @Transactional
    public int alertOverdueAcknowledgements() {
        Instant cutoff = Instant.now().minus(ackSlaMinutes, ChronoUnit.MINUTES);
        List<Order> candidates = orderRepository
                .findTop200ByStatusAndPlacedAtBeforeOrderByPlacedAtAsc(
                        Order.Status.PLACED.name(), cutoff);
        int alerted = 0;
        for (Order o : candidates) {
            if (!isActionableForOutlet(o)) {
                continue;
            }
            if (recordAlert(o, OrderOpsAlert.KIND_ACK_SLA,
                    "unacknowledged for over " + ackSlaMinutes + " minutes")) {
                notifyStoreStaff(o.getStoreId(), "ORDER_ACK_SLA",
                        "Order " + o.getOrderNumber() + " awaiting acknowledgement",
                        "Order has been unacknowledged for over " + ackSlaMinutes + " minutes.",
                        dataJson(o.getId(), o.getStoreId(), OrderOpsAlert.KIND_ACK_SLA));
                alerted++;
            }
        }
        return alerted;
    }

    /** ORD-03 — sweep: PICKING/PACKED orders whose stage exceeded the SLA. */
    @Transactional
    public int alertOverduePreparation() {
        Instant cutoff = Instant.now().minus(prepSlaMinutes, ChronoUnit.MINUTES);
        List<Order> candidates = orderRepository
                .findTop200ByStatusInOrderByUpdatedAtAsc(PREP_STATUSES);
        int alerted = 0;
        for (Order o : candidates) {
            Instant stageStart = stageStartedAt(o);
            if (stageStart == null || stageStart.isAfter(cutoff)) {
                continue;
            }
            if (recordAlert(o, OrderOpsAlert.KIND_PREP_SLA,
                    "in " + o.getStatus() + " for over " + prepSlaMinutes + " minutes")) {
                notifyStoreStaff(o.getStoreId(), "ORDER_PREP_SLA",
                        "Order " + o.getOrderNumber() + " preparation overdue",
                        "Order has been in " + o.getStatus().toLowerCase()
                                + " for over " + prepSlaMinutes + " minutes.",
                        dataJson(o.getId(), o.getStoreId(), OrderOpsAlert.KIND_PREP_SLA));
                alerted++;
            }
        }
        return alerted;
    }

    /**
     * ORD-04 timeout sweep — substitution exceptions unanswered past
     * {@code f2c.ops.substitution-timeout-minutes} auto-decline: the order is
     * cancelled and flagged for refund (delegates to {@link OrderService}).
     */
    @Transactional
    public int expireSubstitutionDecisions() {
        return orderService.expirePendingSubstitutions(substitutionTimeoutMinutes);
    }

    /**
     * An ONLINE order whose payment was never captured cannot be fulfilled —
     * staff cannot acknowledge what the customer has not paid for, so SLA
     * alerts skip it (payment timeout/reconciliation owns that path).
     */
    private boolean isActionableForOutlet(Order order) {
        return paymentRepository.findFirstByOrderIdOrderByIdDesc(order.getId())
                .map(p -> !"ONLINE".equals(p.getMethod()) || "CAPTURED".equals(p.getStatus()))
                .orElse(true);
    }

    /** When the order entered its current fulfilment stage (last matching history row). */
    private Instant stageStartedAt(Order order) {
        List<OrderStatusHistory> history = historyRepository
                .findByOrderIdOrderByCreatedAtAsc(order.getId());
        for (int i = history.size() - 1; i >= 0; i--) {
            OrderStatusHistory h = history.get(i);
            if (order.getStatus().equals(h.getToStatus())) {
                return h.getCreatedAt();
            }
        }
        return order.getConfirmedAt() != null ? order.getConfirmedAt() : order.getPlacedAt();
    }

    /** Check-then-insert dedupe; returns true only for the first alert of its kind. */
    private boolean recordAlert(Order order, String kind, String detail) {
        if (alertRepository.existsByOrderIdAndKind(order.getId(), kind)) {
            return false;
        }
        try {
            alertRepository.save(OrderOpsAlert.of(order.getId(), order.getStoreId(), kind, detail));
            return true;
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // Concurrent worker won the race on the unique key — already alerted.
            return false;
        }
    }

    private void notifyStoreStaff(Long storeId, String type, String title, String body,
                                  String dataJson) {
        List<StoreUser> members = storeUserRepository.findByStoreId(storeId);
        if (members.isEmpty()) {
            log.warn("Order ops alert '{}' for store {} has no staff recipients", type, storeId);
            return;
        }
        for (StoreUser su : members) {
            try {
                notificationService.notifyUser(su.getUserId(), type, title, body, dataJson);
            } catch (Exception e) {
                log.warn("Failed to notify staff user {} for {}: {}", su.getUserId(), type, e.getMessage());
            }
        }
    }

    private static String dataJson(Long orderId, Long storeId, String kind) {
        return "{\"orderId\":" + orderId + ",\"storeId\":" + storeId
                + ",\"alertKind\":\"" + kind + "\"}";
    }
}
