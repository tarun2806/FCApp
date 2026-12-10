package com.farmers2customers.geo.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.geo.config.GeoProperties;
import com.farmers2customers.geo.dto.GeoReverseResponse;
import com.farmers2customers.geo.dto.GeoSearchResult;
import com.farmers2customers.geo.provider.GeoProvider;
import com.farmers2customers.geo.provider.GeoProviderException;
import com.farmers2customers.geo.provider.GoogleGeoProvider;
import com.farmers2customers.geo.provider.PhotonGeoProvider;

/**
 * Geocoding facade: input validation, provider selection, response caching
 * and graceful provider-failure mapping. Never fabricates coordinates —
 * a failed provider call surfaces as {@link GeoProviderException} and the
 * endpoint degrades to 503/429, letting the client offer manual entry.
 */
@Service
public class GeoService {

    public static final int MAX_QUERY_LENGTH = 120;
    public static final int MIN_QUERY_LENGTH = 2;
    public static final int MAX_LIMIT = 10;

    private final GeoProperties properties;
    private final GeoProvider provider; // null when disabled
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    private record CacheEntry(Object value, long expiresAt) {}

    @Autowired
    public GeoService(GeoProperties properties) {
        this.properties = properties;
        this.provider = buildProvider(properties);
    }

    /** Test seam: inject a stub provider instead of a live HTTP client. */
    public GeoService(GeoProperties properties, GeoProvider provider) {
        this.properties = properties;
        this.provider = provider;
    }

    private static GeoProvider buildProvider(GeoProperties properties) {
        return switch (properties.resolvedProvider()) {
            case "google" -> properties.hasGoogleKey()
                    ? new GoogleGeoProvider(properties) : null;
            case "photon" -> new PhotonGeoProvider(properties);
            default -> null; // "disabled" or unknown
        };
    }

    public boolean enabled() { return provider != null; }

    public String providerName() { return provider == null ? "disabled" : provider.name(); }

    public List<GeoSearchResult> search(String query, int limit, Double biasLat, Double biasLng)
            throws GeoProviderException {
        String q = query == null ? "" : query.trim().replaceAll("\\s+", " ");
        if (q.length() < MIN_QUERY_LENGTH) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Search query must be at least " + MIN_QUERY_LENGTH + " characters");
        }
        if (q.length() > MAX_QUERY_LENGTH) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Search query must be at most " + MAX_QUERY_LENGTH + " characters");
        }
        requireEnabled();
        String key = "s|" + provider.name() + "|" + q.toLowerCase(Locale.ROOT)
                + "|" + limit + "|" + biasLat + "," + biasLng;
        @SuppressWarnings("unchecked")
        List<GeoSearchResult> cached = (List<GeoSearchResult>) get(key);
        if (cached != null) return cached;
        List<GeoSearchResult> results = provider.search(q, limit, biasLat, biasLng);
        put(key, results, properties.searchCacheTtlSeconds());
        return results;
    }

    public GeoReverseResponse reverse(double latitude, double longitude) throws GeoProviderException {
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Coordinate out of range");
        }
        requireEnabled();
        // ~1 m grid — pin micro-jitters share one cache entry.
        String key = "r|" + provider.name() + "|"
                + String.format(Locale.ROOT, "%.5f", latitude) + ","
                + String.format(Locale.ROOT, "%.5f", longitude);
        GeoReverseResponse cached = (GeoReverseResponse) get(key);
        if (cached != null) return cached;
        GeoReverseResponse result = provider.reverse(latitude, longitude);
        put(key, result, properties.reverseCacheTtlSeconds());
        return result;
    }

    private void requireEnabled() {
        if (provider == null) {
            throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                    "Address search is not configured on this server");
        }
    }

    private Object get(String key) {
        CacheEntry e = cache.get(key);
        if (e == null) return null;
        if (e.expiresAt() < System.currentTimeMillis()) {
            cache.remove(key);
            return null;
        }
        return e.value();
    }

    private void put(String key, Object value, long ttlSeconds) {
        if (cache.size() >= properties.cacheMaxEntries()) {
            long now = System.currentTimeMillis();
            cache.entrySet().removeIf(en -> en.getValue().expiresAt() < now);
            // Still full: drop oldest ~10% (insertion order not guaranteed —
            // a coarse eviction is fine for a best-effort response cache).
            if (cache.size() >= properties.cacheMaxEntries()) {
                int toRemove = Math.max(1, properties.cacheMaxEntries() / 10);
                var it = cache.keySet().iterator();
                while (toRemove-- > 0 && it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }
        }
        cache.put(key, new CacheEntry(value, System.currentTimeMillis() + ttlSeconds * 1000));
    }
}
