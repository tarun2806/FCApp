package com.farmers2customers.delivery.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.delivery.adapter.DeliveryProviderAdapter;
import com.farmers2customers.delivery.entity.DeliveryBooking;
import com.farmers2customers.delivery.entity.DeliveryEvent;
import com.farmers2customers.delivery.entity.DeliveryProvider;
import com.farmers2customers.delivery.repository.DeliveryBookingRepository;
import com.farmers2customers.delivery.repository.DeliveryEventRepository;
import com.farmers2customers.delivery.repository.DeliveryProviderRepository;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.payment.entity.WebhookEvent;
import com.farmers2customers.payment.repository.WebhookEventRepository;
import com.farmers2customers.payment.service.WebhookDedupService;

import tools.jackson.databind.ObjectMapper;

/**
 * Delivery orchestration: provider registry, quotes, booking, cancellation,
 * and inbound webhooks. Provider rows carry non-secret config only;
 * adapters are code, selected by provider code.
 */
@Service
@Transactional
public class DeliveryService {

    public record ProviderDto(Long id, String code, String name, boolean active, int priority,
                              Map<String, Object> config) {}

    public record QuoteDto(String providerCode, BigDecimal amount, Integer etaMinutes) {}

    public record BookingDto(Long id, Long orderId, String providerCode, String providerBookingId,
                             String status, BigDecimal deliveryFee, Instant etaAt,
                             String failureReason, String podMethod, String podReference,
                             Instant podCapturedAt, String failureResolution) {}

    private final DeliveryProviderRepository providerRepository;
    private final DeliveryBookingRepository bookingRepository;
    private final DeliveryEventRepository eventRepository;
    private final OrderRepository orderRepository;
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookDedupService webhookDedup;
    private final Map<String, DeliveryProviderAdapter> adapters;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;
    private final DeliveryCapacityService capacityService;
    private final DeliveryOperationsService operationsService;
    private final DeliveryDispatchService dispatchService;

    public DeliveryService(DeliveryProviderRepository providerRepository,
                           DeliveryBookingRepository bookingRepository,
                           DeliveryEventRepository eventRepository,
                           OrderRepository orderRepository,
                           WebhookEventRepository webhookEventRepository,
                           WebhookDedupService webhookDedup,
                           List<DeliveryProviderAdapter> adapterList,
                           ObjectMapper objectMapper,
                           AuditService auditService,
                           DeliveryCapacityService capacityService,
                           DeliveryOperationsService operationsService,
                           DeliveryDispatchService dispatchService) {
        this.providerRepository = providerRepository;
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.orderRepository = orderRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.webhookDedup = webhookDedup;
        this.adapters = adapterList.stream()
                .collect(Collectors.toMap(DeliveryProviderAdapter::code, a -> a));
        this.objectMapper = objectMapper;
        this.auditService = auditService;
        this.capacityService = capacityService;
        this.operationsService = operationsService;
        this.dispatchService = dispatchService;
    }

    // ---------- provider administration ----------

    @Transactional(readOnly = true)
    public List<ProviderDto> listProviders() {
        return providerRepository.findAll().stream()
                .sorted(java.util.Comparator.comparingInt(DeliveryProvider::getPriority))
                .map(this::toDto).toList();
    }

