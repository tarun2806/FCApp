package com.farmers2customers.delivery.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.delivery.entity.DeliveryBooking;
import com.farmers2customers.delivery.entity.DeliveryEvent;
import com.farmers2customers.delivery.repository.DeliveryBookingRepository;
import com.farmers2customers.delivery.repository.DeliveryEventRepository;
import com.farmers2customers.notification.service.NotificationService;
import com.farmers2customers.notification.service.StoreStaffNotifier;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderOpsAlert;
import com.farmers2customers.order.repository.OrderOpsAlertRepository;
import com.farmers2customers.order.repository.OrderRepository;

/**
 * Phase-4 delivery operations (registry DEL-26/27/29):
 *
 * <ul>
 *   <li>{@link #notifyRiderAssigned} — DEL-26: exactly-once customer + outlet
 *   staff notification when a booking reaches an assignment state
 *   (ASSIGNED / RIDER_ASSIGNED / OUT_FOR_DELIVERY). Dedupe marker is a
 *   {@code delivery_events} row per (booking, status).</li>
 *   <li>{@link #sweepDeliveryDelays} — DEL-27: bookings out for delivery past
 *   {@code etaAt + f2c.delivery.delay-grace-minutes} raise a
 *   {@code DELIVERY_DELAY} ops alert (deduped per order) and notify outlet
 *   staff + the customer once.</li>
 *   <li>{@link #handleDeliveryFailure} — DEL-29: a booking that fails after
 *   dispatch (provider webhook FAILED or waterfall exhaustion) raises a
 *   {@code DELIVERY_FAILED} ops alert and notifies staff + customer. Staff
 *   resolution (reschedule / return / refund review) is recorded via
 *   {@code DeliveryService#resolveFailure}.</li>
 * </ul>
 */
