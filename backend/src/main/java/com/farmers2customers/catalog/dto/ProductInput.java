package com.farmers2customers.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProductInput(
        @NotNull Long categoryId,
        Long taxClassId,
        String sku,
        @NotBlank String name,
        String nameKn,
        String description,
        @NotBlank String baseUnit,
        String customUnitLabel,
        String stockTracking,
        Boolean active,
        @Size(max = 120) String brand,
        @Size(max = 120) String productType,
        @Size(max = 100) String originCountry,
        @Size(max = 80) String dietaryPreference,
        @Size(max = 120) String shelfLife,
        @Size(max = 80) String storageType,
        @Size(max = 2000) String storageInstructions,
        @Size(max = 2000) String usageInstructions,
        @Size(max = 4000) String ingredients,
        @Size(max = 4000) String nutritionalInfo,
        @Size(max = 4000) String healthBenefits,
        @Size(max = 8000) String highlightsJson,
        @Size(max = 80) String badgeText) {

    /** Backwards-compatible 10-arg constructor for existing callers/tests. */
    public ProductInput(Long categoryId, Long taxClassId, String sku, String name, String nameKn,
                        String description, String baseUnit, String customUnitLabel,
                        String stockTracking, Boolean active) {
        this(categoryId, taxClassId, sku, name, nameKn, description, baseUnit, customUnitLabel,
                stockTracking, active, null, null, null, null, null, null,
                null, null, null, null, null, null, null);
    }
}
