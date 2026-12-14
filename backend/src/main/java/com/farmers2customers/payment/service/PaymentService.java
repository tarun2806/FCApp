package com.farmers2customers.payment.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderStatusHistory;
import com.farmers2customers.order.entity.Payment;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.repository.OrderStatusHistoryRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.payment.entity.FinanceAlert;
import com.farmers2customers.payment.entity.PaymentTransaction;
import com.farmers2customers.payment.entity.WebhookEvent;
import com.farmers2customers.payment.gateway.PaymentGateway;
import com.farmers2customers.payment.gateway.RazorpayGateway;
import com.farmers2customers.payment.repository.PaymentTransactionRepository;
import com.farmers2customers.payment.repository.WebhookEventRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Payment orchestration: gateway order creation at checkout, client-side
 * signature verification, webhook ingestion with dedup, COD capture on
 * delivery, and refund-required flagging for failed/cancelled paid orders.
 */
@Service
@Transactional
public class PaymentService {

    /** SEC-05: webhook payloads are persisted verbatim — bound them. */
    private static final int MAX_WEBHOOK_PAYLOAD_BYTES = 256 * 1024;

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    public record VerifyResult(Long paymentId, String status, String orderNumber) {}

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final WebhookEventRepository webhookEventRepository;
    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final RazorpayGateway razorpay;
    private final WebhookDedupService webhookDedup;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meters;
    private final FinanceAlertService financeAlertService;

    public PaymentService(PaymentRepository paymentRepository,
                          PaymentTransactionRepository transactionRepository,
                          WebhookEventRepository webhookEventRepository,
                          OrderRepository orderRepository,
                          OrderStatusHistoryRepository historyRepository,
                          RazorpayGateway razorpay,
                          WebhookDedupService webhookDedup,
                          ObjectMapper objectMapper,
                          MeterRegistry meters,
                          FinanceAlertService financeAlertService) {
        this.paymentRepository = paymentRepository;
        this.transactionRepository = transactionRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.razorpay = razorpay;
        this.webhookDedup = webhookDedup;
        this.objectMapper = objectMapper;
        this.meters = meters;
        this.financeAlertService = financeAlertService;
    }

    private PaymentGateway gatewayFor(String provider) {
        if ("RAZORPAY".equals(provider)) {
            return razorpay;
        }
        throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unsupported payment provider: " + provider);
    }

