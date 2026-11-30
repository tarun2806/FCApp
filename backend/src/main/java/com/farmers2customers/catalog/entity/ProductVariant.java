package com.farmers2customers.catalog.entity;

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

@Entity
@Table(name = "product_variants")
public class ProductVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 30)
    private String unit;

    @Column(name = "unit_quantity", precision = 12, scale = 3)
    private BigDecimal unitQuantity;

    @Column(name = "base_unit_quantity", precision = 12, scale = 3)
    private BigDecimal baseUnitQuantity;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    @Column(nullable = false, unique = true, length = 100)
    private String sku;

    @Column(columnDefinition = "JSON")
    private String attributes;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected ProductVariant() {}

    public static ProductVariant create(Long productId, String name, String sku) {
        ProductVariant v = new ProductVariant();
        v.productId = productId;
        v.name = name;
        v.sku = sku;
        return v;
    }

    public Long getId() { return id; }
    public Long getProductId() { return productId; }
    public String getName() { return name; }
    public void setName(String v) { name = v; }
    public String getUnit() { return unit; }
    public void setUnit(String v) { unit = v; }
    public BigDecimal getUnitQuantity() { return unitQuantity; }
    public void setUnitQuantity(BigDecimal v) { unitQuantity = v; }
    public BigDecimal getBaseUnitQuantity() { return baseUnitQuantity; }
    public void setBaseUnitQuantity(BigDecimal v) { baseUnitQuantity = v; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int v) { sortOrder = v; }
    public String getSku() { return sku; }
    public void setSku(String v) { sku = v; }
    public String getAttributes() { return attributes; }
    public void setAttributes(String v) { attributes = v; }
    public boolean isActive() { return active; }
    public void setActive(boolean v) { active = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
