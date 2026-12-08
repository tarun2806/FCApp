package com.farmers2customers.store.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record StorePublicDto(
        Long id,
        String code,
        String name,
        String area,
        String city,
        BigDecimal distanceKm,
        Boolean openNow,
        String status,
        boolean acceptsOrders,
        Instant expectedReopenAt) {
}
