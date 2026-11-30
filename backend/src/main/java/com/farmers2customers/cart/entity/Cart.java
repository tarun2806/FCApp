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
 * One cart per user (uk_carts_user). status: ACTIVE | CHECKED_OUT | ABANDONED.
 * store_id is the browsing outlet resolved from delivery context.
 */
@Entity
@Table(name = "carts")
public class Cart {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_CHECKED_OUT = "CHECKED_OUT";
    public static final String STATUS_ABANDONED = "ABANDONED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(name = "store_id")
    private Long storeId;

    @Column(name = "address_id")
    private Long addressId;

    @Column(nullable = false, length = 20)
    private String status = STATUS_ACTIVE;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Cart() {}

    public static Cart forUser(Long userId) {
        Cart c = new Cart();
        c.userId = userId;
        return c;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getStoreId() { return storeId; }
    public void setStoreId(Long v) { storeId = v; }
    public Long getAddressId() { return addressId; }
    public void setAddressId(Long v) { addressId = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant v) { expiresAt = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
