package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Set;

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
import com.farmers2customers.common.security.JwtTokenProvider;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for privileged staff TOTP MFA (SUPER_ADMIN, BUSINESS_OWNER):
 * enrollment, encrypted secret storage, login challenge, replay protection,
 * single-use recovery codes, and reauthenticated disablement.
 */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class StaffMfaIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    private static int counter = 0;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtTokenProvider jwtProvider;

    private String createStaffAndLogin(String role) throws Exception {
        String email = "mfa" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"),
                "MfaUser " + counter, role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return email + "|" + objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void nonPrivilegedStaffAndCustomer_cannotEnrollMfa() throws Exception {
        String[] parts = createStaffAndLogin("ORDER_STAFF").split("\\|");
        mvc.perform(post("/api/v1/auth/staff/mfa/enroll")
                        .header("Authorization", "Bearer " + parts[1]))
                .andExpect(status().isForbidden());

        String customerToken = jwtProvider.issueAccessToken(88888L, "CUSTOMER", Set.of("CUSTOMER"));
        mvc.perform(post("/api/v1/auth/staff/mfa/enroll")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void superAdmin_enroll_challenge_replayProtection_recoveryCode_andDisable() throws Exception {
        String[] parts = createStaffAndLogin("SUPER_ADMIN").split("\\|");
        String email = parts[0];
        String token = parts[1];

        // 1. Enroll -> returns Base32 secret + otpauth QR URI, secret encrypted at rest
        MvcResult enrollRes = mvc.perform(post("/api/v1/auth/staff/mfa/enroll")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secret").isNotEmpty())
                .andExpect(jsonPath("$.otpauthUri").value(org.hamcrest.Matchers.startsWith("otpauth://totp/")))
                .andReturn();
        JsonNode enrollJson = objectMapper.readTree(enrollRes.getResponse().getContentAsString());
        String secret = enrollJson.get("secret").asText();

        User enrolledUser = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(enrolledUser.isMfaEnabled()).isFalse();
        assertThat(enrolledUser.getMfaPendingSecretEnc()).isNotBlank().isNotEqualTo(secret);

        // 2. Confirm with wrong code fails; valid TOTP enables MFA + returns 8 recovery codes
        mvc.perform(post("/api/v1/auth/staff/mfa/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized());

        long currentStep = Instant.now().getEpochSecond() / TotpUtil.PERIOD_SECONDS;
        String validCode = TotpUtil.generateCodeForStep(secret, currentStep);
        MvcResult confirmRes = mvc.perform(post("/api/v1/auth/staff/mfa/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + validCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(true))
                .andExpect(jsonPath("$.recoveryCodes.length()").value(8))
                .andReturn();
        JsonNode confirmJson = objectMapper.readTree(confirmRes.getResponse().getContentAsString());
        String recovery1 = confirmJson.get("recoveryCodes").get(0).asText();
        String recovery2 = confirmJson.get("recoveryCodes").get(1).asText();

        User activeMfaUser = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(activeMfaUser.isMfaEnabled()).isTrue();
        assertThat(activeMfaUser.getMfaSecretEnc()).isNotBlank().isNotEqualTo(secret);

        // 3. Login now returns MFA challenge without accessToken or Set-Cookie
        MvcResult challengeRes = mvc.perform(post("/api/v1/auth/staff/login")
                        .header("X-Client-Platform", "web")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaRequired").value(true))
                .andExpect(jsonPath("$.challengeToken").isNotEmpty())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andReturn();
        String challenge1 = objectMapper.readTree(challengeRes.getResponse().getContentAsString())
                .get("challengeToken").asText();

        // 4. Replaying the same TOTP step (already used at confirm) is rejected
        mvc.perform(post("/api/v1/auth/staff/mfa/verify")
                        .header("X-Client-Platform", "web")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeToken\":\"" + challenge1 + "\",\"code\":\"" + validCode + "\"}"))
                .andExpect(status().isUnauthorized());

        // 5. Verify with next step (+30s) succeeds and issues accessToken + HttpOnly cookie (no body refreshToken)
        String nextStepCode = TotpUtil.generateCodeForStep(secret, currentStep + 1);
        mvc.perform(post("/api/v1/auth/staff/mfa/verify")
                        .header("X-Client-Platform", "web")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeToken\":\"" + challenge1 + "\",\"code\":\"" + nextStepCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("f2c_refresh=")));

        // Reusing the same challengeToken fails
        mvc.perform(post("/api/v1/auth/staff/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeToken\":\"" + challenge1 + "\",\"recoveryCode\":\"" + recovery1 + "\"}"))
                .andExpect(status().isUnauthorized());

        // 6. Fresh login challenge verified with recovery code (single-use)
        MvcResult challenge2Res = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String challenge2 = objectMapper.readTree(challenge2Res.getResponse().getContentAsString())
                .get("challengeToken").asText();

        mvc.perform(post("/api/v1/auth/staff/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeToken\":\"" + challenge2 + "\",\"recoveryCode\":\"" + recovery1 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // Reusing recovery1 on a 3rd challenge fails
        MvcResult challenge3Res = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String challenge3 = objectMapper.readTree(challenge3Res.getResponse().getContentAsString())
                .get("challengeToken").asText();
        mvc.perform(post("/api/v1/auth/staff/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challengeToken\":\"" + challenge3 + "\",\"recoveryCode\":\"" + recovery1 + "\"}"))
                .andExpect(status().isUnauthorized());

        // 7. Disable MFA requires password + valid second factor
        mvc.perform(post("/api/v1/auth/staff/mfa/disable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"WrongPass!\",\"recoveryCode\":\"" + recovery2 + "\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/auth/staff/mfa/disable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Passw0rd!\",\"recoveryCode\":\"" + recovery2 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(false));

        // Login after disablement issues tokens directly
        mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.mfaRequired").doesNotExist());
    }
}
