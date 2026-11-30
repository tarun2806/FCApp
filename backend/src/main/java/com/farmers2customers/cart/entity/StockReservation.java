package com.farmers2customers.cart.entity;

import java.math.BigDecimal;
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
 * Stock hold created at the approved checkout stage. status:
 * ACTIVE | CONSUMED | RELEASED | EXPIRED. Quantities are stored in the stock
 * pool unit (product base units for SHARED products).
 */
@Entity
@Table(name = "stock_reservations")
public class StockReservation {

    public enum Status { ACTIVE, CONSUMED, RELEASED, EXPIRED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "variant_id")
    private Long variantId;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    @Column(nullable = false, length = 20)
    private String status = Status.ACTIVE.name();

    @Column(name = "reference_type", nullable = false, length = 30)
    private String referenceType;

    @Column(name = "reference_id", nullable = false)
    private Long referenceId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "released_at")
    private Instant releasedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected StockReservation() {}

    public static StockReservation of(Long storeId, Long productId, Long variantId, BigDecimal quantity,
                                      String referenceType, Long referenceId, Instant expiresAt) {
        StockReservation r = new StockReservation();
        r.storeId = storeId;
        r.productId = productId;
        r.variantId = variantId;
        r.quantity = quantity;
        r.referenceType = referenceType;
        r.referenceId = referenceId;
        r.expiresAt = expiresAt;
        return r;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public BigDecimal getQuantity() { return quantity; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public String getReferenceType() { return referenceType; }
    public Long getReferenceId() { return referenceId; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConsumedAt() { return consumedAt; }
    public void setConsumedAt(Instant v) { consumedAt = v; }
    public Instant getReleasedAt() { return releasedAt; }
    public void setReleasedAt(Instant v) { releasedAt = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
