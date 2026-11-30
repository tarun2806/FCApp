package com.farmers2customers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.ObjectMapper;

/** Phase A security quick wins: login lockout, request IDs, pagination cap. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class PhaseSecAIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    private static final String H = "Authorization";
    private static int counter = 0;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;

    private String createStaff(String role) {
        String email = "seca" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"),
                "SecA " + counter, role);
        return email;
    }

    private void staffLoginAttempt(String email, String password) throws Exception {
        mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private String loginToken(String email, String password) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    // ---------- SEC-01: per-account login lockout ----------

    @Test
    void staffLogin_lockoutAfterMaxFailures_blocksEvenCorrectPassword() throws Exception {
        String email = createStaff("OUTLET_MANAGER");
        for (int i = 0; i < 5; i++) {
            staffLoginAttempt(email, "wrong-password");
        }
        // 6th attempt with the CORRECT password is rejected while locked
        mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    @Test
    void staffLogin_successResetsFailureCounter() throws Exception {
        String email = createStaff("ORDER_STAFF");
        // 3 failures, then a success — counter resets
        for (int i = 0; i < 3; i++) {
            staffLoginAttempt(email, "wrong-password");
        }
        loginToken(email, "Passw0rd!"); // 200 — resets
        // 4 more failures must NOT lock (would be 7 cumulative without reset)
        for (int i = 0; i < 4; i++) {
            staffLoginAttempt(email, "wrong-password");
        }
        mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void staffLogin_unknownEmail_stillUniform401() throws Exception {
        mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ghost" + counter + "@test.local\",\"password\":\"wrongpass1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    // ---------- SEC-07: request correlation ID ----------

    @Test
    void requestId_echoedWhenProvided_generatedOtherwise() throws Exception {
        mvc.perform(get("/actuator/health").header("X-Request-Id", "test-req_123"))
                .andExpect(header().string("X-Request-Id", "test-req_123"));
        mvc.perform(get("/actuator/health"))
                .andExpect(header().exists("X-Request-Id"));
        // unsafe IDs are replaced, not echoed
        mvc.perform(get("/actuator/health").header("X-Request-Id", "bad id!<script>"))
                .andExpect(header().string("X-Request-Id",
                        org.hamcrest.Matchers.not("bad id!<script>")));
    }

    // ---------- SEC-03: per-identifier OTP verify throttle ----------

    @Test
    void otpVerify_throttledPerDestinationIndependentOfIp() throws Exception {
        // Phone that never requested an OTP: every verify is a "no_challenge"
        // failure counted against the per-identifier throttle (default 30/10min).
        String phone = "+91990000" + String.format("%04d", ++counter);
        for (int i = 0; i < 30; i++) {
            mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"phone\":\"" + phone + "\",\"code\":\"000000\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"code\":\"000000\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("OTP_RATE_LIMITED"));
        // A different destination is unaffected.
        mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"+91981111" + String.format("%04d", counter) + "\",\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("OTP_INVALID"));
    }

    // ---------- REL-01: pagination cap ----------

    @Test
    void pagination_cappedAtMaxPageSize() throws Exception {
        String email = createStaff("SUPER_ADMIN");
        String token = loginToken(email, "Passw0rd!");
        mvc.perform(get("/api/v1/admin/staff").param("size", "5000")
                        .header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.size").value(100));
    }
}
