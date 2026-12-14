package com.farmers2customers.payment.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One settled payment inside an imported gateway settlement batch
 * (PAY-37). match_status: MATCHED | AMOUNT_MISMATCH | UNMATCHED.
 */
@Entity
@Table(name = "settlement_lines")
public class SettlementLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private SettlementBatch batch;

    @Column(name = "provider_payment_id", nullable = false, length = 100)
    private String providerPaymentId;

    @Column(name = "payment_id")
    private Long paymentId;

    @Column(name = "gross_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal grossAmount;

    @Column(name = "fee_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal feeAmount = BigDecimal.ZERO;

    @Column(name = "net_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal netAmount;

    @Column(name = "settled_at")
    private Instant settledAt;

    @Column(name = "match_status", nullable = false, length = 20)
    private String matchStatus = "UNMATCHED";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SettlementLine() {}

    public static SettlementLine of(String providerPaymentId, BigDecimal grossAmount,
                                    BigDecimal feeAmount, BigDecimal netAmount, Instant settledAt) {
        SettlementLine l = new SettlementLine();
        l.providerPaymentId = providerPaymentId;
        l.grossAmount = grossAmount;
        l.feeAmount = feeAmount == null ? BigDecimal.ZERO : feeAmount;
        l.netAmount = netAmount;
        l.settledAt = settledAt;
        return l;
    }

    public void setBatch(SettlementBatch b) { batch = b; }
    public void setPaymentId(Long v) { paymentId = v; }
    public void setMatchStatus(String v) { matchStatus = v; }

    public Long getId() { return id; }
    public SettlementBatch getBatch() { return batch; }
    public String getProviderPaymentId() { return providerPaymentId; }
    public Long getPaymentId() { return paymentId; }
    public BigDecimal getGrossAmount() { return grossAmount; }
    public BigDecimal getFeeAmount() { return feeAmount; }
    public BigDecimal getNetAmount() { return netAmount; }
    public Instant getSettledAt() { return settledAt; }
    public String getMatchStatus() { return matchStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
