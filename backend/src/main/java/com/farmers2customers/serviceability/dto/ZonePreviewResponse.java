package com.farmers2customers.serviceability.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Admin "test point" preview across ALL outlets. Uses the same coverage,
 * operating-status and ranking logic as customer store discovery — zone
 * priority only orders matching zones within each outlet, never outlets.
 */
public record ZonePreviewResponse(
        BigDecimal latitude,
        BigDecimal longitude,
        List<OutletCoverage> outlets,
        Long selectedStoreId,
        String message) {

    public record OutletCoverage(
            Long storeId,
            String storeName,
            String storeStatus,
            boolean acceptsOrders,
            BigDecimal distanceKm,
            boolean covered,
            Boolean openNow,
            String unavailableReason,
            boolean selected,
            List<ZoneMatch> matchingZones) {}

    /** An active zone of this outlet containing the point, in priority order. */
    public record ZoneMatch(Long zoneId, String name, int priority, boolean credited) {}
}
