package com.farmers2customers.cart.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Append-only stock ledger row written by every inventory mutation. */
@Entity
@Table(name = "stock_movements")
public class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "variant_id")
    private Long variantId;

    @Column(name = "movement_type", nullable = false, length = 30)
    private String movementType;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    @Column(name = "quantity_on_hand_after", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityOnHandAfter;

    @Column(name = "quantity_reserved_after", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityReservedAfter;

    @Column(name = "reference_type", length = 30)
    private String referenceType;

    @Column(name = "reference_id")
    private Long referenceId;

    @Column(length = 255)
    private String reason;

    @Column(name = "created_by")
    private Long createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected StockMovement() {}

    public static StockMovement of(Long storeId, Long productId, Long variantId, String movementType,
                                   BigDecimal quantity, BigDecimal onHandAfter, BigDecimal reservedAfter,
                                   String referenceType, Long referenceId, String reason, Long createdBy) {
        StockMovement m = new StockMovement();
        m.storeId = storeId;
        m.productId = productId;
        m.variantId = variantId;
        m.movementType = movementType;
        m.quantity = quantity;
        m.quantityOnHandAfter = onHandAfter;
        m.quantityReservedAfter = reservedAfter;
        m.referenceType = referenceType;
        m.referenceId = referenceId;
        m.reason = reason;
        m.createdBy = createdBy;
        return m;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public String getMovementType() { return movementType; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getQuantityOnHandAfter() { return quantityOnHandAfter; }
    public BigDecimal getQuantityReservedAfter() { return quantityReservedAfter; }
    public String getReferenceType() { return referenceType; }
    public Long getReferenceId() { return referenceId; }
    public String getReason() { return reason; }
    public Long getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
