package com.farmers2customers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Rate-limit 429 + standard headers on auth endpoints. */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=true"})
@AutoConfigureMockMvc
@Testcontainers
class OtpRateLimitTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;

    @Test
    void otpRequest_rateLimited_returns429WithHeaders() throws Exception {
        // otp/request allows 10/hour per IP — the 11th must be rejected.
        // Distinct phones avoid tripping the per-phone OTP limit first.
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"phone\":\"+9197000003" + String.format("%02d", i) + "\"}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"+919700000399\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().exists("RateLimit-Limit"))
                .andExpect(header().exists("RateLimit-Remaining"))
                .andExpect(header().exists("RateLimit-Reset"));
    }

    @Test
    void guestCart_rateLimited_returns429() throws Exception {
        // Unauthenticated /api/v1/cart/** calls share a 300/hour/IP bucket —
        // the 301st must be rejected with the standard 429 contract.
        for (int i = 0; i < 300; i++) {
            mvc.perform(getCart());
        }
        mvc.perform(getCart())
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string("RateLimit-Limit", "300"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder getCart() {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/cart")
                .header("X-Guest-Token", "123e4567-e89b-42d3-a456-426614174000");
    }
}
