package com.farmers2customers.payment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.Payment;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.payment.entity.PaymentTransaction;
import com.farmers2customers.payment.entity.Refund;
import com.farmers2customers.payment.gateway.PaymentGateway;
import com.farmers2customers.payment.gateway.RazorpayGateway;
import com.farmers2customers.payment.repository.PaymentTransactionRepository;
import com.farmers2customers.payment.repository.RefundRepository;

/** Finance-initiated refunds against captured payments. */
@Service
@Transactional
public class RefundService {

    private static final Set<String> OFFLINE_CHANNELS = Set.of("UPI", "BANK", "STORE_CREDIT");
    private static final Set<String> COMMITTED = Set.of("REQUESTED", "PROCESSED");

    public record RefundDto(Long id, Long orderId, Long paymentId, BigDecimal amount, String reason,
                            String status, String channel, String providerRefundId,
                            Instant processedAt, Instant createdAt) {
        static RefundDto of(Refund r) {
            return new RefundDto(r.getId(), r.getOrderId(), r.getPaymentId(), r.getAmount(),
                    r.getReason(), r.getStatus(), r.getChannel(), r.getProviderRefundId(),
                    r.getProcessedAt(), r.getCreatedAt());
        }
    }

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final RefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final OrderRepository orderRepository;
    private final RazorpayGateway razorpay;
    private final AuditService auditService;
    private final TransactionTemplate txTemplate;

