package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.LoggingOtpSender;
import com.farmers2customers.auth.repository.OtpSendAttemptRepository;
import com.farmers2customers.auth.entity.OtpSendAttempt;
import com.farmers2customers.cart.entity.Cart;
import com.farmers2customers.cart.repository.CartRepository;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.entity.StoreProduct;
import com.farmers2customers.catalog.entity.StoreProductPrice;
import com.farmers2customers.catalog.repository.CategoryRepository;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.catalog.repository.StoreProductPriceRepository;
import com.farmers2customers.catalog.repository.StoreProductRepository;
import com.farmers2customers.common.event.CustomerRegisteredEvent;
import com.farmers2customers.notification.email.TransactionalEmailListener;
import com.farmers2customers.notification.entity.CrmTouch;
import com.farmers2customers.notification.entity.Notification;
import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.repository.CrmTouchRepository;
import com.farmers2customers.notification.repository.NotificationRepository;
import com.farmers2customers.notification.repository.OpsAlertRepository;
import com.farmers2customers.notification.service.CustomerEngagementService;
import com.farmers2customers.notification.service.OpsHealthService;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.Payment;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Phase-6 customer engagement (CRM-39/40/41/42/44). Quiet hours are disabled
 * (start == end) so sends are deterministic; the quiet-window computation is
 * covered by {@code CustomerEngagementQuietHoursTest}. Scheduler jobs are
 * exercised by direct service calls.
 */
@SpringBootTest(properties = {
        "f2c.security.rate-limit-enabled=false",
        "f2c.events.outbox.enabled=false",
        "f2c.jobs.initial-delay-ms=3600000",
        "f2c.jobs.reservation-expiry-delay-ms=3600000",
        "f2c.jobs.delivery-dispatch-delay-ms=3600000",
        "f2c.jobs.delivery-dispatch-sweep-delay-ms=3600000",
        "f2c.jobs.order-ops-delay-ms=3600000",
        "f2c.jobs.inventory-automation-delay-ms=3600000",
        "f2c.jobs.outlet-schedule-delay-ms=3600000",
        "f2c.jobs.delivery-ops-delay-ms=3600000",
        "f2c.jobs.notification-dispatch-delay-ms=3600000",
        "f2c.jobs.webhook-retry-delay-ms=3600000",
        "f2c.jobs.payment-reconcile-delay-ms=3600000",
        "f2c.jobs.payment-timeout-delay-ms=3600000",
        "f2c.jobs.payment-anomaly-delay-ms=3600000",
        "f2c.jobs.cod-settlement-delay-ms=3600000",
        "f2c.jobs.crm-engagement-delay-ms=3600000",
        "f2c.jobs.ops-health-delay-ms=3600000",
        "f2c.crm.quiet-start=00:00",
        "f2c.crm.quiet-end=00:00",
        "f2c.ops.otp.min-attempts=3",
        "f2c.ops.push.min-notifications=10"})
