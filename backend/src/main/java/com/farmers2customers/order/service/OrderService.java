package com.farmers2customers.order.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.cart.entity.Cart;
import com.farmers2customers.cart.entity.CartItem;
import com.farmers2customers.cart.entity.StockReservation;
import com.farmers2customers.cart.repository.CartItemRepository;
import com.farmers2customers.cart.repository.CartRepository;
import com.farmers2customers.cart.repository.StockReservationRepository;
import com.farmers2customers.catalog.service.OutletCatalogService;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.inventory.service.InventoryService;
import com.farmers2customers.notification.service.NotificationService;
import com.farmers2customers.order.dto.OrderDetailDto;
import com.farmers2customers.order.dto.OrderPlacedDto;
import com.farmers2customers.order.dto.OrderSummaryDto;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderItem;
import com.farmers2customers.order.entity.OrderStatusHistory;
import com.farmers2customers.order.entity.Payment;
import com.farmers2customers.order.repository.OrderItemRepository;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.repository.OrderStatusHistoryRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.payment.service.PaymentService;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.user.repository.UserRepository;

import tools.jackson.databind.ObjectMapper;

/** Customer-facing order reads, cancellation, reorder. */
@Service
@Transactional
public class OrderService {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final OrderItemRepository itemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final PaymentRepository paymentRepository;
    private final StockReservationRepository reservationRepository;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final OutletCatalogService outletCatalog;
    private final StoreRepository storeRepository;
    private final InventoryService inventoryService;
    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final com.farmers2customers.common.event.DomainEvents domainEvents;
    private final UserRepository userRepository;
    private final com.farmers2customers.delivery.repository.DeliveryBookingRepository deliveryBookingRepository;
    private final AuditService auditService;