    /**
     * SEC-04: post-commit gateway initialization. Runs in its own transaction
     * (REQUIRES_NEW so it also works when called under a read-only TX, e.g.
     * idempotent replay). Idempotent: skips payments that already have a
     * provider order or are no longer ONLINE/INITIATED. A provider failure is
     * recorded on the payment (failureReason) but NOT rethrown — the order is
     * already committed and the reconciliation sweep retries initialization.
     *
     * @return true when a provider order id is now present
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public boolean initializeGatewayOrder(Long paymentId) {
        Payment p = paymentRepository.findById(paymentId).orElse(null);
        if (p == null || !"ONLINE".equals(p.getMethod())
                || p.getProviderOrderId() != null
                || !("INITIATED".equals(p.getStatus()) || "AUTHORIZED".equals(p.getStatus()))) {
            return p != null && p.getProviderOrderId() != null;
        }
        try {
            createGatewayOrder(p);
            Counter.builder("f2c.payment.gateway.init.success").register(meters).increment();
            return true;
        } catch (Exception e) {
            Counter.builder("f2c.payment.gateway.init.failure").register(meters).increment();
            p.setFailureReason("gateway-init: " + e.getMessage());
            paymentRepository.save(p);
            log.warn("Gateway order init failed for payment {} (order {}): {}",
                    p.getId(), p.getOrderId(), e.getMessage());
            return false;
        }
    }

    /** Creates a provider-side order for an ONLINE payment; sets provider_order_id. */
    public void createGatewayOrder(Payment payment) {
        if (!"ONLINE".equals(payment.getMethod())) {
            return;
        }
        PaymentGateway gw = gatewayFor(payment.getProvider());
        if (!gw.isConfigured()) {
            throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                    "Online payments are not configured");
        }
        PaymentGateway.GatewayOrder go = gw.createOrder(payment.getAmount(), payment.getCurrency(),
                "f2c-p" + payment.getId());
        payment.setProviderOrderId(go.providerOrderId());
        paymentRepository.save(payment);
    }

    /** Customer-facing Razorpay checkout verification. Idempotent per payment. */
    public VerifyResult verifyRazorpay(Long userId, String razorpayOrderId, String razorpayPaymentId,
                                       String signature) {
        Payment p = paymentRepository.findByProviderOrderId(razorpayOrderId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Payment not found"));
        Order order = orderRepository.findById(p.getOrderId())
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order not found"));
        if (!order.getUserId().equals(userId)) {
            throw ApiException.notFound(ErrorCode.NOT_FOUND, "Payment not found");
        }
        if (!razorpay.verifyPaymentSignature(razorpayOrderId, razorpayPaymentId, signature)) {
            throw ApiException.unauthorized(ErrorCode.UNAUTHENTICATED,
                    "Payment signature verification failed");
        }
        if ("CAPTURED".equals(p.getStatus())) {
            // idempotent replay — same or different provider payment id already captured
            return new VerifyResult(p.getId(), p.getStatus(), order.getOrderNumber());
        }
        if (!"INITIATED".equals(p.getStatus()) && !"AUTHORIZED".equals(p.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Payment cannot be verified in status " + p.getStatus());
        }
        Payment captured = capture(p, razorpayPaymentId, "client-verify");
        return new VerifyResult(captured.getId(), captured.getStatus(), order.getOrderNumber());
    }

    /**
     * Razorpay webhook: signature-verified, deduplicated via webhook_events
     * insert-first, then applied. Unknown/irrelevant events are IGNORED.
     */
    public void handleRazorpayWebhook(String rawBody, String signature, String eventIdHeader) {
        if (rawBody != null
                && rawBody.getBytes(StandardCharsets.UTF_8).length > MAX_WEBHOOK_PAYLOAD_BYTES) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Webhook payload too large");
        }
        if (!razorpay.verifyWebhookSignature(rawBody, signature)) {
            throw ApiException.unauthorized(ErrorCode.UNAUTHENTICATED, "Invalid webhook signature");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(rawBody);
        } catch (Exception e) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Malformed webhook payload");
        }
        String event = text(root, "event");
        JsonNode entity = root.path("payload").path("payment").path("entity");
        String providerPaymentId = text(entity, "id");
        String providerOrderId = text(entity, "order_id");
        String dedupId = eventIdHeader != null && !eventIdHeader.isBlank()
                ? eventIdHeader
                : (event == null ? "unknown" : event) + "|" + (providerPaymentId != null
                        ? providerPaymentId : sha256(rawBody));

        WebhookEvent we = webhookDedup.record("RAZORPAY",
                event == null ? "unknown" : event, dedupId, signature, rawBody);
        if (we == null) {
            return; // duplicate delivery — already accepted
        }
        try {
            applyRazorpayEvent(we, event, providerPaymentId, providerOrderId, entity);
            we.markProcessed();
            webhookEventRepository.save(we);
        } catch (Exception e) {
            // Persist FAILED + backoff schedule in a separate TX — the
            // rethrow below rolls back this transaction, which would
            // otherwise lose the failure record entirely.
            webhookDedup.markProcessingFailed(we.getId(), e.getMessage());
            throw e;
        }
    }

    /** Applies a verified Razorpay event to local payment state. Idempotent. */
    private void applyRazorpayEvent(WebhookEvent we, String event, String providerPaymentId,
                                    String providerOrderId, JsonNode entity) {
        if ("payment.captured".equals(event) && providerOrderId != null) {
            paymentRepository.findByProviderOrderId(providerOrderId).ifPresent(p -> {
                if (!"CAPTURED".equals(p.getStatus())) {
                    if (isWebhookAmountOrCurrencyMismatch(p, entity)) {
                        p.setFailureReason("Webhook amount/currency mismatch");
                        paymentRepository.save(p);
                        transactionRepository.save(PaymentTransaction.of(p.getId(), "CHARGE",
                                p.getAmount(), "FAILED", providerPaymentId,
                                "{\"reason\":\"Webhook amount/currency mismatch\"}"));
                        return;
                    }
                    capture(p, providerPaymentId, "webhook:" + event);
                }
            });
        } else if ("payment.failed".equals(event) && providerOrderId != null) {
            paymentRepository.findByProviderOrderId(providerOrderId).ifPresent(p -> {
                if ("INITIATED".equals(p.getStatus()) || "AUTHORIZED".equals(p.getStatus())) {
                    p.setStatus("FAILED");
                    p.setFailureReason("Provider reported payment.failed");
                    paymentRepository.save(p);
                    transactionRepository.save(PaymentTransaction.of(p.getId(), "CHARGE",
                            p.getAmount(), "FAILED", providerPaymentId, null));
                }
            });
        }
    }

    private boolean isWebhookAmountOrCurrencyMismatch(Payment p, JsonNode entity) {
        if (entity == null || entity.isMissingNode()) {
            return false;
        }
        JsonNode amtNode = entity.get("amount");
        if (amtNode != null && !amtNode.isNull() && amtNode.isNumber()) {
            long expectedPaise = p.getAmount().multiply(BigDecimal.valueOf(100)).longValue();
            if (amtNode.asLong() != expectedPaise) {
                return true;
            }
        }
        String cur = text(entity, "currency");
        return cur != null && p.getCurrency() != null && !cur.equalsIgnoreCase(p.getCurrency());
    }

    /**
     * REL-04: re-applies FAILED webhook events (transient errors at receive
     * time). Signature was already verified when the event was recorded;
     * re-application is idempotent because state transitions only fire on
     * non-terminal payment statuses. Returns the number retried.
     */
    public int reprocessFailedWebhooks() {
        int retried = 0;
        java.util.concurrent.ThreadLocalRandom jitter = java.util.concurrent.ThreadLocalRandom.current();
        Instant now = Instant.now();
        // FAILED events due for retry + RECEIVED events stale >2min (crashed
        // mid-processing before a status was written). applyRazorpayEvent is
        // idempotent, so overlapping deliveries are safe.
        java.util.List<WebhookEvent> candidates = new java.util.ArrayList<>(
                webhookEventRepository.findTop50ByProviderAndStatusOrderByReceivedAtAsc("RAZORPAY", "FAILED"));
        candidates.addAll(webhookEventRepository
                .findTop50ByProviderAndStatusOrderByReceivedAtAsc("RAZORPAY", "RECEIVED").stream()
                .filter(we -> we.getReceivedAt() != null
                        && we.getReceivedAt().isBefore(now.minusSeconds(120)))
                .toList());
        for (WebhookEvent we : candidates) {
            // Exponential backoff: skip events not yet due (null = due now,
            // covering rows written before V0020).
            if (we.getNextRetryAt() != null && we.getNextRetryAt().isAfter(now)) {
                continue;
            }
            try {
                JsonNode root = objectMapper.readTree(we.getPayload());
                JsonNode entity = root.path("payload").path("payment").path("entity");
                applyRazorpayEvent(we, text(root, "event"), text(entity, "id"),
                        text(entity, "order_id"), entity);
                we.markProcessed();
                retried++;
            } catch (Exception e) {
                // +0-30s jitter decorrelates retries across events/instances.
                we.markFailed(e.getMessage(), jitter.nextLong(30_000));
                if ("DEAD".equals(we.getStatus())) {
                    log.error("Webhook event {} ({}) dead-lettered after {} attempts: {}",
                            we.getId(), we.getProviderEventId(), we.getAttempts(), e.getMessage());
                }
            }
            webhookEventRepository.save(we);
        }
        if (retried > 0) {
            log.info("Reprocessed {} failed webhook events", retried);
        }
        return retried;
    }

    /**
     * Reconciliation sweep: ONLINE payments still INITIATED past {@code cutoff}
     * are checked against the provider. A provider-side "paid" order means a
     * payment.captured webhook was missed — capture locally (idempotent via
     * the CAPTURED guard in capture path). Other statuses are left alone:
     * stock reservations self-expire via their TTL and the order stays
     * payable while the provider order is still open.
     */
    public int reconcileStalePayments(Instant cutoff) {
        int healed = 0;
        // Retry gateway initialization for payments committed while the
        // provider call failed post-commit (SEC-04 recovery path).
        for (Payment p : paymentRepository
                .findTop50ByStatusAndMethodAndProviderOrderIdIsNullAndCreatedAtBeforeOrderByCreatedAtAsc(
                        "INITIATED", "ONLINE", cutoff)) {
            if (initializeGatewayOrder(p.getId())) {
                healed++;
            }
        }
        for (Payment p : paymentRepository
                .findTop50ByStatusAndMethodAndProviderOrderIdIsNotNullAndCreatedAtBeforeOrderByCreatedAtAsc(
                        "INITIATED", "ONLINE", cutoff)) {
            try {
                String providerStatus = gatewayFor(p.getProvider())
                        .fetchOrderStatus(p.getProviderOrderId());
                if ("paid".equalsIgnoreCase(providerStatus) && !"CAPTURED".equals(p.getStatus())) {
                    capture(p, null, "reconciliation");
                    healed++;
                }
            } catch (Exception e) {
                log.warn("Payment reconciliation skipped payment {}: {}", p.getId(), e.getMessage());
            }
        }
        return healed;
    }

    /**
     * ORD-06: provider-side order status for payment-timeout checks.
     * Returns null when the provider order id is absent, the gateway is
     * unconfigured, or the provider call fails — callers treat null as
     * "unknown", never as "paid".
     */
    public String providerOrderStatus(Payment p) {
        if (p.getProviderOrderId() == null || p.getProviderOrderId().isBlank()) {
            return null;
        }
        try {
            return gatewayFor(p.getProvider()).fetchOrderStatus(p.getProviderOrderId());
        } catch (Exception e) {
            return null;
        }
    }

    /** Marks a COD payment captured when its order is delivered. Idempotent. */
    public void captureCodOnDelivery(Order order) {
        paymentRepository.findFirstByOrderIdOrderByIdDesc(order.getId()).ifPresent(p -> {
            if ("COD".equals(p.getMethod()) && "INITIATED".equals(p.getStatus())) {
                capture(p, null, "cod-on-delivery");
            }
        });
    }

    /**
     * Flags orders that ended with captured money but no refund: writes an
     * order-history note so finance sees it in the queue. Actual refund
     * initiation stays an explicit finance action via /admin/orders/{id}/refunds.
     */
    public void flagRefundIfNeeded(Order order, String terminalStatus) {
        paymentRepository.findFirstByOrderIdOrderByIdDesc(order.getId()).ifPresent(p -> {
            if (("CAPTURED".equals(p.getStatus()) || "PARTIALLY_REFUNDED".equals(p.getStatus()))
                    && ("CANCELLED".equals(terminalStatus) || "FAILED".equals(terminalStatus))) {
                historyRepository.save(OrderStatusHistory.of(order.getId(), order.getStatus(),
                        order.getStatus(), null,
                        "Refund required: payment " + p.getId() + " (₹" + p.getAmount()
                                + ") captured — order " + terminalStatus.toLowerCase()));
                // PAY-35: durable finance queue entry — exactly once per payment.
                financeAlertService.raise(FinanceAlert.KIND_REFUND_REQUIRED,
                        "REFUND_REQUIRED:" + p.getId(), "PAYMENT", String.valueOf(p.getId()),
                        order.getStoreId(),
                        "Payment " + p.getId() + " (₹" + p.getAmount() + ") captured on order "
                                + order.getOrderNumber() + " now " + terminalStatus.toLowerCase()
                                + " — refund required");
            }
        });
    }

    /**
     * Marks a payment CAPTURED under a pessimistic row lock. Callers check
     * status on an unlocked read first; two concurrent captures (client
     * verify racing a webhook, or the reconcile sweep) could both pass that
     * check — the lock + re-check makes the second a no-op so only one
     * CHARGE transaction row is ever written.
     */
    private Payment capture(Payment p, String providerPaymentId, String ref) {
        Payment locked = paymentRepository.findByIdForUpdate(p.getId()).orElse(p);
        if ("CAPTURED".equals(locked.getStatus())) {
            return locked;
        }
        locked.setStatus("CAPTURED");
        locked.setPaidAt(Instant.now());
        if (providerPaymentId != null) {
            locked.setProviderPaymentId(providerPaymentId);
        }
        paymentRepository.save(locked);
        transactionRepository.save(PaymentTransaction.of(locked.getId(), "CHARGE", locked.getAmount(),
                "SUCCESS", providerPaymentId != null ? providerPaymentId : ref, null));
        // ORD-06: a capture landing after the order was terminated (payment
        // timeout expiry or cancellation) still records the money — flag it
        // for finance refund instead of losing it silently.
        orderRepository.findById(locked.getOrderId()).ifPresent(o ->
                flagRefundIfNeeded(o, o.getStatus()));
        return locked;
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v == null || v.isNull() ? null : v.asString();
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }

    public Map<String, Object> gatewayStatus() {
        return Map.of("razorpayConfigured", razorpay.isConfigured());
    }

    /** Publishable gateway key id for client checkout initialisation (null when unconfigured). */
    public String razorpayKeyId() {
        return razorpay.isConfigured() ? razorpay.keyId() : null;
    }
}
