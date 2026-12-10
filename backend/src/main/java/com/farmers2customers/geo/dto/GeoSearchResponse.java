package com.farmers2customers.geo.dto;

import java.util.List;

/** Response for GET /api/v1/geo/search. */
public record GeoSearchResponse(String query, List<GeoSearchResult> results) {
}
