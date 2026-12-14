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
 * Google Geocoding API adapter (India pricing: 70k free calls/month per SKU,
 * then $1.50/1k — see docs/location-experience/map-provider-cost-analysis.md).
 * The API key stays server-side; the browser never sees it.
 *
 * <p>Search is biased to India ({@code region=in}) and results without an
 * India country component are dropped, preserving the previous
 * {@code countrycodes=in} behavior of the Nominatim client.
 */
public class GoogleGeoProvider implements GeoProvider {

    private final GeoProperties properties;
    private final RestClient http;
    private final ObjectMapper mapper = new ObjectMapper();

    public GoogleGeoProvider(GeoProperties properties) {
        this.properties = properties;
        org.springframework.http.client.SimpleClientHttpRequestFactory rf =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(java.time.Duration.ofMillis(properties.connectTimeoutMs()));
        rf.setReadTimeout(java.time.Duration.ofMillis(properties.readTimeoutMs()));
        this.http = RestClient.builder().baseUrl(properties.googleBaseUrl())
                .requestFactory(rf)
                .defaultHeader("User-Agent", properties.userAgent())
                .build();
    }

    @Override
    public String name() { return "google"; }

    @Override
    public List<GeoSearchResult> search(String query, int limit, Double biasLat, Double biasLng)
            throws GeoProviderException {
        StringBuilder uri = new StringBuilder("/json")
                .append("?address=").append(urlEncode(query))
                .append("&language=en&region=in&result_type=street_address|route|neighborhood|locality|postal_code")
                .append("&key=").append(urlEncode(properties.googleApiKey()));
        if (biasLat != null && biasLng != null) {
            uri.append("&latlng=").append(biasLat).append(',').append(biasLng);
        }
        JsonNode root = call(uri.toString());
        List<GeoSearchResult> out = new ArrayList<>();
        for (JsonNode r : root.path("results")) {
            if (out.size() >= limit) break;
            if (!india(r.path("address_components"))) continue;
            String label = text(r.path("formatted_address"));
            if (label.isEmpty()) continue;
            JsonNode loc = r.path("geometry").path("location");
            if (!loc.path("lat").isNumber() || !loc.path("lng").isNumber()) continue;
            out.add(new GeoSearchResult(
                    text(r.path("place_id")).isEmpty() ? label : text(r.path("place_id")),
                    label,
                    component(r.path("address_components"),
                            "neighborhood", "sublocality_level_1", "sublocality"),
                    component(r.path("address_components"), "locality", "postal_town"),
                    component(r.path("address_components"), "administrative_area_level_1"),
                    component(r.path("address_components"), "postal_code"),
                    BigDecimal.valueOf(loc.path("lat").asDouble()),
                    BigDecimal.valueOf(loc.path("lng").asDouble())));
        }
        return out;
    }

    @Override
    public GeoReverseResponse reverse(double latitude, double longitude) throws GeoProviderException {
        String uri = "/json?latlng=" + latitude + "," + longitude
                + "&language=en&result_type=street_address|route|neighborhood|locality|postal_code"
                + "&key=" + urlEncode(properties.googleApiKey());
        JsonNode root = call(uri);
        for (JsonNode r : root.path("results")) {
            String label = text(r.path("formatted_address"));
            if (label.isEmpty()) continue;
            JsonNode loc = r.path("geometry").path("location");
            if (!loc.path("lat").isNumber()) continue;
            return new GeoReverseResponse(
                    BigDecimal.valueOf(latitude),
                    BigDecimal.valueOf(longitude),
                    label,
                    component(r.path("address_components"),
                            "neighborhood", "sublocality_level_1", "sublocality"),
                    component(r.path("address_components"), "locality", "postal_town"),
                    component(r.path("address_components"), "administrative_area_level_1"),
                    component(r.path("address_components"), "postal_code"),
                    true);
        }
        // No address text for this pin — coordinates still usable by the client.
        return new GeoReverseResponse(BigDecimal.valueOf(latitude), BigDecimal.valueOf(longitude),
                null, null, null, null, null, false);
    }

    private JsonNode call(String uriAndQuery) throws GeoProviderException {
        String body;
        try {
            body = http.get().uri(uriAndQuery).retrieve().body(String.class);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 429) {
                throw new GeoProviderException(GeoProviderException.Kind.RATE_LIMITED,
                        "Google geocoding rate limit", e);
            }
            throw new GeoProviderException(GeoProviderException.Kind.UNAVAILABLE,
                    "Google geocoding HTTP " + e.getStatusCode().value(), e);
        } catch (ResourceAccessException e) {
            throw new GeoProviderException(GeoProviderException.Kind.UNAVAILABLE,
                    "Google geocoding unreachable", e);
        }
        try {
            JsonNode root = mapper.readTree(body);
            String status = root.path("status").asString("");
            if ("OK".equals(status) || "ZERO_RESULTS".equals(status)) return root;
            // OVER_QUERY_LIMIT/REQUEST_DENIED/etc. — surface as a graceful
            // provider outage; the workflow degrades to manual entry.
            throw new GeoProviderException(GeoProviderException.Kind.UNAVAILABLE,
                    "Google geocoding status: " + status);
        } catch (GeoProviderException e) {
            throw e;
        } catch (Exception e) {
            throw new GeoProviderException(GeoProviderException.Kind.UNAVAILABLE,
                    "Google geocoding malformed response", e);
        }
    }

    private static boolean india(JsonNode components) {
        String country = component(components, "country");
        // No country component (biased local hit) → keep; explicit non-IN → drop.
        return country.isEmpty() || "IN".equalsIgnoreCase(country);
    }

    private static String component(JsonNode components, String... types) {
        for (JsonNode c : components) {
            for (String want : types) {
                for (JsonNode t : c.path("types")) {
                    if (want.equals(t.asString())) {
                        String v = text(c.path("long_name"));
                        return v.isEmpty() ? text(c.path("short_name")) : v;
                    }
                }
            }
        }
        return "";
    }

    private static String text(JsonNode n) {
        return n == null || n.isNull() ? "" : n.asString("").trim();
    }

    private static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8);
    }
}
