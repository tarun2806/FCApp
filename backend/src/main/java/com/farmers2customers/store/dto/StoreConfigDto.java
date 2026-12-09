package com.farmers2customers.store.dto;

import java.math.BigDecimal;

/** Public per-outlet commerce config (free-delivery threshold, delivery fee). */
public record StoreConfigDto(
        Long storeId,
        BigDecimal deliveryFee,
        BigDecimal freeDeliveryThreshold) {
}
