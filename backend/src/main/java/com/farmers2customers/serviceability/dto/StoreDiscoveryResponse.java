package com.farmers2customers.serviceability.dto;

import java.math.BigDecimal;
import java.util.List;

public record StoreDiscoveryResponse(
        boolean serviceable,
        /**
         * Machine-readable coverage/availability state for the customer UI:
         * DELIVERABLE — an eligible outlet serves the location;
         * STORE_OFFLINE — outlets cover the location but none can take orders;
         * NOT_DELIVERABLE — no outlet covers the location at all.
         * (A technical/check failure never reaches this field — it surfaces
         * as an API error the client renders separately.)
         */
        String status,
        /** Stable reason code: NO_COVERAGE, or the first blocked outlet's
         *  reasonCode (OUTLET_INACTIVE | OUTLET_NOT_ACCEPTING_ORDERS |
         *  OUTLET_CLOSED). Null when DELIVERABLE. */
        String statusReason,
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
            String reason,
            /** Stable machine code: OUTLET_INACTIVE | OUTLET_NOT_ACCEPTING_ORDERS | OUTLET_CLOSED. */
            String reasonCode) {}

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
