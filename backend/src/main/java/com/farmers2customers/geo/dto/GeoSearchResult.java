package com.farmers2customers.geo.dto;

import java.math.BigDecimal;

/**
 * One address suggestion. Coordinates are lat-first (API convention);
 * providers converting GeoJSON must map [lng, lat] → latitude/longitude
 * explicitly. {@code resolved=false} on a reverse result means the provider
 * could not attach a usable address text — callers may still use the
 * coordinates (subject to their own validation rules).
 */
public record GeoSearchResult(
        String id,
        String label,
        String locality,
        String city,
        String state,
        String pincode,
        BigDecimal latitude,
        BigDecimal longitude) {
}
