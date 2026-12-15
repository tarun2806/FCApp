package com.farmers2customers.order.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.service.OpsAlertService;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderItem;
import com.farmers2customers.order.repository.OrderItemRepository;
import com.farmers2customers.order.repository.OrderRepository;

/**
 * ORD-09 duplicate checkout/order anomaly detection. Checkout idempotency
 * already protects request replay; this sweep catches cross-key duplicates —
 * same customer placing identical orders (same store, same item multiset)
 * inside a short window — and raises a review-only ops alert. It never
 * cancels or merges orders.
 */
@Service
public class OrderAnomalyService {

    private static final Logger log = LoggerFactory.getLogger(OrderAnomalyService.class);

    /** Statuses that never represent a live duplicate concern. */
    private static final List<String> EXCLUDED = List.of("CANCELLED", "FAILED");

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OpsAlertService opsAlertService;
    private final long windowMinutes;

    public OrderAnomalyService(OrderRepository orderRepository,
                               OrderItemRepository orderItemRepository,
                               OpsAlertService opsAlertService,
                               @Value("${f2c.orders.duplicate-window-minutes:30}") long windowMinutes) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.opsAlertService = opsAlertService;
        this.windowMinutes = windowMinutes;
    }

    /**
     * Scans orders placed within the window for same-customer/same-store
     * identical item sets. Returns the number of new alerts raised.
     */
    public int sweepDuplicateOrders() {
        Instant since = Instant.now().minusSeconds(windowMinutes * 60);
        List<Order> recent = orderRepository.findPlacedSinceExcluding(since, EXCLUDED);
        if (recent.size() < 2) {
            return 0;
        }
        Map<Long, List<Order>> byUser = recent.stream()
                .collect(Collectors.groupingBy(Order::getUserId));

        List<Long> candidateIds = byUser.values().stream()
                .filter(list -> list.size() > 1)
                .flatMap(List::stream)
                .map(Order::getId)
                .toList();
        if (candidateIds.isEmpty()) {
            return 0;
        }
        Map<Long, String> signatures = orderItemRepository.findByOrderIdIn(candidateIds).stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId))
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey,
                        e -> signature(e.getValue())));

        int raised = 0;
        for (List<Order> orders : byUser.values()) {
            if (orders.size() < 2) continue;
            for (int i = 0; i < orders.size(); i++) {
                for (int j = i + 1; j < orders.size(); j++) {
                    Order a = orders.get(i);
                    Order b = orders.get(j);
                    if (!a.getStoreId().equals(b.getStoreId())) continue;
                    if (!signatures.getOrDefault(a.getId(), "").equals(signatures.getOrDefault(b.getId(), ""))) continue;
                    if (signatures.get(a.getId()).isEmpty()) continue;
                    boolean created = opsAlertService.raise(
                            OpsAlert.KIND_DUPLICATE_ORDER_SUSPECTED,
                            "dup-order-" + Math.min(a.getId(), b.getId()),
                            "Possible duplicate orders " + a.getOrderNumber() + " and "
                                    + b.getOrderNumber() + " for user " + a.getUserId()
                                    + " at store " + a.getStoreId() + " within "
                                    + windowMinutes + "min — review only");
                    if (created) {
                        raised++;
                        log.info("Duplicate-order suspect: {} / {} (user {})",
                                a.getOrderNumber(), b.getOrderNumber(), a.getUserId());
                    }
                }
            }
        }
        return raised;
    }

    /** Canonical item signature: sorted variantId:qty pairs (variant NULL → productId). */
    private String signature(List<OrderItem> items) {
        List<String> parts = new ArrayList<>();
        for (OrderItem i : items) {
            parts.add((i.getVariantId() != null ? "v" + i.getVariantId() : "p" + i.getProductId())
                    + ":" + i.getQuantity().stripTrailingZeros().toPlainString());
        }
        return String.join(",", parts.stream().sorted().toList());
    }
}
