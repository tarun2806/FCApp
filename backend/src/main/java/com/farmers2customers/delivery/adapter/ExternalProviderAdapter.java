package com.farmers2customers.delivery.adapter;

import java.math.BigDecimal;
import java.util.Map;

import com.farmers2customers.delivery.entity.DeliveryBooking;
import com.farmers2customers.order.entity.Order;

/**
 * Base for third-party courier adapters (SHIPROCKET_QUICK, SHADOWFAX,
 * PORTER_ENTERPRISE). Real carrier integrations land behind these classes;
 * until provider credentials are provisioned in Secrets Manager and wired
 * into config_json, {@link #book} reports FAILED with an explicit reason so
 * the dispatch waterfall records the attempt and cascades to the next
 * provider instead of silently skipping an enabled row.
 */
abstract class ExternalProviderAdapter implements DeliveryProviderAdapter {

    private final String providerCode;
    private final String displayName;

    ExternalProviderAdapter(String providerCode, String displayName) {
        this.providerCode = providerCode;
        this.displayName = displayName;
    }

    @Override
    public String code() { return providerCode; }

    @Override
    public boolean supportsWebhookVerification() { return false; }

    @Override
    public Quote quote(Order order, Map<String, Object> config) {
        return new Quote(fee(config), etaMinutes(config));
    }

    @Override
    public BookingResult book(Order order, DeliveryBooking booking,
                              Map<String, Object> config) {
        if (!isConfigured(config)) {
            return new BookingResult(null, "FAILED", null,
                    displayName + " is not configured — set apiKey/apiSecret in provider config");
        }
        // Credentials present but the carrier API client is not implemented
        // yet — fail loudly rather than pretend a booking exists.
        return new BookingResult(null, "FAILED", null,
                displayName + " adapter is not implemented yet");
    }

    @Override
    public boolean cancel(DeliveryBooking booking, Map<String, Object> config) {
        // Nothing was ever booked remotely — local cancellation always succeeds.
        return true;
    }

    @Override
    public WebhookEvent verifyAndParse(String rawBody, Map<String, String> headers,
                                       Map<String, Object> config) {
        return null;
    }

    /** Provider is usable only when non-secret config carries credential refs. */
    private boolean isConfigured(Map<String, Object> config) {
        return config != null
                && config.get("apiKey") != null
                && !String.valueOf(config.get("apiKey")).isBlank();
    }

    private static BigDecimal fee(Map<String, Object> config) {
        Object v = config == null ? null : config.get("deliveryFee");
        return v instanceof Number n ? BigDecimal.valueOf(n.doubleValue()) : BigDecimal.ZERO;
    }

    private static int etaMinutes(Map<String, Object> config) {
        Object v = config == null ? null : config.get("etaMinutes");
        return v instanceof Number n ? n.intValue() : 60;
    }
}
