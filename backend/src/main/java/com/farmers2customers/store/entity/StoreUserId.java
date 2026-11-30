package com.farmers2customers.store.entity;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class StoreUserId implements Serializable {

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    protected StoreUserId() {}

    public StoreUserId(Long storeId, Long userId) {
        this.storeId = storeId;
        this.userId = userId;
    }

    public Long getStoreId() { return storeId; }
    public Long getUserId() { return userId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof StoreUserId other)) return false;
        return Objects.equals(storeId, other.storeId) && Objects.equals(userId, other.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(storeId, userId);
    }
}
