package com.farmers2customers.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ProductInput(
        @NotNull Long categoryId,
        Long taxClassId,
        @NotBlank String sku,
        @NotBlank String name,
        String nameKn,
        String description,
        @NotBlank String baseUnit,
        String customUnitLabel,
        String stockTracking,
        Boolean active) {
}
