package com.farmers2customers.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record InventoryDto(
        Long id,
        Long storeId,
        Long productId,
        Long variantId,
        BigDecimal quantityOnHand,
        BigDecimal quantityReserved,
        BigDecimal availableQty,
        BigDecimal lowStockThreshold,
        Instant updatedAt) {
}
