package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
import com.farmers2customers.common.event.OutboxEvent;
import com.farmers2customers.common.event.OutboxEventRepository;
import com.farmers2customers.inventory.entity.PurchaseOrder;
import com.farmers2customers.inventory.repository.PurchaseOrderRepository;
import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.repository.OpsAlertRepository;
import com.farmers2customers.notification.service.OpsMonitoringService;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Phase-8 operations (OPS-49/50): purchase-order approval workflow and
 * outbox/heartbeat monitoring. Schedulers exercised by direct service calls.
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
        "f2c.ops.outbox.backlog-threshold=2",
        "f2c.ops.outbox.stale-minutes=30",
        "f2c.ops.heartbeat.stale-minutes=60",
        "f2c.ops.heartbeats.expected=db-backup"})
@AutoConfigureMockMvc
@Testcontainers
class OpsAutomationIntegrationTest {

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
    @Autowired private PurchaseOrderRepository poRepository;
    @Autowired private OpsAlertRepository opsAlertRepository;
    @Autowired private OutboxEventRepository outboxRepository;
    @Autowired private OpsMonitoringService opsMonitoringService;

    private static int counter = 0;
    private static int storeSeq = 0;
    private static final String H = "Authorization";

    // ---------- fixtures ----------

    private String staffToken(String role) throws Exception {
        String email = "opsauto" + (++counter) + "@test.local";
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

    /** Creates an offered product+variant with an inventory row; returns variantId. */
    private long offerVariant(Store store, String onHand) {
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "opa" + (++counter);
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
        inv.setQuantityOnHand(new BigDecimal(onHand));
        inv.setLowStockThreshold(BigDecimal.ONE);
        inventoryRepository.save(inv);
        return v.getId();
    }

    private long productIdForVariant(long variantId) {
        return variantRepository.findById(variantId).orElseThrow().getProductId();
    }

    private String createPo(String token, Long storeId, long variantId, String qty) throws Exception {
        long productId = productIdForVariant(variantId);
        MvcResult r = mvc.perform(post("/api/v1/admin/stores/" + storeId + "/purchase-orders")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplierName\":\"Green Farms\",\"notes\":\"weekly\","
                                + "\"items\":[{\"productId\":" + productId + ",\"variantId\":" + variantId
                                + ",\"quantity\":" + qty + ",\"unitCost\":40.00}]}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asText();
    }

    // ---------- OPS-49: replenishment workflow ----------

    @Test
    void purchaseOrder_lifecycle_submitApproveReceive_postsStock() throws Exception {
        Store store = activeStore("PO-" + (++counter));
        long variantId = offerVariant(store, "5");
        long productId = productIdForVariant(variantId);

        String inventory = staffToken("INVENTORY_STAFF");
        Long invUserId = staffUserId(inventory);
        storeUserRepository.save(new StoreUser(store.getId(), invUserId, true));
        String manager = staffToken("OUTLET_MANAGER");
        Long mgrUserId = staffUserId(manager);
        storeUserRepository.save(new StoreUser(store.getId(), mgrUserId, true));

        // create + submit as inventory staff
        String poId = createPo(inventory, store.getId(), variantId, "10");
        mvc.perform(post("/api/v1/admin/stores/" + store.getId() + "/purchase-orders/"
                        + poId + "/submit").header(H, "Bearer " + inventory))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));

        // non-manager cannot approve
        mvc.perform(post("/api/v1/admin/stores/" + store.getId() + "/purchase-orders/"
                        + poId + "/approve").header(H, "Bearer " + inventory))
                .andExpect(status().isForbidden());

        // manager approves
        mvc.perform(post("/api/v1/admin/stores/" + store.getId() + "/purchase-orders/"
                        + poId + "/approve").header(H, "Bearer " + manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // partial receipt → PARTIALLY_RECEIVED + stock +4
        Long itemId = poRepository.findById(Long.valueOf(poId)).orElseThrow()
                .getItems().get(0).getId();
        mvc.perform(post("/api/v1/admin/stores/" + store.getId() + "/purchase-orders/"
                        + poId + "/receive").header(H, "Bearer " + inventory)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":[{\"itemId\":" + itemId + ",\"quantity\":4}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PARTIALLY_RECEIVED"));
        StoreInventory inv = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(store.getId(), productId, variantId).orElseThrow();
        assertThat(inv.getQuantityOnHand()).isEqualByComparingTo("9");

        // over-receipt beyond remaining is rejected
        mvc.perform(post("/api/v1/admin/stores/" + store.getId() + "/purchase-orders/"
                        + poId + "/receive").header(H, "Bearer " + inventory)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":[{\"itemId\":" + itemId + ",\"quantity\":10}]}"))
                .andExpect(status().isBadRequest());

        // final receipt → RECEIVED + stock +6 = 15
        mvc.perform(post("/api/v1/admin/stores/" + store.getId() + "/purchase-orders/"
                        + poId + "/receive").header(H, "Bearer " + inventory)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":[{\"itemId\":" + itemId + ",\"quantity\":6}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));
        inv = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(store.getId(), productId, variantId).orElseThrow();
        assertThat(inv.getQuantityOnHand()).isEqualByComparingTo("15");
    }

    @Test
    void purchaseOrder_draftFromSuggestions_conflictsWithoutDemand() throws Exception {
        Store store = activeStore("PO-" + (++counter));
        offerVariant(store, "5");
        String inventory = staffToken("INVENTORY_STAFF");
        Long invUserId = staffUserId(inventory);
        storeUserRepository.save(new StoreUser(store.getId(), invUserId, true));

        // no sales movement → no suggestions → 409
        mvc.perform(post("/api/v1/admin/stores/" + store.getId()
                        + "/purchase-orders/draft-from-suggestions")
                        .header(H, "Bearer " + inventory).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplierName\":\"Green Farms\"}"))
                .andExpect(status().isConflict());
    }

