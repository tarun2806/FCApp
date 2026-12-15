package com.farmers2customers.order.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Full order detail incl. items, totals, status history and optional delivery tracking. */
public record OrderDetailDto(String orderNumber, String status, String paymentMethod,
                             String paymentStatus, BigDecimal paymentAmount, String paymentCurrency,
                             String contactName, String contactPhone,
                             StoreRef store, Map<String, Object> deliveryAddress,
                             List<Item> items, Totals totals, List<HistoryEntry> statusHistory,
                             DeliveryInfo delivery) {

    public record StoreRef(Long id, String name) {}

    public record Item(Long id, Long variantId, Long productId, String productName,
                       String variantName, String sku, String imageUrl,
                       BigDecimal unitPrice, BigDecimal quantity,
                       BigDecimal lineTotal, BigDecimal discountAmount, BigDecimal taxAmount,
                       BigDecimal packedQuantity, String fulfilmentStatus,
                       String customerDecision, String substituteLabel,
                       BigDecimal substituteUnitPrice) {}

    public record Totals(BigDecimal subtotal, BigDecimal discountAmount, BigDecimal deliveryFee,
                         BigDecimal taxAmount, BigDecimal totalAmount, String currency,
                         Long couponId, String customerNote, Instant placedAt, Instant scheduledFor) {}

    public record HistoryEntry(String fromStatus, String toStatus, Long changedBy, String changedByName,
                               String note, Instant createdAt) {}

    public record DeliveryInfo(String status, String trackingUrl, String riderName,
                               Instant etaAt) {}
}
