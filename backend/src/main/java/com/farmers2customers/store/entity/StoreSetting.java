package com.farmers2customers.store.entity;

import java.time.Instant;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Key/value settings. store_id NULL is the global scope; a store_id scopes the
 * key to one outlet (uk_store_settings on COALESCE(store_id,0)+key).
 */
@Entity
@Table(name = "store_settings")
public class StoreSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id")
    private Long storeId;

    @Column(name = "setting_key", nullable = false, length = 100)
    private String settingKey;

    @Column(name = "setting_value", nullable = false, length = 500)
    private String settingValue;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StoreSetting() {}

    public static StoreSetting of(Long storeId, String settingKey, String settingValue) {
        StoreSetting s = new StoreSetting();
        s.storeId = storeId;
        s.settingKey = settingKey;
        s.settingValue = settingValue;
        return s;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public String getSettingKey() { return settingKey; }
    public String getSettingValue() { return settingValue; }
    public void setSettingValue(String v) { settingValue = v; }
    public Instant getUpdatedAt() { return updatedAt; }
}
