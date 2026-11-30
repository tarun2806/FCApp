package com.farmers2customers.catalog.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Per-outlet offer row: whether a product/variant is sold at an outlet and its
 * coarse availability status. variantId NULL is the product-level scope.
 */
@Entity
@Table(name = "store_products")
public class StoreProduct {

    public static final String STATUS_IN_STOCK = "IN_STOCK";
    public static final String STATUS_LOW_STOCK = "LOW_STOCK";
    public static final String STATUS_OUT_OF_STOCK = "OUT_OF_STOCK";
    public static final String STATUS_NOT_OFFERED = "NOT_OFFERED";
    public static final String STATUS_INACTIVE = "INACTIVE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "variant_id")
    private Long variantId;

    @Column(name = "is_offered", nullable = false)
    private boolean offered = false;

    @Column(name = "is_featured", nullable = false)
    private boolean featured = false;

    @Column(name = "availability_status", nullable = false, length = 20)
    private String availabilityStatus = "INACTIVE";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected StoreProduct() {}

    public static StoreProduct of(Long storeId, Long productId, Long variantId) {
        StoreProduct sp = new StoreProduct();
        sp.storeId = storeId;
        sp.productId = productId;
        sp.variantId = variantId;
        return sp;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public boolean isOffered() { return offered; }
    public void setOffered(boolean v) { offered = v; }
    public boolean isFeatured() { return featured; }
    public void setFeatured(boolean v) { featured = v; }
    public String getAvailabilityStatus() { return availabilityStatus; }
    public void setAvailabilityStatus(String v) { availabilityStatus = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
