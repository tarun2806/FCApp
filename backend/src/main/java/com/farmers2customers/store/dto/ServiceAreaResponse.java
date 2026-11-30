package com.farmers2customers.store.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record ServiceAreaResponse(
        Long id,
        Long storeId,
        String name,
        String pincode,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal radiusKm,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {
}
