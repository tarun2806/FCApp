package com.farmers2customers.payment.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.ArrayList;
import java.util.List;

/**
 * Imported gateway settlement batch (PAY-37): one row per provider
 * settlement report/file. UNIQUE(provider, provider_settlement_id) makes
 * re-imports idempotent.
 */
@Entity
@Table(name = "settlement_batches")
public class SettlementBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_settlement_id", nullable = false, length = 100)
    private String providerSettlementId;

    @Column(name = "period_start")
    private LocalDate periodStart;

    @Column(name = "period_end")
    private LocalDate periodEnd;

    @Column(name = "gross_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal grossAmount = BigDecimal.ZERO;

    @Column(name = "fee_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal feeAmount = BigDecimal.ZERO;

    @Column(name = "net_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal netAmount = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(nullable = false, length = 20)
    private String status = "IMPORTED";

    @Column(length = 500)
    private String note;

    @Column(name = "imported_by")
    private Long importedBy;

    @OneToMany(mappedBy = "batch", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SettlementLine> lines = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected SettlementBatch() {}

    public static SettlementBatch of(String provider, String providerSettlementId,
                                     LocalDate periodStart, LocalDate periodEnd,
                                     String currency, Long importedBy) {
        SettlementBatch b = new SettlementBatch();
        b.provider = provider;
        b.providerSettlementId = providerSettlementId;
        b.periodStart = periodStart;
        b.periodEnd = periodEnd;
        b.currency = currency == null || currency.isBlank() ? "INR" : currency;
        b.importedBy = importedBy;
        return b;
    }

    public void addLine(SettlementLine line) {
        line.setBatch(this);
        lines.add(line);
    }

    public Long getId() { return id; }
    public String getProvider() { return provider; }
    public String getProviderSettlementId() { return providerSettlementId; }
    public LocalDate getPeriodStart() { return periodStart; }
    public LocalDate getPeriodEnd() { return periodEnd; }
    public BigDecimal getGrossAmount() { return grossAmount; }
    public void setGrossAmount(BigDecimal v) { grossAmount = v; }
    public BigDecimal getFeeAmount() { return feeAmount; }
    public void setFeeAmount(BigDecimal v) { feeAmount = v; }
    public BigDecimal getNetAmount() { return netAmount; }
    public void setNetAmount(BigDecimal v) { netAmount = v; }
    public String getCurrency() { return currency; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public String getNote() { return note; }
    public void setNote(String v) { note = v; }
    public Long getImportedBy() { return importedBy; }
    public List<SettlementLine> getLines() { return lines; }
    public Instant getCreatedAt() { return createdAt; }
}
