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

/** Per-line migration diff stored with a {@link CartMigration} preview. */
@Entity
@Table(name = "cart_migration_items")
public class CartMigrationItem {

    public enum Action { KEEP, REDUCE, REMOVE, UNAVAILABLE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "migration_id", nullable = false)
    private Long migrationId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "variant_id")
    private Long variantId;

    @Column(name = "old_quantity", nullable = false, precision = 12, scale = 3)
    private BigDecimal oldQuantity;

    @Column(name = "new_quantity", nullable = false, precision = 12, scale = 3)
    private BigDecimal newQuantity;

    @Column(name = "old_unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal oldUnitPrice;

    @Column(name = "new_unit_price", precision = 12, scale = 2)
    private BigDecimal newUnitPrice;

    @Column(nullable = false, length = 20)
    private String action;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CartMigrationItem() {}

    public static CartMigrationItem of(Long migrationId, Long productId, Long variantId,
                                       BigDecimal oldQuantity, BigDecimal newQuantity,
                                       BigDecimal oldUnitPrice, BigDecimal newUnitPrice,
                                       Action action) {
        CartMigrationItem i = new CartMigrationItem();
        i.migrationId = migrationId;
        i.productId = productId;
        i.variantId = variantId;
        i.oldQuantity = oldQuantity;
        i.newQuantity = newQuantity;
        i.oldUnitPrice = oldUnitPrice;
        i.newUnitPrice = newUnitPrice;
        i.action = action.name();
        return i;
    }

    public Long getId() { return id; }
    public Long getMigrationId() { return migrationId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public BigDecimal getOldQuantity() { return oldQuantity; }
    public BigDecimal getNewQuantity() { return newQuantity; }
    public BigDecimal getOldUnitPrice() { return oldUnitPrice; }
    public BigDecimal getNewUnitPrice() { return newUnitPrice; }
    public String getAction() { return action; }
    public Instant getCreatedAt() { return createdAt; }
}
