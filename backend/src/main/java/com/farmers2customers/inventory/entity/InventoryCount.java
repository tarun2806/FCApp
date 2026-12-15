package com.farmers2customers.inventory.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Physical-count session header (INV-19). */
@Entity
@Table(name = "inventory_counts")
public class InventoryCount {

    public static final String OPEN = "OPEN";
    public static final String REVIEWED = "REVIEWED";
    public static final String APPLIED = "APPLIED";
    public static final String CANCELLED = "CANCELLED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false) private Long storeId;
    @Column(nullable = false, length = 20) private String status = OPEN;
    @Column(length = 500) private String notes;
    @Column(name = "created_by", nullable = false) private Long createdBy;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "applied_at") private Instant appliedAt;
    @Column(name = "applied_by") private Long appliedBy;

    protected InventoryCount() {}

    public static InventoryCount of(Long storeId, String notes, Long createdBy) {
        InventoryCount c = new InventoryCount();
        c.storeId = storeId; c.notes = notes; c.createdBy = createdBy;
        return c;
    }

    public void markReviewed() { if (OPEN.equals(status)) this.status = REVIEWED; }
    public void markApplied(Long userId) {
        this.status = APPLIED; this.appliedAt = Instant.now(); this.appliedBy = userId;
    }
    public void cancel() { if (!APPLIED.equals(status)) this.status = CANCELLED; }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public String getStatus() { return status; }
    public String getNotes() { return notes; }
    public Long getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
