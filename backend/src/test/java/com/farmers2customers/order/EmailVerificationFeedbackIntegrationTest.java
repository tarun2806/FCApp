package com.farmers2customers.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.farmers2customers.auth.service.LoggingEmailSender;
import com.farmers2customers.auth.service.LoggingOtpSender;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderDeliveryFeedback;
import com.farmers2customers.order.repository.OrderDeliveryFeedbackRepository;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.service.DeliveryFeedbackService;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;

/**
 * Optional profile-email verification + post-delivery feedback email workflow:
 * verified-email gating, secure expiring single-use links, per-order dedupe,
 * send-status tracking, and the public token-authorized feedback endpoints.
 */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class EmailVerificationFeedbackIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private LoggingEmailSender emailSender;
    @Autowired private UserRepository userRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private OrderDeliveryFeedbackRepository feedbackRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private DeliveryFeedbackService deliveryFeedbackService;

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final String H = "Authorization";

    private String customerToken(String phone) throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}")).andExpect(status().isOk());
        String code = otpSender.lastCodeFor(phone);
        MvcResult r = mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long userId(String phone) {
        return userRepository.findByPhone(phone).orElseThrow().getId();
    }

    /** Fresh customer + profile email saved via PATCH (unverified). */
    private String[] customerWithEmail() throws Exception {
        int n = SEQ.incrementAndGet();
        String phone = "+91" + (8000000000L + n);
        String token = customerToken(phone);
        String email = "cust" + n + "@test.local";
        mvc.perform(patch("/api/v1/users/me").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk());
        return new String[]{token, phone, email};
    }

    private void markEmailVerified(String phone) {
        User u = userRepository.findByPhone(phone).orElseThrow();
        u.setEmailVerifiedAt(Instant.now());
        userRepository.save(u);
    }

    private Store store() {
        int n = SEQ.incrementAndGet();
        Store s = Store.create("FB-" + n, "Feedback Outlet " + n, "Bengaluru");
        s.setLatitude(BigDecimal.valueOf(12.9 + n * 0.001));
        s.setLongitude(BigDecimal.valueOf(77.6 + n * 0.001));
        s.setLocationConfirmed(true); /* test fixture: confirmed physical location */
        s.setStatus(Store.Status.ACTIVE);
        return storeRepository.save(s);
    }

    private Order deliveredOrder(Long userId, Long storeId, String tag) {
        Order o = Order.placed(userId, storeId, "idem-" + tag);
        o.setOrderNumber("F2C-" + tag);
        o.setStatus(Order.Status.DELIVERED.name());
        o.setDeliveredAt(Instant.now());
        o.setAddressSnapshot("{}");
        o.setContactName("Test Customer");
        o.setContactPhone("9999999999");
        o.setSubtotal(BigDecimal.TEN);
        o.setTotalAmount(BigDecimal.TEN);
        return orderRepository.save(o);
    }

    private static String tokenFromEmail(String body, String marker) {
        int i = body.indexOf(marker);
        assertTrue(i >= 0, "email body should contain " + marker);
        return body.substring(i + marker.length()).split("\\s")[0];
    }

    // ---------- email verification ----------

    @Test
    void verificationRequest_requiresAuth() throws Exception {
        mvc.perform(post("/api/v1/users/me/email/verification"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void verificationRequest_withoutEmail_rejected() throws Exception {
        String phone = "+91" + (8100000000L + SEQ.incrementAndGet());
        String token = customerToken(phone);
        mvc.perform(post("/api/v1/users/me/email/verification").header(H, "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void verificationFlow_marksEmailVerified() throws Exception {
        String[] c = customerWithEmail();
        String token = c[0], email = c[2];

        mvc.perform(post("/api/v1/users/me/email/verification").header(H, "Bearer " + token))
                .andExpect(status().isAccepted());

        // Resend cooldown: immediate second request is rate-limited.
        mvc.perform(post("/api/v1/users/me/email/verification").header(H, "Bearer " + token))
                .andExpect(status().isTooManyRequests());

        var msg = emailSender.lastMessageFor(email);
        assertNotNull(msg);
        String rawToken = tokenFromEmail(msg.textBody(), "/verify-email?token=");

        mvc.perform(post("/api/v1/users/me/email/verification/confirm")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + rawToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true));

        assertNotNull(userRepository.findByPhone(c[1]).orElseThrow().getEmailVerifiedAt());

        // Single-use: replaying the same token fails.
        mvc.perform(post("/api/v1/users/me/email/verification/confirm")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + rawToken + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void verificationConfirm_invalidToken_rejected() throws Exception {
        String[] c = customerWithEmail();
        mvc.perform(post("/api/v1/users/me/email/verification/confirm")
                        .header(H, "Bearer " + c[0]).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"not-a-real-token\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void emailChange_clearsVerifiedFlag() throws Exception {
        String[] c = customerWithEmail();
        markEmailVerified(c[1]);
        mvc.perform(patch("/api/v1/users/me").header(H, "Bearer " + c[0])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new" + SEQ.incrementAndGet() + "@test.local\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(false));
    }

    // ---------- delivery feedback ----------

    @Test
    void deliveredOrder_verifiedEmail_sendsFeedbackEmail_once() throws Exception {
        String[] c = customerWithEmail();
        markEmailVerified(c[1]);
        long uid = userId(c[1]);
        Order order = deliveredOrder(uid, store().getId(), "D" + SEQ.incrementAndGet());

        deliveryFeedbackService.handleOrderDelivered(order.getId());
        deliveryFeedbackService.handleOrderDelivered(order.getId()); // idempotent

        var feedback = feedbackRepository.findByOrderId(order.getId()).orElseThrow();
        assertEquals(OrderDeliveryFeedback.STATUS_SENT, feedback.getStatus());
        assertNotNull(feedback.getSentAt());

        var msg = emailSender.lastMessageFor(c[2]);
        assertNotNull(msg);
        org.junit.jupiter.api.Assertions.assertTrue(msg.subject().contains(order.getOrderNumber()));
        assertTrue(feedbackRepository.findByOrderId(order.getId()).isPresent());
    }

    @Test
    void deliveredOrder_unverifiedEmail_skipped() throws Exception {
        String[] c = customerWithEmail(); // email set but NOT verified
        long uid = userId(c[1]);
        Order order = deliveredOrder(uid, store().getId(), "U" + SEQ.incrementAndGet());

        deliveryFeedbackService.handleOrderDelivered(order.getId());

        var feedback = feedbackRepository.findByOrderId(order.getId()).orElseThrow();
        assertEquals(OrderDeliveryFeedback.STATUS_SKIPPED, feedback.getStatus());
        assertNull(emailSender.lastMessageFor(c[2]));
    }

    @Test
    void deliveredOrder_noEmail_skipped() throws Exception {
        String phone = "+91" + (8200000000L + SEQ.incrementAndGet());
        customerToken(phone);
        long uid = userId(phone);
        Order order = deliveredOrder(uid, store().getId(), "N" + SEQ.incrementAndGet());

        deliveryFeedbackService.handleOrderDelivered(order.getId());

        assertEquals(OrderDeliveryFeedback.STATUS_SKIPPED,
                feedbackRepository.findByOrderId(order.getId()).orElseThrow().getStatus());
    }

    @Test
    void deliveredOrder_deliveryUpdatesOptedOut_skipped() throws Exception {
        String[] c = customerWithEmail();
        markEmailVerified(c[1]);
        User u = userRepository.findByPhone(c[1]).orElseThrow();
        u.setNotifyDeliveryUpdates(false);
        userRepository.save(u);
        Order order = deliveredOrder(u.getId(), store().getId(), "O" + SEQ.incrementAndGet());

        deliveryFeedbackService.handleOrderDelivered(order.getId());

        assertEquals(OrderDeliveryFeedback.STATUS_SKIPPED,
                feedbackRepository.findByOrderId(order.getId()).orElseThrow().getStatus());
    }

    @Test
    void feedbackLink_viewSubmit_andSingleUse() throws Exception {
        String[] c = customerWithEmail();
        markEmailVerified(c[1]);
        Order order = deliveredOrder(userId(c[1]), store().getId(), "F" + SEQ.incrementAndGet());
        deliveryFeedbackService.handleOrderDelivered(order.getId());

        String rawToken = tokenFromEmail(emailSender.lastMessageFor(c[2]).textBody(), "/feedback/");

        mvc.perform(get("/api/v1/feedback/" + rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value(order.getOrderNumber()))
                .andExpect(jsonPath("$.submitted").value(false));

        mvc.perform(post("/api/v1/feedback/" + rawToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"comment\":\"Fresh and fast!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submitted").value(true));

        var feedback = feedbackRepository.findByOrderId(order.getId()).orElseThrow();
        assertEquals(5, feedback.getRating());
        assertEquals("Fresh and fast!", feedback.getComment());
        assertNotNull(feedback.getUsedAt());

        // Link is single-use: view shows submitted state, re-submit rejected.
        mvc.perform(get("/api/v1/feedback/" + rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submitted").value(true))
                .andExpect(jsonPath("$.rating").value(5));
        mvc.perform(post("/api/v1/feedback/" + rawToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void feedbackLink_invalidToken_rejected() throws Exception {
        mvc.perform(get("/api/v1/feedback/does-not-exist"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/feedback/does-not-exist").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":3}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void feedbackLink_ratingValidation_enforced() throws Exception {
        String[] c = customerWithEmail();
        markEmailVerified(c[1]);
        Order order = deliveredOrder(userId(c[1]), store().getId(), "V" + SEQ.incrementAndGet());
        deliveryFeedbackService.handleOrderDelivered(order.getId());
        String rawToken = tokenFromEmail(emailSender.lastMessageFor(c[2]).textBody(), "/feedback/");

        mvc.perform(post("/api/v1/feedback/" + rawToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":9}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/feedback/" + rawToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"no rating\"}"))
                .andExpect(status().isBadRequest());
    }
}
