package com.farmers2customers.store.dto;

import java.util.List;
import java.util.Map;

/** Outlet operating hours + holidays + delivery slots + settings map. */
public record HoursConfigDto(
        List<HourEntry> hours,
        List<HolidayEntry> holidays,
        List<SlotEntry> slots,
        Map<String, String> settings) {

    public record HourEntry(int dayOfWeek, String openTime, String closeTime, boolean closed) {}

    public record HolidayEntry(String date, String reason) {}

    public record SlotEntry(String name, String startTime, String endTime, boolean active,
                            Integer capacity) {}
}
