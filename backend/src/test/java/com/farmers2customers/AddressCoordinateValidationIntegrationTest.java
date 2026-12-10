package com.farmers2customers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.LoggingOtpSender;

import tools.jackson.databind.ObjectMapper;

/**
 * Address coordinate validation hardening (audit gap G14): coordinates are
 * optional but must be paired and in range when present. Pincode-only
 * addresses keep working — existing flows are not broken.
 */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class AddressCoordinateValidationIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    private static final String H = "Authorization";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;

    private String customerToken(String phone) throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}")).andExpect(status().isOk());
        String code = otpSender.lastCodeFor(phone);
        MvcResult r = mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String baseAddress(String pincode, String coords) {
        return "{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"9700009300\","
                + "\"line1\":\"22 Service Rd\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                + "\"pincode\":\"" + pincode + "\"" + (coords == null ? "" : "," + coords) + "}";
    }

    @Test
    void createRejectsUnpairedCoordinates() throws Exception {
        String token = customerToken("+919700009301");
        mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseAddress("560103", "\"latitude\":12.9700")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void createRejectsOutOfRangeCoordinates() throws Exception {
        String token = customerToken("+919700009302");
        mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseAddress("560104", "\"latitude\":95,\"longitude\":77.6")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseAddress("560104", "\"latitude\":12.9,\"longitude\":200")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void pincodeOnlyAddressStillCreates() throws Exception {
        String token = customerToken("+919700009303");
        mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseAddress("560105", null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.latitude").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void pairedValidCoordinatesCreate() throws Exception {
        String token = customerToken("+919700009304");
        mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseAddress("560106",
                                "\"latitude\":12.9716,\"longitude\":77.5946")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.latitude").value(12.9716))
                .andExpect(jsonPath("$.longitude").value(77.5946));
    }

    @Test
    void createValidatesRecipientPhone() throws Exception {
        String token = customerToken("+919700009306");
        // Too short / wrong prefix → 400
        mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseAddress("560108", null).replace("9700009300", "12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        // +91-prefixed input is accepted and normalized to 10 digits
        mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseAddress("560109", null).replace("9700009300", "+91 98765 00001")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contactPhone").value("9876500001"));
    }

    @Test
    void updateRejectsUnpairedCoordinates() throws Exception {
        String token = customerToken("+919700009305");
        MvcResult created = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseAddress("560107", null)))
                .andExpect(status().isCreated()).andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/addresses/" + id).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baseAddress("560107", "\"longitude\":77.5946")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
