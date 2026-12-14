package com.farmers2customers.catalog.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Per-outlet stock row. available = quantity_on_hand - quantity_reserved.
 * variantId NULL is the shared pool used by SHARED (non variant-tracked)
 * products and by product-level (variant-less) items.
 */
@Entity
@Table(name = "store_inventory")
public class StoreInventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "variant_id")
    private Long variantId;

    @Column(name = "quantity_on_hand", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityOnHand = BigDecimal.ZERO;

    @Column(name = "quantity_reserved", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityReserved = BigDecimal.ZERO;

    @Column(name = "low_stock_threshold", nullable = false, precision = 12, scale = 3)
    private BigDecimal lowStockThreshold = BigDecimal.ZERO;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Set while sellable stock is zero; cleared on restock (back-in-stock events). */
    @Column(name = "stockout_at")
    private Instant stockoutAt;

    @Version
    private Long version;

    protected StoreInventory() {}

    public static StoreInventory of(Long storeId, Long productId, Long variantId) {
        StoreInventory i = new StoreInventory();
        i.storeId = storeId;
        i.productId = productId;
        i.variantId = variantId;
        return i;
    }

    /** Sellable quantity: on hand minus reserved. */
    public BigDecimal available() {
        return quantityOnHand.subtract(quantityReserved);
    }

    /**
     * Marks the row dirty so updated_at is refreshed. The timestamp itself is
     * maintained by {@link UpdateTimestamp}; callers invoke this after mutating
     * quantities to make the intent explicit.
     */
    public void touch() {
        // no-op: @UpdateTimestamp fires on dirty checking during flush
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public BigDecimal getQuantityOnHand() { return quantityOnHand; }
    public void setQuantityOnHand(BigDecimal v) { quantityOnHand = v; }
    public BigDecimal getQuantityReserved() { return quantityReserved; }
    public void setQuantityReserved(BigDecimal v) { quantityReserved = v; }
    public BigDecimal getLowStockThreshold() { return lowStockThreshold; }
    public void setLowStockThreshold(BigDecimal v) { lowStockThreshold = v; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getStockoutAt() { return stockoutAt; }
    public void setStockoutAt(Instant v) { stockoutAt = v; }
}
