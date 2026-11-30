package com.farmers2customers.payment.entity;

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
@Table(name = "refunds")
public class Refund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payment_id", nullable = false)
    private Long paymentId;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(length = 255)
    private String reason;

    @Column(nullable = false, length = 20)
    private String status = "REQUESTED";

    @Column(length = 20)
    private String channel;

    @Column(name = "provider_refund_id", length = 100)
    private String providerRefundId;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "idempotency_key", unique = true, length = 100)
    private String idempotencyKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Refund() {}

    public static Refund of(Long paymentId, Long orderId, BigDecimal amount, String reason,
                            String channel, String idempotencyKey, Long createdBy) {
        Refund r = new Refund();
        r.paymentId = paymentId;
        r.orderId = orderId;
        r.amount = amount;
        r.reason = reason;
        r.channel = channel;
        r.idempotencyKey = idempotencyKey;
        r.createdBy = createdBy;
        return r;
    }

    public Long getId() { return id; }
    public Long getPaymentId() { return paymentId; }
    public Long getOrderId() { return orderId; }
    public BigDecimal getAmount() { return amount; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public String getChannel() { return channel; }
    public String getProviderRefundId() { return providerRefundId; }
    public void setProviderRefundId(String v) { providerRefundId = v; }
    public Instant getProcessedAt() { return processedAt; }
    public void setProcessedAt(Instant v) { processedAt = v; }
    public Long getCreatedBy() { return createdBy; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
}
