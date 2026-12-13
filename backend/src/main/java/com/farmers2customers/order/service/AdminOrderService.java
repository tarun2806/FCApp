package com.farmers2customers.order.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.order.dto.OrderDetailDto;
import com.farmers2customers.order.dto.OrderSummaryDto;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderItem;
import com.farmers2customers.order.entity.OrderStatusHistory;
import com.farmers2customers.order.repository.OrderItemRepository;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.catalog.service.OutletCatalogService;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.notification.service.NotificationService;
import com.farmers2customers.order.repository.OrderStatusHistoryRepository;
import com.farmers2customers.payment.service.PaymentService;

/** Outlet fulfilment: queue, detail, validated status transitions, item updates, reject. */
@Service
@Transactional
public class AdminOrderService {

    /** Allowed forward transitions; CANCELLED reachable only via customer/admin cancel paths. */
    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "PLACED", Set.of("CONFIRMED", "CANCELLED", "FAILED"),
            "CONFIRMED", Set.of("PICKING", "CANCELLED", "FAILED"),
            "PICKING", Set.of("PACKED", "FAILED"),
            "PACKED", Set.of("READY_FOR_DISPATCH", "FAILED"),
            "READY_FOR_DISPATCH", Set.of("OUT_FOR_DELIVERY", "FAILED"),
            "OUT_FOR_DELIVERY", Set.of("DELIVERED", "FAILED"),
            "DELIVERED", Set.of(),
            "CANCELLED", Set.of(),
            "FAILED", Set.of());

    private static final Set<String> TERMINAL = Set.of("DELIVERED", "CANCELLED", "FAILED");

    private final OrderRepository orderRepository;
    private final OrderItemRepository itemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final OrderService orderService;
    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final OutletCatalogService outletCatalog;
    private final com.farmers2customers.common.event.DomainEvents domainEvents;

    public AdminOrderService(OrderRepository orderRepository, OrderItemRepository itemRepository,
                             OrderStatusHistoryRepository historyRepository, OrderService orderService,
                             PaymentService paymentService, NotificationService notificationService,
                             AuditService auditService, OutletCatalogService outletCatalog,
                             com.farmers2customers.common.event.DomainEvents domainEvents) {
        this.orderRepository = orderRepository;
        this.itemRepository = itemRepository;
        this.historyRepository = historyRepository;
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.outletCatalog = outletCatalog;
        this.domainEvents = domainEvents;
    }

    @Transactional(readOnly = true)
    public Page<OrderSummaryDto> queue(Long storeId, String status, Instant from, Instant to,
                                       String query, String paymentStatus, Pageable pageable) {
        String st = status == null || status.isBlank() ? null : status.toUpperCase();
        String ps = paymentStatus == null || paymentStatus.isBlank() ? null : paymentStatus.toUpperCase();
        String q = query == null || query.isBlank() ? null : query.trim();
        Page<Order> page = orderRepository.queue(storeId, st, from, to, q, ps, pageable);
        Map<Long, OrderSummaryDto> byId = orderService.summaries(page.getContent()).stream()
                .collect(java.util.stream.Collectors.toMap(OrderSummaryDto::id, d -> d));
        return page.map(o -> byId.get(o.getId()));
    }

    @Transactional(readOnly = true)
    public Page<OrderSummaryDto> queueAll(java.util.Collection<Long> storeIds, String status, Instant from, Instant to,
                                          String query, String paymentStatus, Pageable pageable) {
        String st = status == null || status.isBlank() ? null : status.toUpperCase();
        String ps = paymentStatus == null || paymentStatus.isBlank() ? null : paymentStatus.toUpperCase();
        String q = query == null || query.isBlank() ? null : query.trim();
        Page<Order> page = orderRepository.queueAll(storeIds, st, from, to, q, ps, pageable);
        Map<Long, OrderSummaryDto> byId = orderService.summaries(page.getContent()).stream()
                .collect(java.util.stream.Collectors.toMap(OrderSummaryDto::id, d -> d));
        return page.map(o -> byId.get(o.getId()));
    }

    @Transactional(readOnly = true)
    public OrderDetailDto detail(Long storeId, Long orderId) {
        return orderService.detailOf(orderService.byIdAndStore(storeId, orderId));
    }

    public OrderSummaryDto transition(Long storeId, Long orderId, String toStatus, String note,
                                      Long staffUserId) {
        Order o = orderService.byIdAndStore(storeId, orderId);
        String to = toStatus == null ? "" : toStatus.toUpperCase();
        boolean known = false;
        for (Order.Status s : Order.Status.values()) if (s.name().equals(to)) known = true;
        if (!known) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown status: " + toStatus);
        }
        String from = o.getStatus();
        if (!TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Cannot transition order from " + from + " to " + to);
        }
        o.setStatus(to);
        Instant now = Instant.now();
        if ("CONFIRMED".equals(to) && o.getConfirmedAt() == null) o.setConfirmedAt(now);
        if ("DELIVERED".equals(to)) {
            o.setDeliveredAt(now);
            orderService.onDelivered(o);
        }
        if ("CANCELLED".equals(to) || "FAILED".equals(to)) {
            o.setCancelledAt(now);
            orderService.releaseForOrder(o, note == null ? "order " + to.toLowerCase() : note);
            paymentService.flagRefundIfNeeded(o, to);
        }
        orderRepository.save(o);
        historyRepository.save(OrderStatusHistory.of(o.getId(), from, to, staffUserId, note));
        auditService.record(new AuditService.AuditEntry(staffUserId, "USER", "ORDER_STATUS_CHANGED",
                "order", String.valueOf(o.getId()), o.getStoreId(), null, null,
                "{\"from\":\"" + from + "\",\"to\":\"" + to + "\"}"));
        domainEvents.emit(new com.farmers2customers.common.event.OrderStatusChangedEvent(
                o.getId(), o.getStoreId(), from, to), "ORDER", String.valueOf(o.getId()));
        notificationService.orderStatusChanged(o.getUserId(), o.getId(), o.getOrderNumber(), to, note);
        return orderService.summary(o);
    }

    public OrderDetailDto.Item updateItem(Long storeId, Long orderId, Long itemId,
                                          java.math.BigDecimal packedQuantity, String fulfilmentStatus) {
        Order o = orderService.byIdAndStore(storeId, orderId);
        if (TERMINAL.contains(o.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Order is " + o.getStatus());
        }
        OrderItem item = itemRepository.findByIdAndOrderId(itemId, o.getId())
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order item not found"));
        if (packedQuantity != null) {
            if (packedQuantity.signum() < 0 || packedQuantity.compareTo(item.getQuantity()) > 0) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "packedQuantity must be between 0 and ordered quantity");
            }
            item.setPackedQuantity(packedQuantity);
        }
        if (fulfilmentStatus != null) {
            try {
                OrderItem.Fulfilment.valueOf(fulfilmentStatus.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "fulfilmentStatus must be PENDING|PACKED|UNAVAILABLE|SUBSTITUTED");
            }
            item.setFulfilmentStatus(fulfilmentStatus.toUpperCase());
        }
        return new OrderDetailDto.Item(item.getId(), item.getVariantId(), item.getProductId(),
                item.getProductName(), item.getVariantName(), item.getSku(),
                outletCatalog.primaryImageUrl(item.getProductId()),
                item.getUnitPrice(),
                item.getQuantity(), item.getLineTotal(), item.getDiscountAmount(), item.getTaxAmount(),
                item.getPackedQuantity(), item.getFulfilmentStatus());
    }

    /** Reject (cannot fulfil) → FAILED + stock release; refund path handled by payments phase. */
    public OrderSummaryDto reject(Long storeId, Long orderId, String reason, Long staffUserId) {
        Order o = orderService.byIdAndStore(storeId, orderId);
        String from = o.getStatus();
        if (TERMINAL.contains(from)) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Order is already " + from);
        }
        o.setStatus(Order.Status.FAILED.name());
        o.setCancelledAt(Instant.now());
        o.setCancelReason(reason);
        orderRepository.save(o);
        historyRepository.save(OrderStatusHistory.of(o.getId(), from, Order.Status.FAILED.name(),
                staffUserId, "Rejected: " + reason));
        auditService.record(new AuditService.AuditEntry(staffUserId, "USER", "ORDER_STATUS_CHANGED",
                "order", String.valueOf(o.getId()), o.getStoreId(), null, null,
                "{\"from\":\"" + from + "\",\"to\":\"FAILED\",\"action\":\"reject\"}"));
        domainEvents.emit(new com.farmers2customers.common.event.OrderStatusChangedEvent(
                o.getId(), o.getStoreId(), from, Order.Status.FAILED.name()),
                "ORDER", String.valueOf(o.getId()));
        notificationService.orderStatusChanged(o.getUserId(), o.getId(), o.getOrderNumber(),
                Order.Status.FAILED.name(), "Rejected: " + reason);
        orderService.releaseForOrder(o, "order rejected: " + reason);
        paymentService.flagRefundIfNeeded(o, "FAILED");
        return orderService.summary(o);
    }
}
