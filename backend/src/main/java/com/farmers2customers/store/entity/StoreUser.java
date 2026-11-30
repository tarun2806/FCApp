package com.farmers2customers.store.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Outlet↔staff membership (composite PK store_id+user_id). */
@Entity
@Table(name = "store_users")
@IdClass(StoreUserId.class)
public class StoreUser {

    @Id
    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "is_primary", nullable = false)
    private boolean primary = false;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public StoreUser() {}

    public StoreUser(Long storeId, Long userId, boolean primary) {
        this.storeId = storeId;
        this.userId = userId;
        this.primary = primary;
    }

    public Long getStoreId() { return storeId; }
    public Long getUserId() { return userId; }
    public boolean isPrimary() { return primary; }
    public Instant getCreatedAt() { return createdAt; }
}
