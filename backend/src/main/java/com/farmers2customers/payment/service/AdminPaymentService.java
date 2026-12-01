package com.farmers2customers.payment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.Payment;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.payment.entity.PaymentTransaction;
import com.farmers2customers.payment.repository.PaymentTransactionRepository;

/**
 * Finance-scope payment reads: payment search, transaction ledger, refund
 * queue, and the COD collected-vs-expected reconciliation report.
 */
@Service
@Transactional(readOnly = true)
public class AdminPaymentService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    public record PaymentDto(Long id, Long orderId, String orderNumber, Long storeId,
                             String provider, String method, String status, BigDecimal amount,
                             String currency, String providerOrderId, String providerPaymentId,
                             String failureReason, Instant paidAt, Instant createdAt) {}

    public record TransactionDto(Long id, Long paymentId, String transactionType,
                                 BigDecimal amount, String status, String providerRef,
                                 Instant createdAt) {}

    public record CodReconciliationRow(Long orderId, String orderNumber, String orderStatus,
                                       BigDecimal orderTotal, String paymentStatus,
                                       BigDecimal paymentAmount) {}

    public record CodReconciliation(Long storeId, LocalDate from, LocalDate to,
                                    int orderCount, BigDecimal expectedAmount,
                                    BigDecimal collectedAmount, BigDecimal pendingAmount,
                                    BigDecimal collected, BigDecimal refunded,
                                    Map<String, BigDecimal> byStatus,
                                    java.util.List<CodReconciliationRow> rows) {}

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final OrderRepository orderRepository;
    private final com.farmers2customers.payment.repository.RefundRepository refundRepository;

    public AdminPaymentService(PaymentRepository paymentRepository,
                               PaymentTransactionRepository transactionRepository,
                               OrderRepository orderRepository,
                               com.farmers2customers.payment.repository.RefundRepository refundRepository) {
        this.paymentRepository = paymentRepository;
        this.transactionRepository = transactionRepository;
        this.orderRepository = orderRepository;
        this.refundRepository = refundRepository;
    }

    public Page<PaymentDto> list(Long storeId, String status, Instant from, Instant to,
                                 Pageable pageable) {
        Page<Payment> page = paymentRepository.search(storeId, status, from, to, pageable);
        Map<Long, Order> orders = ordersById(page.getContent());
        return page.map(p -> toDto(p, orders.get(p.getOrderId())));
    }

    public List<TransactionDto> transactions(Long paymentId) {
        paymentRepository.findById(paymentId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Payment not found"));
        return transactionRepository.findByPaymentIdOrderByCreatedAtAsc(paymentId).stream()
                .map(this::toDto).toList();
    }

    public Page<RefundService.RefundDto> refunds(String status, Pageable pageable) {
        Page<com.farmers2customers.payment.entity.Refund> page =
                status == null || status.isBlank()
                        ? refundRepository.findAllByOrderByCreatedAtDesc(pageable)
                        : refundRepository.findByStatusOrderByCreatedAtDesc(status.toUpperCase(), pageable);
        return page.map(RefundService.RefundDto::of);
    }

    /**
     * COD reconciliation: sums COD payments created in [from, to] (IST days,
     * inclusive) grouped by payment status. "collected" = money actually
     * captured (CAPTURED + PARTIALLY_REFUNDED + REFUNDED); "refunded" = the
     * refunded portion is approximated by REFUNDED-status payments' full
     * amount (per-refund breakdown lives in /admin/refunds).
     */
    public CodReconciliation codReconciliation(Long storeId, LocalDate from, LocalDate to) {
        Instant fromInstant = from == null ? Instant.EPOCH
                : from.atStartOfDay(IST).toInstant();
        Instant toInstant = to == null ? Instant.now().plusSeconds(86400)
                : to.plusDays(1).atStartOfDay(IST).toInstant();
        List<Payment> payments = paymentRepository
                .search(storeId, null, fromInstant, toInstant, Pageable.unpaged())
                .getContent().stream()
                .filter(p -> "COD".equals(p.getMethod()))
                .toList();
        Map<String, BigDecimal> byStatus = new LinkedHashMap<>();
        BigDecimal collected = BigDecimal.ZERO;
        BigDecimal refunded = BigDecimal.ZERO;
        for (Payment p : payments) {
            BigDecimal amt = p.getAmount() == null ? BigDecimal.ZERO : p.getAmount();
            byStatus.merge(p.getStatus(), amt, BigDecimal::add);
            if ("CAPTURED".equals(p.getStatus()) || "PARTIALLY_REFUNDED".equals(p.getStatus())
                    || "REFUNDED".equals(p.getStatus())) {
                collected = collected.add(amt);
            }
            if ("REFUNDED".equals(p.getStatus())) {
                refunded = refunded.add(amt);
            }
        }
        Map<Long, Order> orders = ordersById(payments);
        List<CodReconciliationRow> rows = new ArrayList<>();
        java.util.Set<Long> orderIds = new java.util.HashSet<>();
        BigDecimal expected = BigDecimal.ZERO;
        for (Payment p : payments) {
            Order o = orders.get(p.getOrderId());
            orderIds.add(p.getOrderId());
            BigDecimal orderTotal = o != null && o.getTotalAmount() != null
                    ? o.getTotalAmount() : BigDecimal.ZERO;
            // Cancelled/failed orders no longer expect collection.
            if (o == null || (!"CANCELLED".equals(o.getStatus()) && !"FAILED".equals(o.getStatus()))) {
                expected = expected.add(orderTotal);
            }
            rows.add(new CodReconciliationRow(p.getOrderId(),
                    o != null ? o.getOrderNumber() : null,
                    o != null ? o.getStatus() : null,
                    orderTotal, p.getStatus(),
                    p.getAmount() == null ? BigDecimal.ZERO : p.getAmount()));
        }
        BigDecimal pending = expected.subtract(collected).max(BigDecimal.ZERO);
        return new CodReconciliation(storeId, from, to, orderIds.size(), expected, collected,
                pending, collected, refunded, byStatus, rows);
    }

    private Map<Long, Order> ordersById(List<Payment> payments) {
        List<Long> orderIds = payments.stream().map(Payment::getOrderId).distinct().toList();
        if (orderIds.isEmpty()) {
            return Map.of();
        }
        return orderRepository.findAllById(orderIds).stream()
                .collect(Collectors.toMap(Order::getId, Function.identity()));
    }

    private PaymentDto toDto(Payment p, Order order) {
        return new PaymentDto(p.getId(), p.getOrderId(),
                order == null ? null : order.getOrderNumber(),
                order == null ? null : order.getStoreId(),
                p.getProvider(), p.getMethod(), p.getStatus(), p.getAmount(), p.getCurrency(),
                p.getProviderOrderId(), p.getProviderPaymentId(), p.getFailureReason(),
                p.getPaidAt(), p.getCreatedAt());
    }

    private TransactionDto toDto(PaymentTransaction t) {
        return new TransactionDto(t.getId(), t.getPaymentId(), t.getTransactionType(),
                t.getAmount(), t.getStatus(), t.getProviderRef(), t.getCreatedAt());
    }
}
