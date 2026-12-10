package com.farmers2customers.geo.provider;

import java.util.List;

import com.farmers2customers.geo.dto.GeoReverseResponse;
import com.farmers2customers.geo.dto.GeoSearchResult;

/**
 * Provider abstraction for forward/reverse geocoding. The customer address
 * workflow depends only on this interface — swapping the tile source or
 * geocoding vendor means adding an implementation and changing
 * {@code f2c.geo.provider}, not touching controllers or the frontend.
 */
public interface GeoProvider {

    /** Stable id used in logs/config ({@code google}, {@code photon}). */
    String name();

    /**
     * Forward geocode / autocomplete suggestions for free-text input.
     *
     * @param query trimmed user query (2..120 chars, already validated)
     * @param limit 1..10 (already validated)
     * @param biasLat optional latitude bias (may be null)
     * @param biasLng optional longitude bias (may be null)
     * @throws GeoProviderException on provider timeout, rate limit or error
     */
    List<GeoSearchResult> search(String query, int limit, Double biasLat, Double biasLng)
            throws GeoProviderException;

    /**
     * Reverse geocode coordinates to the best available address text.
     * Never throws for "no result" — returns {@code resolved=false}.
     *
     * @throws GeoProviderException on provider timeout, rate limit or error
     */
    GeoReverseResponse reverse(double latitude, double longitude) throws GeoProviderException;
}
