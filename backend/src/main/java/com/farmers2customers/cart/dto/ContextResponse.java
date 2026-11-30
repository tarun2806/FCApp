package com.farmers2customers.cart.dto;

/** Response of PUT /cart/context: cart plus optional migration preview. */
public record ContextResponse(
        CartDto cart,
        boolean migrationRequired,
        MigrationPreviewDto migrationPreview) {
}