@AutoConfigureMockMvc
@Testcontainers
class CustomerEngagementIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreSettingRepository settingRepository;
    @Autowired private StoreProductRepository storeProductRepository;
    @Autowired private StoreProductPriceRepository priceRepository;
    @Autowired private StoreInventoryRepository inventoryRepository;
    @Autowired private CartRepository cartRepository;
    @Autowired private CrmTouchRepository crmTouchRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private OpsAlertRepository opsAlertRepository;
    @Autowired private OtpSendAttemptRepository otpAttemptRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private TransactionalEmailListener emailListener;
    @Autowired private CustomerEngagementService engagementService;
    @Autowired private OpsHealthService opsHealthService;

    private static int counter = 0;
    private static int storeSeq = 0;
    private static final String H = "Authorization";

    // ---------- fixtures ----------

    private String customerToken(String phone) throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}")).andExpect(status().isOk());
        String code = otpSender.lastCodeFor(phone);
        MvcResult r = mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private Long userIdFor(String token) throws Exception {
        MvcResult r = mvc.perform(get("/api/v1/users/me").header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private String staffToken(String role) throws Exception {
        String email = "crmops" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"),
                "Staff", role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private Store activeStore(String code) {
        double la = 12.9000 + (++storeSeq) * 0.01;
        double ln = 77.6000 + storeSeq * 0.01;
        Store s = Store.create(code, "Outlet " + code, "Bengaluru");
        s.setLatitude(BigDecimal.valueOf(la));
        s.setLongitude(BigDecimal.valueOf(ln));
        s.setLocationConfirmed(true);
        s.setStatus(Store.Status.ACTIVE);
        s.setAcceptsOrders(true);
        Store saved = storeRepository.save(s);
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_radius_km", "10"));
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_fee", "30"));
        return saved;
    }

    private long offerVariant(Store store) {
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "crm" + (++counter);
        Product p = Product.create("SKU-" + tag, "slug-" + tag, "Item " + tag, catId, "KG");
        p.setTrackByVariant(true);
        productRepository.save(p);
        ProductVariant v = variantRepository.save(ProductVariant.create(p.getId(), "1 kg", "VS-" + tag));
        v.setUnit("KG");
        v.setUnitQuantity(BigDecimal.ONE);
        v.setBaseUnitQuantity(BigDecimal.ONE);
        variantRepository.save(v);
        StoreProduct sp = StoreProduct.of(store.getId(), p.getId(), v.getId());
        sp.setOffered(true);
        sp.setAvailabilityStatus("IN_STOCK");
        storeProductRepository.save(sp);
        priceRepository.save(StoreProductPrice.of(store.getId(), p.getId(), v.getId(),
                new BigDecimal("50.00"), null, LocalDate.now().minusDays(1), null));
        StoreInventory inv = StoreInventory.of(store.getId(), p.getId(), v.getId());
        inv.setQuantityOnHand(new BigDecimal("10"));
        inv.setLowStockThreshold(BigDecimal.ONE);
        inventoryRepository.save(inv);
        return v.getId();
    }

    private long createAddress(String token, String phone, Store s) throws Exception {
        String mobile = phone.replaceAll("\\D", "");
        if (mobile.length() > 10) mobile = mobile.substring(mobile.length() - 10);
        MvcResult r = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"" + mobile
                                + "\",\"line1\":\"1 St\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                                + "\"pincode\":\"560102\",\"latitude\":" + s.getLatitude()
                                + ",\"longitude\":" + s.getLongitude() + "}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    /** Leaves an ACTIVE cart with one item for the user (no checkout). */
    private Cart abandonableCart(String phone) throws Exception {
        Store s = activeStore("CRM-" + (++counter));
        long variantId = offerVariant(s);
        String token = customerToken(phone);
        long addressId = createAddress(token, phone, s);
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        return cartRepository.findByUserId(userIdFor(token)).orElseThrow();
    }

    private Order placeCodOrder(String phone) throws Exception {
        Store s = activeStore("ORD-" + (++counter));
        long variantId = offerVariant(s);
        String token = customerToken(phone);
        long addressId = createAddress(token, phone, s);
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "crm-" + (++counter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"paymentMethod\":\"COD\","
                                + "\"deliveryMode\":\"ON_DEMAND\"}"))
                .andExpect(status().isCreated());
        return orderRepository.findAll().stream()
                .filter(o -> o.getStoreId().equals(s.getId()))
                .max(java.util.Comparator.comparing(Order::getId)).orElseThrow();
    }

    /** Marks an order DELIVERED with a CAPTURED payment paid at {@code paidAt}. */
    private void markDelivered(Order o, Instant paidAt) {
        o.setStatus("DELIVERED");
        o.setDeliveredAt(paidAt);
        orderRepository.save(o);
        Payment p = paymentRepository.findFirstByOrderIdOrderByIdDesc(o.getId()).orElseThrow();
        p.setStatus("CAPTURED");
        p.setPaidAt(paidAt);
        paymentRepository.save(p);
    }

    private void setConsent(Long userId, boolean promotions) {
        userRepository.findById(userId).ifPresent(u -> {
            u.setNotifyPromotions(promotions);
            u.setMarketingConsent(promotions);
            userRepository.save(u);
        });
    }

    /** Backdates a datetime column; UTC wall-clock string per audit §5c. */
    private void backdate(String column, String table, Long id, Instant when) {
        String utc = when.atOffset(java.time.ZoneOffset.UTC).toLocalDateTime()
                .format(java.time.format.DateTimeFormatter
                        .ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS"));
        jdbc.update("UPDATE " + table + " SET " + column + " = ? WHERE id = ?", utc, id);
    }

    private List<Notification> notificationsFor(Long userId) {
        return notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId, Pageable.ofSize(50)).getContent();
    }

    // ---------- CRM-41: abandoned cart ----------

    @Test
    void abandonedCart_sendsOnce_onlyWithConsent_andSkipsEmptyCart() throws Exception {
        // consented user, stale cart
        String phone = "+919820000001";
        Cart cart = abandonableCart(phone);
        Long userId = cart.getUserId();
        setConsent(userId, true);
        backdate("updated_at", "carts", cart.getId(), Instant.now().minus(3, ChronoUnit.HOURS));

        // opted-out user, stale cart
        String phone2 = "+919820000002";
        Cart cart2 = abandonableCart(phone2);
        backdate("updated_at", "carts", cart2.getId(), Instant.now().minus(3, ChronoUnit.HOURS));

        int sent = engagementService.sweepAbandonedCarts();
        assertThat(sent).isEqualTo(1);

        assertThat(notificationsFor(userId).stream()
                .anyMatch(n -> "CART_ABANDON".equals(n.getType()))).isTrue();
        assertThat(crmTouchRepository.findByDedupeKey("cart-abandon-" + cart.getId())).isPresent();
        // opted-out user got nothing
        assertThat(notificationsFor(cart2.getUserId()).stream()
                .noneMatch(n -> "CART_ABANDON".equals(n.getType()))).isTrue();

        // second sweep — exactly once
        assertThat(engagementService.sweepAbandonedCarts()).isZero();
        assertThat(notificationsFor(userId).stream()
                .filter(n -> "CART_ABANDON".equals(n.getType())).count()).isEqualTo(1);
    }

    // ---------- CRM-42: reorder reminder ----------

    @Test
    void reorderReminder_firesAfterMeasuredInterval_onlyWithConsent() throws Exception {
        String phone = "+919820000003";
        Instant t1 = Instant.now().minus(20, ChronoUnit.DAYS);
        Instant t2 = Instant.now().minus(10, ChronoUnit.DAYS);
        Order o1 = placeCodOrder(phone);
        markDelivered(o1, t1);
        Order o2 = placeCodOrder(phone);
        markDelivered(o2, t2);
        Long userId = o2.getUserId();
        setConsent(userId, true);

        // non-consented repeat customer — two delivered orders, same cadence
        String phone2 = "+919820000004";
        Order p1 = placeCodOrder(phone2);
        markDelivered(p1, t1);
        Order p2 = placeCodOrder(phone2);
        markDelivered(p2, t2);

        int sent = engagementService.sweepReorderReminders();
        assertThat(sent).isEqualTo(1);

        assertThat(notificationsFor(userId).stream()
                .anyMatch(n -> "REORDER".equals(n.getType()))).isTrue();
        assertThat(crmTouchRepository.findByDedupeKey("reorder-" + userId + "-" + o2.getId()))
                .isPresent();
        assertThat(notificationsFor(p2.getUserId()).stream()
                .noneMatch(n -> "REORDER".equals(n.getType()))).isTrue();

        // idempotent
        assertThat(engagementService.sweepReorderReminders()).isZero();
    }

    // ---------- CRM-39: welcome ----------

    @Test
    void welcomeNotification_isExactlyOncePerUser() throws Exception {
        String phone = "+919820000005";
        String token = customerToken(phone);
        Long userId = userIdFor(token);

        // Direct handler invocations (legacy path + future outbox redelivery).
        emailListener.handleCustomerRegistered(new CustomerRegisteredEvent(userId, "SMS"));
        emailListener.handleCustomerRegistered(new CustomerRegisteredEvent(userId, "SMS"));

        assertThat(crmTouchRepository.findByDedupeKey("welcome-" + userId)).isPresent();
        assertThat(notificationsFor(userId).stream()
                .filter(n -> "WELCOME".equals(n.getType())).count()).isEqualTo(1);
    }

    // ---------- CRM-40: OTP send health ----------

    @Test
    void otpSendDegradation_raisesOpsAlert_andAckResolveWorkflow() throws Exception {
        // Enough failures to stay above the ratio even with successful OTP
        // sends recorded by earlier tests in this class.
        for (int i = 0; i < 20; i++) {
            otpAttemptRepository.save(OtpSendAttempt.of("SMS", false, "provider timeout"));
        }
        otpAttemptRepository.save(OtpSendAttempt.of("SMS", true, null));

        assertThat(opsHealthService.sweepOtpSendHealth()).isTrue();
        // same window bucket — dedupe keeps it at one alert
        assertThat(opsHealthService.sweepOtpSendHealth()).isFalse();

        OpsAlert alert = opsAlertRepository
                .findByDedupeKeyContaining("otp-send-degraded-").stream().findFirst().orElseThrow();
        assertThat(alert.getKind()).isEqualTo(OpsAlert.KIND_OTP_SEND_DEGRADED);
        assertThat(alert.getStatus()).isEqualTo("OPEN");

        String ops = staffToken("SUPER_ADMIN");
        mvc.perform(get("/api/v1/admin/ops/alerts?status=OPEN").header(H, "Bearer " + ops))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + alert.getId() + ")].kind")
                        .value(org.hamcrest.Matchers.hasItem("OTP_SEND_DEGRADED")));

        String outlet = staffToken("OUTLET_MANAGER");
        mvc.perform(get("/api/v1/admin/ops/alerts").header(H, "Bearer " + outlet))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/admin/ops/alerts/" + alert.getId() + "/acknowledge")
                        .header(H, "Bearer " + ops))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKED"));
        mvc.perform(post("/api/v1/admin/ops/alerts/" + alert.getId() + "/resolve")
                        .header(H, "Bearer " + ops))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    // ---------- CRM-44: push/notification health ----------

    @Test
    void pushDeliveryDegradation_raisesOpsAlert() throws Exception {
        Long userId = userIdFor(customerToken("+919820000006"));
        for (int i = 0; i < 40; i++) {
            Notification n = Notification.of(userId, "TEST", "PUSH", "t" + i, "b", null);
            n.markFailed();
            notificationRepository.save(n);
        }
        assertThat(opsHealthService.sweepPushHealth()).isTrue();
        assertThat(opsAlertRepository.findByDedupeKeyContaining("push-degraded-")
                .stream().findFirst()).isPresent();
    }
}
