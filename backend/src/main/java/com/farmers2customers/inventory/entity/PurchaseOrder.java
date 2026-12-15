package com.farmers2customers.inventory.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * Supplier replenishment order (OPS-49). Lifecycle:
 * DRAFT -> PENDING_APPROVAL -> APPROVED -> PARTIALLY_RECEIVED -> RECEIVED,
 * with REJECTED / CANCELLED exits. Approval and stock receipt are always
 * backend-recorded; receipt adjusts stock through InventoryService.adjust.
 */
@Entity
@Table(name = "purchase_orders")
public class PurchaseOrder {

    public static final String DRAFT = "DRAFT";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String PARTIALLY_RECEIVED = "PARTIALLY_RECEIVED";
    public static final String RECEIVED = "RECEIVED";
    public static final String CANCELLED = "CANCELLED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "supplier_name", nullable = false, length = 160)
    private String supplierName;

    @Column(nullable = false, length = 20)
    private String status = DRAFT;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "rejected_by")
    private Long rejectedBy;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

    @Column(name = "rejection_note", length = 300)
    private String rejectionNote;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @jakarta.persistence.Version
    private Long version;

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<PurchaseOrderItem> items = new ArrayList<>();

    protected PurchaseOrder() {}

    public static PurchaseOrder of(Long storeId, String supplierName, String notes, Long userId) {
        PurchaseOrder po = new PurchaseOrder();
        po.storeId = storeId;
        po.supplierName = supplierName;
        po.notes = notes;
        po.createdBy = userId;
        return po;
    }

    public void addItem(Long productId, Long variantId, BigDecimal qty, BigDecimal unitCost) {
        items.add(PurchaseOrderItem.of(this, productId, variantId, qty, unitCost));
    }

    public void submit() {
        if (!DRAFT.equals(status)) {
            throw new IllegalStateException("Only DRAFT purchase orders can be submitted (current: " + status + ")");
        }
        if (items.isEmpty()) {
            throw new IllegalStateException("Purchase order has no items");
        }
        status = PENDING_APPROVAL;
        touch();
    }

    public void approve(Long userId) {
        if (!PENDING_APPROVAL.equals(status)) {
            throw new IllegalStateException("Only PENDING_APPROVAL purchase orders can be approved (current: " + status + ")");
        }
        status = APPROVED;
        approvedBy = userId;
        approvedAt = Instant.now();
        touch();
    }

    public void reject(Long userId, String note) {
        if (!PENDING_APPROVAL.equals(status)) {
            throw new IllegalStateException("Only PENDING_APPROVAL purchase orders can be rejected (current: " + status + ")");
        }
        status = REJECTED;
        rejectedBy = userId;
        rejectedAt = Instant.now();
        rejectionNote = note;
        touch();
    }

    public void cancel() {
        if (RECEIVED.equals(status) || PARTIALLY_RECEIVED.equals(status)) {
            throw new IllegalStateException("Received purchase orders cannot be cancelled");
        }
        status = CANCELLED;
        touch();
    }

    /** Marks receipt progress after item quantities were updated. */
    public void refreshReceiptStatus() {
        boolean anyReceived = items.stream().anyMatch(i -> i.getQuantityReceived().signum() > 0);
        boolean allReceived = items.stream().allMatch(PurchaseOrderItem::isFullyReceived);
        if (allReceived && anyReceived) {
            status = RECEIVED;
            receivedAt = Instant.now();
        } else if (anyReceived && (APPROVED.equals(status) || PARTIALLY_RECEIVED.equals(status))) {
            status = PARTIALLY_RECEIVED;
        }
        touch();
    }

    private void touch() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public String getSupplierName() { return supplierName; }
    public String getStatus() { return status; }
    public String getNotes() { return notes; }
    public Long getCreatedBy() { return createdBy; }
    public Long getApprovedBy() { return approvedBy; }
    public Instant getApprovedAt() { return approvedAt; }
    public Long getRejectedBy() { return rejectedBy; }
    public Instant getRejectedAt() { return rejectedAt; }
    public String getRejectionNote() { return rejectionNote; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }
    public List<PurchaseOrderItem> getItems() { return items; }
}
