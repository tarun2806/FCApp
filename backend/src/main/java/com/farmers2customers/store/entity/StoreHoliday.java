package com.farmers2customers.store.entity;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "store_holidays")
public class StoreHoliday {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "holiday_date", nullable = false)
    private LocalDate holidayDate;

    @Column(length = 150)
    private String reason;

    protected StoreHoliday() {}

    public static StoreHoliday of(Long storeId, LocalDate holidayDate, String reason) {
        StoreHoliday h = new StoreHoliday();
        h.storeId = storeId;
        h.holidayDate = holidayDate;
        h.reason = reason;
        return h;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public LocalDate getHolidayDate() { return holidayDate; }
    public String getReason() { return reason; }
}
