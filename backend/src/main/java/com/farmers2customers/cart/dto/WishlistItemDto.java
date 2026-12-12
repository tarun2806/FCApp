package com.farmers2customers.cart.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Enriched wishlist row for customer UI; preserves WishlistItem core fields. */
public record WishlistItemDto(
        Long id,
        Long wishlistId,
        Long productId,
        String productSlug,
        String productName,
        String productNameKn,
        String imageUrl,
        Long variantId,
        String variantName,
        String unit,
        BigDecimal unitPrice,
        BigDecimal mrp,
        String availabilityStatus,
        BigDecimal availableQty,
        Instant createdAt) {}
