package com.farmers2customers.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import com.farmers2customers.auth.service.LoggingOtpSender;
import com.farmers2customers.user.entity.UserStatus;
import com.farmers2customers.user.repository.UserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * End-to-end auth flow tests against real MySQL (Testcontainers).
 * Rate limiting is disabled here (dedicated RateLimitIntegrationTest covers it);
 * the per-phone OTP request limit is service-level and always active.
 */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=false",
        "f2c.security.refresh-rotation-grace=0s"})
@AutoConfigureMockMvc
@Testcontainers
class AuthFlowIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LoggingOtpSender otpSender;

    @Autowired
    private UserAccountServiceImpl userAccountService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static final String PHONE = "+919876543210";

    private String requestOtp(String phone) throws Exception {
        return mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresInSeconds").value(300))
                .andReturn().getResponse().getContentAsString();
    }

    private MvcResult verifyOtp(String phone, String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andReturn();
    }

    private JsonNode verifyCustomer(String phone) throws Exception {
        requestOtp(phone);
        String code = otpSender.lastCodeFor(phone);
        assertThat(code).isNotNull();
        MvcResult result = verifyOtp(phone, code);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    // ---------- OTP request ----------

    @Test
    void otpRequest_validPhone_returns200() throws Exception {
        requestOtp("+919811122233");
    }

    @Test
    void otpRequest_invalidPhone_returns400() throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"9876543210\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void otpRequest_rateLimitedPerPhone() throws Exception {
        String phone = "+919800011122";
        requestOtp(phone);
        requestOtp(phone);
        requestOtp(phone);
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("OTP_RATE_LIMITED"));
    }

    // ---------- OTP verify ----------

    @Test
    void otpVerify_wrongCode_returns401() throws Exception {
        requestOtp(PHONE);
        MvcResult result = verifyOtp(PHONE, "000000");
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(objectMapper.readTree(result.getResponse().getContentAsString())
                .get("code").asString()).isEqualTo("OTP_INVALID");
    }

    @Test
    void otpVerify_noChallenge_returns401() throws Exception {
        MvcResult result = verifyOtp("+919822233344", "123456");
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void otpVerify_correctCode_createsCustomerAndIssuesTokens() throws Exception {
        JsonNode body = verifyCustomer(PHONE);

        assertThat(body.get("accessToken").asString()).isNotBlank();
        assertThat(body.get("refreshToken").asString()).isNotBlank();
        assertThat(body.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(body.get("expiresIn").asLong()).isEqualTo(900);

        JsonNode user = body.get("user");
        assertThat(user.get("userType").asString()).isEqualTo("CUSTOMER");
        assertThat(user.get("roles").toString()).contains("CUSTOMER");
        assertThat(user.get("phone").asString()).isEqualTo(PHONE);
        assertThat(user.get("storeIds")).isNotNull();

        var account = userAccountService.findByPhone(PHONE).orElseThrow();
        assertThat(account.roles()).contains("CUSTOMER");
        assertThat(account.isActive()).isTrue();
    }

    @Test
    void otpVerify_repeatLogin_reusesSameCustomer() throws Exception {
        JsonNode first = verifyCustomer("+919833344455");
        JsonNode second = verifyCustomer("+919833344455");
        assertThat(second.get("user").get("id").asLong())
                .isEqualTo(first.get("user").get("id").asLong());
    }

    @Test
    void otpVerify_attemptsExceeded_blocksFurtherTries() throws Exception {
        String phone = "+919844455566";
        requestOtp(phone);
        for (int i = 0; i < 5; i++) {
            MvcResult r = verifyOtp(phone, "999999");
            assertThat(r.getResponse().getStatus()).isEqualTo(401);
        }
        // Sixth attempt (even with the real code) is rejected.
        String realCode = otpSender.lastCodeFor(phone);
        MvcResult blocked = verifyOtp(phone, realCode);
        assertThat(blocked.getResponse().getStatus()).isEqualTo(401);
        assertThat(objectMapper.readTree(blocked.getResponse().getContentAsString())
                .get("code").asString()).isEqualTo("OTP_ATTEMPTS_EXCEEDED");
    }

    @Test
    void otpVerify_singleUse_secondVerifyFails() throws Exception {
        String phone = "+919855566677";
        requestOtp(phone);
        String code = otpSender.lastCodeFor(phone);
        assertThat(verifyOtp(phone, code).getResponse().getStatus()).isEqualTo(200);
        // Same code cannot be replayed.
        assertThat(verifyOtp(phone, code).getResponse().getStatus()).isEqualTo(401);
    }

    // ---------- Staff login ----------

    private String createStaff(String email, String role) {
        userAccountService.createStaffUser(email, passwordEncoder.encode("Str0ng!Passw0rd"),
                "Test Staff", role);
        return email;
    }

    @Test
    void staffLogin_success_issuesTokensWithRolesAndStoreIds() throws Exception {
        createStaff("admin@f2c.test", "SUPER_ADMIN");
        MvcResult result = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@f2c.test\",\"password\":\"Str0ng!Passw0rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.userType").value("STAFF"))
                .andExpect(jsonPath("$.user.roles[0]").value("SUPER_ADMIN"))
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        // SUPER_ADMIN sees all three seeded outlets.
        assertThat(body.get("user").get("storeIds").size()).isEqualTo(3);
    }

    @Test
    void staffLogin_wrongPassword_returns401() throws Exception {
        createStaff("mgr@f2c.test", "OUTLET_MANAGER");
        mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mgr@f2c.test\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void staffLogin_unknownEmail_returns401() throws Exception {
        mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@f2c.test\",\"password\":\"whatever123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    // ---------- Refresh / rotation / reuse / logout ----------

    private JsonNode staffLoginTokens(String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Str0ng!Passw0rd\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void refresh_rotatesTokenPair() throws Exception {
        String email = createStaff("rotate@f2c.test", "ORDER_STAFF");
        JsonNode first = staffLoginTokens(email);
        String oldRefresh = first.get("refreshToken").asString();

        MvcResult result = mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + oldRefresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        JsonNode second = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(second.get("refreshToken").asString()).isNotEqualTo(oldRefresh);
    }

    @Test
    void refresh_reuseOfRotatedToken_revokesEntireFamily() throws Exception {
        String email = createStaff("reuse@f2c.test", "ORDER_STAFF");
        JsonNode first = staffLoginTokens(email);
        String originalRefresh = first.get("refreshToken").asString();

        // Rotate once -> original becomes revoked.
        MvcResult rotated = mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + originalRefresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String newestRefresh = objectMapper.readTree(rotated.getResponse().getContentAsString())
                .get("refreshToken").asString();

        // Reuse the rotated-out token -> theft detected, family revoked.
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + originalRefresh + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSE"));

        // Even the newest token in the family is now dead.
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + newestRefresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logout_revokesRefreshToken() throws Exception {
        String email = createStaff("logout@f2c.test", "SUPPORT_STAFF");
        JsonNode tokens = staffLoginTokens(email);
        String refresh = tokens.get("refreshToken").asString();

        mvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_unknownToken_returns401() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"not-a-real-token\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    }

    // ---------- Authorization on protected endpoints ----------

    @Test
    void protectedEndpoint_requiresAuth() throws Exception {
        mvc.perform(get("/api/v1/probe/ping"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerToken_accessesAuthenticatedEndpoint() throws Exception {
        JsonNode tokens = verifyCustomer("+919866677788");
        mvc.perform(get("/api/v1/probe/ping")
                        .header("Authorization", "Bearer " + tokens.get("accessToken").asString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userType").value("CUSTOMER"));
    }

    @Test
    void customerToken_deniedOnAdminEndpoint() throws Exception {
        JsonNode tokens = verifyCustomer("+919877788899");
        mvc.perform(get("/api/v1/probe/admin")
                        .header("Authorization", "Bearer " + tokens.get("accessToken").asString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffToken_withRole_accessesAdminEndpoint() throws Exception {
        String email = createStaff("superadmin@f2c.test", "SUPER_ADMIN");
        JsonNode tokens = staffLoginTokens(email);
        mvc.perform(get("/api/v1/probe/admin")
                        .header("Authorization", "Bearer " + tokens.get("accessToken").asString()))
                .andExpect(status().isOk());
    }

    @Test
    void staffToken_withoutRole_deniedOnAdminEndpoint() throws Exception {
        String email = createStaff("orderstaff@f2c.test", "ORDER_STAFF");
        JsonNode tokens = staffLoginTokens(email);
        mvc.perform(get("/api/v1/probe/admin")
                        .header("Authorization", "Bearer " + tokens.get("accessToken").asString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void tamperedToken_rejected() throws Exception {
        JsonNode tokens = verifyCustomer("+919888899900");
        String token = tokens.get("accessToken").asString();
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        mvc.perform(get("/api/v1/probe/ping")
                        .header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void disabledAccount_tokenRejectedPerRequest() throws Exception {
        String email = createStaff("disabled@f2c.test", "FINANCE_STAFF");
        JsonNode tokens = staffLoginTokens(email);
        String accessToken = tokens.get("accessToken").asString();

        var account = userAccountService.findByEmail(email).orElseThrow();
        userRepository.findById(account.id()).ifPresent(u -> {
            u.setStatus(UserStatus.DISABLED);
            userRepository.save(u);
        });

        mvc.perform(get("/api/v1/probe/ping")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
    }
}
