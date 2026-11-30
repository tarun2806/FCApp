package com.farmers2customers.cart.entity;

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
 * Cart migration state machine: PREVIEWED -> CONFIRMED | CANCELLED | EXPIRED.
 * One open migration per cart (uk_migration_cart).
 */
@Entity
@Table(name = "cart_migrations")
public class CartMigration {

    public enum Status { PREVIEWED, CONFIRMED, CANCELLED, EXPIRED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cart_id", nullable = false, unique = true)
    private Long cartId;

    @Column(name = "from_store_id")
    private Long fromStoreId;

    @Column(name = "to_store_id")
    private Long toStoreId;

    @Column(nullable = false, length = 20)
    private String status = Status.PREVIEWED.name();

    @Column(name = "preview_token", nullable = false, unique = true, length = 36)
    private String previewToken;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected CartMigration() {}

    public static CartMigration preview(Long cartId, Long fromStoreId, Long toStoreId,
                                        String previewToken, Instant expiresAt) {
        CartMigration m = new CartMigration();
        m.cartId = cartId;
        m.fromStoreId = fromStoreId;
        m.toStoreId = toStoreId;
        m.previewToken = previewToken;
        m.expiresAt = expiresAt;
        return m;
    }

    public Long getId() { return id; }
    public Long getCartId() { return cartId; }
    public Long getFromStoreId() { return fromStoreId; }
    public Long getToStoreId() { return toStoreId; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public String getPreviewToken() { return previewToken; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(Instant v) { confirmedAt = v; }
    public Instant getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(Instant v) { cancelledAt = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
