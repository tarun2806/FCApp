package com.farmers2customers.notification.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * OPS-50: heartbeat reported by an external job (DB backup, cert renewal,
 * off-site sync, ...). The ops-monitoring sweep raises an alert when an
 * expected heartbeat is missing or stale.
 */
@Entity
@Table(name = "ops_heartbeats")
public class OpsHeartbeat {

    @Id
    @Column(length = 60)
    private String name;

    @Column(name = "last_success_at")
    private Instant lastSuccessAt;

    @Column(length = 300)
    private String detail;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected OpsHeartbeat() {}

    public static OpsHeartbeat of(String name, String detail) {
        OpsHeartbeat h = new OpsHeartbeat();
        h.name = name;
        h.detail = detail;
        h.lastSuccessAt = Instant.now();
        return h;
    }

    public void reportSuccess(String detail) {
        this.detail = detail;
        this.lastSuccessAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public String getName() { return name; }
    public Instant getLastSuccessAt() { return lastSuccessAt; }
    public String getDetail() { return detail; }
    public Instant getUpdatedAt() { return updatedAt; }
}
