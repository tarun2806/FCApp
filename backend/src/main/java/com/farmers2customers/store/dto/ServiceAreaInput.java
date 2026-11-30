package com.farmers2customers.store.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

/**
 * Service-area write input. A row requires a pincode or a lat+lng pair
 * (enforced in {@code ServiceAreaService}).
 */
public record ServiceAreaInput(
        @Size(max = 150) String name,
        @Size(max = 10) String pincode,
        @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        @DecimalMin(value = "0", inclusive = false) BigDecimal radiusKm,
        Boolean active) {
}