    public RefundService(RefundRepository refundRepository, PaymentRepository paymentRepository,
                         PaymentTransactionRepository transactionRepository,
                         OrderRepository orderRepository, RazorpayGateway razorpay,
                         AuditService auditService, PlatformTransactionManager transactionManager) {
        this.refundRepository = refundRepository;
        this.paymentRepository = paymentRepository;
        this.transactionRepository = transactionRepository;
        this.orderRepository = orderRepository;
        this.razorpay = razorpay;
        this.auditService = auditService;
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    /** Replay lookup for the idempotency-key race (unique constraint loser). */
    @Transactional(readOnly = true)
    public RefundDto replay(String idempotencyKey) {
        return refundRepository.findByIdempotencyKey(idempotencyKey)
                .map(RefundDto::of)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Refund not found"));
    }

    private record RefundInit(Refund refund, Order order, Payment payment, String channel,
                              BigDecimal amount, Long userId) {}

    /**
     * Two-phase refund (REL): TX1 validates and persists the refund row —
     * REQUESTED for gateway refunds, PROCESSED for offline settlement —
     * committing before any provider call. The Razorpay refund HTTP call then
     * runs outside the transaction; TX2 records the provider id and marks the
     * refund PROCESSED. A provider failure/timeout leaves the refund REQUESTED
     * (counted in COMMITTED, so it blocks duplicate refunds) for finance
     * reconciliation — we never auto-retry a possibly-succeeded refund.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public RefundDto initiate(Long orderId, BigDecimal amount, String reason, String channel,
                              String idempotencyKey, Long userId) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Idempotency-Key header is required");
        }
        var replay = refundRepository.findByIdempotencyKey(idempotencyKey);
        if (replay.isPresent()) {
            return RefundDto.of(replay.get());
        }
        String ch = channel == null ? "" : channel.toUpperCase();
        if (!OFFLINE_CHANNELS.contains(ch) && !"GATEWAY".equals(ch)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "channel must be GATEWAY | UPI | BANK | STORE_CREDIT");
        }
        if (amount == null || amount.signum() <= 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "amount must be positive");
        }

        RefundInit init = txTemplate.execute(status -> {
            Order order = orderRepository.findById(orderId)
                    .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order not found"));
            Payment p = paymentRepository.findFirstByOrderIdOrderByIdDesc(orderId)
                    .orElseThrow(() -> ApiException.conflict(ErrorCode.CONFLICT, "Order has no payment"));
            // Pessimistic lock serializes concurrent refund initiations on the
            // same payment — the refundable-balance check below is authoritative.
            p = paymentRepository.findByIdForUpdate(p.getId()).orElse(p);
            if (!"CAPTURED".equals(p.getStatus()) && !"PARTIALLY_REFUNDED".equals(p.getStatus())) {
                throw ApiException.conflict(ErrorCode.CONFLICT,
                        "Only captured payments can be refunded (status " + p.getStatus() + ")");
            }
            BigDecimal committed = refundRepository.findByPaymentId(p.getId()).stream()
                    .filter(r -> COMMITTED.contains(r.getStatus()))
                    .map(Refund::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal refundable = p.getAmount().subtract(committed);
            if (amount.compareTo(refundable) > 0) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "Refund exceeds refundable amount (" + refundable + ")");
            }
            Refund refund = refundRepository.save(Refund.of(p.getId(), orderId, amount, reason,
                    ch, idempotencyKey, userId));
            if (!"GATEWAY".equals(ch)) {
                // Offline settlement channels are recorded as processed
                // immediately; money movement happens outside the system.
                refund.setStatus("PROCESSED");
                refund.setProcessedAt(Instant.now());
                refundRepository.save(refund);
                transactionRepository.save(PaymentTransaction.of(p.getId(), "REFUND", amount,
                        "SUCCESS", "refund:" + refund.getId(), null));
                updatePaymentRefundStatus(p);
            }
            auditService.record(new AuditService.AuditEntry(userId, "USER", "REFUND_INITIATED",
                    "refund", String.valueOf(refund.getId()), order.getStoreId(), null, null,
                    "{\"orderId\":" + orderId + ",\"amount\":\"" + amount + "\",\"channel\":\"" + ch + "\"}"));
            return new RefundInit(refund, order, p, ch, amount, userId);
        });

        if (!"GATEWAY".equals(init.channel())) {
            return txTemplate.execute(s -> RefundDto.of(
                    refundRepository.findById(init.refund().getId()).orElse(init.refund())));
        }

        // Post-commit provider call — outside any DB transaction.
        try {
            PaymentGateway gw = gatewayFor(init.payment().getProvider());
            String providerRefundId = gw.refund(init.payment().getProviderPaymentId(),
                    init.amount(), "f2c-r" + init.refund().getId());
            return txTemplate.execute(s -> {
                Refund r = refundRepository.findById(init.refund().getId()).orElse(init.refund());
                r.setProviderRefundId(providerRefundId);
                r.setStatus("PROCESSED");
                r.setProcessedAt(Instant.now());
                refundRepository.save(r);
                transactionRepository.save(PaymentTransaction.of(init.payment().getId(), "REFUND",
                        init.amount(), "SUCCESS",
                        providerRefundId != null ? providerRefundId : "refund:" + r.getId(), null));
                Payment p = paymentRepository.findByIdForUpdate(init.payment().getId())
                        .orElse(init.payment());
                updatePaymentRefundStatus(p);
                return RefundDto.of(r);
            });
        } catch (Exception e) {
            // Uncertain outcome — the refund stays REQUESTED and blocks
            // duplicate initiations until finance reconciles with the provider.
            log.warn("Gateway refund failed for refund {} (payment {}): {} — left REQUESTED",
                    init.refund().getId(), init.payment().getId(), e.getMessage());
            return txTemplate.execute(s -> RefundDto.of(
                    refundRepository.findById(init.refund().getId()).orElse(init.refund())));
        }
    }

    private void updatePaymentRefundStatus(Payment p) {
        BigDecimal total = refundRepository.findByPaymentId(p.getId()).stream()
                .filter(r -> "PROCESSED".equals(r.getStatus()))
                .map(Refund::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(p.getAmount()) >= 0) {
            p.setStatus("REFUNDED");
        } else if (total.signum() > 0) {
            p.setStatus("PARTIALLY_REFUNDED");
        }
        paymentRepository.save(p);
    }

    private PaymentGateway gatewayFor(String provider) {
        if ("RAZORPAY".equals(provider)) {
            return razorpay;
        }
        throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                "Gateway refunds unsupported for provider " + provider);
    }

    @Transactional(readOnly = true)
    public List<RefundDto> forOrder(Long orderId) {
        return refundRepository.findByOrderId(orderId).stream().map(RefundDto::of).toList();
    }
}
