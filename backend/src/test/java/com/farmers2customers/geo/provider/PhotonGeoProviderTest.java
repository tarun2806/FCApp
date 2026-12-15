package com.farmers2customers.geo.provider;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.farmers2customers.geo.dto.GeoReverseResponse;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Photon /reverse returns a FeatureCollection — the nearest feature must be
 * unwrapped before mapping, otherwise every pin resolved to "no address"
 * and the UI fell back to raw coordinates.
 */
class PhotonGeoProviderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode json(String s) {
        try {
            return MAPPER.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // Real Photon response shape for a Bengaluru residential point.
    private static final String HOUSE_FEATURE = """
        {"type":"FeatureCollection","features":[{
          "type":"Feature",
          "properties":{"osm_type":"W","osm_id":1212365374,"osm_key":"building",
            "osm_value":"yes","type":"house","housenumber":"656",
            "street":"13th Cross Road","district":"Iblur","county":"Bangalore South",
            "state":"Karnataka","country":"India","postcode":"560102","countrycode":"IN"},
          "geometry":{"type":"Point","coordinates":[77.6529968,12.9160545]}
        }]}
        """;

    @Test
    void reverseUnwrapsFirstFeatureIntoReadableAddress() {
        GeoReverseResponse r = PhotonGeoProvider.resolveFeatureCollection(
                json(HOUSE_FEATURE), 12.91605, 77.65299);
        assertThat(r.resolved()).isTrue();
        assertThat(r.label()).contains("13th Cross Road").contains("Karnataka").contains("560102");
        assertThat(r.state()).isEqualTo("Karnataka");
        assertThat(r.pincode()).isEqualTo("560102");
        assertThat(r.latitude().doubleValue()).isEqualTo(12.91605);
        assertThat(r.longitude().doubleValue()).isEqualTo(77.65299);
    }

    @Test
    void emptyFeatureCollectionIsUnresolvedButKeepsCoordinates() {
        GeoReverseResponse r = PhotonGeoProvider.resolveFeatureCollection(
                json("{\"type\":\"FeatureCollection\",\"features\":[]}"), 12.9, 77.6);
        assertThat(r.resolved()).isFalse();
        assertThat(r.label()).isNull();
        assertThat(r.latitude().doubleValue()).isEqualTo(12.9);
    }

    @Test
    void nonIndiaFeatureIsUnresolved() {
        GeoReverseResponse r = PhotonGeoProvider.resolveFeatureCollection(json("""
            {"type":"FeatureCollection","features":[{
              "type":"Feature",
              "properties":{"type":"house","name":"Somewhere","country":"United States"},
              "geometry":{"type":"Point","coordinates":[-74.0,40.7]}
            }]}
            """), 40.7, -74.0);
        assertThat(r.resolved()).isFalse();
    }

    @Test
    void missingFeaturesNodeIsUnresolved() {
        GeoReverseResponse r = PhotonGeoProvider.resolveFeatureCollection(
                json("{\"type\":\"Feature\"}"), 12.9, 77.6);
        assertThat(r.resolved()).isFalse();
    }
}
