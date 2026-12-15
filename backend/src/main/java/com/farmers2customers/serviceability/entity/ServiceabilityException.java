package com.farmers2customers.serviceability.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * ORD-08: a customer-reported (or checkout-captured) case where an address
 * was rejected as unserviceable. Ops triages OPEN rows; resolution is
 * backend-recorded. Dedupe is service-level: one OPEN row per
 * (user, address, store).
 */
@Entity
@Table(name = "serviceability_exceptions")
public class ServiceabilityException {

    public static final String OPEN = "OPEN";
    public static final String RESOLVED = "RESOLVED";
    public static final String DECLINED = "DECLINED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "address_id", nullable = false)
    private Long addressId;

    @Column(name = "store_id")
    private Long storeId;

    @Column(length = 10)
    private String pincode;

    @Column(nullable = false, length = 20)
    private String status = OPEN;

    @Column(name = "resolution_note", length = 500)
    private String resolutionNote;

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

    protected ServiceabilityException() {}

    public static ServiceabilityException of(Long userId, Long addressId, Long storeId, String pincode) {
        ServiceabilityException e = new ServiceabilityException();
        e.userId = userId;
        e.addressId = addressId;
        e.storeId = storeId;
        e.pincode = pincode;
        return e;
    }

    public void resolve(Long userId, String note) {
        requireOpen();
        status = RESOLVED;
        close(userId, note);
    }

    public void decline(Long userId, String note) {
        requireOpen();
        status = DECLINED;
        close(userId, note);
    }

    private void requireOpen() {
        if (!OPEN.equals(status)) {
            throw new IllegalStateException("Exception is " + status);
        }
    }

    private void close(Long userId, String note) {
        resolvedBy = userId;
        resolvedAt = Instant.now();
        resolutionNote = note;
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getAddressId() { return addressId; }
    public Long getStoreId() { return storeId; }
    public String getPincode() { return pincode; }
    public String getStatus() { return status; }
    public String getResolutionNote() { return resolutionNote; }
    public Long getResolvedBy() { return resolvedBy; }
    public Instant getResolvedAt() { return resolvedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }
}
