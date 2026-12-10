package com.farmers2customers.geo.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Geocoding provider configuration. Secrets come from env only
 * ({@code F2C_GEO_GOOGLE_API_KEY}); nothing provider-specific is committed.
 *
 * <p>Provider selection ({@code f2c.geo.provider} / {@code F2C_GEO_PROVIDER}):
 * <ul>
 *   <li>{@code auto} (default) — Google when an API key is configured,
 *       otherwise Photon (OSM-derived, keyless).</li>
 *   <li>{@code google} — Google Geocoding API (recommended for production;
 *       India pricing: 70k free calls/month then $1.50/1k).</li>
 *   <li>{@code photon} — Photon public instance (dev/default fallback; OSM
 *       data, no SLA — see map-provider-comparison.md).</li>
 *   <li>{@code disabled} — endpoints fail honestly with 503.</li>
 * </ul>
 */
@Component
public class GeoProperties {

    private final String provider;
    private final String googleApiKey;
    private final String googleBaseUrl;
    private final String photonBaseUrl;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final long searchCacheTtlSeconds;
    private final long reverseCacheTtlSeconds;
    private final int cacheMaxEntries;
    private final String userAgent;

    public GeoProperties(
            @Value("${f2c.geo.provider:auto}") String provider,
            @Value("${f2c.geo.google.api-key:}") String googleApiKey,
            @Value("${f2c.geo.google.base-url:https://maps.googleapis.com/maps/api/geocode}") String googleBaseUrl,
            @Value("${f2c.geo.photon.base-url:https://photon.komoot.io}") String photonBaseUrl,
            @Value("${f2c.geo.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${f2c.geo.read-timeout-ms:5000}") int readTimeoutMs,
            @Value("${f2c.geo.cache.search-ttl-seconds:600}") long searchCacheTtlSeconds,
            @Value("${f2c.geo.cache.reverse-ttl-seconds:21600}") long reverseCacheTtlSeconds,
            @Value("${f2c.geo.cache.max-entries:500}") int cacheMaxEntries,
            @Value("${f2c.geo.user-agent:F2C-Geo/1.0}") String userAgent) {
        this.provider = provider;
        this.googleApiKey = googleApiKey;
        this.googleBaseUrl = googleBaseUrl;
        this.photonBaseUrl = photonBaseUrl;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
        this.searchCacheTtlSeconds = searchCacheTtlSeconds;
        this.reverseCacheTtlSeconds = reverseCacheTtlSeconds;
        this.cacheMaxEntries = cacheMaxEntries;
        this.userAgent = userAgent;
    }

    /** Resolved provider id: never {@code auto}. */
    public String resolvedProvider() {
        if (provider == null || provider.isBlank()) return "auto";
        String p = provider.trim().toLowerCase(java.util.Locale.ROOT);
        if (!"auto".equals(p)) return p;
        return hasGoogleKey() ? "google" : "photon";
    }

    public boolean hasGoogleKey() {
        return googleApiKey != null && !googleApiKey.isBlank();
    }

    public String googleApiKey() { return googleApiKey; }
    public String googleBaseUrl() { return googleBaseUrl; }
    public String photonBaseUrl() { return photonBaseUrl; }
    public int connectTimeoutMs() { return connectTimeoutMs; }
    public int readTimeoutMs() { return readTimeoutMs; }
    public long searchCacheTtlSeconds() { return searchCacheTtlSeconds; }
    public long reverseCacheTtlSeconds() { return reverseCacheTtlSeconds; }
    public int cacheMaxEntries() { return cacheMaxEntries; }
    public String userAgent() { return userAgent; }
}
