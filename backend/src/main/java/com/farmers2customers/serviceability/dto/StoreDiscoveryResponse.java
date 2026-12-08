package com.farmers2customers.serviceability.dto;

import java.math.BigDecimal;
import java.util.List;

public record StoreDiscoveryResponse(
        boolean serviceable,
        Location location,
        List<Outlet> outlets,
        Long recommendedStoreId,
        List<UnavailableOutlet> unavailableOutlets) {

    public record Location(BigDecimal latitude, BigDecimal longitude, String resolvedAddress) {}

    /** Nearby outlets that exist but cannot currently accept orders. */
    public record UnavailableOutlet(
            Long storeId,
            String code,
            String name,
            String area,
            BigDecimal distanceKm,
            String reason) {}

    public record Outlet(
            Long storeId,
            String code,
            String name,
            String area,
            BigDecimal distanceKm,
            Integer etaMinutes,
            BigDecimal deliveryFee,
            Boolean openNow,
            int rank,
            boolean recommended,
            List<String> reasons) {}
}
