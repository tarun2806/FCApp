package com.farmers2customers.store.dto;

import java.math.BigDecimal;

public record StorePublicDto(
        Long id,
        String code,
        String name,
        String area,
        String city,
        BigDecimal distanceKm,
        Boolean openNow,
        String status,
        boolean acceptsOrders) {
}
