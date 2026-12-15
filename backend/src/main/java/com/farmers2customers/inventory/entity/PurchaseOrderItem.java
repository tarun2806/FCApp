package com.farmers2customers.inventory.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "purchase_order_items")
public class PurchaseOrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false)
    private PurchaseOrder purchaseOrder;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "variant_id")
    private Long variantId;

    @Column(name = "quantity_ordered", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityOrdered;

    @Column(name = "quantity_received", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityReceived = BigDecimal.ZERO;

    @Column(name = "unit_cost", precision = 12, scale = 2)
    private BigDecimal unitCost;

    protected PurchaseOrderItem() {}

    static PurchaseOrderItem of(PurchaseOrder po, Long productId, Long variantId,
                                BigDecimal qty, BigDecimal unitCost) {
        PurchaseOrderItem i = new PurchaseOrderItem();
        i.purchaseOrder = po;
        i.productId = productId;
        i.variantId = variantId;
        i.quantityOrdered = qty;
        i.unitCost = unitCost;
        return i;
    }

    public BigDecimal remaining() {
        return quantityOrdered.subtract(quantityReceived).max(BigDecimal.ZERO);
    }

    public boolean isFullyReceived() {
        return quantityReceived.compareTo(quantityOrdered) >= 0;
    }

    /** Adds received qty; returns false when it would exceed ordered qty. */
    public boolean receive(BigDecimal qty) {
        if (qty == null || qty.signum() <= 0 || qty.compareTo(remaining()) > 0) {
            return false;
        }
        quantityReceived = quantityReceived.add(qty);
        return true;
    }

    public Long getId() { return id; }
    // No getPurchaseOrder() — avoids bidirectional JSON recursion.
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public BigDecimal getQuantityOrdered() { return quantityOrdered; }
    public BigDecimal getQuantityReceived() { return quantityReceived; }
    public BigDecimal getUnitCost() { return unitCost; }
}
