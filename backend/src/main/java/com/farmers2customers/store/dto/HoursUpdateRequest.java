package com.farmers2customers.store.dto;

import java.util.List;

import jakarta.validation.Valid;

/** PUT body for outlet hours/holidays/slots. Each section replaces the stored set. */
public record HoursUpdateRequest(
        @Valid List<HourEntry> hours,
        @Valid List<HolidayEntry> holidays,
        @Valid List<SlotEntry> slots) {

    public record HourEntry(Integer dayOfWeek, String openTime, String closeTime, Boolean closed) {}

    public record HolidayEntry(String date, String reason) {}

    public record SlotEntry(String name, String startTime, String endTime, Boolean active,
                            Integer capacity) {}
}
