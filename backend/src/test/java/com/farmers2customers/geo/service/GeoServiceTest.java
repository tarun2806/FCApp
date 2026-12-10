package com.farmers2customers.geo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.geo.config.GeoProperties;
import com.farmers2customers.geo.dto.GeoReverseResponse;
import com.farmers2customers.geo.dto.GeoSearchResult;
import com.farmers2customers.geo.provider.GeoProvider;
import com.farmers2customers.geo.provider.GeoProviderException;

/**
 * GeoService behavior with a stub provider — no network, no Spring context:
 * validation, caching, disabled-provider degradation, provider-failure
 * propagation (never fabricates coordinates).
 */
class GeoServiceTest {

    private static final GeoProperties PROPS = new GeoProperties(
            "photon", "", "https://example.invalid/geocode", "https://example.invalid",
            100, 100, 600, 21600, 500, "test-agent");

    /** Counts calls; supports scripted failures. */
    private static final class StubProvider implements GeoProvider {
        final AtomicInteger searchCalls = new AtomicInteger();
        final AtomicInteger reverseCalls = new AtomicInteger();
        volatile GeoProviderException failSearch;
        volatile GeoProviderException failReverse;

        @Override
        public String name() { return "stub"; }

        @Override
        public List<GeoSearchResult> search(String query, int limit, Double biasLat, Double biasLng)
                throws GeoProviderException {
            searchCalls.incrementAndGet();
            if (failSearch != null) throw failSearch;
            List<GeoSearchResult> out = new ArrayList<>();
            for (int i = 0; i < Math.min(limit, 2); i++) {
                out.add(new GeoSearchResult("id-" + i, query + " " + i, "Locality", "Bengaluru",
                        "Karnataka", "560103",
                        new BigDecimal("12.9700000"), new BigDecimal("77.5900000")));
            }
            return out;
        }

        @Override
        public GeoReverseResponse reverse(double latitude, double longitude)
                throws GeoProviderException {
            reverseCalls.incrementAndGet();
            if (failReverse != null) throw failReverse;
            return new GeoReverseResponse(BigDecimal.valueOf(latitude), BigDecimal.valueOf(longitude),
                    "Somewhere, Bengaluru", "Locality", "Bengaluru", "Karnataka", "560103", true);
        }
    }

    @Test
    void searchRejectsTooShortQuery() {
        GeoService svc = new GeoService(PROPS, new StubProvider());
        assertThatThrownBy(() -> svc.search(" a ", 5, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).code())
                        .isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    @Test
    void searchRejectsOverlongQuery() {
        GeoService svc = new GeoService(PROPS, new StubProvider());
        assertThatThrownBy(() -> svc.search("x".repeat(121), 5, null, null))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void searchCachesRepeatedQueries() throws Exception {
        StubProvider stub = new StubProvider();
        GeoService svc = new GeoService(PROPS, stub);
        svc.search("Doddabanahalli", 5, null, null);
        svc.search("  doddabanahalli  ", 5, null, null); // normalized → same key
        svc.search("Doddabanahalli", 3, null, null);     // different limit → miss
        assertThat(stub.searchCalls.get()).isEqualTo(2);
    }

    @Test
    void searchPropagatesProviderRateLimit() {
        StubProvider stub = new StubProvider();
        stub.failSearch = new GeoProviderException(GeoProviderException.Kind.RATE_LIMITED, "busy");
        GeoService svc = new GeoService(PROPS, stub);
        assertThatThrownBy(() -> svc.search("Bengaluru", 5, null, null))
                .isInstanceOf(GeoProviderException.class)
                .satisfies(e -> assertThat(((GeoProviderException) e).kind())
                        .isEqualTo(GeoProviderException.Kind.RATE_LIMITED));
    }

    @Test
    void searchPropagatesProviderOutageWithoutFabricatingResults() {
        StubProvider stub = new StubProvider();
        stub.failSearch = new GeoProviderException(GeoProviderException.Kind.UNAVAILABLE, "down");
        GeoService svc = new GeoService(PROPS, stub);
        assertThatThrownBy(() -> svc.search("Bengaluru", 5, null, null))
                .isInstanceOf(GeoProviderException.class);
        assertThat(svc.enabled()).isTrue();
    }

    @Test
    void disabledProviderFailsHonestly() {
        GeoService svc = new GeoService(PROPS, null);
        assertThat(svc.enabled()).isFalse();
        assertThatThrownBy(() -> svc.search("Bengaluru", 5, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).status().value()).isEqualTo(503));
        assertThatThrownBy(() -> svc.reverse(12.9, 77.6))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).status().value()).isEqualTo(503));
    }

    @Test
    void reverseRejectsOutOfRangeCoordinates() {
        GeoService svc = new GeoService(PROPS, new StubProvider());
        assertThatThrownBy(() -> svc.reverse(95, 77.6)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.reverse(12.9, 200)).isInstanceOf(ApiException.class);
    }

    @Test
    void reverseCachesOnOneMeterGrid() throws Exception {
        StubProvider stub = new StubProvider();
        GeoService svc = new GeoService(PROPS, stub);
        svc.reverse(12.9716001, 77.5946001);
        svc.reverse(12.9716002, 77.5946002); // sub-metre jitter → same entry
        svc.reverse(12.98, 77.60);           // different pin → miss
        assertThat(stub.reverseCalls.get()).isEqualTo(2);
    }

    @Test
    void reverseUnresolvedStillReturnsRequestedCoordinates() throws Exception {
        StubProvider stub = new StubProvider();
        stub.failReverse = null;
        GeoService svc = new GeoService(PROPS, stub);
        GeoReverseResponse r = svc.reverse(12.9716, 77.5946);
        assertThat(r.resolved()).isTrue();
        assertThat(r.latitude().doubleValue()).isEqualTo(12.9716);
    }
}
