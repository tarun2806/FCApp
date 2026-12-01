package com.farmers2customers.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.farmers2customers.auth.service.LoggingEmailSender;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;

import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;

/**
 * Email-channel OTP flow: request → verify → tokens, plus the account
 * ownership guard (unverified emails must never resolve to an account).
 */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class EmailOtpIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    private static final Pattern CODE = Pattern.compile("code is (\\d{6})");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingEmailSender emailSender;
    @Autowired private UserRepository userRepository;
    @Autowired private com.farmers2customers.user.repository.RoleRepository roleRepository;

    private String lastCode(String email) {
        var msg = emailSender.lastMessageFor(email.toLowerCase());
        assertThat(msg).as("email OTP message for %s", email).isNotNull();
        Matcher m = CODE.matcher(msg.textBody());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private MvcResult requestEmailOtp(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"EMAIL\",\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresInSeconds").value(300))
                .andReturn();
    }

    private MvcResult verifyEmailOtp(String email, String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"EMAIL\",\"email\":\"" + email + "\",\"code\":\"" + code + "\"}"))
                .andReturn();
    }

    @Test
    void emailOtp_fullFlow_createsVerifiedCustomerAndReturnsTokens() throws Exception {
        // service normalizes: trims + lowercases
        String email = "shopper" + System.nanoTime() + "@Example.COM";
        requestEmailOtp(email);
        String code = lastCode(email);
        MvcResult result = verifyEmailOtp(email, code);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("accessToken").asText()).isNotBlank();
        User u = userRepository.findByEmailWithRoles(email.toLowerCase()).orElseThrow();
        assertThat(u.getEmailVerifiedAt()).isNotNull();
        assertThat(u.getUserType().name()).isEqualTo("CUSTOMER");
    }

    @Test
    void emailOtp_reuse_isRejected() throws Exception {
        String email = "reuse" + System.nanoTime() + "@example.com";
        requestEmailOtp(email);
        String code = lastCode(email);
        assertThat(verifyEmailOtp(email, code).getResponse().getStatus()).isEqualTo(200);
        assertThat(verifyEmailOtp(email, code).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void emailOtp_wrongCode_thenCorrect_stillVerifiesWithinAttempts() throws Exception {
        String email = "wrong" + System.nanoTime() + "@example.com";
        requestEmailOtp(email);
        String code = lastCode(email);
        String wrong = code.equals("000000") ? "000001" : "000000";
        assertThat(verifyEmailOtp(email, wrong).getResponse().getStatus()).isEqualTo(401);
        assertThat(verifyEmailOtp(email, code).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void emailOtp_invalidEmail_returns400() throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"EMAIL\",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void emailOtp_unknownChannel_returns400() throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"PIGEON\",\"email\":\"a@b.com\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unverifiedEmail_doesNotResolveToExistingAccount() throws Exception {
        // Simulate a phone-based account that has an UNVERIFIED email set —
        // email OTP must not be able to claim it.
        String email = "unverified" + System.nanoTime() + "@example.com";
        User phoneUser = new User(com.farmers2customers.user.entity.UserType.CUSTOMER);
        phoneUser.setPhone("+91" + (6000000000L + (System.nanoTime() % 999999999)));
        phoneUser.setPhoneVerifiedAt(java.time.Instant.now());
        phoneUser.setEmail(email); // deliberately NOT verified
        phoneUser.setStatus(com.farmers2customers.user.entity.UserStatus.ACTIVE);
        phoneUser.addRole(roleRepository.findByCode("CUSTOMER").orElseThrow());
        userRepository.save(phoneUser);

        // Email OTP verify should fail at account resolution (409 conflict),
        // proving no session was issued for the phone account.
        requestEmailOtp(email);
        String code = lastCode(email);
        MvcResult result = verifyEmailOtp(email, code);
        int status = result.getResponse().getStatus();
        assertThat(status).isIn(401, 409);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("accessToken");
    }

    @Test
    void smsOtp_stillWorks_channelDefaultsToSms() throws Exception {
        // Regression: {phone}-only payload keeps the SMS path.
        String phone = "+91" + (7000000000L + (System.nanoTime() % 999999999));
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk());
    }
}
