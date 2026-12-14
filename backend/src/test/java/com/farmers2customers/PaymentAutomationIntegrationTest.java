package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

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
import com.farmers2customers.cart.entity.StockReservation;
import com.farmers2customers.cart.repository.StockReservationRepository;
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
import com.farmers2customers.common.scheduler.SchedulerJobs;
import com.farmers2customers.inventory.service.InventoryService;
import com.farmers2customers.notification.repository.NotificationRepository;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.Payment;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.repository.OrderStatusHistoryRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.order.service.OrderService;
import com.farmers2customers.payment.entity.CodSettlement;
import com.farmers2customers.payment.entity.FinanceAlert;
import com.farmers2customers.payment.entity.Refund;
import com.farmers2customers.payment.repository.CodSettlementRepository;
import com.farmers2customers.payment.repository.FinanceAlertRepository;
import com.farmers2customers.payment.repository.RefundRepository;
import com.farmers2customers.payment.service.CodSettlementService;
import com.farmers2customers.payment.service.PaymentAnomalyService;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Phase-5 payment operations (PAY-35/36/37/38 + ORD-06). Razorpay keys are
 * left unconfigured so gateway calls fail fast locally; the webhook secret
 * is set so signed webhook payloads still verify. Scheduler jobs are
 * exercised by direct service/SchedulerJobs calls.
 */
@SpringBootTest(properties = {
        "f2c.security.rate-limit-enabled=false",
        "f2c.payments.razorpay.webhook-secret=test_webhook_secret",
        "f2c.events.outbox.enabled=false",
        "f2c.jobs.initial-delay-ms=3600000",
        "f2c.jobs.payment-reconcile-delay-ms=3600000",
        "f2c.jobs.payment-timeout-delay-ms=3600000",
        "f2c.jobs.payment-anomaly-delay-ms=3600000",
        "f2c.jobs.cod-settlement-delay-ms=3600000",
        "f2c.payments.anomaly.large-refund-amount=100",
        "f2c.payments.anomaly.failure-burst-count=3",
        "f2c.payments.anomaly.refund-velocity-count=100",
        "f2c.payments.anomaly.volume-spike-min-count=100000"})
@AutoConfigureMockMvc
@Testcontainers
class PaymentAutomationIntegrationTest {

    private static final String WH_SECRET = "test_webhook_secret";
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
    @Autowired private StockReservationRepository reservationRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private OrderStatusHistoryRepository historyRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private RefundRepository refundRepository;
    @Autowired private FinanceAlertRepository financeAlertRepository;
    @Autowired private CodSettlementRepository codSettlementRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private SchedulerJobs schedulerJobs;
    @Autowired private OrderService orderService;
    @Autowired private CodSettlementService codSettlementService;
    @Autowired private PaymentAnomalyService paymentAnomalyService;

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

    private String staffToken(String role) throws Exception {
        String email = "payops" + (++counter) + "@test.local";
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
        String tag = "pop" + (++counter);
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

    /** Places a COD order (mutated to ONLINE by callers that need it). */
    private Order placeOrder(String phone, Store s, long variantId) throws Exception {
        String token = customerToken(phone);
        long addressId = createAddress(token, phone, s);
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "pop-" + (++counter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"paymentMethod\":\"COD\","
                                + "\"deliveryMode\":\"ON_DEMAND\"}"))
                .andExpect(status().isCreated());
        return orderRepository.findAll().stream()
                .filter(o -> o.getStoreId().equals(s.getId()))
                .max(java.util.Comparator.comparing(Order::getId)).orElseThrow();
    }

    private Order placeCodOrder(String phone) throws Exception {
        Store s = activeStore("POP-" + (++counter));
        long variantId = offerVariant(s);
        return placeOrder(phone, s, variantId);
    }

    private Payment latestPayment(Order o) {
        return paymentRepository.findFirstByOrderIdOrderByIdDesc(o.getId()).orElseThrow();
    }

    /** Converts the order's payment to an ONLINE/Razorpay payment. */
    private Payment asOnlinePayment(Order o, String providerOrderId) {
        Payment p = latestPayment(o);
        p.setMethod("ONLINE");
        p.setProvider("RAZORPAY");
        p.setProviderOrderId(providerOrderId);
        return paymentRepository.save(p);
    }

