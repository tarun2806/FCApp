package com.farmers2customers.delivery.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.farmers2customers.common.event.OrderStatusChangedEvent;
import com.farmers2customers.delivery.adapter.DeliveryProviderAdapter;
import com.farmers2customers.delivery.entity.DeliveryBooking;
import com.farmers2customers.delivery.entity.DeliveryEvent;
import com.farmers2customers.delivery.entity.DeliveryProvider;
import com.farmers2customers.delivery.repository.DeliveryBookingRepository;
import com.farmers2customers.delivery.repository.DeliveryEventRepository;
import com.farmers2customers.delivery.repository.DeliveryProviderRepository;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.repository.OrderRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * Automated multi-provider delivery dispatch waterfall.
 *
 * <p>When an order reaches PACKED / READY_FOR_DISPATCH the highest-priority
 * enabled provider (delivery_providers.priority ASC — OWN_FLEET 10, then
 * SHIPROCKET_QUICK 20, SHADOWFAX 30, PORTER_ENTERPRISE 40) with an adapter is
 * booked automatically. Provider failures cascade down the waterfall within
 * the same dispatch attempt.</p>
 *
 * <p>If no rider is assigned within {@code f2c.delivery.rider-assignment-sla-minutes},
 * the scheduled reaper cancels the stale booking and cascades to the next
 * untried provider. Order lifecycle events keep booking status in sync:
 * OUT_FOR_DELIVERY marks the booking dispatched (rider assigned), terminal
 * states close or cancel it.</p>
 */
