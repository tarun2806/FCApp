package com.farmers2customers.catalog.dto;

import java.math.BigDecimal;
import java.util.Map;

/** Product detail resolved for an outlet context (contract §products/{slug}). */
public record ProductDetailDto(
        Long id,
        String slug,
        String name,
        String nameKn,
        String description,
        CategoryDto category,
        java.util.List<java.util.Map<String, Object>> images,
        java.util.List<VariantDetail> variants,
        String brand,
        String productType,
        String originCountry,
        String dietaryPreference,
        String shelfLife,
        String storageType,
        String storageInstructions,
        String usageInstructions,
        String ingredients,
        String nutritionalInfo,
        String healthBenefits,
        Map<String, String> highlights,
        String badgeText,
        boolean featured,
        String sellerName) {

    public record VariantDetail(
            Long variantId,
            String name,
            String unit,
            BigDecimal unitPrice,
            BigDecimal mrp,
            String availabilityStatus,
            BigDecimal availableQty) {}
}
