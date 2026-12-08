package com.farmers2customers.store.dto;

/** Result of testing a coordinate against an outlet's delivery zones. */
public record ZoneCheckResponse(
        boolean inside,
        Long zoneId,
        String zoneName,
        Integer zonePriority,
        String outletName,
        String outletStatus,
        Boolean acceptsOrders,
        String reason) {}
