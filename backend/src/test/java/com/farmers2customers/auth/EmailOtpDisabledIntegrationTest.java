package com.farmers2customers.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;

/**
 * Customer sign-in is mobile-number OTP only. Email OTP was removed as a
 * login channel — these tests prove the route rejects it server-side (not
 * merely hidden in the UI), while SMS OTP and the optional profile email
 * field remain unaffected.
 */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class EmailOtpDisabledIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;

    @Test
    void emailChannel_otpRequest_isRejected() throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"EMAIL\",\"email\":\"shopper@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("mobile number")));
    }

    @Test
    void emailChannel_otpVerify_isRejected() throws Exception {
        mvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"EMAIL\",\"email\":\"shopper@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void emailChannel_lowercase_isRejected() throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"email\",\"email\":\"shopper@example.com\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownChannel_stillRejected() throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"PIGEON\",\"email\":\"a@b.com\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void smsChannel_defaultStillWorks() throws Exception {
        // Regression: {phone}-only payload keeps the SMS path.
        String phone = "+91" + (7000000000L + (System.nanoTime() % 999999999));
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresInSeconds").value(300));
    }

    @Test
    void explicitSmsChannel_stillWorks() throws Exception {
        String phone = "+91" + (8000000000L + (System.nanoTime() % 999999999));
        mvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"SMS\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk());
    }
}
