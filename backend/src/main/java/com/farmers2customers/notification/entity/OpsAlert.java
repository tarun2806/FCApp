package com.farmers2customers.notification.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Generic ops alert work queue — platform health signals (OTP provider
 * degradation, push delivery degradation, ...). Same OPEN -> ACKED ->
 * RESOLVED lifecycle as finance_alerts; dedupe_key gives exactly-once
 * raising across scheduler retries.
 */
@Entity
@Table(name = "ops_alerts")
public class OpsAlert {

    public static final String KIND_OTP_SEND_DEGRADED = "OTP_SEND_DEGRADED";
    public static final String KIND_PUSH_DELIVERY_DEGRADED = "PUSH_DELIVERY_DEGRADED";
    public static final String KIND_SUPPORT_FIRST_RESPONSE_BREACHED = "SUPPORT_FIRST_RESPONSE_BREACHED";
    public static final String KIND_SUPPORT_RESOLUTION_BREACHED = "SUPPORT_RESOLUTION_BREACHED";
    public static final String KIND_OUTLET_REPORT_FAILED = "OUTLET_REPORT_FAILED";
    public static final String KIND_OUTBOX_DEAD_LETTERED = "OUTBOX_DEAD_LETTERED";
    public static final String KIND_OUTBOX_BACKLOG = "OUTBOX_BACKLOG";
    public static final String KIND_HEARTBEAT_STALE = "HEARTBEAT_STALE";
    public static final String KIND_SERVICEABILITY_EXCEPTION = "SERVICEABILITY_EXCEPTION";
    public static final String KIND_DUPLICATE_ORDER_SUSPECTED = "DUPLICATE_ORDER_SUSPECTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String kind;

    @Column(name = "dedupe_key", nullable = false, unique = true, length = 160)
    private String dedupeKey;

    @Column(length = 1000)
    private String detail;

    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    @Column(name = "acknowledged_by")
    private Long acknowledgedBy;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @jakarta.persistence.Version
    private Long version;

    protected OpsAlert() {}

    public static OpsAlert of(String kind, String dedupeKey, String detail) {
        OpsAlert a = new OpsAlert();
        a.kind = kind;
        a.dedupeKey = dedupeKey;
        a.detail = detail == null ? null : detail.substring(0, Math.min(detail.length(), 1000));
        return a;
    }

    public Long getId() { return id; }
    public String getKind() { return kind; }
    public String getDedupeKey() { return dedupeKey; }
    public String getDetail() { return detail; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; updatedAt = Instant.now(); }
    public Long getAcknowledgedBy() { return acknowledgedBy; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public Long getResolvedBy() { return resolvedBy; }
    public Instant getResolvedAt() { return resolvedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public void setAcknowledgedBy(Long v) { acknowledgedBy = v; }
    public void setAcknowledgedAt(Instant v) { acknowledgedAt = v; }
    public void setResolvedBy(Long v) { resolvedBy = v; }
    public void setResolvedAt(Instant v) { resolvedAt = v; }
}