    /**
     * Backdates a created_at column. Hibernate reads datetime columns as UTC
     * (hibernate.jdbc.time_zone=UTC), so the stored wall-clock must be the
     * UTC rendering of the instant — a bound Timestamp would be shifted by
     * the JDBC connection timezone instead.
     */
    private void backdateCreatedAt(String table, Long id, Instant when) {
        String utc = when.atOffset(java.time.ZoneOffset.UTC).toLocalDateTime()
                .format(java.time.format.DateTimeFormatter
                        .ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS"));
        jdbc.update("UPDATE " + table + " SET created_at = ? WHERE id = ?", utc, id);
    }

    private static String hmac(String secret, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    // ---------- PAY-35: stuck refunds + finance alert queue ----------

    @Test
    void stuckRefund_raisesDedupedFinanceAlert_andAckResolveWorkflow() throws Exception {
        Order o = placeCodOrder("+919810000001");
        Payment p = latestPayment(o);
        p.setStatus("CAPTURED");
        p.setPaidAt(Instant.now());
        paymentRepository.save(p);

        // Gateway refund left REQUESTED (uncertain provider outcome), aged >15min.
        Refund refund = refundRepository.save(Refund.of(p.getId(), o.getId(),
                new BigDecimal("10.00"), "test", "GATEWAY", "pop-idem-" + (++counter), null));
        backdateCreatedAt("refunds", refund.getId(),
                Instant.now().minus(1, ChronoUnit.DAYS));

        schedulerJobs.reconcileStalePayments();
        schedulerJobs.reconcileStalePayments(); // idempotent — dedupe key

        FinanceAlert alert = financeAlertRepository
                .findByDedupeKey("REFUND_STUCK:" + refund.getId()).orElseThrow();
        assertThat(alert.getKind()).isEqualTo(FinanceAlert.KIND_REFUND_STUCK);
        assertThat(alert.getStatus()).isEqualTo("OPEN");
        assertThat(financeAlertRepository.findByDedupeKey("REFUND_STUCK:" + refund.getId()))
                .isPresent();

        String finance = staffToken("FINANCE_STAFF");
        // visible in the queue
        mvc.perform(get("/api/v1/admin/finance/alerts?status=OPEN")
                        .header(H, "Bearer " + finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + alert.getId() + ")].kind")
                        .value(org.hamcrest.Matchers.hasItem("REFUND_STUCK")));

        // outlet staff cannot see finance alerts
        String outlet = staffToken("OUTLET_MANAGER");
        mvc.perform(get("/api/v1/admin/finance/alerts")
                        .header(H, "Bearer " + outlet))
                .andExpect(status().isForbidden());

        // acknowledge -> ACKED, resolve -> RESOLVED, double-ack rejected
        mvc.perform(post("/api/v1/admin/finance/alerts/" + alert.getId() + "/acknowledge")
                        .header(H, "Bearer " + finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKED"));
        mvc.perform(post("/api/v1/admin/finance/alerts/" + alert.getId() + "/acknowledge")
                        .header(H, "Bearer " + finance))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/admin/finance/alerts/" + alert.getId() + "/resolve")
                        .header(H, "Bearer " + finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    // ---------- ORD-06: pending-payment timeout ----------

    @Test
    void paymentTimeout_expiresUnpaidOnlineOrder_butNotCodOrFresh() throws Exception {
        Order stale = placeCodOrder("+919810000002");
        Payment stalePay = asOnlinePayment(stale, null);
        backdateCreatedAt("payments", stalePay.getId(), Instant.now().minus(3, ChronoUnit.DAYS));

        Order fresh = placeCodOrder("+919810000003");
        asOnlinePayment(fresh, null);

        Order cod = placeCodOrder("+919810000004");
        Payment codPay = latestPayment(cod);
        backdateCreatedAt("payments", codPay.getId(), Instant.now().minus(3, ChronoUnit.DAYS));

        int expired = orderService.expireUnpaidOrders(Instant.now().minus(1, ChronoUnit.HOURS));
        assertThat(expired).isEqualTo(1);

        Order reloaded = orderRepository.findById(stale.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo("CANCELLED");
        assertThat(reloaded.getCancelReason()).isEqualTo("PAYMENT_TIMEOUT");
        Payment rp = paymentRepository.findById(stalePay.getId()).orElseThrow();
        assertThat(rp.getStatus()).isEqualTo("EXPIRED");
        assertThat(rp.getFailureReason()).isEqualTo("payment-timeout");

        // reservations released
        var reservations = reservationRepository.findByReferenceTypeAndReferenceIdAndStatus(
                InventoryService.REF_ORDER, stale.getId(), StockReservation.Status.ACTIVE.name());
        assertThat(reservations).isEmpty();
        var released = reservationRepository.findByReferenceTypeAndReferenceIdAndStatus(
                InventoryService.REF_ORDER, stale.getId(), StockReservation.Status.RELEASED.name());
        assertThat(released).isNotEmpty();

        // history + customer notification
        assertThat(historyRepository.findByOrderIdOrderByCreatedAtAsc(stale.getId()).stream()
                .anyMatch(h -> "CANCELLED".equals(h.getToStatus()))).isTrue();
        Long userId = reloaded.getUserId();
        assertThat(notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId, Pageable.ofSize(20)).getContent().stream()
                .anyMatch(n -> "ORDER_STATUS".equals(n.getType()))).isTrue();

        // fresh ONLINE and old COD orders untouched
        assertThat(orderRepository.findById(fresh.getId()).orElseThrow().getStatus()).isEqualTo("PLACED");
        assertThat(orderRepository.findById(cod.getId()).orElseThrow().getStatus()).isEqualTo("PLACED");
        assertThat(paymentRepository.findById(codPay.getId()).orElseThrow().getStatus()).isEqualTo("INITIATED");
    }

    @Test
    void lateCapture_afterPaymentTimeout_flagsRefundRequired() throws Exception {
        Order o = placeCodOrder("+919810000005");
        Payment p = asOnlinePayment(o, "order_late_" + o.getId());
        backdateCreatedAt("payments", p.getId(), Instant.now().minus(3, ChronoUnit.DAYS));

        orderService.expireUnpaidOrders(Instant.now().minus(1, ChronoUnit.HOURS));
        assertThat(orderRepository.findById(o.getId()).orElseThrow().getStatus()).isEqualTo("CANCELLED");
        assertThat(paymentRepository.findById(p.getId()).orElseThrow().getStatus()).isEqualTo("EXPIRED");

        // Customer completes the still-open provider order anyway → webhook capture.
        String body = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":"
                + "{\"id\":\"pay_late_1\",\"order_id\":\"order_late_" + o.getId() + "\"}}}}";
        mvc.perform(post("/api/v1/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", hmac(WH_SECRET, body)).content(body))
                .andExpect(status().isOk());

        Payment captured = paymentRepository.findById(p.getId()).orElseThrow();
        assertThat(captured.getStatus()).isEqualTo("CAPTURED");
        // order stays cancelled; money is flagged for refund — never silent.
        assertThat(orderRepository.findById(o.getId()).orElseThrow().getStatus()).isEqualTo("CANCELLED");
        assertThat(financeAlertRepository.findByDedupeKey("REFUND_REQUIRED:" + p.getId()))
                .isPresent();
        assertThat(historyRepository.findByOrderIdOrderByCreatedAtAsc(o.getId()).stream()
                .anyMatch(h -> h.getNote() != null && h.getNote().contains("Refund required")))
                .isTrue();
    }

    // ---------- PAY-36: COD settlement ----------

    @Test
    void codSettlement_draftExpectedAmount_settleShortageRaisesAlert() throws Exception {
        Order o = placeCodOrder("+919810000006");
        Payment p = latestPayment(o);
        p.setStatus("CAPTURED");
        // COD captured on delivery "yesterday" IST.
        p.setPaidAt(LocalDate.now(IST).minusDays(1).atTime(12, 0).atZone(IST).toInstant());
        paymentRepository.save(p);

        LocalDate yesterday = LocalDate.now(IST).minusDays(1);
        int opened = codSettlementService.openDailyDrafts();
        assertThat(opened).isGreaterThanOrEqualTo(1);
        CodSettlement s = codSettlementRepository
                .findByStoreIdAndPeriodDate(o.getStoreId(), yesterday).orElseThrow();
        assertThat(s.getStatus()).isEqualTo("OPEN");
        assertThat(s.getExpectedAmount()).isEqualByComparingTo(p.getAmount());

        // idempotent re-run does not duplicate
        codSettlementService.openDailyDrafts();
        assertThat(codSettlementRepository.findByStoreIdAndPeriodDate(o.getStoreId(), yesterday))
                .isPresent();

        // finance records a short remittance via the admin endpoint
        String finance = staffToken("FINANCE_STAFF");
        BigDecimal shortAmount = s.getExpectedAmount().subtract(new BigDecimal("25.00"));
        mvc.perform(post("/api/v1/admin/finance/cod-settlements/" + s.getId() + "/settle")
                        .header(H, "Bearer " + finance)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collectedAmount\":" + shortAmount + ",\"note\":\"short\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SETTLED"));

        CodSettlement settled = codSettlementRepository.findById(s.getId()).orElseThrow();
        assertThat(settled.getVarianceAmount()).isEqualByComparingTo("-25.00");
        assertThat(financeAlertRepository.findByDedupeKey("COD_SHORTAGE:" + s.getId()))
                .isPresent();

        // double-settle rejected
        mvc.perform(post("/api/v1/admin/finance/cod-settlements/" + s.getId() + "/settle")
                        .header(H, "Bearer " + finance)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collectedAmount\":" + s.getExpectedAmount() + "}"))
                .andExpect(status().isConflict());
    }

    // ---------- PAY-37: gateway settlement reconciliation ----------

    @Test
    void settlementImport_matchesLocalPayments_andFlagsDiscrepancy() throws Exception {
        Order o = placeCodOrder("+919810000007");
        Payment p = asOnlinePayment(o, "order_settle_" + o.getId());
        p.setStatus("CAPTURED");
        p.setProviderPaymentId("pay_settle_" + o.getId());
        p.setPaidAt(Instant.now());
        paymentRepository.save(p);

        String body = "{\"provider\":\"RAZORPAY\",\"providerSettlementId\":\"setl_" + (++counter)
                + "\",\"currency\":\"INR\",\"lines\":["
                + "{\"providerPaymentId\":\"pay_settle_" + o.getId() + "\",\"grossAmount\":"
                + p.getAmount() + ",\"feeAmount\":2.00,\"netAmount\":"
                + p.getAmount().subtract(new BigDecimal("2.00")) + "},"
                + "{\"providerPaymentId\":\"pay_ghost_" + counter + "\",\"grossAmount\":10.00,"
                + "\"feeAmount\":0.50,\"netAmount\":9.50}]}";
        String finance = staffToken("FINANCE_STAFF");
        MvcResult r = mvc.perform(post("/api/v1/admin/finance/settlements/import")
                        .header(H, "Bearer " + finance)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        long batchId = objectMapper.readTree(r.getResponse().getContentAsString())
                .get("batchId").asLong();

        // replay is idempotent
        MvcResult replay = mvc.perform(post("/api/v1/admin/finance/settlements/import")
                        .header(H, "Bearer " + finance)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        assertThat(objectMapper.readTree(replay.getResponse().getContentAsString())
                .get("batchId").asLong()).isEqualTo(batchId);
        assertThat(objectMapper.readTree(replay.getResponse().getContentAsString())
                .get("replayed").asBoolean()).isTrue();

        // reconciliation detail via GET
        mvc.perform(get("/api/v1/admin/finance/settlements/" + batchId)
                        .header(H, "Bearer " + finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(1))
                .andExpect(jsonPath("$.unmatched").value(1))
                .andExpect(jsonPath("$.status").value("RECONCILED"));

        // discrepancy alert raised (unmatched line + possibly unsettled locals)
        assertThat(financeAlertRepository.findByDedupeKey("SETTLEMENT_DISCREPANCY:" + batchId))
                .isPresent();
    }

    // ---------- PAY-38: anomaly detection ----------

    @Test
    void anomalySweep_largeRefundAndFailureBurst_raiseAlerts() throws Exception {
        Order o = placeCodOrder("+919810000008");
        Payment p = latestPayment(o);
        p.setStatus("CAPTURED");
        p.setPaidAt(Instant.now());
        paymentRepository.save(p);

        // large refund (threshold 100 in test config)
        Refund refund = refundRepository.save(Refund.of(p.getId(), o.getId(),
                new BigDecimal("150.00"), "big", "UPI", "pop-idem2-" + (++counter), null));
        refund.setStatus("PROCESSED");
        refund.setProcessedAt(Instant.now());
        refundRepository.save(refund);

        // failure burst: 3 FAILED payments on the same store/order in the last hour
        for (int i = 0; i < 3; i++) {
            Payment f = Payment.of(o.getId(), "RAZORPAY", Payment.Method.ONLINE,
                    new BigDecimal("80.00"), "pop-fail-" + (++counter));
            f.setStatus("FAILED");
            paymentRepository.save(f);
        }

        int raised = paymentAnomalyService.sweepPaymentAnomalies();
        assertThat(raised).isGreaterThanOrEqualTo(2);
        assertThat(financeAlertRepository.findByDedupeKey("LARGE_REFUND:" + refund.getId()))
                .isPresent();
        assertThat(financeAlertRepository.findByStatus("OPEN").stream()
                .anyMatch(a -> FinanceAlert.KIND_PAYMENT_FAILURE_BURST.equals(a.getKind())
                        && o.getStoreId().equals(a.getStoreId())))
                .isTrue();
    }
}
