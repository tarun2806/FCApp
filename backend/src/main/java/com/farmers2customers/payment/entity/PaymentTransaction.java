package com.farmers2customers.payment.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Append-only ledger entry for a payment (CHARGE / REFUND / …). */
@Entity
@Table(name = "payment_transactions")
public class PaymentTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Column(name = "transaction_type", nullable = false, length = 20)
    private String transactionType;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "provider_ref", length = 100)
    private String providerRef;

    @Column(name = "raw_payload", columnDefinition = "JSON")
    private String rawPayload;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PaymentTransaction() {}

    public static PaymentTransaction of(Long paymentId, String transactionType, BigDecimal amount,
                                        String status, String providerRef, String rawPayload) {
        PaymentTransaction t = new PaymentTransaction();
        t.paymentId = paymentId;
        t.transactionType = transactionType;
        t.amount = amount;
        t.status = status;
        t.providerRef = providerRef;
        t.rawPayload = rawPayload;
        return t;
    }

    public Long getId() { return id; }
    public Long getPaymentId() { return paymentId; }
    public String getTransactionType() { return transactionType; }
    public BigDecimal getAmount() { return amount; }
    public String getStatus() { return status; }
    public String getProviderRef() { return providerRef; }
    public String getRawPayload() { return rawPayload; }
    public Instant getCreatedAt() { return createdAt; }
}
