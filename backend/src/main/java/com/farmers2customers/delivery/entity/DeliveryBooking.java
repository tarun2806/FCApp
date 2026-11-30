package com.farmers2customers.delivery.entity;

import java.math.BigDecimal;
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

/** A delivery booking for an order via a specific provider. */
@Entity
@Table(name = "delivery_bookings")
public class DeliveryBooking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "provider_id", nullable = false)
    private Long providerId;

    @Column(name = "provider_booking_id", length = 100)
    private String providerBookingId;

    @Column(nullable = false, length = 30)
    private String status = "PENDING";

    @Column(name = "pickup_store_id")
    private Long pickupStoreId;

    @Column(name = "delivery_address_snapshot", nullable = false, columnDefinition = "JSON")
    private String deliveryAddressSnapshot;

    @Column(name = "delivery_fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal deliveryFee = BigDecimal.ZERO;

    @Column(name = "eta_at")
    private Instant etaAt;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected DeliveryBooking() {}

    public static DeliveryBooking of(Long orderId, Long providerId, Long pickupStoreId,
                                     String deliveryAddressSnapshot, BigDecimal deliveryFee) {
        DeliveryBooking b = new DeliveryBooking();
        b.orderId = orderId;
        b.providerId = providerId;
        b.pickupStoreId = pickupStoreId;
        b.deliveryAddressSnapshot = deliveryAddressSnapshot;
        b.deliveryFee = deliveryFee;
        return b;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public Long getProviderId() { return providerId; }
    public String getProviderBookingId() { return providerBookingId; }
    public void setProviderBookingId(String v) { providerBookingId = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public Long getPickupStoreId() { return pickupStoreId; }
    public String getDeliveryAddressSnapshot() { return deliveryAddressSnapshot; }
    public BigDecimal getDeliveryFee() { return deliveryFee; }
    public void setDeliveryFee(BigDecimal v) { deliveryFee = v; }
    public Instant getEtaAt() { return etaAt; }
    public void setEtaAt(Instant v) { etaAt = v; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String v) { failureReason = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
