package com.farmers2customers.catalog.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record VariantInput(
        @NotBlank String sku,
        @NotBlank String name,
        @Size(max = 30) String unit,
        @NotNull @Positive BigDecimal unitQuantity,
        @NotNull @Positive BigDecimal baseUnitQuantity,
        Integer sortOrder,
        Boolean active,
        String attributes) {
}
