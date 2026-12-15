package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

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
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.service.OrderAnomalyService;
import com.farmers2customers.serviceability.entity.ServiceabilityException;
import com.farmers2customers.serviceability.repository.ServiceabilityExceptionRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Phase-9 order anomaly hardening (ORD-08/09): serviceability exception
 * triage queue and duplicate-order detection sweep.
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
        "f2c.jobs.ops-monitoring-delay-ms=3600000",
        "f2c.jobs.order-anomaly-delay-ms=3600000",
        "f2c.orders.duplicate-window-minutes=60"})
@AutoConfigureMockMvc
@Testcontainers
class OrderAnomalyIntegrationTest {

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
    @Autowired private OrderRepository orderRepository;
    @Autowired private OpsAlertRepository opsAlertRepository;
    @Autowired private ServiceabilityExceptionRepository exceptionRepository;
    @Autowired private OrderAnomalyService orderAnomalyService;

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
        String email = "ordanom" + (++counter) + "@test.local";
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
        String tag = "oan" + (++counter);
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
        inv.setQuantityOnHand(new BigDecimal("50"));
        inv.setLowStockThreshold(BigDecimal.ONE);
        inventoryRepository.save(inv);
        return v.getId();
    }

    private long createAddress(String token, Store s) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"9830000001\","
                                + "\"line1\":\"1 St\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                                + "\"pincode\":\"560102\",\"latitude\":" + s.getLatitude()
                                + ",\"longitude\":" + s.getLongitude() + "}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    /** Places one COD order for the given user/address/store/variant. */
    private void placeOrder(String token, long addressId, long variantId, String key) throws Exception {
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"paymentMethod\":\"COD\","
                                + "\"deliveryMode\":\"ON_DEMAND\"}"))
                .andExpect(status().isCreated());
    }

    // ---------- ORD-08: serviceability exception triage ----------

    @Test
    void serviceabilityException_customerReport_dedupes_andOpsResolves() throws Exception {
        String customer = customerToken("+919840000001");
        MvcResult me = mvc.perform(get("/api/v1/users/me").header(H, "Bearer " + customer))
                .andExpect(status().isOk()).andReturn();
        Long userId = objectMapper.readTree(me.getResponse().getContentAsString()).get("id").asLong();

        Store store = activeStore("SVC-" + (++counter));
        long addressId = createAddress(customer, store);

        // customer reports the address as wrongly rejected
        MvcResult r = mvc.perform(post("/api/v1/serviceability/exceptions")
                        .header(H, "Bearer " + customer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"storeId\":" + store.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        long exId = objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();

        // dedupe: repeat report returns the same OPEN row
        MvcResult r2 = mvc.perform(post("/api/v1/serviceability/exceptions")
                        .header(H, "Bearer " + customer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"storeId\":" + store.getId() + "}"))
                .andExpect(status().isOk()).andReturn();
        assertThat(objectMapper.readTree(r2.getResponse().getContentAsString()).get("id").asLong())
                .isEqualTo(exId);

        // ops alert raised exactly once
        assertThat(opsAlertRepository.findByDedupeKey("svc-ex-" + exId)).isPresent();
        assertThat(opsAlertRepository.findByDedupeKey("svc-ex-" + exId).get().getKind())
                .isEqualTo(OpsAlert.KIND_SERVICEABILITY_EXCEPTION);

        // ops queue lists it; resolve records actor + note
        String admin = staffToken("SUPER_ADMIN");
        mvc.perform(get("/api/v1/admin/serviceability/exceptions?status=OPEN")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(exId));
        mvc.perform(post("/api/v1/admin/serviceability/exceptions/" + exId + "/resolve")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"zone extended to cover pincode\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
        ServiceabilityException ex = exceptionRepository.findById(exId).orElseThrow();
        assertThat(ex.getResolutionNote()).isEqualTo("zone extended to cover pincode");
        assertThat(ex.getResolvedBy()).isNotNull();
        assertThat(userId).isNotNull();
    }

    // ---------- ORD-09: duplicate order detection ----------

    @Test
    void duplicateOrderSweep_flagsIdenticalPair_once() throws Exception {
        Store store = activeStore("DUP-" + (++counter));
        long variantId = offerVariant(store);
        String customer = customerToken("+919840000002");
        long addressId = createAddress(customer, store);

        // two identical COD orders under different idempotency keys
        placeOrder(customer, addressId, variantId, "dup-a-" + counter);
        placeOrder(customer, addressId, variantId, "dup-b-" + counter);

        assertThat(orderAnomalyService.sweepDuplicateOrders()).isEqualTo(1);
        assertThat(opsAlertRepository.findByDedupeKeyContaining("dup-order-")).hasSize(1);
        assertThat(opsAlertRepository.findByDedupeKeyContaining("dup-order-").get(0).getKind())
                .isEqualTo(OpsAlert.KIND_DUPLICATE_ORDER_SUSPECTED);

        // idempotent — same pair does not re-alert
        assertThat(orderAnomalyService.sweepDuplicateOrders()).isZero();
    }

    @Test
    void duplicateOrderSweep_ignoresDifferentItems_andCancelled() throws Exception {
        Store store = activeStore("DUP-" + (++counter));
        long variantA = offerVariant(store);
        long variantB = offerVariant(store);
        String customer = customerToken("+919840000003");
        long addressId = createAddress(customer, store);

        // different item sets → no alert
        placeOrder(customer, addressId, variantA, "diff-a-" + counter);
        placeOrder(customer, addressId, variantB, "diff-b-" + counter);

        // identical pair where the second order is then cancelled → no alert
        String customer2 = customerToken("+919840000004");
        MvcResult me2 = mvc.perform(get("/api/v1/users/me").header(H, "Bearer " + customer2))
                .andExpect(status().isOk()).andReturn();
        Long user2Id = objectMapper.readTree(me2.getResponse().getContentAsString()).get("id").asLong();
        long addressId2 = createAddress(customer2, store);
        placeOrder(customer2, addressId2, variantA, "cx-a-" + counter);
        placeOrder(customer2, addressId2, variantA, "cx-b-" + counter);
        Order second = orderRepository.findAll().stream()
                .filter(o -> o.getUserId().equals(user2Id))
                .max(java.util.Comparator.comparing(Order::getId)).orElseThrow();
        jdbc.update("UPDATE orders SET status = 'CANCELLED' WHERE id = ?", second.getId());

        // order-independent: no NEW duplicate alert may be raised by this sweep
        long before = opsAlertRepository.findByDedupeKeyContaining("dup-order-").size();
        orderAnomalyService.sweepDuplicateOrders();
        assertThat(opsAlertRepository.findByDedupeKeyContaining("dup-order-")).hasSize((int) before);
    }
}