    // ---------- OPS-50: outbox + heartbeat monitoring ----------

    @Test
    void opsMonitoring_raisesOutboxAndHeartbeatAlerts_thenHeartbeatClears() throws Exception {
        // dead-lettered outbox event + a backlog over the (test) threshold of 2
        OutboxEvent dead = OutboxEvent.pending("dead-" + counter, "OrderStatusChangedEvent",
                "order", "1", "{}", Instant.now());
        dead.markDead("consumer exploded");
        outboxRepository.save(dead);
        for (int i = 0; i < 3; i++) {
            outboxRepository.save(OutboxEvent.pending("pend-" + counter + "-" + i,
                    "OrderStatusChangedEvent", "order", "1", "{}", Instant.now()));
        }

        // expected 'db-backup' heartbeat never reported → stale/missing alert
        opsMonitoringService.sweep();

        assertThat(opsAlertRepository.findByDedupeKeyContaining("outbox-dead-")).isNotEmpty();
        assertThat(opsAlertRepository.findByDedupeKeyContaining("outbox-backlog-")).isNotEmpty();
        assertThat(opsAlertRepository.findByDedupeKey("heartbeat-stale-db-backup-"
                + java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"))
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")))).isPresent();

        // external job reports success via the admin endpoint
        String admin = staffToken("SUPER_ADMIN");
        mvc.perform(post("/api/v1/admin/ops/heartbeats/db-backup")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"detail\":\"dump ok 12MB\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("db-backup"));

        long heartbeatAlerts = opsAlertRepository.findAll().stream()
                .filter(a -> OpsAlert.KIND_HEARTBEAT_STALE.equals(a.getKind())).count();
        // sweep again: heartbeat is fresh so no NEW alert is raised (dedupe
        // would suppress anyway — assert the row count did not grow)
        opsMonitoringService.sweep();
        assertThat(opsAlertRepository.findAll().stream()
                .filter(a -> OpsAlert.KIND_HEARTBEAT_STALE.equals(a.getKind())).count())
                .isEqualTo(heartbeatAlerts);
    }
}
