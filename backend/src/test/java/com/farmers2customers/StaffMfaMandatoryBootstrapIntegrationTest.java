package com.farmers2customers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.TotpUtil;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Verifies mandatory enrollment-first MFA bootstrap for SUPER_ADMIN and BUSINESS_OWNER
 * when {@code f2c.security.mfa-required-for-privileged=true}.
 */
@SpringBootTest(properties = {
        "f2c.security.rate-limit-enabled=false",
        "f2c.security.mfa-required-for-privileged=true"
})
@AutoConfigureMockMvc
@Testcontainers
class StaffMfaMandatoryBootstrapIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    private static int counter = 0;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void unenrolledSuperAdmin_getsScopedBootstrapToken_cannotAccessAdmin_untilMfaConfirmed() throws Exception {
        String email = "bootmfa" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"),
                "BootMfa " + counter, "SUPER_ADMIN");

        // 1. Login returns mfaEnrollmentRequired with NO accessToken and NO refresh cookie
        MvcResult loginRes = mvc.perform(post("/api/v1/auth/staff/login")
                        .header("X-Client-Platform", "web")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnrollmentRequired").value(true))
                .andExpect(jsonPath("$.mfaEnrollmentToken").isNotEmpty())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andReturn();
        String bootstrapToken = objectMapper.readTree(loginRes.getResponse().getContentAsString())
                .get("mfaEnrollmentToken").asText();

        // 2. Bootstrap token is rejected from all admin, MCP, and disable endpoints
        mvc.perform(get("/api/v1/admin/staff").header("Authorization", "Bearer " + bootstrapToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/orders").header("Authorization", "Bearer " + bootstrapToken))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/mcp").header("Authorization", "Bearer " + bootstrapToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/staff/mfa/disable").header("Authorization", "Bearer " + bootstrapToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"Passw0rd!\",\"code\":\"000000\"}"))
                .andExpect(status().isForbidden());

        // 3. Bootstrap token CAN check MFA status, enroll, and confirm with valid TOTP
        mvc.perform(get("/api/v1/auth/staff/mfa/status").header("Authorization", "Bearer " + bootstrapToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(false))
                .andExpect(jsonPath("$.required").value(true));

        MvcResult enrollRes = mvc.perform(post("/api/v1/auth/staff/mfa/enroll")
                        .header("Authorization", "Bearer " + bootstrapToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secret").isNotEmpty())
                .andReturn();
        String secret = objectMapper.readTree(enrollRes.getResponse().getContentAsString()).get("secret").asText();

        String code = TotpUtil.generateCodeForStep(secret, Instant.now().getEpochSecond() / TotpUtil.PERIOD_SECONDS);
        MvcResult confirmRes = mvc.perform(post("/api/v1/auth/staff/mfa/confirm")
                        .header("Authorization", "Bearer " + bootstrapToken)
                        .header("X-Client-Platform", "web")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(true))
                .andExpect(jsonPath("$.recoveryCodes.length()").value(8))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("f2c_refresh=")))
                .andReturn();

        JsonNode confirmJson = objectMapper.readTree(confirmRes.getResponse().getContentAsString());
        String fullToken = confirmJson.get("accessToken").asText();

        // 4. Full token can now access admin endpoints
        mvc.perform(get("/api/v1/admin/staff").header("Authorization", "Bearer " + fullToken))
                .andExpect(status().isOk());
    }

    @Test
    void nonPrivilegedStaff_logsInDirectlyWithoutMfaEnrollment() throws Exception {
        String email = "bootorder" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"),
                "OrderStaff " + counter, "ORDER_STAFF");

        mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.mfaEnrollmentRequired").doesNotExist());
    }
}
