package com.farmers2customers.notification.entity;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Registered device for push delivery. The {@code (user_id, platform, token)}
 *  triple is unique; deactivated tokens are kept for audit and re-activation. */
@Entity
@Table(name = "device_tokens")
public class DeviceToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 10)
    private String platform;

    @Column(nullable = false, length = 500)
    private String token;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "failure_count", nullable = false)
    private int failureCount = 0;

    @Column(name = "last_failure_at")
    private Instant lastFailureAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DeviceToken() {}

    private DeviceToken(Long userId, String platform, String token) {
        this.userId = userId;
        this.platform = platform;
        this.token = token;
    }

    public static DeviceToken of(Long userId, String platform, String token) {
        return new DeviceToken(userId, platform, token);
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getPlatform() { return platform; }
    public String getToken() { return token; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public int getFailureCount() { return failureCount; }
    public void setFailureCount(int v) { failureCount = v; }
    public Instant getLastFailureAt() { return lastFailureAt; }
    public void setLastFailureAt(Instant v) { lastFailureAt = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