@Service
public class DeliveryOperationsService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryOperationsService.class);

    /** Booking statuses that mean a rider/partner has the parcel. */
    private static final Set<String> ASSIGNMENT_STATUSES =
            Set.of("ASSIGNED", "RIDER_ASSIGNED", "OUT_FOR_DELIVERY");
    /** Booking statuses still consuming an ETA — delay sweep candidates. */
    private static final List<String> ETA_TRACKED =
            List.of("OUT_FOR_DELIVERY", "RIDER_ASSIGNED", "ASSIGNED");

    private final DeliveryBookingRepository bookingRepository;
    private final DeliveryEventRepository eventRepository;
    private final OrderRepository orderRepository;
    private final OrderOpsAlertRepository alertRepository;
    private final NotificationService notificationService;
    private final StoreStaffNotifier staffNotifier;
    private final long delayGraceMinutes;

    public DeliveryOperationsService(DeliveryBookingRepository bookingRepository,
                                     DeliveryEventRepository eventRepository,
                                     OrderRepository orderRepository,
                                     OrderOpsAlertRepository alertRepository,
                                     NotificationService notificationService,
                                     StoreStaffNotifier staffNotifier,
                                     @Value("${f2c.delivery.delay-grace-minutes:15}")
                                     long delayGraceMinutes) {
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.orderRepository = orderRepository;
        this.alertRepository = alertRepository;
        this.notificationService = notificationService;
        this.staffNotifier = staffNotifier;
        this.delayGraceMinutes = delayGraceMinutes;
    }

    // ---------- DEL-26: assignment notifications ----------

    /**
     * Notifies the customer and outlet staff that a rider/partner is on the
     * way. Safe to call on every booking status application — a
     * {@code delivery_events} marker row dedupes per (booking, status).
     */
    @Transactional
    public void notifyRiderAssigned(DeliveryBooking booking) {
        if (booking == null || !ASSIGNMENT_STATUSES.contains(booking.getStatus())) {
            return;
        }
        String markerType = "ASSIGNMENT_NOTIFY";
        if (eventRepository.existsByBookingIdAndEventTypeAndStatus(
                booking.getId(), markerType, booking.getStatus())) {
            return;
        }
        eventRepository.save(DeliveryEvent.of(
                booking.getId(), markerType, booking.getStatus(), "Assignment notification sent"));
        Order order = orderRepository.findById(booking.getOrderId()).orElse(null);
        if (order != null) {
            try {
                notificationService.notifyUser(order.getUserId(), "DELIVERY_UPDATE",
                        "Rider assigned — order " + order.getOrderNumber(),
                        "A rider is on the way with your order.",
                        "{\"orderId\":" + order.getId() + ",\"bookingId\":" + booking.getId() + "}");
            } catch (Exception e) {
                log.warn("Customer assignment notification failed for order {}: {}",
                        order.getId(), e.getMessage());
            }
        }
        staffNotifier.notifyStoreStaff(booking.getPickupStoreId(), "DELIVERY_ASSIGNED",
                "Rider assigned — order " + (order == null ? "#" + booking.getOrderId()
                        : order.getOrderNumber()),
                "A rider/partner is on the way for this order.",
                "{\"orderId\":" + booking.getOrderId()
                        + ",\"storeId\":" + booking.getPickupStoreId()
                        + ",\"bookingId\":" + booking.getId() + "}");
    }

    // ---------- DEL-27: delivery-delay escalation ----------

    /**
     * ETA-breach sweep: bookings whose {@code etaAt} passed more than
     * {@code delayGraceMinutes} ago raise one DELIVERY_DELAY alert per order
     * (order_ops_alerts dedupe) and notify outlet staff + customer.
     */
    @Transactional
    public int sweepDeliveryDelays() {
        Instant cutoff = Instant.now().minus(delayGraceMinutes, ChronoUnit.MINUTES);
        List<DeliveryBooking> late = bookingRepository
                .findByStatusInAndEtaAtBefore(ETA_TRACKED, cutoff);
        int alerted = 0;
        for (DeliveryBooking b : late) {
            Order order = orderRepository.findById(b.getOrderId()).orElse(null);
            if (order == null) {
                continue;
            }
            if (alertRepository.existsByOrderIdAndKind(order.getId(),
                    OrderOpsAlert.KIND_DELIVERY_DELAY)) {
                continue;
            }
            try {
                alertRepository.save(OrderOpsAlert.of(order.getId(),
                        b.getPickupStoreId() != null ? b.getPickupStoreId() : order.getStoreId(),
                        OrderOpsAlert.KIND_DELIVERY_DELAY,
                        "Delivery ETA breached by over " + delayGraceMinutes + " minutes"));
            } catch (org.springframework.dao.DataIntegrityViolationException e) {
                continue; // concurrent worker won the dedupe race
            }
            String body = "Order " + order.getOrderNumber()
                    + " is running late (ETA breached by over " + delayGraceMinutes + " min).";
            staffNotifier.notifyStoreStaff(order.getStoreId(), "DELIVERY_DELAY",
                    "Delivery delayed — " + order.getOrderNumber(), body,
                    "{\"orderId\":" + order.getId() + ",\"alertKind\":\"DELIVERY_DELAY\"}");
            try {
                notificationService.notifyUser(order.getUserId(), "DELIVERY_DELAY",
                        "Your delivery is running late",
                        "Order " + order.getOrderNumber() + " is taking longer than expected.",
                        "{\"orderId\":" + order.getId() + "}");
            } catch (Exception e) {
                log.warn("Customer delay notification failed for order {}: {}",
                        order.getId(), e.getMessage());
            }
            alerted++;
        }
        return alerted;
    }

    // ---------- DEL-29: failed-delivery alerting ----------

    /**
     * Records a post-dispatch delivery failure: exactly-once ops alert per
     * order plus staff + customer notification. Resolution (reschedule /
     * return / refund review) happens via the admin endpoint — this method
     * only surfaces the incident.
     */
    @Transactional
    public void handleDeliveryFailure(DeliveryBooking booking, String reason) {
        if (booking == null) {
            return;
        }
        Order order = orderRepository.findById(booking.getOrderId()).orElse(null);
        if (order == null
                || alertRepository.existsByOrderIdAndKind(order.getId(),
                        OrderOpsAlert.KIND_DELIVERY_FAILED)) {
            return;
        }
        try {
            String detail = "Delivery failed"
                    + (reason == null || reason.isBlank() ? ""
                            : ": " + (reason.length() > 400 ? reason.substring(0, 400) : reason));
            alertRepository.save(OrderOpsAlert.of(order.getId(),
                    booking.getPickupStoreId() != null ? booking.getPickupStoreId()
                            : order.getStoreId(),
                    OrderOpsAlert.KIND_DELIVERY_FAILED, detail));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            return;
        }
        staffNotifier.notifyStoreStaff(order.getStoreId(), "DELIVERY_FAILED",
                "Delivery failed — " + order.getOrderNumber(),
                "Delivery attempt failed"
                        + (reason == null || reason.isBlank() ? "." : ": " + reason)
                        + " Resolve via reschedule, return-to-outlet, or refund review.",
                "{\"orderId\":" + order.getId() + ",\"alertKind\":\"DELIVERY_FAILED\"}");
        try {
            notificationService.notifyUser(order.getUserId(), "DELIVERY_FAILED",
                    "Delivery issue — order " + order.getOrderNumber(),
                    "We could not complete your delivery and are resolving it.",
                    "{\"orderId\":" + order.getId() + "}");
        } catch (Exception e) {
            log.warn("Customer failure notification failed for order {}: {}",
                    order.getId(), e.getMessage());
        }
    }

    /**
     * Waterfall exhaustion: every eligible provider declined/failed for the
     * order — surface as a delivery failure so ops can reroute manually.
     */
    @Transactional
    public void handleDispatchExhausted(Order order) {
        if (alertRepository.existsByOrderIdAndKind(order.getId(),
                OrderOpsAlert.KIND_DELIVERY_FAILED)) {
            return;
        }
        try {
            alertRepository.save(OrderOpsAlert.of(order.getId(), order.getStoreId(),
                    OrderOpsAlert.KIND_DELIVERY_FAILED,
                    "All delivery providers exhausted"));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            return;
        }
        staffNotifier.notifyStoreStaff(order.getStoreId(), "DELIVERY_FAILED",
                "Delivery dispatch exhausted — " + order.getOrderNumber(),
                "No delivery provider could fulfil this order. Resolve manually.",
                "{\"orderId\":" + order.getId() + ",\"alertKind\":\"DELIVERY_FAILED\"}");
        try {
            notificationService.notifyUser(order.getUserId(), "DELIVERY_FAILED",
                    "Delivery issue — order " + order.getOrderNumber(),
                    "We could not complete your delivery and are resolving it.",
                    "{\"orderId\":" + order.getId() + "}");
        } catch (Exception e) {
            log.warn("Customer failure notification failed for order {}: {}",
                    order.getId(), e.getMessage());
        }
    }
}