    public ProviderDto updateProvider(String code, Boolean enabled, Integer priority,
                                      Map<String, Object> config, Long actorId) {
        DeliveryProvider p = providerRepository.findByCode(code)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND,
                        "Unknown delivery provider: " + code));
        ProviderDto before = toDto(p);
        if (enabled != null) {
            p.setActive(enabled);
        }
        if (priority != null) {
            if (priority < 0) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "priority must be >= 0");
            }
            p.setPriority(priority);
        }
        if (config != null) {
            try {
                p.setConfigJson(objectMapper.writeValueAsString(config));
            } catch (Exception e) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "config must be JSON-serializable");
            }
        }
        ProviderDto after = toDto(providerRepository.save(p));
        auditService.recordChange(actorId, "USER", "DELIVERY_PROVIDER_UPDATED",
                "delivery_provider", code, null, before, after, null);
        return after;
    }

    // ---------- quotes / booking ----------

    /** Quotes from every enabled provider that has an adapter, cheapest-priority first. */
    @Transactional(readOnly = true)
    public List<QuoteDto> quotes(Long storeId, Long orderId) {
        Order order = orderForStore(storeId, orderId);
        return activeProviders().stream()
                .map(p -> {
                    DeliveryProviderAdapter a = adapters.get(p.getCode());
                    if (a == null) {
                        return null;
                    }
                    DeliveryProviderAdapter.Quote q = a.quote(order, configOf(p));
                    return new QuoteDto(p.getCode(), q.fee(), q.etaMinutes());
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** Books delivery via the chosen provider. Idempotent per order+provider. */
    public BookingDto book(Long storeId, Long orderId, String providerCode, BigDecimal deliveryCharge,
                           String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Idempotency-Key header is required");
        }
        Order order = orderForStore(storeId, orderId);
        DeliveryProvider p = providerRepository.findByCode(providerCode)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND,
                        "Unknown delivery provider: " + providerCode));
        if (!p.isActive()) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Delivery provider " + providerCode + " is not enabled");
        }
        DeliveryProviderAdapter adapter = adapters.get(p.getCode());
        if (adapter == null) {
            throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                    "No adapter implemented for provider " + providerCode);
        }
        // idempotent: an existing live booking for this order+provider is returned
        var existing = bookingRepository.findByOrderIdOrderByIdDesc(orderId).stream()
                .filter(b -> b.getProviderId().equals(p.getId()))
                .filter(b -> !"CANCELLED".equals(b.getStatus()) && !"FAILED".equals(b.getStatus()))
                .findFirst();
        if (existing.isPresent()) {
            return toDto(existing.get(), p.getCode());
        }
        // DEL-30: transactional capacity guard — outlet and provider caps are
        // counted inside this transaction so check-and-book cannot race.
        if (capacityService.storeAtCapacity(order.getStoreId())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Outlet delivery capacity reached — try again later");
        }
        if (capacityService.providerAtCapacity(p)) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Delivery provider " + providerCode + " is at capacity");
        }
        BigDecimal fee = deliveryCharge != null ? deliveryCharge
                : adapter.quote(order, configOf(p)).fee();
        DeliveryBooking booking = bookingRepository.save(DeliveryBooking.of(orderId, p.getId(),
                order.getStoreId(), order.getAddressSnapshot(), fee));
        try {
            DeliveryProviderAdapter.BookingResult r =
                    adapter.book(order, booking, configOf(p));
            booking.setProviderBookingId(r.providerBookingId());
            booking.setStatus(r.status() == null ? "BOOKED" : r.status());
            booking.setEtaAt(r.etaAt());
            booking.setFailureReason(r.failureReason());
        } catch (Exception e) {
            booking.setStatus("FAILED");
            booking.setFailureReason(e.getMessage());
            bookingRepository.save(booking);
            throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                    "Delivery provider booking failed: " + e.getMessage());
        }
        booking = bookingRepository.save(booking);
        eventRepository.save(DeliveryEvent.of(booking.getId(), "BOOKING", booking.getStatus(),
                "Booked via " + providerCode));
        return toDto(booking, p.getCode());
    }

    public BookingDto cancel(Long storeId, Long orderId) {
        Order order = orderForStore(storeId, orderId);
        DeliveryBooking booking = bookingRepository.findByOrderIdOrderByIdDesc(orderId).stream()
                .filter(b -> !"CANCELLED".equals(b.getStatus()) && !"DELIVERED".equals(b.getStatus()))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND,
                        "No active delivery booking for this order"));
        DeliveryProvider p = providerRepository.findById(booking.getProviderId()).orElse(null);
        DeliveryProviderAdapter adapter = p == null ? null : adapters.get(p.getCode());
        boolean ok = adapter == null || adapter.cancel(booking, p == null ? Map.of() : configOf(p));
        if (!ok) {
            throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                    "Provider refused cancellation");
        }
        booking.setStatus("CANCELLED");
        bookingRepository.save(booking);
        eventRepository.save(DeliveryEvent.of(booking.getId(), "CANCELLATION", "CANCELLED",
                "Cancelled by outlet"));
        return toDto(booking, p == null ? null : p.getCode());
    }

    // ---------- inbound webhooks ----------

    /**
     * Provider webhook: adapter verifies the signature, then the event is
     * deduplicated via webhook_events and applied to the booking.
     */
    public void handleWebhook(String providerCode, String rawBody, Map<String, String> headers) {
        DeliveryProvider p = providerRepository.findByCode(providerCode)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND,
                        "Unknown delivery provider: " + providerCode));
        DeliveryProviderAdapter adapter = adapters.get(providerCode);
        if (adapter == null || !adapter.supportsWebhookVerification()) {
            throw ApiException.unauthorized(ErrorCode.UNAUTHENTICATED,
                    "Provider does not support webhook verification");
        }
        DeliveryProviderAdapter.WebhookEvent ev =
                adapter.verifyAndParse(rawBody, headers, configOf(p));
        if (ev == null) {
            throw ApiException.unauthorized(ErrorCode.UNAUTHENTICATED, "Webhook verification failed");
        }
        String eventId = providerCode + "|" + ev.bookingRef() + "|" + ev.status();
        WebhookEvent we = webhookDedup.record(providerCode,
                "delivery." + (ev.status() == null ? "event" : ev.status().toLowerCase()),
                eventId, null, rawBody);
        if (we == null) {
            return; // duplicate
        }
        try {
            if (ev.bookingRef() != null) {
                bookingRepository
                        .findByProviderIdAndProviderBookingId(p.getId(), ev.bookingRef())
                        .ifPresent(b -> {
                            if (ev.status() != null) {
                                b.setStatus(ev.status());
                                applyWebhookProof(b, ev);
                                bookingRepository.save(b);
                            }
                            eventRepository.save(DeliveryEvent.of(b.getId(), "WEBHOOK",
                                    ev.status(), ev.note()));
                            // DEL-26/29: assignment notification + failure alerting.
                            operationsService.notifyRiderAssigned(b);
                            if ("FAILED".equalsIgnoreCase(ev.status() == null ? "" : ev.status())) {
                                operationsService.handleDeliveryFailure(b, ev.note());
                            }
                        });
            }
            we.markProcessed();
            webhookEventRepository.save(we);
        } catch (Exception e) {
            webhookDedup.markProcessingFailed(we.getId(), e.getMessage());
            throw e;
        }
    }

    // ---------- proof of delivery & failure resolution (DEL-28/29) ----------

    private static final Set<String> POD_METHODS = Set.of("OTP", "SIGNATURE", "PHOTO", "NONE");
    private static final Set<String> FAILURE_ACTIONS =
            Set.of("RESCHEDULE", "RETURN_TO_OUTLET", "REFUND_REVIEW");

    /**
     * DEL-28 — records proof of delivery on the order's latest live booking.
     * OTP/SIGNATURE/PHOTO require a provider-side reference; NONE records an
     * explicit "no artefact" acknowledgement. Audited + timeline event.
     */
    public BookingDto recordProof(Long storeId, Long orderId, String method,
                                  String reference, String note, Long actorId) {
        orderForStore(storeId, orderId);
        String m = method == null ? "" : method.trim().toUpperCase();
        if (!POD_METHODS.contains(m)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "pod method must be one of OTP, SIGNATURE, PHOTO, NONE");
        }
        if (!"NONE".equals(m) && (reference == null || reference.isBlank())) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "proof reference is required for method " + m);
        }
        DeliveryBooking b = bookingRepository.findFirstByOrderIdOrderByIdDesc(orderId)
                .filter(x -> !"CANCELLED".equals(x.getStatus()) && !"FAILED".equals(x.getStatus()))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND,
                        "No delivery booking for this order"));
        b.setPodMethod(m);
        b.setPodReference("NONE".equals(m) ? null : reference.trim());
        b.setPodNote(note);
        b.setPodCapturedAt(Instant.now());
        bookingRepository.save(b);
        eventRepository.save(DeliveryEvent.of(b.getId(), "PROOF_OF_DELIVERY",
                b.getStatus(), "POD " + m + (note == null ? "" : " — " + note)));
        auditService.recordChange(actorId, "STAFF", "DELIVERY_POD_RECORDED",
                "delivery_booking", String.valueOf(b.getId()), storeId, null, null, null);
        return toDto(b, providerCodeOf(b));
    }

    /**
     * DEL-29 — staff resolution for a failed delivery. RESCHEDULE re-enters
     * the provider waterfall (already-attempted providers are skipped, so the
     * order cascades to the next carrier); RETURN_TO_OUTLET and REFUND_REVIEW
     * only record the decision — the order itself is handled through the
     * normal order operations.
     */
    public BookingDto resolveFailure(Long storeId, Long orderId, String action,
                                     String note, Long actorId) {
        orderForStore(storeId, orderId);
        String a = action == null ? "" : action.trim().toUpperCase();
        if (!FAILURE_ACTIONS.contains(a)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "action must be one of RESCHEDULE, RETURN_TO_OUTLET, REFUND_REVIEW");
        }
        DeliveryBooking b = bookingRepository.findFirstByOrderIdOrderByIdDesc(orderId)
                .filter(x -> "FAILED".equals(x.getStatus()) && x.getFailureResolution() == null)
                .orElseThrow(() -> ApiException.conflict(ErrorCode.CONFLICT,
                        "No unresolved failed delivery booking for this order"));
        b.setFailureResolution(a);
        b.setResolvedAt(Instant.now());
        b.setResolvedBy(actorId);
        bookingRepository.save(b);
        eventRepository.save(DeliveryEvent.of(b.getId(), "FAILURE_RESOLUTION",
                "FAILED", a + (note == null ? "" : " — " + note)));
        auditService.recordChange(actorId, "STAFF", "DELIVERY_FAILURE_RESOLVED",
                "delivery_booking", String.valueOf(b.getId()), storeId, null, null, null);
        if ("RESCHEDULE".equals(a)) {
            // New waterfall attempt; failed provider rows stay on record so
            // they are skipped and the cascade continues downstream.
            dispatchService.dispatchForOrder(orderId);
        }
        return toDto(b, providerCodeOf(b));
    }

    private void applyWebhookProof(DeliveryBooking b,
                                   DeliveryProviderAdapter.WebhookEvent ev) {
        if (!"DELIVERED".equalsIgnoreCase(ev.status() == null ? "" : ev.status())) {
            return;
        }
        if (ev.podMethod() != null && !ev.podMethod().isBlank()) {
            b.setPodMethod(ev.podMethod().trim().toUpperCase());
            b.setPodReference(ev.podReference());
            b.setPodCapturedAt(Instant.now());
        }
    }

    private String providerCodeOf(DeliveryBooking b) {
        return providerRepository.findById(b.getProviderId()).map(DeliveryProvider::getCode).orElse(null);
    }

    // ---------- internals ----------

    private List<DeliveryProvider> activeProviders() {
        return providerRepository.findByActiveTrueOrderByPriorityAsc();
    }

    private Order orderForStore(Long storeId, Long orderId) {
        return orderRepository.findById(orderId)
                .filter(o -> o.getStoreId().equals(storeId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order not found"));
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

    private ProviderDto toDto(DeliveryProvider p) {
        return new ProviderDto(p.getId(), p.getCode(), p.getName(), p.isActive(), p.getPriority(),
                configOf(p));
    }

    private BookingDto toDto(DeliveryBooking b, String providerCode) {
        return new BookingDto(b.getId(), b.getOrderId(), providerCode, b.getProviderBookingId(),
                b.getStatus(), b.getDeliveryFee(), b.getEtaAt(), b.getFailureReason(),
                b.getPodMethod(), b.getPodReference(), b.getPodCapturedAt(),
                b.getFailureResolution());
    }
}
