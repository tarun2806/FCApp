package com.farmers2customers.cart.dto;

import java.math.BigDecimal;
import java.util.List;

/** Cart priced live for the browsing outlet (contract §cart). */
public record CartDto(
        Long id,
        Long storeId,
        String storeName,
        Long addressId,
        List<Item> items,
        Totals totals) {

    public record Item(
            Long variantId,
            Long productId,
            String productName,
            String variantName,
            BigDecimal quantity,
            String unit,
            BigDecimal unitPrice,
            BigDecimal lineTotal,
            String availabilityStatus,
            BigDecimal availableQty,
            String productSlug,
            String imageUrl) {}

    public record Totals(
            BigDecimal itemsSubtotal,
            BigDecimal grandTotal) {}
}
