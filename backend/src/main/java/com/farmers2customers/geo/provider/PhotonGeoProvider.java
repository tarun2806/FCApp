package com.farmers2customers.geo.provider;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.farmers2customers.geo.config.GeoProperties;
import com.farmers2customers.geo.dto.GeoReverseResponse;
import com.farmers2customers.geo.dto.GeoSearchResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Photon adapter (https://github.com/komoot/photon) — OSM-derived geocoding,
 * keyless, used as the default/dev provider when no Google key is configured.
 * The public instance has no SLA; production should set
 * {@code F2C_GEO_PROVIDER=google} (see map-provider-comparison.md).
 *
 * <p>Photon speaks GeoJSON: feature geometry coordinates are
 * {@code [longitude, latitude]} — converted to lat-first API fields here.
 * Results explicitly tagged with a non-India country are dropped to match
 * the previous India-only Nominatim behavior.
 */
public class PhotonGeoProvider implements GeoProvider {

    private final GeoProperties properties;
    private final RestClient http;
    private final ObjectMapper mapper = new ObjectMapper();

    public PhotonGeoProvider(GeoProperties properties) {
        this.properties = properties;
        org.springframework.http.client.SimpleClientHttpRequestFactory rf =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(java.time.Duration.ofMillis(properties.connectTimeoutMs()));
        rf.setReadTimeout(java.time.Duration.ofMillis(properties.readTimeoutMs()));
        this.http = RestClient.builder().baseUrl(properties.photonBaseUrl())
                .requestFactory(rf)
                .defaultHeader("User-Agent", properties.userAgent())
                .build();
    }

    @Override
    public String name() { return "photon"; }

    @Override
    public List<GeoSearchResult> search(String query, int limit, Double biasLat, Double biasLng)
            throws GeoProviderException {
        StringBuilder uri = new StringBuilder("/api/?q=").append(urlEncode(query))
                .append("&lang=en&limit=").append(limit);
        if (biasLat != null && biasLng != null) {
            uri.append("&lat=").append(biasLat).append("&lon=").append(biasLng);
        }
        JsonNode root = call(uri.toString(), false);
        List<GeoSearchResult> out = new ArrayList<>();
        for (JsonNode f : root.path("features")) {
            if (out.size() >= limit) break;
            GeoSearchResult r = fromFeature(f);
            if (r != null) out.add(r);
        }
        return out;
    }

    @Override
    public GeoReverseResponse reverse(double latitude, double longitude) throws GeoProviderException {
        String uri = "/reverse?lat=" + latitude + "&lon=" + longitude + "&lang=en";
        JsonNode root;
        try {
            root = call(uri, true);
        } catch (GeoProviderException e) {
            // Photon answers 404 when nothing is indexed at this point —
            // that is "no address text", not an outage.
            if (e.getMessage() != null && e.getMessage().contains("HTTP 404")) {
                return new GeoReverseResponse(BigDecimal.valueOf(latitude),
                        BigDecimal.valueOf(longitude), null, null, null, null, null, false);
            }
            throw e;
        }
        return resolveFeatureCollection(root, latitude, longitude);
    }

    /**
     * Maps a Photon /reverse FeatureCollection to a response. The nearest
     * feature ({@code features[0]}) is the address hit — passing the
     * collection itself to {@link #fromFeature} always yielded unresolved,
     * which is why map pins showed raw coordinates instead of an address.
     */
    static GeoReverseResponse resolveFeatureCollection(JsonNode root, double latitude, double longitude) {
        JsonNode features = root.path("features");
        if (!features.isArray() || features.isEmpty()) {
            return new GeoReverseResponse(BigDecimal.valueOf(latitude),
                    BigDecimal.valueOf(longitude), null, null, null, null, null, false);
        }
        GeoSearchResult r = fromFeature(features.get(0));
        if (r == null) {
            return new GeoReverseResponse(BigDecimal.valueOf(latitude),
                    BigDecimal.valueOf(longitude), null, null, null, null, null, false);
        }
        return new GeoReverseResponse(BigDecimal.valueOf(latitude), BigDecimal.valueOf(longitude),
                r.label(), r.locality(), r.city(), r.state(), r.pincode(), true);
    }

    /** Maps one Photon feature; returns null for non-India or geometry-less hits. */
    private static GeoSearchResult fromFeature(JsonNode f) {
        JsonNode p = f.path("properties");
        String country = text(p.path("country"));
        if (!country.isEmpty() && !"India".equalsIgnoreCase(country)
                && !"IN".equalsIgnoreCase(country)) {
            return null;
        }
        JsonNode coords = f.path("geometry").path("coordinates");
        if (!coords.isArray() || coords.size() < 2
                || !coords.get(0).isNumber() || !coords.get(1).isNumber()) {
            return null;
        }
        // GeoJSON [lng, lat] → API lat-first.
        double lng = coords.get(0).asDouble();
        double lat = coords.get(1).asDouble();
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return null;

        String street = text(p.path("street"));
        String house = text(p.path("housenumber"));
        String road = house.isEmpty() ? street : (street + " " + house).trim();
        String name = text(p.path("name"));
        String locality = first(p, "suburb", "quarter", "city_district", "district");
        String city = first(p, "city", "town", "village", "county");
        String state = text(p.path("state"));
        String pincode = text(p.path("postcode"));

        String label = String.join(", ", distinct(
                road.isEmpty() || road.equals(name) ? name : road,
                locality, city,
                state.isEmpty() ? pincode : (pincode.isEmpty() ? state : state + " " + pincode)));
        if (label.isEmpty()) return null;
        return new GeoSearchResult(label, label, locality, city, state, pincode,
                BigDecimal.valueOf(lat), BigDecimal.valueOf(lng));
    }

    private JsonNode call(String uriAndQuery, boolean allow404) throws GeoProviderException {
        String body;
        try {
            body = http.get().uri(uriAndQuery).retrieve().body(String.class);
        } catch (RestClientResponseException e) {
            int sc = e.getStatusCode().value();
            if (allow404 && sc == 404) {
                throw new GeoProviderException(GeoProviderException.Kind.UNAVAILABLE, "HTTP 404");
            }
            if (sc == 429) {
                throw new GeoProviderException(GeoProviderException.Kind.RATE_LIMITED,
                        "Photon rate limit", e);
            }
            throw new GeoProviderException(GeoProviderException.Kind.UNAVAILABLE,
                    "Photon HTTP " + sc, e);
        } catch (ResourceAccessException e) {
            throw new GeoProviderException(GeoProviderException.Kind.UNAVAILABLE,
                    "Photon unreachable", e);
        }
        try {
            return mapper.readTree(body);
        } catch (Exception e) {
            throw new GeoProviderException(GeoProviderException.Kind.UNAVAILABLE,
                    "Photon malformed response", e);
        }
    }

    private static String first(JsonNode p, String... keys) {
        for (String k : keys) {
            String v = text(p.path(k));
            if (!v.isEmpty()) return v;
        }
        return "";
    }

    private static List<String> distinct(String... parts) {
        List<String> out = new ArrayList<>();
        for (String s : parts) {
            if (s != null && !s.isBlank() && !out.contains(s.trim())) out.add(s.trim());
        }
        return out;
    }

    private static String text(JsonNode n) {
        return n == null || n.isNull() ? "" : n.asString("").trim();
    }

    private static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8);
    }
}
