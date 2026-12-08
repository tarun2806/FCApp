package com.farmers2customers.store.dto;

import java.time.Instant;

/** Delivery-zone read model for admin screens. */
public record DeliveryZoneResponse(
        Long id,
        Long storeId,
        String name,
        String boundaryType,
        String boundary,
        boolean active,
        int priority,
        Instant createdAt,
        Instant updatedAt) {}
