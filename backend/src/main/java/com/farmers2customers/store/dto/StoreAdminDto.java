package com.farmers2customers.store.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record StoreAdminDto(
        Long id,
        String code,
        String name,
        String status,
        String addressLine1,
        String addressLine2,
        String area,
        String city,
        String state,
        String pincode,
        BigDecimal latitude,
        BigDecimal longitude,
        String phone,
        boolean acceptsOrders,
        List<Long> staffIds,
        Instant createdAt,
        Instant updatedAt) {
}
