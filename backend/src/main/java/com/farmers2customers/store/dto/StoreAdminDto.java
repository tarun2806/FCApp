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
        boolean locationConfirmed,
        Instant locationConfirmedAt,
        Long locationConfirmedBy,
        Long version,
        String phone,
        boolean acceptsOrders,
        String offlineReason,
        Instant expectedReopenAt,
        Instant operatingChangedAt,
        Long operatingChangedBy,
        List<Long> staffIds,
        Instant createdAt,
        Instant updatedAt) {
    /** Derived customer-facing operating state: ONLINE only when lifecycle is ACTIVE and acceptsOrders. */
    @com.fasterxml.jackson.annotation.JsonProperty
    public String operatingStatus() {
        if (!"ACTIVE".equals(status)) return status;
        return acceptsOrders ? "ONLINE" : "OFFLINE";
    }
}
