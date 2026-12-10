package com.farmers2customers.geo.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.geo.dto.GeoReverseResponse;
import com.farmers2customers.geo.dto.GeoSearchResponse;
import com.farmers2customers.geo.dto.GeoSearchResult;
import com.farmers2customers.geo.provider.GeoProviderException;
import com.farmers2customers.geo.service.GeoService;

/**
 * Public (permitAll) geocoding endpoints backing the customer location
 * experience. Browser clients call these instead of a public Nominatim
 * instance; the provider key and quota stay behind the backend.
 *
 * <p>Failure contract: provider outage → 503 SERVICE_UNAVAILABLE, provider
 * rate limit → 429 RATE_LIMITED, disabled provider → 503. The frontend shows
 * "search unavailable" and offers current-location / manual entry.
 */
@RestController
@RequestMapping("/api/v1/geo")
public class GeoController {

    private final GeoService geoService;

    public GeoController(GeoService geoService) {
        this.geoService = geoService;
    }

    /** Forward geocode / address autocomplete suggestions. */
    @GetMapping("/search")
    public GeoSearchResponse search(
            @RequestParam("q") String q,
            @RequestParam(value = "limit", defaultValue = "5") int limit,
            @RequestParam(value = "lat", required = false) Double lat,
            @RequestParam(value = "lng", required = false) Double lng) {
        if (limit < 1 || limit > GeoService.MAX_LIMIT) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "limit must be between 1 and " + GeoService.MAX_LIMIT);
        }
        if ((lat == null) != (lng == null)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "latitude and longitude required together");
        }
        try {
            List<GeoSearchResult> results = geoService.search(q, limit, lat, lng);
            return new GeoSearchResponse(q == null ? "" : q.trim(), results);
        } catch (GeoProviderException e) {
            throw translate(e);
        }
    }

    /** Reverse geocode a pin the customer placed on the map. */
    @GetMapping("/reverse")
    public GeoReverseResponse reverse(@RequestParam("lat") double lat,
                                      @RequestParam("lng") double lng) {
        try {
            return geoService.reverse(lat, lng);
        } catch (GeoProviderException e) {
            throw translate(e);
        }
    }

    private static ApiException translate(GeoProviderException e) {
        if (e.kind() == GeoProviderException.Kind.RATE_LIMITED) {
            return new ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,
                    ErrorCode.RATE_LIMITED, "Address search is busy — try again in a moment");
        }
        return ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                "Address search is temporarily unavailable");
    }
}
