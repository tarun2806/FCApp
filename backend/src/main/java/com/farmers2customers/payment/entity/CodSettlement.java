package com.farmers2customers.payment.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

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
 * COD collection settlement (PAY-36): one row per (store, settlement day).
 * expected_amount = gross COD captured on deliveries that day; collected is
 * the amount finance records as remitted; variance = collected - expected
 * (negative = shortage).
 */
@Entity
@Table(name = "cod_settlements")
public class CodSettlement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "period_date", nullable = false)
    private LocalDate periodDate;

    @Column(name = "expected_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal expectedAmount = BigDecimal.ZERO;

    @Column(name = "refunded_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal refundedAmount = BigDecimal.ZERO;

    @Column(name = "collected_amount", precision = 12, scale = 2)
    private BigDecimal collectedAmount;

    @Column(name = "variance_amount", precision = 12, scale = 2)
    private BigDecimal varianceAmount;

    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    @Column(length = 500)
    private String note;

    @Column(name = "settled_by")
    private Long settledBy;

    @Column(name = "settled_at")
    private Instant settledAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected CodSettlement() {}

    public static CodSettlement of(Long storeId, LocalDate periodDate) {
        CodSettlement s = new CodSettlement();
        s.storeId = storeId;
        s.periodDate = periodDate;
        return s;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public LocalDate getPeriodDate() { return periodDate; }
    public BigDecimal getExpectedAmount() { return expectedAmount; }
    public void setExpectedAmount(BigDecimal v) { expectedAmount = v; }
    public BigDecimal getRefundedAmount() { return refundedAmount; }
    public void setRefundedAmount(BigDecimal v) { refundedAmount = v; }
    public BigDecimal getCollectedAmount() { return collectedAmount; }
    public void setCollectedAmount(BigDecimal v) { collectedAmount = v; }
    public BigDecimal getVarianceAmount() { return varianceAmount; }
    public void setVarianceAmount(BigDecimal v) { varianceAmount = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public String getNote() { return note; }
    public void setNote(String v) { note = v; }
    public Long getSettledBy() { return settledBy; }
    public void setSettledBy(Long v) { settledBy = v; }
    public Instant getSettledAt() { return settledAt; }
    public void setSettledAt(Instant v) { settledAt = v; }
    public Instant getCreatedAt() { return createdAt; }
}
