package com.farmers2customers.delivery.adapter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import com.farmers2customers.delivery.entity.DeliveryBooking;
import com.farmers2customers.order.entity.Order;

/**
 * Provider-agnostic delivery adapter (ADR-029 style isolation). One adapter
 * per provider code; enabled/configured providers live in delivery_providers
 * with non-secret config only — credentials stay in Secrets Manager.
 */
public interface DeliveryProviderAdapter {

    /** Provider code matching delivery_providers.code, e.g. OWN_FLEET. */
    String code();

    /** Whether this adapter can verify inbound webhook signatures. */
    boolean supportsWebhookVerification();

    /** Price + ETA quote for an order. */
    Quote quote(Order order, Map<String, Object> config);

    /** Books delivery; must be safe to call once per booking row. */
    BookingResult book(Order order, DeliveryBooking booking, Map<String, Object> config);

    /** Cancels a booking; returns false when the provider refuses. */
    boolean cancel(DeliveryBooking booking, Map<String, Object> config);

    /**
     * Verifies the provider signature over the raw body and parses the event.
     * Returns null when verification fails.
     */
    WebhookEvent verifyAndParse(String rawBody, Map<String, String> headers,
                                Map<String, Object> config);

    record Quote(BigDecimal fee, Integer etaMinutes) {}

    record BookingResult(String providerBookingId, String status, Instant etaAt,
                         String failureReason) {}

    /**
     * Parsed provider webhook: booking reference + new status + optional
     * note. {@code podMethod}/{@code podReference} carry proof-of-delivery
     * artefacts when the provider reports a DELIVERED transition (DEL-28);
     * both may be null.
     */
    record WebhookEvent(String bookingRef, String status, String note,
                        String podMethod, String podReference) {}
}
