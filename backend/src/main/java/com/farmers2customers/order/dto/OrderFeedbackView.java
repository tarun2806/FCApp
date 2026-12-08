package com.farmers2customers.order.dto;

import java.time.Instant;
import java.util.List;

/** Public view behind a delivery-feedback link — order context only, no
 *  pricing or customer PII beyond what the order itself shows. */
public record OrderFeedbackView(String orderNumber, String storeName,
                                Instant deliveredAt, Instant expiresAt,
                                boolean submitted, Integer rating, String comment,
                                List<Item> items) {

    public record Item(String productName, String variantName, java.math.BigDecimal quantity) {}
}
