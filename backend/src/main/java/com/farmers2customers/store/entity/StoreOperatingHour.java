package com.farmers2customers.store.entity;

import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "store_operating_hours")
public class StoreOperatingHour {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "day_of_week", nullable = false)
    private byte dayOfWeek;

    @Column(name = "open_time", nullable = false)
    private LocalTime openTime;

    @Column(name = "close_time", nullable = false)
    private LocalTime closeTime;

    @Column(name = "is_closed", nullable = false)
    private boolean closed = false;

    protected StoreOperatingHour() {}

    public static StoreOperatingHour of(Long storeId, int dayOfWeek, LocalTime open, LocalTime close, boolean closed) {
        StoreOperatingHour h = new StoreOperatingHour();
        h.storeId = storeId;
        h.dayOfWeek = (byte) dayOfWeek;
        h.openTime = open;
        h.closeTime = close;
        h.closed = closed;
        return h;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public byte getDayOfWeek() { return dayOfWeek; }
    public LocalTime getOpenTime() { return openTime; }
    public LocalTime getCloseTime() { return closeTime; }
    public boolean isClosed() { return closed; }
}
