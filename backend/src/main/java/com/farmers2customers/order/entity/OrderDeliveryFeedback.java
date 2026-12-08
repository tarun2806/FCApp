package com.farmers2customers.order.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Post-delivery feedback record — one row per delivered order (unique
 * {@code orderId} prevents duplicate feedback emails). {@code tokenHash} backs
 * the secure expiring feedback link; only the hash is stored. {@code status}
 * tracks the email lifecycle: PENDING → SENT/FAILED, or SKIPPED when the
 * customer has no verified email or opted out of delivery updates.
 */
@Entity
@Table(name = "order_delivery_feedback")
public class OrderDeliveryFeedback {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_SKIPPED = "SKIPPED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false, unique = true)
    private Long orderId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "token_hash", nullable = false, length = 64, unique = true)
    private String tokenHash;

    @Column(nullable = false, length = 20)
    private String status = STATUS_PENDING;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column
    private Integer rating;

    @Column(columnDefinition = "text")
    private String comment;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected OrderDeliveryFeedback() {}

    public OrderDeliveryFeedback(Long orderId, Long userId, String tokenHash, Instant expiresAt) {
        this.orderId = orderId;
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public Long getUserId() { return userId; }
    public String getTokenHash() { return tokenHash; }
    public String getStatus() { return status; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getSentAt() { return sentAt; }
    public Instant getUsedAt() { return usedAt; }
    public Integer getRating() { return rating; }
    public String getComment() { return comment; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void markSent() {
        this.status = STATUS_SENT;
        this.sentAt = Instant.now();
        this.lastError = null;
    }

    public void markFailed(String error) {
        this.status = STATUS_FAILED;
        this.lastError = error == null ? null
                : (error.length() > 500 ? error.substring(0, 500) : error);
    }

    public void markSkipped() { this.status = STATUS_SKIPPED; }

    public void submitFeedback(int rating, String comment) {
        this.rating = rating;
        this.comment = comment;
        this.usedAt = Instant.now();
    }

    public boolean isLinkUsable(Instant now) {
        return usedAt == null && expiresAt.isAfter(now);
    }
}
