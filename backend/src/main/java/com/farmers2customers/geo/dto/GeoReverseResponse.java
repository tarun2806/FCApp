package com.farmers2customers.geo.dto;

import java.math.BigDecimal;

/**
 * Response for GET /api/v1/geo/reverse. {@code resolved=false} means the
 * provider returned no address text for these coordinates; latitude and
 * longitude are still the requested coordinates so the client can let the
 * customer confirm a manually placed pin.
 */
public record GeoReverseResponse(
        BigDecimal latitude,
        BigDecimal longitude,
        String label,
        String locality,
        String city,
        String state,
        String pincode,
        boolean resolved) {
}
