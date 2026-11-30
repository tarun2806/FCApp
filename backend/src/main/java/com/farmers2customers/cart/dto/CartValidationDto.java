package com.farmers2customers.cart.dto;

import java.util.List;

/** Result of POST /cart/validate (contract §cart). */
public record CartValidationDto(
        boolean valid,
        boolean migrationRequired,
        List<Issue> issues) {

    public record Issue(
            Long variantId,
            String code,
            String message) {}
}
