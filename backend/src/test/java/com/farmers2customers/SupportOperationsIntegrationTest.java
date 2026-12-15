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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.LoggingOtpSender;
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
import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.repository.OpsAlertRepository;
import com.farmers2customers.notification.repository.NotificationRepository;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.support.entity.SupportTicket;
import com.farmers2customers.support.repository.SupportTicketRepository;
import com.farmers2customers.support.service.OutletReportService;
import com.farmers2customers.support.service.SupportSlaService;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Phase-7 support operations (OPS-45/46/47/48). Schedulers exercised by direct
 * service calls; the daily-report cron is set to a never-fire expression.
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
        "f2c.jobs.support-sla-delay-ms=3600000",
        "f2c.jobs.outlet-report-cron=0 0 0 31 2 *",
        "f2c.support.first-response-sla-minutes=60",
        "f2c.support.resolution-sla-hours=48"})
@AutoConfigureMockMvc
@Testcontainers
class SupportOperationsIntegrationTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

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
    @Autowired private StoreUserRepository storeUserRepository;
    @Autowired private SupportTicketRepository ticketRepository;
    @Autowired private OpsAlertRepository opsAlertRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SupportSlaService supportSlaService;
    @Autowired private OutletReportService outletReportService;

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
        String email = "supops" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"),
                "Staff", role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private Long staffUserId(String token) throws Exception {
        MvcResult r = mvc.perform(get("/api/v1/users/me").header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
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
        String tag = "sop" + (++counter);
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

    private Order placeCodOrder(String phone) throws Exception {
        Store s = activeStore("SOP-" + (++counter));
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
                        .header("Idempotency-Key", "sop-" + (++counter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"paymentMethod\":\"COD\","
                                + "\"deliveryMode\":\"ON_DEMAND\"}"))
                .andExpect(status().isCreated());
        return orderRepository.findAll().stream()
                .filter(o -> o.getStoreId().equals(s.getId()))
                .max(java.util.Comparator.comparing(Order::getId)).orElseThrow();
    }

    private long createTicket(String token, String category, String subject) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/support/tickets").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"" + category + "\",\"subject\":\"" + subject
                                + "\",\"description\":\"help please\"}"))
                .andExpect(status().isCreated()).andReturn();
        JsonNode ticket = objectMapper.readTree(r.getResponse().getContentAsString())
                .get("ticket");
        return ticket.get("id").asLong();
    }

    private void staffReply(String staffToken, long ticketId, String body) throws Exception {
        mvc.perform(post("/api/v1/admin/support/tickets/" + ticketId + "/messages")
                        .header(H, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"" + body + "\"}"))
                .andExpect(status().isCreated());
    }

    /** Backdates a datetime column; UTC wall-clock string per audit §5c. */
    private void backdate(String column, String table, Long id, Instant when) {
        String utc = when.atOffset(java.time.ZoneOffset.UTC).toLocalDateTime()
                .format(java.time.format.DateTimeFormatter
                        .ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS"));
        jdbc.update("UPDATE " + table + " SET " + column + " = ? WHERE id = ?", utc, id);
    }

    // ---------- OPS-45: auto-routing ----------

    @Test
    void ticketCreation_autoRoutesPriorityAndAssignee() throws Exception {
        String support = staffToken("SUPPORT_STAFF");
        Long supportUserId = staffUserId(support);
        String customer = customerToken("+919830000001");

        long refundTicket = createTicket(customer, "REFUND", "Need my refund");
        SupportTicket rt = ticketRepository.findById(refundTicket).orElseThrow();
        assertThat(rt.getPriority()).isEqualTo("HIGH");
        assertThat(rt.getAssignedTo()).isEqualTo(supportUserId);

        long accountTicket = createTicket(customer, "ACCOUNT", "Change my name");
        SupportTicket at = ticketRepository.findById(accountTicket).orElseThrow();
        assertThat(at.getPriority()).isEqualTo("NORMAL");
        // least-loaded routing: refund ticket already on the only agent,
        // account ticket still lands on them (only SUPPORT_STAFF in scope)
        assertThat(at.getAssignedTo()).isEqualTo(supportUserId);
    }

    // ---------- OPS-46: SLA sweep ----------

    @Test
    void slaSweep_breachesOnce_andClearsOnStaffReply() throws Exception {
        String support = staffToken("SUPPORT_STAFF");
        String customer = customerToken("+919830000002");
        long ticketId = createTicket(customer, "ORDER", "Where is my order");

        // age the ticket past both SLA windows (60min first-response, 48h resolution)
        backdate("created_at", "support_tickets", ticketId, Instant.now().minus(3, ChronoUnit.DAYS));

        assertThat(supportSlaService.sweepSupportSla()).isEqualTo(2);
        assertThat(opsAlertRepository
                .findByDedupeKey("support-fr-" + ticketId)).isPresent();
        assertThat(opsAlertRepository
                .findByDedupeKey("support-res-" + ticketId)).isPresent();
        assertThat(opsAlertRepository.findByDedupeKey("support-fr-" + ticketId).get().getKind())
                .isEqualTo(OpsAlert.KIND_SUPPORT_FIRST_RESPONSE_BREACHED);

        // idempotent — same breaches do not re-alert
        assertThat(supportSlaService.sweepSupportSla()).isZero();

        // staff reply stamps first_staff_reply_at and notifies the customer
        Long customerId = userIdFor(customer);
        staffReply(support, ticketId, "Looking into it");
        SupportTicket t = ticketRepository.findById(ticketId).orElseThrow();
        assertThat(t.getFirstStaffReplyAt()).isNotNull();
        assertThat(notificationRepository
                .findByUserIdOrderByCreatedAtDesc(customerId,
                        org.springframework.data.domain.Pageable.ofSize(20)).getContent()
                .stream().anyMatch(n -> "SUPPORT_REPLY".equals(n.getType()))).isTrue();

        // next sweep: first-response no longer breaches (resolution still open —
        // its alert already exists, so still zero new)
        assertThat(supportSlaService.sweepSupportSla()).isZero();
    }

    // ---------- OPS-47: unread summary + reply preference ----------

    @Test
    void unreadSummary_andSupportReplyPreference() throws Exception {
        String support = staffToken("SUPPORT_STAFF");
        String customer = customerToken("+919830000003");
        Long customerId = userIdFor(customer);
        long ticketId = createTicket(customer, "ACCOUNT", "Pref test");

        // staff reply → customer unread summary shows 1 ticket / 1 message
        staffReply(support, ticketId, "first reply");
        MvcResult r = mvc.perform(get("/api/v1/support/tickets/unread-summary")
                        .header(H, "Bearer " + customer))
                .andExpect(status().isOk()).andReturn();
        JsonNode sum = objectMapper.readTree(r.getResponse().getContentAsString());
        assertThat(sum.get("tickets").asLong()).isEqualTo(1);
        assertThat(sum.get("messages").asLong()).isEqualTo(1);

        // opt out of support updates → next reply sends no notification
        userRepository.findById(customerId).ifPresent(u -> {
            u.setNotifySupportUpdates(false);
            userRepository.save(u);
        });
        long before = notificationRepository
                .findByUserIdOrderByCreatedAtDesc(customerId,
                        org.springframework.data.domain.Pageable.ofSize(50)).getContent().stream()
                .filter(n -> "SUPPORT_REPLY".equals(n.getType())).count();
        staffReply(support, ticketId, "second reply");
        long after = notificationRepository
                .findByUserIdOrderByCreatedAtDesc(customerId,
                        org.springframework.data.domain.Pageable.ofSize(50)).getContent().stream()
                .filter(n -> "SUPPORT_REPLY".equals(n.getType())).count();
        assertThat(after).isEqualTo(before);

        // viewing the ticket clears the customer unread cursor
        mvc.perform(get("/api/v1/support/tickets/" + ticketId).header(H, "Bearer " + customer))
                .andExpect(status().isOk());
        MvcResult r2 = mvc.perform(get("/api/v1/support/tickets/unread-summary")
                        .header(H, "Bearer " + customer))
                .andExpect(status().isOk()).andReturn();
        JsonNode sum2 = objectMapper.readTree(r2.getResponse().getContentAsString());
        assertThat(sum2.get("messages").asLong()).isZero();
    }

    // ---------- OPS-48: daily outlet report ----------

    @Test
    void dailyOutletReport_notifiesStoreStaff_withYesterdayMetrics() throws Exception {
        Store store = activeStore("RPT-" + (++counter));
        // outlet manager mapped to the store receives the report
        String managerToken = staffToken("OUTLET_MANAGER");
        Long managerId = staffUserId(managerToken);
        storeUserRepository.save(new StoreUser(store.getId(), managerId, true));

        // an order placed yesterday IST, delivered
        Order o = placeCodOrder("+919830000004");
        // move the order onto our report store is complex — instead place the
        // order then re-point storeId is unsafe; use the order's own store:
        Store orderStore = storeRepository.findById(o.getStoreId()).orElseThrow();
        storeUserRepository.save(new StoreUser(orderStore.getId(), managerId, true));
        o.setStatus("DELIVERED");
        o.setDeliveredAt(Instant.now().minus(20, ChronoUnit.HOURS));
        orderRepository.save(o);
        backdate("placed_at", "orders", o.getId(),
                LocalDate.now(IST).minusDays(1).atTime(12, 0).atZone(IST).toInstant());
        backdate("delivered_at", "orders", o.getId(),
                LocalDate.now(IST).minusDays(1).atTime(14, 0).atZone(IST).toInstant());

        int sent = outletReportService.sweepDailyOutletReports();
        assertThat(sent).isGreaterThanOrEqualTo(1);

        // the manager gets an OUTLET_DAILY_REPORT notification for the order's store
        assertThat(notificationRepository
                .findByUserIdOrderByCreatedAtDesc(managerId,
                        org.springframework.data.domain.Pageable.ofSize(20)).getContent()
                .stream().anyMatch(n -> "OUTLET_DAILY_REPORT".equals(n.getType())
                        && n.getBody() != null && n.getBody().contains("Orders:"))).isTrue();
    }
}
