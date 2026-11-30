package com.farmers2customers.catalog.dto;

import java.math.BigDecimal;

/** One entry of the bulk availability map (contract §stores/{id}/availability). */
public record AvailabilityEntryDto(
        Long variantId,
        String status,
        BigDecimal availableQty,
        BigDecimal unitPrice) {
}
