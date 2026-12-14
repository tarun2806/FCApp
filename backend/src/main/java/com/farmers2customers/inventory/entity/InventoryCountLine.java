package com.farmers2customers.inventory.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One counted line inside an {@link InventoryCount} session. */
@Entity
@Table(name = "inventory_count_lines")
public class InventoryCountLine {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "count_id", nullable = false) private Long countId;
    @Column(name = "inventory_id", nullable = false) private Long inventoryId;
    @Column(name = "product_id", nullable = false) private Long productId;
    @Column(name = "variant_id") private Long variantId;
    @Column(name = "system_qty", nullable = false, precision = 12, scale = 3) private BigDecimal systemQty;
    @Column(name = "physical_qty", precision = 12, scale = 3) private BigDecimal physicalQty;
    @Column(precision = 12, scale = 3) private BigDecimal variance;
    @Column(nullable = false) private boolean applied = false;

    protected InventoryCountLine() {}

    public static InventoryCountLine snapshot(Long countId, Long inventoryId, Long productId,
                                              Long variantId, BigDecimal systemQty) {
        InventoryCountLine l = new InventoryCountLine();
        l.countId = countId; l.inventoryId = inventoryId; l.productId = productId;
        l.variantId = variantId; l.systemQty = systemQty;
        return l;
    }

    /** Records the physical count; variance = physical - system. */
    public void recordPhysical(BigDecimal physical) {
        this.physicalQty = physical;
        this.variance = physical == null ? null : physical.subtract(systemQty);
    }

    public Long getId() { return id; }
    public Long getCountId() { return countId; }
    public Long getInventoryId() { return inventoryId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public BigDecimal getSystemQty() { return systemQty; }
    public BigDecimal getPhysicalQty() { return physicalQty; }
    public BigDecimal getVariance() { return variance; }
    public boolean isApplied() { return applied; }
    public void markApplied() { this.applied = true; }
}
