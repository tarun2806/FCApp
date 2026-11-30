package com.farmers2customers.delivery.adapter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.farmers2customers.delivery.entity.DeliveryBooking;
import com.farmers2customers.order.entity.Order;

/**
 * Built-in self-delivery adapter: the outlet's own fleet/staff delivers.
 * Booking is instantaneous (status BOOKED); quotes come from the provider
 * row's non-secret config_json (deliveryFee, etaMinutes) with sane defaults.
 * No inbound webhooks — status is driven by the order state machine.
 */
@Component
public class OwnFleetAdapter implements DeliveryProviderAdapter {

    public static final String CODE = "OWN_FLEET";

    @Override
    public String code() { return CODE; }

    @Override
    public boolean supportsWebhookVerification() { return false; }

    @Override
    public Quote quote(Order order, Map<String, Object> config) {
        return new Quote(fee(config), etaMinutes(config));
    }

    @Override
    public BookingResult book(Order order, DeliveryBooking booking, Map<String, Object> config) {
        return new BookingResult("OWN-" + order.getOrderNumber(), "BOOKED",
                Instant.now().plus(etaMinutes(config), ChronoUnit.MINUTES), null);
    }

    @Override
    public boolean cancel(DeliveryBooking booking, Map<String, Object> config) {
        return true;
    }

    @Override
    public WebhookEvent verifyAndParse(String rawBody, Map<String, String> headers,
                                       Map<String, Object> config) {
        return null; // own fleet has no inbound webhook channel
    }

    private static BigDecimal fee(Map<String, Object> config) {
        Object v = config == null ? null : config.get("deliveryFee");
        if (v instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        return BigDecimal.ZERO;
    }

    private static int etaMinutes(Map<String, Object> config) {
        Object v = config == null ? null : config.get("etaMinutes");
        if (v instanceof Number n) {
            return n.intValue();
        }
        return 45;
    }
}
