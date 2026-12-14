package com.farmers2customers.inventory.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Deduped inventory operations alert (low stock, expiry, depletion, restock). */
@Entity
@Table(name = "inventory_alerts")
public class InventoryAlert {

    public static final String OPEN = "OPEN";
    public static final String ACKED = "ACKED";
    public static final String RESOLVED = "RESOLVED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false) private Long storeId;
    @Column(name = "product_id") private Long productId;
    @Column(name = "variant_id") private Long variantId;
    @Column(nullable = false, length = 40) private String kind;
    @Column(name = "dedupe_key", nullable = false, length = 160, unique = true) private String dedupeKey;
    @Column(nullable = false, length = 20) private String status = OPEN;
    @Column(columnDefinition = "JSON") private String detail;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "resolved_at") private Instant resolvedAt;
    @Column(name = "resolved_by") private Long resolvedBy;

    protected InventoryAlert() {}

    public static InventoryAlert of(Long storeId, Long productId, Long variantId, String kind,
                                     String dedupeKey, String detail) {
        InventoryAlert a = new InventoryAlert();
        a.storeId = storeId; a.productId = productId; a.variantId = variantId;
        a.kind = kind; a.dedupeKey = dedupeKey; a.detail = detail;
        return a;
    }

    public void resolve(Long userId) {
        this.status = RESOLVED; this.resolvedAt = Instant.now(); this.resolvedBy = userId;
    }
    /** Re-arms a resolved alert for a new episode (e.g. stock dropped again). */
    public void reopen() {
        this.status = OPEN; this.resolvedAt = null; this.resolvedBy = null;
    }
    public void ack() { if (OPEN.equals(status)) this.status = ACKED; }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public String getKind() { return kind; }
    public String getDedupeKey() { return dedupeKey; }
    public String getStatus() { return status; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
}
