package com.farmers2customers.store.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record StoreInput(
        @NotBlank String code,
        @NotBlank String name,
        String addressLine,
        String area,
        @NotBlank String city,
        @NotBlank String state,
        String pincode,
        BigDecimal latitude,
        BigDecimal longitude,
        @NotNull BigDecimal deliveryRadiusKm,
        String phone,
        String email) {
}