@Service
public class DeliveryDispatchService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryDispatchService.class);

    /** Booking statuses that still await a rider assignment. */
    private static final Set<String> AWAITING_RIDER = Set.of("PENDING", "BOOKED", "ASSIGNED");
    /** Booking statuses that count as live — dispatch is skipped while one exists. */
    private static final Set<String> LIVE = Set.of("PENDING", "BOOKED", "ASSIGNED",
            "OUT_FOR_DELIVERY", "RIDER_ASSIGNED");
    private static final Set<String> TERMINAL_BOOKING = Set.of("CANCELLED", "FAILED", "DELIVERED");

    private final DeliveryProviderRepository providerRepository;
    private final DeliveryBookingRepository bookingRepository;
    private final DeliveryEventRepository eventRepository;
    private final OrderRepository orderRepository;
    private final Map<String, DeliveryProviderAdapter> adapters;
    private final ObjectMapper objectMapper;
    private final DeliveryCapacityService capacityService;
    private final DeliveryOperationsService operationsService;

    private final boolean autoDispatchEnabled;
    private final boolean dispatchSweepEnabled;
    private final int riderAssignmentSlaMinutes;
    private final int dispatchSweepStaleMinutes;

    public DeliveryDispatchService(DeliveryProviderRepository providerRepository,
                                   DeliveryBookingRepository bookingRepository,
                                   DeliveryEventRepository eventRepository,
                                   OrderRepository orderRepository,
                                   List<DeliveryProviderAdapter> adapterList,
                                   ObjectMapper objectMapper,
                                   DeliveryCapacityService capacityService,
                                   DeliveryOperationsService operationsService,
                                   @Value("${f2c.delivery.auto-dispatch-enabled:true}")
                                   boolean autoDispatchEnabled,
                                   @Value("${f2c.delivery.dispatch-sweep-enabled:true}")
                                   boolean dispatchSweepEnabled,
                                   @Value("${f2c.delivery.dispatch-sweep-stale-minutes:10}")
                                   int dispatchSweepStaleMinutes,
                                   @Value("${f2c.delivery.rider-assignment-sla-minutes:30}")
                                   int riderAssignmentSlaMinutes) {
        this.providerRepository = providerRepository;
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.orderRepository = orderRepository;
        this.adapters = adapterList.stream()
                .collect(Collectors.toMap(DeliveryProviderAdapter::code, a -> a));
        this.objectMapper = objectMapper;
        this.capacityService = capacityService;
        this.operationsService = operationsService;
        this.autoDispatchEnabled = autoDispatchEnabled;
        this.dispatchSweepEnabled = dispatchSweepEnabled;
        this.dispatchSweepStaleMinutes = dispatchSweepStaleMinutes;
        this.riderAssignmentSlaMinutes = riderAssignmentSlaMinutes;
    }

    // ---------- order lifecycle hooks ----------

    /**
     * Post-commit listener: dispatch on PACKED/READY_FOR_DISPATCH, sync rider
     * assignment on OUT_FOR_DELIVERY, and close/cancel on terminal states.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        handleOrderStatusChanged(event);
    }

    /**
     * Synchronous status-change handling — shared by the legacy
     * {@code @TransactionalEventListener} path and the transactional-outbox
     * consumer ({@code DeliveryDispatchOutboxConsumer}). Idempotent: the
     * dispatch waterfall self-guards on live bookings and per-provider
     * attempt rows, so duplicate delivery cannot create duplicate bookings.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleOrderStatusChanged(OrderStatusChangedEvent event) {
        try {
            switch (event.toStatus() == null ? "" : event.toStatus()) {
                case "PACKED", "READY_FOR_DISPATCH" -> {
                    if (autoDispatchEnabled) {
                        dispatchForOrder(event.orderId());
                    }
                }
                case "OUT_FOR_DELIVERY" -> markRiderAssigned(event.orderId());
                case "DELIVERED" -> markBookingStatus(event.orderId(), "DELIVERED", "Order delivered");
                case "CANCELLED", "FAILED" -> cancelActiveBooking(event.orderId(),
                        "Order " + event.toStatus().toLowerCase());
                default -> { }
            }
        } catch (Exception e) {
            // Dispatch must never break the order flow — the booking stays
            // absent/manual and the SLA reaper/admin endpoints can recover it.
            log.warn("Delivery dispatch handling failed for order {}: {}", event.orderId(), e.toString());
        }
    }

    // ---------- waterfall dispatch ----------

    /**
     * Books the highest-priority untried enabled provider for an order whose
     * status is dispatchable. Idempotent: returns immediately when a live
     * booking already exists or the order is not in a dispatchable state.
     */
    @Transactional
    public boolean dispatchForOrder(Long orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || !isDispatchable(order.getStatus())) {
            return false;
        }
        List<DeliveryBooking> bookings = bookingRepository.findByOrderIdOrderByIdDesc(orderId);
        boolean liveExists = bookings.stream().anyMatch(b -> LIVE.contains(b.getStatus()));
        if (liveExists) {
            return false;
        }
        Set<Long> attempted = bookings.stream().map(DeliveryBooking::getProviderId)
                .collect(Collectors.toCollection(HashSet::new));
        // DEL-30: outlet-level concurrent-delivery cap defers the whole
        // dispatch — the stuck-order sweep retries once capacity frees up.
        if (capacityService.storeAtCapacity(order.getStoreId())) {
            log.info("Dispatch deferred for order {} — outlet {} at delivery capacity",
                    orderId, order.getStoreId());
            return false;
        }
        boolean anyAttempted = false;
        for (DeliveryProvider p : waterfallProviders()) {
            if (attempted.contains(p.getId())) {
                continue;
            }
            // Provider-level cap: skip without marking attempted so a later
            // sweep can use this provider once its capacity frees up.
            if (capacityService.providerAtCapacity(p)) {
                continue;
            }
            anyAttempted = true;
            try {
                if (attemptBook(order, p)) {
                    return true;
                }
            } catch (Exception e) {
                // One bad provider (quote/booking blows up) must not abort the
                // waterfall or — when called from the SLA reaper — roll back
                // the cancellations already applied in this transaction.
                log.warn("Dispatch attempt via {} failed for order {}: {}",
                        p.getCode(), orderId, e.toString());
            }
        }
        if (!anyAttempted) {
            // Every eligible provider is capacity-blocked — deferred, not exhausted.
            return false;
        }
        log.warn("Delivery dispatch exhausted all providers for order {}", orderId);
        operationsService.handleDispatchExhausted(order);
        return false;
    }

    /**
     * Recovery sweep for orders stuck in a dispatchable state with no live
     * booking — covers the lost-event window (JVM crash between order commit
     * and the AFTER_COMMIT dispatch listener) that the SLA reaper cannot see
     * because it only scans existing bookings. Idempotent: dispatchForOrder
     * self-guards on live bookings and provider attempts.
     */
    @Transactional
    public int redispatchStuckOrders() {
        if (!dispatchSweepEnabled || !autoDispatchEnabled) {
            return 0;
        }
        Instant cutoff = Instant.now().minus(dispatchSweepStaleMinutes, ChronoUnit.MINUTES);
        List<Order> stuck = orderRepository.findTop50ByStatusInAndUpdatedAtBeforeOrderByUpdatedAtAsc(
                List.of("PACKED", "READY_FOR_DISPATCH"), cutoff);
        int dispatched = 0;
        for (Order o : stuck) {
            try {
                if (dispatchForOrder(o.getId())) {
                    dispatched++;
                }
            } catch (Exception e) {
                log.warn("Dispatch sweep failed for order {}: {}", o.getId(), e.toString());
            }
        }
        if (dispatched > 0) {
            log.info("Dispatch sweep recovered {} stuck order(s)", dispatched);
        }
        return dispatched;
    }

    /**
     * SLA reaper entry point (scheduled). Cancels bookings stuck awaiting a
     * rider past the SLA window, then cascades the order to the next provider.
     */
    @Transactional
    public int reapStaleAssignments() {
        Instant cutoff = Instant.now().minus(riderAssignmentSlaMinutes, ChronoUnit.MINUTES);
        List<DeliveryBooking> stale = bookingRepository.findByStatusInAndCreatedAtBefore(
                List.copyOf(AWAITING_RIDER), cutoff);
        int reaped = 0;
        for (DeliveryBooking b : stale) {
            // Re-check under the row's current state — a webhook or manual
            // action may have advanced the booking since the scan.
            if (!AWAITING_RIDER.contains(b.getStatus())) {
                continue;
            }
            DeliveryProvider p = providerRepository.findById(b.getProviderId()).orElse(null);
            DeliveryProviderAdapter adapter = p == null ? null : adapters.get(p.getCode());
            boolean cancelled = adapter == null || adapter.cancel(b, p == null ? Map.of() : configOf(p));
            if (!cancelled) {
                log.warn("Provider refused SLA cancellation for booking {}", b.getId());
                continue;
            }
            b.setStatus("CANCELLED");
            b.setFailureReason("No rider assigned within " + riderAssignmentSlaMinutes + "m SLA");
            bookingRepository.save(b);
            eventRepository.save(DeliveryEvent.of(b.getId(), "SLA_TIMEOUT", "CANCELLED",
                    "Auto-cancelled: no rider assigned within SLA — cascading to next provider"));
            reaped++;
            dispatchForOrder(b.getOrderId());
        }
        return reaped;
    }

    // ---------- internals ----------

    private boolean isDispatchable(String status) {
        return "PACKED".equals(status) || "READY_FOR_DISPATCH".equals(status);
    }

    /** Enabled providers that have an adapter, lowest priority value first. */
    private List<DeliveryProvider> waterfallProviders() {
        return providerRepository.findByActiveTrueOrderByPriorityAsc().stream()
                .filter(p -> adapters.containsKey(p.getCode()))
                .toList();
    }

    /**
     * Single waterfall attempt. The booking row is always persisted — FAILED
     * attempts stay on record so the next dispatch skips that provider and
     * ops can see the cascade trail.
     */
    private boolean attemptBook(Order order, DeliveryProvider provider) {
        DeliveryProviderAdapter adapter = adapters.get(provider.getCode());
        DeliveryBooking booking = bookingRepository.save(DeliveryBooking.of(order.getId(),
                provider.getId(), order.getStoreId(), order.getAddressSnapshot(),
                adapter.quote(order, configOf(provider)).fee()));
        try {
            DeliveryProviderAdapter.BookingResult r =
                    adapter.book(order, booking, configOf(provider));
            booking.setProviderBookingId(r.providerBookingId());
            booking.setStatus(r.status() == null ? "BOOKED" : r.status());
            booking.setEtaAt(r.etaAt());
            booking.setFailureReason(r.failureReason());
            bookingRepository.save(booking);
            eventRepository.save(DeliveryEvent.of(booking.getId(), "AUTO_DISPATCH",
                    booking.getStatus(),
                    "Auto-dispatched via " + provider.getCode() + " (priority "
                            + provider.getPriority() + ")"
                            + (r.failureReason() == null ? "" : " — " + r.failureReason())));
            // A provider may decline without throwing (status FAILED or a
            // failureReason) — that still counts as a failed waterfall step.
            if ("FAILED".equals(booking.getStatus()) || r.failureReason() != null) {
                log.warn("Provider {} declined order {}: {}", provider.getCode(),
                        order.getId(), r.failureReason());
                return false;
            }
        } catch (Exception e) {
            booking.setStatus("FAILED");
            booking.setFailureReason(e.getMessage());
            bookingRepository.save(booking);
            eventRepository.save(DeliveryEvent.of(booking.getId(), "AUTO_DISPATCH", "FAILED",
                    "Provider " + provider.getCode() + " failed: " + e.getMessage()));
            return false;
        }
        log.info("Auto-dispatched order {} via {}", order.getId(), provider.getCode());
        return true;
    }

    private void markRiderAssigned(Long orderId) {
        markBookingStatus(orderId, "OUT_FOR_DELIVERY", "Rider assigned — order out for delivery");
    }

    private void markBookingStatus(Long orderId, String status, String note) {
        bookingRepository.findByOrderIdOrderByIdDesc(orderId).stream()
                .filter(b -> !TERMINAL_BOOKING.contains(b.getStatus()))
                .findFirst()
                .ifPresent(b -> {
                    b.setStatus(status);
                    bookingRepository.save(b);
                    eventRepository.save(DeliveryEvent.of(b.getId(), "STATUS_SYNC", status, note));
                    // DEL-26: customer + staff assignment notification.
                    operationsService.notifyRiderAssigned(b);
                });
    }

    private void cancelActiveBooking(Long orderId, String reason) {
        bookingRepository.findByOrderIdOrderByIdDesc(orderId).stream()
                .filter(b -> !TERMINAL_BOOKING.contains(b.getStatus()))
                .findFirst()
                .ifPresent(b -> {
                    DeliveryProvider p = providerRepository.findById(b.getProviderId()).orElse(null);
                    DeliveryProviderAdapter adapter = p == null ? null : adapters.get(p.getCode());
                    if (adapter == null || adapter.cancel(b, p == null ? Map.of() : configOf(p))) {
                        b.setStatus("CANCELLED");
                        b.setFailureReason(reason);
                        bookingRepository.save(b);
                        eventRepository.save(DeliveryEvent.of(b.getId(), "CANCELLATION", "CANCELLED", reason));
                    }
                });
    }

    private Map<String, Object> configOf(DeliveryProvider p) {
        if (p.getConfigJson() == null || p.getConfigJson().isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(p.getConfigJson(), Map.class);
        } catch (Exception e) {
            return Map.of();
        }
    }
}
