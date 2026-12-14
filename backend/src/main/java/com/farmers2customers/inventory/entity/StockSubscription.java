package com.farmers2customers.inventory.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Customer back-in-stock subscription for a product/variant at an outlet. */
@Entity
@Table(name = "stock_subscriptions")
public class StockSubscription {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "store_id", nullable = false) private Long storeId;
    @Column(name = "product_id", nullable = false) private Long productId;
    @Column(name = "variant_id") private Long variantId;
    @Column(name = "last_notified_at") private Instant lastNotifiedAt;
    @Column(name = "unsubscribed_at") private Instant unsubscribedAt;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    protected StockSubscription() {}

    public static StockSubscription of(Long userId, Long storeId, Long productId, Long variantId) {
        StockSubscription s = new StockSubscription();
        s.userId = userId; s.storeId = storeId; s.productId = productId; s.variantId = variantId;
        return s;
    }

    public boolean isActive() { return unsubscribedAt == null; }
    public void unsubscribe() { this.unsubscribedAt = Instant.now(); }
    public void resubscribe() { this.unsubscribedAt = null; this.lastNotifiedAt = null; }
    public void markNotified() { this.lastNotifiedAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getStoreId() { return storeId; }
    public Long getProductId() { return productId; }
    public Long getVariantId() { return variantId; }
    public Instant getLastNotifiedAt() { return lastNotifiedAt; }
    public Instant getUnsubscribedAt() { return unsubscribedAt; }
}
