package com.farmers2customers.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Outlet-admin view of one product: offer state + per-variant stock/price. */
public record AdminOutletProductDto(
        Long productId,
        String sku,
        String slug,
        String name,
        String nameKn,
        Long categoryId,
        boolean productActive,
        boolean offered,
        String availabilityStatus,
        List<VariantStock> variants) {

    public record VariantStock(
            Long variantId,
            String sku,
            String name,
            String unit,
            BigDecimal unitPrice,
            BigDecimal mrp,
            BigDecimal costPrice,
            BigDecimal competitorPrice,
            Boolean priceProvisional,
            Instant priceUpdatedAt,
            BigDecimal quantityOnHand,
            BigDecimal quantityReserved,
            BigDecimal availableQty,
            BigDecimal lowStockThreshold,
            String availabilityStatus,
            Instant updatedAt) {}
}
