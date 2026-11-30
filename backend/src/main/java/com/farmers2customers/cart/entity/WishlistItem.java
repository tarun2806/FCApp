package com.farmers2customers.cart.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "wishlist_items")
public class WishlistItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "wishlist_id", nullable = false)
    private Long wishlistId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "variant_id")
    private Long variantId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WishlistItem() {}

    public static WishlistItem of(Long wishlistId, Long productId, Long variantId) {
        WishlistItem i = new WishlistItem();
        i.wishlistId = wishlistId;
        i.productId = productId;
        i.variantId = variantId;
        return i;
    }

    public Long getId() { return id; }
    public Long getWishlistId() { return wishlistId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public Instant getCreatedAt() { return createdAt; }
}
