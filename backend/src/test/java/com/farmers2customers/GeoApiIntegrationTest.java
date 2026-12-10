package com.farmers2customers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Public geocoding proxy contract (/api/v1/geo/*): validation, disabled
 * provider degradation (503, never 500), permitAll access. Provider HTTP
 * behavior is covered by GeoServiceTest with a stub — no live network calls
 * in the suite.
 */
@SpringBootTest(properties = {
        "f2c.security.rate-limit-enabled=false",
        "f2c.geo.provider=disabled"
})
@AutoConfigureMockMvc
@Testcontainers
class GeoApiIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;

    @Test
    void searchRequiresQuery() throws Exception {
        mvc.perform(get("/api/v1/geo/search"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void searchRejectsTooShortQuery() throws Exception {
        mvc.perform(get("/api/v1/geo/search").param("q", "a"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void searchRejectsLimitOutOfRange() throws Exception {
        mvc.perform(get("/api/v1/geo/search").param("q", "bengaluru").param("limit", "50"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void searchRejectsHalfPairedBias() throws Exception {
        mvc.perform(get("/api/v1/geo/search").param("q", "bengaluru").param("lat", "12.9"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void searchDegradesGracefullyWhenProviderDisabled() throws Exception {
        mvc.perform(get("/api/v1/geo/search").param("q", "Doddabanahalli"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }

    @Test
    void reverseRejectsOutOfRangeCoordinates() throws Exception {
        mvc.perform(get("/api/v1/geo/reverse").param("lat", "95").param("lng", "77.6"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void reverseRejectsMissingLongitude() throws Exception {
        mvc.perform(get("/api/v1/geo/reverse").param("lat", "12.9"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void reverseDegradesGracefullyWhenProviderDisabled() throws Exception {
        mvc.perform(get("/api/v1/geo/reverse").param("lat", "12.9716").param("lng", "77.5946"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }
}
