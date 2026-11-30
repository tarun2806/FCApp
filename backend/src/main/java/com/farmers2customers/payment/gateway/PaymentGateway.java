package com.farmers2customers.payment.gateway;

import java.math.BigDecimal;

/**
 * Provider-agnostic payment gateway. Implementations are selected by
 * provider code; credentials come from configuration/Secrets Manager,
 * never from the database.
 */
public interface PaymentGateway {

    /** Provider code matching payments.provider, e.g. RAZORPAY. */
    String providerCode();

    /** True when credentials are configured and the gateway can take calls. */
    boolean isConfigured();

    /** Creates a provider-side order; returns its provider_order_id. */
    GatewayOrder createOrder(BigDecimal amount, String currency, String receipt);

    /** Verifies the client-side payment signature for a completed payment. */
    boolean verifyPaymentSignature(String providerOrderId, String providerPaymentId, String signature);

    /**
     * Initiates a refund against a captured provider payment.
     * Returns the provider refund id.
     */
    String refund(String providerPaymentId, BigDecimal amount, String receipt);

    /** Verifies an inbound webhook signature over the raw request body. */
    boolean verifyWebhookSignature(String rawBody, String signature);

    /**
     * Fetches the provider-side order status for reconciliation sweeps.
     * Returns the provider's status string (e.g. Razorpay: created, attempted,
     * paid) or null when unsupported/unavailable. May throw on provider errors —
     * callers must treat that as "skip this payment".
     */
    default String fetchOrderStatus(String providerOrderId) {
        return null;
    }

    record GatewayOrder(String providerOrderId) {}
}
