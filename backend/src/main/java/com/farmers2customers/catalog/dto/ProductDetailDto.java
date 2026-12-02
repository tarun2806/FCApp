package com.farmers2customers.catalog.dto;

import java.math.BigDecimal;

/** Product detail resolved for an outlet context (contract §products/{slug}). */
public record ProductDetailDto(
        Long id,
        String slug,
        String name,
        String nameKn,
        String description,
        CategoryDto category,
        java.util.List<java.util.Map<String, Object>> images,
        java.util.List<VariantDetail> variants) {

    public record VariantDetail(
            Long variantId,
            String name,
            String unit,
            BigDecimal unitPrice,
            BigDecimal mrp,
            String availabilityStatus,
            BigDecimal availableQty) {}
}
