package com.farmers2customers.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import com.farmers2customers.auth.repository.RefreshTokenRepository;
import com.farmers2customers.auth.service.LoggingOtpSender;
import com.farmers2customers.notification.repository.DeviceTokenRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.entity.UserStatus;
import com.farmers2customers.user.repository.AddressRepository;
import com.farmers2customers.user.repository.UserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * End-to-end Google Play account-deletion compliance tests against MySQL (Testcontainers):
 * PII anonymization, refresh-token revocation, device push-token cleanup, address soft-deletion,
 * subsequent auth rejection, and idempotency.
 */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=false"})
@AutoConfigureMockMvc
@Testcontainers
class AccountDeletionIntegrationTest {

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
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private DeviceTokenRepository deviceTokenRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private UserAccountServiceImpl userAccountService;

    @Test
    void deleteMe_anonymizesPii_revokesRefreshTokens_cleansDevicesAndAddresses_andIsIdempotent() throws Exception {
        String phone = "+919876543299";
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"SMS\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk());

        String otp = otpSender.lastCodeFor(phone);
        MvcResult login = mvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"SMS\",\"phone\":\"" + phone + "\",\"code\":\"" + otp + "\"}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(login.getResponse().getContentAsString());
        String accessToken = body.get("accessToken").asText();
        String refreshToken = body.get("refreshToken").asText();
        long userId = body.get("user").get("id").asLong();

        mvc.perform(patch("/api/v1/users/me")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Test Customer\",\"email\":\"del@f2c.test\"}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/notifications/devices")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"platform\":\"ANDROID\",\"token\":\"ExponentPushToken[test-token-1]\"}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/addresses")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "label":"Home",
                                  "contactName":"Test Customer",
                                  "contactPhone":"+919876543299",
                                  "line1":"12 Main Road",
                                  "area":"HSR Layout",
                                  "city":"Bengaluru",
                                  "state":"Karnataka",
                                  "pincode":"560102"
                                }
                                """))
                .andExpect(status().isCreated());

        // Trigger account deletion
        mvc.perform(delete("/api/v1/users/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isAccepted());

        User deleted = userRepository.findById(userId).orElseThrow();
        assertThat(deleted.getStatus()).isEqualTo(UserStatus.DELETED);
        assertThat(deleted.getPhone()).isNull();
        assertThat(deleted.getEmail()).isNull();
        assertThat(deleted.getFullName()).isEqualTo("Deleted User");

        assertThat(refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId)).isEmpty();
        assertThat(deviceTokenRepository.findByUserIdAndActiveTrue(userId)).isEmpty();
        assertThat(addressRepository.findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtAsc(userId)).isEmpty();

        // Refresh token must no longer work
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized());

        // Old access token must be rejected because account is DELETED
        mvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isForbidden());

        // Idempotent repeat invocation does not throw
        userAccountService.requestAccountDeletion(userId);
    }
}
