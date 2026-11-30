package com.farmers2customers.order.entity;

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
@Table(name = "payments")
public class Payment {

    public enum Method { ONLINE, COD }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(nullable = false, length = 30)
    private String method;

    @Column(nullable = false, length = 30)
    private String status = "INITIATED";

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "provider_order_id", length = 100)
    private String providerOrderId;

    @Column(name = "provider_payment_id", length = 100)
    private String providerPaymentId;

    @Column(name = "idempotency_key", unique = true, length = 100)
    private String idempotencyKey;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "paid_at")
    private Instant paidAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Payment() {}

    public static Payment of(Long orderId, String provider, Method method, BigDecimal amount,
                             String idempotencyKey) {
        Payment p = new Payment();
        p.orderId = orderId;
        p.provider = provider;
        p.method = method.name();
        p.amount = amount;
        p.idempotencyKey = idempotencyKey;
        return p;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public String getProvider() { return provider; }
    public void setProvider(String v) { provider = v; }
    public String getMethod() { return method; }
    public void setMethod(String v) { method = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getProviderOrderId() { return providerOrderId; }
    public void setProviderOrderId(String v) { providerOrderId = v; }
    public String getProviderPaymentId() { return providerPaymentId; }
    public void setProviderPaymentId(String v) { providerPaymentId = v; }
    public Instant getPaidAt() { return paidAt; }
    public void setPaidAt(Instant v) { paidAt = v; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String v) { failureReason = v; }
    public Instant getCreatedAt() { return createdAt; }
}
