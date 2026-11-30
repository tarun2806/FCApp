package com.farmers2customers.delivery.entity;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Append-only timeline of delivery booking events (bookings, webhooks, GPS pings). */
@Entity
@Table(name = "delivery_events")
public class DeliveryEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id", nullable = false)
    private Long bookingId;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(length = 30)
    private String status;

    @Column(name = "location_lat", precision = 10, scale = 7)
    private BigDecimal locationLat;

    @Column(name = "location_lng", precision = 10, scale = 7)
    private BigDecimal locationLng;

    @Column(length = 255)
    private String note;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DeliveryEvent() {}

    public static DeliveryEvent of(Long bookingId, String eventType, String status, String note) {
        return of(bookingId, eventType, status, null, null, note);
    }

    public static DeliveryEvent of(Long bookingId, String eventType, String status,
                                   BigDecimal locationLat, BigDecimal locationLng, String note) {
        DeliveryEvent e = new DeliveryEvent();
        e.bookingId = bookingId;
        e.eventType = eventType;
        e.status = status;
        e.locationLat = locationLat;
        e.locationLng = locationLng;
        e.note = note;
        e.occurredAt = Instant.now();
        return e;
    }

    public Long getId() { return id; }
    public Long getBookingId() { return bookingId; }
    public String getEventType() { return eventType; }
    public String getStatus() { return status; }
    public BigDecimal getLocationLat() { return locationLat; }
    public BigDecimal getLocationLng() { return locationLng; }
    public String getNote() { return note; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getCreatedAt() { return createdAt; }
}
