package com.farmers2customers.payment.gateway;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

/**
 * Razorpay adapter. Signature verification is local HMAC-SHA256, so the
 * verify endpoint works with just the key secret; order creation and
 * refunds call the Razorpay Orders/Payments REST API and require
 * {@code f2c.payments.razorpay.key-id} + {@code key-secret}.
 */
@Component
public class RazorpayGateway implements PaymentGateway {

    private static final String API_BASE = "https://api.razorpay.com/v1";

    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;
    private final RestClient http;

    public RazorpayGateway(
            @Value("${f2c.payments.razorpay.key-id:}") String keyId,
            @Value("${f2c.payments.razorpay.key-secret:}") String keySecret,
            @Value("${f2c.payments.razorpay.webhook-secret:}") String webhookSecret) {
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.webhookSecret = webhookSecret;
        // Bounded timeouts (REL-02): a hung provider must not pin request
        // threads or hold DB transactions open indefinitely.
        org.springframework.http.client.SimpleClientHttpRequestFactory rf =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(java.time.Duration.ofSeconds(3));
        rf.setReadTimeout(java.time.Duration.ofSeconds(10));
        this.http = RestClient.builder().baseUrl(API_BASE)
                .requestFactory(rf)
                .defaultHeader("Authorization", "Basic " + java.util.Base64.getEncoder()
                        .encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8)))
                .build();
    }

    @Override
    public String providerCode() { return "RAZORPAY"; }

    @Override
    public boolean isConfigured() {
        return keyId != null && !keyId.isBlank() && keySecret != null && !keySecret.isBlank();
    }

    /** Publishable key id safe to return to clients for checkout.js. */
    public String keyId() { return keyId; }

    @Override
    public GatewayOrder createOrder(BigDecimal amount, String currency, String receipt) {
        requireConfigured();
        Map<String, Object> body = Map.of(
                "amount", amount.movePointRight(2).longValueExact(),
                "currency", currency == null ? "INR" : currency,
                "receipt", receipt == null ? "f2c-order" : receipt);
        try {
            Map<?, ?> resp = http.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().body(Map.class);
            Object id = resp == null ? null : resp.get("id");
            if (id == null) {
                throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                        "Payment provider did not return an order id");
            }
            return new GatewayOrder(id.toString());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                    "Payment provider unavailable: " + e.getMessage());
        }
    }

    @Override
    public String fetchOrderStatus(String providerOrderId) {
        if (!isConfigured() || providerOrderId == null || providerOrderId.isBlank()) {
            return null;
        }
        try {
            Map<?, ?> resp = http.get().uri("/orders/" + providerOrderId)
                    .retrieve().body(Map.class);
            Object status = resp == null ? null : resp.get("status");
            return status == null ? null : status.toString();
        } catch (Exception e) {
            // Reconciliation treats provider errors as "skip", not fatal.
            return null;
        }
    }

    @Override
    public boolean verifyPaymentSignature(String providerOrderId, String providerPaymentId,
                                          String signature) {
        if (!isConfigured() || providerOrderId == null || providerPaymentId == null
                || signature == null || signature.isBlank()) {
            return false;
        }
        String expected = hmacHex(keySecret, providerOrderId + "|" + providerPaymentId);
        return java.security.MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String refund(String providerPaymentId, BigDecimal amount, String receipt) {
        requireConfigured();
        if (providerPaymentId == null || providerPaymentId.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Payment has no provider payment id to refund against");
        }
        Map<String, Object> body = Map.of(
                "amount", amount.movePointRight(2).longValueExact(),
                "receipt", receipt == null ? "f2c-refund" : receipt);
        try {
            Map<?, ?> resp = http.post().uri("/payments/" + providerPaymentId + "/refund")
                    .contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().body(Map.class);
            Object id = resp == null ? null : resp.get("id");
            return id == null ? null : id.toString();
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                    "Refund provider unavailable: " + e.getMessage());
        }
    }

    @Override
    public boolean verifyWebhookSignature(String rawBody, String signature) {
        if (webhookSecret == null || webhookSecret.isBlank() || signature == null
                || signature.isBlank() || rawBody == null) {
            return false;
        }
        String expected = hmacHex(webhookSecret, rawBody);
        return java.security.MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().getBytes(StandardCharsets.UTF_8));
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                    "Online payments are not configured");
        }
    }

    private static String hmacHex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC failure", e);
        }
    }
}
