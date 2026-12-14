package com.farmers2customers.inventory.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Received stock batch with optional expiry — drives INV-17/18 controls. */
@Entity
@Table(name = "inventory_batches")
public class InventoryBatch {

    public static final String ACTIVE = "ACTIVE";
    public static final String QUARANTINED = "QUARANTINED";
    public static final String EXPIRED = "EXPIRED";
    public static final String DEPLETED = "DEPLETED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false) private Long storeId;
    @Column(name = "product_id", nullable = false) private Long productId;
    @Column(name = "variant_id") private Long variantId;
    @Column(name = "batch_code", nullable = false, length = 80) private String batchCode;
    @Column(name = "expiry_date") private LocalDate expiryDate;
    @Column(nullable = false, precision = 12, scale = 3) private BigDecimal quantity = BigDecimal.ZERO;
    @Column(nullable = false, length = 20) private String status = ACTIVE;
    @CreationTimestamp @Column(name = "received_at", nullable = false, updatable = false) private Instant receivedAt;
    @Column(name = "created_by") private Long createdBy;

    protected InventoryBatch() {}

    public static InventoryBatch of(Long storeId, Long productId, Long variantId, String batchCode,
                                     LocalDate expiryDate, BigDecimal quantity, Long createdBy) {
        InventoryBatch b = new InventoryBatch();
        b.storeId = storeId; b.productId = productId; b.variantId = variantId;
        b.batchCode = batchCode; b.expiryDate = expiryDate;
        b.quantity = quantity == null ? BigDecimal.ZERO : quantity;
        b.createdBy = createdBy;
        return b;
    }

    public boolean isSellableOn(LocalDate today) {
        return ACTIVE.equals(status) && quantity.signum() > 0
                && (expiryDate == null || !expiryDate.isBefore(today));
    }
    public void quarantine() { this.status = QUARANTINED; }
    public void release() { if (QUARANTINED.equals(status)) this.status = ACTIVE; }
    public void expire() { this.status = EXPIRED; }
    public void deplete() { this.quantity = BigDecimal.ZERO; this.status = DEPLETED; }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public String getBatchCode() { return batchCode; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public BigDecimal getQuantity() { return quantity; }
    public String getStatus() { return status; }
}
