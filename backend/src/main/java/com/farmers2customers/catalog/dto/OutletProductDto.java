package com.farmers2customers.catalog.dto;

import java.math.BigDecimal;
import java.util.List;

/** Public outlet-scoped product row (contract §stores/{id}/products). */
public record OutletProductDto(
        Long productId,
        String slug,
        String name,
        String nameKn,
        Long categoryId,
        String imageUrl,
        List<VariantAvailability> variants,
        String badgeText,
        String brand,
        String productType,
        boolean featured) {

    public record VariantAvailability(
            Long variantId,
            String name,
            String unit,
            BigDecimal unitPrice,
            BigDecimal mrp,
            String availabilityStatus,
            BigDecimal availableQty) {}
}
