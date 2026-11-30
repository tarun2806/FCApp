package com.farmers2customers.cart.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Cart migration preview (contract §cart/migration). PREVIEWED state with a
 * ~10 minute TTL; store refs are {storeId, name, code?} maps.
 */
public record MigrationPreviewDto(
        Long migrationId,
        Map<String, Object> fromStore,
        Map<String, Object> toStore,
        Instant expiresAt,
        List<Item> items,
        Totals totals,
        boolean requiresItemRemoval) {

    public record Item(
            Long variantId,
            String productName,
            String variantName,
            String action,
            BigDecimal oldQuantity,
            BigDecimal newQuantity,
            BigDecimal oldUnitPrice,
            BigDecimal newUnitPrice,
            BigDecimal oldLineTotal,
            BigDecimal newLineTotal,
            String reason) {}

    public record Totals(
            BigDecimal oldGrandTotal,
            BigDecimal newGrandTotal,
            Map<String, Object> deliveryFee) {}
}