    public OrderService(OrderRepository orderRepository, OrderItemRepository itemRepository,
                        OrderStatusHistoryRepository historyRepository, PaymentRepository paymentRepository,
                        StockReservationRepository reservationRepository, CartRepository cartRepository,
                        CartItemRepository cartItemRepository, OutletCatalogService outletCatalog,
                        StoreRepository storeRepository, InventoryService inventoryService,
                        PaymentService paymentService, NotificationService notificationService,
                        ObjectMapper objectMapper,
                        com.farmers2customers.common.event.DomainEvents domainEvents,
                        UserRepository userRepository,
                        com.farmers2customers.delivery.repository.DeliveryBookingRepository deliveryBookingRepository,
                        AuditService auditService) {
        this.orderRepository = orderRepository;
        this.itemRepository = itemRepository;
        this.historyRepository = historyRepository;
        this.paymentRepository = paymentRepository;
        this.reservationRepository = reservationRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.outletCatalog = outletCatalog;
        this.storeRepository = storeRepository;
        this.inventoryService = inventoryService;
        this.paymentService = paymentService;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
        this.domainEvents = domainEvents;
        this.userRepository = userRepository;
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<OrderSummaryDto> list(Long userId, String status, Pageable pageable) {
        Page<Order> page = status == null || status.isBlank()
                ? orderRepository.findByUserIdOrderByPlacedAtDesc(userId, pageable)
                : orderRepository.findByUserIdAndStatusOrderByPlacedAtDesc(userId, status.toUpperCase(), pageable);
        // REL-05: batch store names and item counts — summary() does 2 queries
        // per order, which is an N+1 on every list page.
        List<Order> orders = page.getContent();
        Map<Long, String> storeNames = new java.util.HashMap<>();
        storeRepository.findAllById(orders.stream().map(Order::getStoreId).distinct().toList())
                .forEach(s -> storeNames.put(s.getId(), s.getName()));
        Map<Long, Long> itemCounts = new java.util.HashMap<>();
        List<Long> orderIds = orders.stream().map(Order::getId).toList();
        if (!orderIds.isEmpty()) {
            for (Object[] row : itemRepository.countByOrderIds(orderIds)) {
                itemCounts.put((Long) row[0], (Long) row[1]);
            }
        }
        Map<Long, Payment> payments = latestPayments(orderIds);
        Map<Long, String> deliveries = latestDeliveryStatuses(orderIds);
        return page.map(o -> summaryRow(o, storeNames.get(o.getStoreId()),
                itemCounts.getOrDefault(o.getId(), 0L).intValue(), payments.get(o.getId()),
                deliveries.get(o.getId())));
    }

    @Transactional(readOnly = true)
    public OrderDetailDto detail(Long userId, String orderNumber) {
        Order o = ownedOrder(userId, orderNumber);
        return detailOf(o);
    }

    /** Resumable Razorpay checkout payload for the order owner; 404 when not payable online. */
    public OrderPlacedDto.PaymentInfo paymentResume(Long userId, String orderNumber) {
        Order o = ownedOrder(userId, orderNumber);
        Payment p = paymentRepository.findFirstByOrderIdOrderByIdDesc(o.getId())
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "No payment to resume"));
        boolean resumable = "ONLINE".equals(p.getMethod()) && "RAZORPAY".equals(p.getProvider())
                && ("INITIATED".equals(p.getStatus()) || "AUTHORIZED".equals(p.getStatus())
                        || "FAILED".equals(p.getStatus()));
        if (!resumable) {
            throw ApiException.notFound(ErrorCode.NOT_FOUND, "No online payment to resume");
        }
        if (p.getProviderOrderId() == null) {
            if (!"INITIATED".equals(p.getStatus()) && !"AUTHORIZED".equals(p.getStatus())) {
                throw ApiException.notFound(ErrorCode.NOT_FOUND, "No online payment to resume");
            }
            paymentService.initializeGatewayOrder(p.getId());
            p = paymentRepository.findById(p.getId()).orElseThrow();
            if (p.getProviderOrderId() == null) {
                throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                        "Online payment is still being prepared. Try again shortly.");
            }
        }
        return new OrderPlacedDto.PaymentInfo(p.getProviderOrderId(), p.getAmount(), p.getCurrency(),
                paymentService.razorpayKeyId());
    }

    public OrderDetailDto cancel(Long userId, String orderNumber, String reason) {
        Order o = ownedOrder(userId, orderNumber);
        if (!Order.Status.PLACED.name().equals(o.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Order can only be cancelled while status is PLACED (current: " + o.getStatus() + ")");
        }
        releaseForOrder(o, reason == null ? "customer cancellation" : reason);
        o.setStatus(Order.Status.CANCELLED.name());
        o.setCancelledAt(java.time.Instant.now());
        o.setCancelReason(reason);
        orderRepository.save(o);
        historyRepository.save(OrderStatusHistory.of(o.getId(), Order.Status.PLACED.name(),
                Order.Status.CANCELLED.name(), null, reason));
        auditService.record(new AuditService.AuditEntry(userId, "USER", "ORDER_STATUS_CHANGED",
                "order", String.valueOf(o.getId()), o.getStoreId(), null, null,
                "{\"from\":\"PLACED\",\"to\":\"CANCELLED\",\"action\":\"customer_cancel\"}"));
        paymentService.flagRefundIfNeeded(o, "CANCELLED");
        notificationService.orderStatusChanged(userId, o.getId(), o.getOrderNumber(), "CANCELLED", reason);
        return detailOf(o);
    }

    /**
     * ORD-06 — pending-payment timeout. ONLINE payments still INITIATED/FAILED
     * past {@code cutoff} whose order never left PLACED are expired: the order
     * is cancelled, stock reservations released and the customer notified.
     * A payment the provider reports as paid is skipped — the reconcile sweep
     * captures it. COD payments are untouched (collected on delivery).
     */
    public int expireUnpaidOrders(Instant cutoff) {
        int expired = 0;
        for (Payment p : paymentRepository.findStaleUnpaidOnline(cutoff,
                PageRequest.of(0, 50))) {
            Order o = orderRepository.findById(p.getOrderId()).orElse(null);
            if (o == null || !Order.Status.PLACED.name().equals(o.getStatus())) {
                continue;
            }
            if ("INITIATED".equals(p.getStatus()) && p.getProviderOrderId() != null
                    && "paid".equalsIgnoreCase(paymentService.providerOrderStatus(p))) {
                continue; // paid provider-side; reconcile/webhook will capture it
            }
            expireForPaymentTimeout(o, p);
            expired++;
        }
        return expired;
    }

    private void expireForPaymentTimeout(Order o, Payment p) {
        String reason = "Payment was not completed in time — order cancelled";
        releaseForOrder(o, reason);
        o.setStatus(Order.Status.CANCELLED.name());
        o.setCancelledAt(Instant.now());
        o.setCancelReason("PAYMENT_TIMEOUT");
        orderRepository.save(o);
        historyRepository.save(OrderStatusHistory.of(o.getId(), Order.Status.PLACED.name(),
                Order.Status.CANCELLED.name(), null, reason));
        auditService.record(new AuditService.AuditEntry(null, "SYSTEM", "ORDER_STATUS_CHANGED",
                "order", String.valueOf(o.getId()), o.getStoreId(), null, null,
                "{\"from\":\"PLACED\",\"to\":\"CANCELLED\",\"action\":\"payment_timeout\"}"));
        // releaseForOrder marks the payment CANCELLED; EXPIRED is the accurate
        // terminal state for a payment that timed out unpaid.
        Payment locked = paymentRepository.findByIdForUpdate(p.getId()).orElse(p);
        locked.setStatus("EXPIRED");
        locked.setFailureReason("payment-timeout");
        paymentRepository.save(locked);
        notificationService.orderStatusChanged(o.getUserId(), o.getId(), o.getOrderNumber(),
                "CANCELLED", reason);
    }

    /** ORD-04: orders still reachable by staff fulfilment — substitution decisions allowed. */
    private static final java.util.Set<String> SUBSTITUTION_DECIDABLE =
            java.util.Set.of("CONFIRMED", "PICKING", "PACKED");

    /**
     * ORD-04 — customer decision on a staff-proposed item exception.
     * ACCEPT approves the proposed substitute (SUBSTITUTED items only).
     * REFUND declines it: the order is cancelled, reservations released and
     * captured funds flagged for refund — same safety path as staff reject.
     */
    public OrderDetailDto decideSubstitution(Long userId, String orderNumber, Long itemId,
                                             String decision) {
        Order o = ownedOrder(userId, orderNumber);
        String d = decision == null ? "" : decision.trim().toUpperCase();
        if (!"ACCEPT".equals(d) && !"REFUND".equals(d)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "decision must be ACCEPT or REFUND");
        }
        if (!SUBSTITUTION_DECIDABLE.contains(o.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Too late to change this order (status: " + o.getStatus() + ")");
        }
        OrderItem item = itemRepository.findByIdAndOrderId(itemId, o.getId())
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order item not found"));
        boolean exception = "UNAVAILABLE".equals(item.getFulfilmentStatus())
                || "SUBSTITUTED".equals(item.getFulfilmentStatus());
        if (!exception || !"PENDING".equals(item.getCustomerDecision())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "This item has no pending substitution decision");
        }
        if ("ACCEPT".equals(d)) {
            if (!"SUBSTITUTED".equals(item.getFulfilmentStatus())) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "Only substituted items can be approved — request a refund instead");
            }
            item.setCustomerDecision("ACCEPTED");
            item.setDecidedAt(java.time.Instant.now());
            itemRepository.save(item);
            auditService.record(new AuditService.AuditEntry(userId, "USER", "ORDER_ITEM_DECISION",
                    "order_item", String.valueOf(item.getId()), o.getStoreId(), null, null,
                    "{\"decision\":\"ACCEPT\",\"orderId\":" + o.getId() + "}"));
            return detailOf(o);
        }
        item.setCustomerDecision("DECLINED");
        item.setDecidedAt(java.time.Instant.now());
        itemRepository.save(item);
        cancelOrderForRefund(o, userId,
                "Customer declined substitution: " + item.getProductName());
        return detailOf(o);
    }

    /**
     * ORD-04 timeout path — exceptions unanswered past the configured window
     * are auto-declined: the order is cancelled and refunded rather than
     * silently substituting or fulfiling against the customer's will.
     */
    @Transactional
    public int expirePendingSubstitutions(long timeoutMinutes) {
        java.time.Instant cutoff = java.time.Instant.now()
                .minus(timeoutMinutes, java.time.temporal.ChronoUnit.MINUTES);
        List<OrderItem> pending = itemRepository
                .findByCustomerDecisionAndExceptionAtBefore("PENDING", cutoff);
        Map<Long, List<OrderItem>> byOrder = new java.util.LinkedHashMap<>();
        for (OrderItem i : pending) {
            byOrder.computeIfAbsent(i.getOrderId(), k -> new java.util.ArrayList<>()).add(i);
        }
        int expired = 0;
        for (Map.Entry<Long, List<OrderItem>> e : byOrder.entrySet()) {
            Order o = orderRepository.findById(e.getKey()).orElse(null);
            if (o == null) continue;
            for (OrderItem i : e.getValue()) {
                i.setCustomerDecision("DECLINED");
                i.setDecidedAt(java.time.Instant.now());
            }
            itemRepository.saveAll(e.getValue());
            if (SUBSTITUTION_DECIDABLE.contains(o.getStatus())) {
                cancelOrderForRefund(o, null,
                        "Substitution approval timed out — order cancelled for refund");
            } else {
                // Order already past the decision window (dispatched etc.) —
                // items are marked declined; staff resolves fulfilment manually.
                log.warn("Substitution timeout on order {} (status {}) — manual fulfilment review needed",
                        o.getOrderNumber(), o.getStatus());
            }
            expired++;
        }
        return expired;
    }

    /** Shared cancel-for-refund path used by customer REFUND decisions and timeouts. */
    private void cancelOrderForRefund(Order o, Long actorUserId, String reason) {
        String from = o.getStatus();
        o.setStatus(Order.Status.FAILED.name());
        o.setCancelledAt(java.time.Instant.now());
        o.setCancelReason(reason);
        orderRepository.save(o);
        historyRepository.save(OrderStatusHistory.of(o.getId(), from, Order.Status.FAILED.name(),
                actorUserId, reason));
        auditService.record(new AuditService.AuditEntry(actorUserId, "USER", "ORDER_STATUS_CHANGED",
                "order", String.valueOf(o.getId()), o.getStoreId(), null, null,
                "{\"from\":\"" + from + "\",\"to\":\"FAILED\",\"action\":\"substitution_refund\"}"));
        domainEvents.emit(new com.farmers2customers.common.event.OrderStatusChangedEvent(
                o.getId(), o.getStoreId(), from, Order.Status.FAILED.name()),
                "ORDER", String.valueOf(o.getId()));
        notificationService.orderStatusChanged(o.getUserId(), o.getId(), o.getOrderNumber(),
                Order.Status.FAILED.name(), reason);
        releaseForOrder(o, reason);
        paymentService.flagRefundIfNeeded(o, "FAILED");
    }

    /** Releases ACTIVE stock reservations and cancels an uncaptured payment. */
    void releaseForOrder(Order o, String reason) {
        for (StockReservation r : reservationRepository.findByReferenceTypeAndReferenceIdAndStatus(
                InventoryService.REF_ORDER, o.getId(), StockReservation.Status.ACTIVE.name())) {
            inventoryService.release(r, reason);
        }
        paymentRepository.findFirstByOrderIdOrderByIdDesc(o.getId()).ifPresent(p -> {
            if (!"CAPTURED".equals(p.getStatus()) && !"REFUNDED".equals(p.getStatus())) {
                p.setStatus("CANCELLED");
                paymentRepository.save(p);
            }
        });
    }

    /** Delivered: convert stock reservations into sales and capture any COD payment. */
    public void onDelivered(Order o) {
        for (StockReservation r : reservationRepository.findByReferenceTypeAndReferenceIdAndStatus(
                InventoryService.REF_ORDER, o.getId(), StockReservation.Status.ACTIVE.name())) {
            inventoryService.consume(r);
        }
        paymentService.captureCodOnDelivery(o);
        domainEvents.emit(new com.farmers2customers.common.event.OrderDeliveredEvent(
                o.getId(), o.getUserId(), o.getOrderNumber()), "ORDER", String.valueOf(o.getId()));
    }

    /** Adds available order items back into the user's cart (same outlet required). */
    public Map<String, Object> reorder(Long userId, String orderNumber) {
        Order o = ownedOrder(userId, orderNumber);
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        if (cart == null) {
            Instant now = Instant.now();
            cartRepository.insertIfAbsent(userId, null, null, now);
            cart = cartRepository.findByUserIdForUpdate(userId)
                    .orElseThrow(() -> new IllegalStateException("Cart insert failed"));
        }
        List<Map<String, Object>> unavailable = new ArrayList<>();
        int added = 0;
        if (cart.getStoreId() != null && !cart.getStoreId().equals(o.getStoreId())) {
            for (OrderItem i : itemRepository.findByOrderId(o.getId())) {
                unavailable.add(Map.of("productId", i.getProductId(), "reason", "cart is scoped to a different outlet"));
            }
            return Map.of("added", 0, "unavailable", unavailable);
        }
        if (cart.getStoreId() == null) {
            cart.setStoreId(o.getStoreId());
        }
        if (!"ACTIVE".equals(cart.getStatus())) {
            cart.setStatus("ACTIVE"); // reorder reactivates a checked-out cart
        }
        final Cart targetCart = cart;
        for (OrderItem i : itemRepository.findByOrderId(o.getId())) {
            OutletCatalogService.VariantView view =
                    outletCatalog.viewFor(o.getStoreId(), i.getProductId(), i.getVariantId());
            boolean ok = !"NOT_OFFERED".equals(view.status()) && !"INACTIVE".equals(view.status())
                    && view.unitPrice() != null
                    && (view.availableQty() == null || view.availableQty().compareTo(i.getQuantity()) >= 0);
            if (!ok) {
                unavailable.add(Map.of("productId", i.getProductId(), "reason", "not available at outlet"));
                continue;
            }
            CartItem ci = (i.getVariantId() == null
                    ? cartItemRepository.findByCartIdAndProductIdAndVariantIdIsNull(targetCart.getId(), i.getProductId())
                    : cartItemRepository.findByCartIdAndProductIdAndVariantId(targetCart.getId(), i.getProductId(), i.getVariantId()))
                    .orElseGet(() -> CartItem.of(targetCart.getId(), i.getProductId(), i.getVariantId(),
                            i.getQuantity()));
            ci.setQuantity(i.getQuantity());
            cartItemRepository.save(ci);
            added++;
        }
        cartRepository.save(cart);
        return Map.of("added", added, "unavailable", unavailable);
    }

    // ---------- shared DTO assembly ----------

    Order ownedOrder(Long userId, String orderNumber) {
        return orderRepository.findByOrderNumber(orderNumber)
                .filter(o -> o.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order not found"));
    }

    Order byIdAndStore(Long storeId, Long orderId) {
        return orderRepository.findById(orderId)
                .filter(o -> o.getStoreId().equals(storeId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order not found"));
    }

    /** Batch summaries for admin queue pages — avoids per-row lookups. */
    @Transactional(readOnly = true)
    public List<OrderSummaryDto> summaries(java.util.Collection<Order> orders) {
        List<Order> list = new ArrayList<>(orders);
        Map<Long, String> storeNames = new java.util.HashMap<>();
        storeRepository.findAllById(list.stream().map(Order::getStoreId).distinct().toList())
                .forEach(s -> storeNames.put(s.getId(), s.getName()));
        Map<Long, Long> itemCounts = new java.util.HashMap<>();
        List<Long> orderIds = list.stream().map(Order::getId).toList();
        if (!orderIds.isEmpty()) {
            for (Object[] row : itemRepository.countByOrderIds(orderIds)) {
                itemCounts.put((Long) row[0], (Long) row[1]);
            }
        }
        Map<Long, Payment> payments = latestPayments(orderIds);
        Map<Long, String> deliveries = latestDeliveryStatuses(orderIds);
        return list.stream()
                .map(o -> summaryRow(o, storeNames.get(o.getStoreId()),
                        itemCounts.getOrDefault(o.getId(), 0L).intValue(), payments.get(o.getId()),
                        deliveries.get(o.getId())))
                .toList();
    }

    OrderSummaryDto summary(Order o) {
        String storeName = storeRepository.findById(o.getStoreId()).map(s -> s.getName()).orElse(null);
        Payment p = paymentRepository.findFirstByOrderIdOrderByIdDesc(o.getId()).orElse(null);
        String ds = deliveryBookingRepository.findByOrderIdOrderByIdDesc(o.getId()).stream()
                .findFirst().map(com.farmers2customers.delivery.entity.DeliveryBooking::getStatus).orElse(null);
        return summaryRow(o, storeName, itemRepository.findByOrderId(o.getId()).size(), p, ds);
    }

    private OrderSummaryDto summaryRow(Order o, String storeName, int itemCount, Payment p,
                                       String deliveryStatus) {
        return new OrderSummaryDto(o.getId(), o.getOrderNumber(), o.getStatus(), o.getStoreId(), storeName,
                o.getTotalAmount(), o.getCurrency(), o.getPlacedAt(), itemCount,
                o.getContactName(), o.getContactPhone(),
                p == null ? null : p.getMethod(), p == null ? null : p.getStatus(),
                deliveryStatus);
    }

    /** Latest delivery-booking status per order id — one query for a whole list page. */
    private Map<Long, String> latestDeliveryStatuses(List<Long> orderIds) {
        Map<Long, String> map = new java.util.HashMap<>();
        if (orderIds.isEmpty()) return map;
        for (com.farmers2customers.delivery.entity.DeliveryBooking b
                : deliveryBookingRepository.findByOrderIdInOrderByIdDesc(orderIds)) {
            map.putIfAbsent(b.getOrderId(), b.getStatus());
        }
        return map;
    }

    /** Latest payment per order id — one query for a whole list page. */
    private Map<Long, Payment> latestPayments(List<Long> orderIds) {
        Map<Long, Payment> map = new java.util.HashMap<>();
        if (orderIds.isEmpty()) return map;
        for (Payment p : paymentRepository.findByOrderIdIn(orderIds)) {
            map.merge(p.getOrderId(), p, (a, b) -> a.getId() > b.getId() ? a : b);
        }
        return map;
    }

    OrderDetailDto detailOf(Order o) {
        Payment p = paymentRepository.findFirstByOrderIdOrderByIdDesc(o.getId()).orElse(null);
        String storeName = storeRepository.findById(o.getStoreId()).map(s -> s.getName()).orElse(null);
        List<OrderItem> orderItems = itemRepository.findByOrderId(o.getId());
        List<OrderDetailDto.Item> items = orderItems.stream()
                .map(i -> new OrderDetailDto.Item(i.getId(), i.getVariantId(), i.getProductId(),
                        i.getProductName(), i.getVariantName(), i.getSku(),
                        outletCatalog.primaryImageUrl(i.getProductId()),
                        i.getUnitPrice(), i.getQuantity(), i.getLineTotal(),
                        i.getDiscountAmount(), i.getTaxAmount(),
                        i.getPackedQuantity(), i.getFulfilmentStatus(),
                        i.getCustomerDecision(), i.getSubstituteLabel(),
                        i.getSubstituteUnitPrice())).toList();
        List<OrderStatusHistory> historyRows = historyRepository.findByOrderIdOrderByCreatedAtAsc(o.getId());
        Map<Long, String> staffNames = staffNames(historyRows.stream()
                .map(OrderStatusHistory::getChangedBy).filter(java.util.Objects::nonNull).distinct().toList());
        List<OrderDetailDto.HistoryEntry> history = historyRows.stream()
                .map(h -> new OrderDetailDto.HistoryEntry(h.getFromStatus(), h.getToStatus(),
                        h.getChangedBy(),
                        h.getChangedBy() == null ? null : staffNames.get(h.getChangedBy()),
                        h.getNote(), h.getCreatedAt())).toList();
        return new OrderDetailDto(o.getOrderNumber(), o.getStatus(),
                p == null ? null : p.getMethod(), p == null ? null : p.getStatus(),
                p == null ? null : p.getAmount(), p == null ? null : p.getCurrency(),
                o.getContactName(), o.getContactPhone(),
                new OrderDetailDto.StoreRef(o.getStoreId(), storeName),
                addressMap(o.getAddressSnapshot()), items,
                new OrderDetailDto.Totals(o.getSubtotal(), o.getDiscountAmount(), o.getDeliveryFee(),
                        o.getTaxAmount(), o.getTotalAmount(), o.getCurrency(), o.getCouponId(),
                        o.getCustomerNote(), o.getPlacedAt(), o.getScheduledFor()),
                history, deliveryInfo(o.getId()));
    }

    private OrderDetailDto.DeliveryInfo deliveryInfo(Long orderId) {
        return deliveryBookingRepository.findByOrderIdOrderByIdDesc(orderId).stream()
                .findFirst()
                .map(b -> new OrderDetailDto.DeliveryInfo(b.getStatus(), null, null, b.getEtaAt()))
                .orElse(null);
    }

    private Map<Long, String> staffNames(List<Long> userIds) {
        Map<Long, String> names = new java.util.HashMap<>();
        if (userIds.isEmpty()) return names;
        for (var u : userRepository.findAllById(userIds)) {
            names.put(u.getId(), u.getFullName());
        }
        return names;
    }

    private Map<String, Object> addressMap(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            return Map.of();
        }
    }
}
