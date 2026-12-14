package com.farmers2customers.payment.entity;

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
 * Durable finance work-queue alert (PAY-35/PAY-38). The unique dedupe_key is
 * the idempotency key — sweeps and retries cannot double-raise. Rows move
 * OPEN -> ACKED -> RESOLVED under finance-staff action.
 */
@Entity
@Table(name = "finance_alerts")
public class FinanceAlert {

    public static final String KIND_REFUND_STUCK = "REFUND_STUCK";
    public static final String KIND_REFUND_REQUIRED = "REFUND_REQUIRED";
    public static final String KIND_LARGE_REFUND = "LARGE_REFUND";
    public static final String KIND_REFUND_VELOCITY = "REFUND_VELOCITY";
    public static final String KIND_PAYMENT_FAILURE_BURST = "PAYMENT_FAILURE_BURST";
    public static final String KIND_VOLUME_SPIKE = "VOLUME_SPIKE";
    public static final String KIND_DUPLICATE_CAPTURE = "DUPLICATE_CAPTURE";
    public static final String KIND_COD_SHORTAGE = "COD_SHORTAGE";
    public static final String KIND_SETTLEMENT_DISCREPANCY = "SETTLEMENT_DISCREPANCY";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String kind;

    @Column(name = "dedupe_key", nullable = false, unique = true, length = 160)
    private String dedupeKey;

    @Column(name = "ref_type", length = 30)
    private String refType;

    @Column(name = "ref_id", length = 60)
    private String refId;

    @Column(name = "store_id")
    private Long storeId;

    @Column(length = 1000)
    private String detail;

    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    @Column(name = "acknowledged_by")
    private Long acknowledgedBy;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected FinanceAlert() {}

    public static FinanceAlert of(String kind, String dedupeKey, String refType, String refId,
                                  Long storeId, String detail) {
        FinanceAlert a = new FinanceAlert();
        a.kind = kind;
        a.dedupeKey = dedupeKey;
        a.refType = refType;
        a.refId = refId;
        a.storeId = storeId;
        a.detail = detail;
        return a;
    }

    public Long getId() { return id; }
    public String getKind() { return kind; }
    public String getDedupeKey() { return dedupeKey; }
    public String getRefType() { return refType; }
    public String getRefId() { return refId; }
    public Long getStoreId() { return storeId; }
    public String getDetail() { return detail; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public Long getAcknowledgedBy() { return acknowledgedBy; }
    public void setAcknowledgedBy(Long v) { acknowledgedBy = v; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant v) { acknowledgedAt = v; }
    public Long getResolvedBy() { return resolvedBy; }
    public void setResolvedBy(Long v) { resolvedBy = v; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant v) { resolvedAt = v; }
    public Instant getCreatedAt() { return createdAt; }
}
