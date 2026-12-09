package com.farmers2customers.store.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;

/**
 * Manual outlet location confirmation via the map picker. Both coordinates
 * are mandatory; range validation happens in the service so the error
 * contract stays consistent with StoreInput handling.
 */
public record LocationUpdateRequest(
        @NotNull BigDecimal latitude,
        @NotNull BigDecimal longitude) {
}
