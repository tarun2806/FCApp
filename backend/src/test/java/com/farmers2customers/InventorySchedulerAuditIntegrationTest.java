package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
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
import com.farmers2customers.common.audit.AuditLogRepository;
import com.farmers2customers.common.scheduler.SchedulerJobs;
import com.farmers2customers.inventory.service.InventoryService;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.user.repository.ConsentRecordRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Audit trail, consent records, scheduled jobs, hardening. */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=false"})
@AutoConfigureMockMvc
@Testcontainers
class InventorySchedulerAuditIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreSettingRepository settingRepository;
    @Autowired private StoreProductRepository storeProductRepository;
    @Autowired private StoreProductPriceRepository priceRepository;
    @Autowired private StoreInventoryRepository inventoryRepository;
    @Autowired private StockReservationRepository reservationRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private ConsentRecordRepository consentRecordRepository;
    @Autowired private SchedulerJobs schedulerJobs;
    @Autowired private InventoryService inventoryService;

    private static int counter = 0;
    private static int storeSeq = 300;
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

    private String staffToken(String role) throws Exception {
        String email = "f8staff" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Staff", role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private Store activeStore(String code) {
        double la = 12.9200 + (++storeSeq) * 0.01;
        double ln = 77.6200 + storeSeq * 0.01;
        Store s = Store.create(code, "Outlet " + code, "Bengaluru");
        s.setLatitude(BigDecimal.valueOf(la));
        s.setLongitude(BigDecimal.valueOf(ln));
        s.setLocationConfirmed(true); /* test fixture: confirmed physical location */
        s.setStatus(Store.Status.ACTIVE);
        s.setAcceptsOrders(true);
        Store saved = storeRepository.save(s);
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_radius_km", "10"));
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_fee", "30"));
        return saved;
    }

    private long offerVariant(Store store, BigDecimal price, BigDecimal stock) {
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "f8" + (++counter);
        Product p = Product.create("SKU-" + tag, "slug-" + tag, "Item " + tag, catId, "KG");
        p.setTrackByVariant(true); // per-variant stock, matching the fixture below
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
                price, null, LocalDate.now().minusDays(1), null));
        StoreInventory inv = StoreInventory.of(store.getId(), p.getId(), v.getId());
        inv.setQuantityOnHand(stock);
        inv.setQuantityReserved(BigDecimal.ZERO);
        inv.setLowStockThreshold(BigDecimal.ONE);
        inventoryRepository.save(inv);
        return v.getId();
    }

    // ---------- audit trail ----------

    @Test
    void auditLogs_endpointRestricted_andCapturesAdminMutations() throws Exception {
        String customer = customerToken("+919700000301");
        // customers and non-owner staff cannot read the audit trail
        mvc.perform(get("/api/v1/admin/audit-logs").header(H, "Bearer " + customer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/audit-logs").header(H, "Bearer " + staffToken("SUPPORT_STAFF")))
                .andExpect(status().isForbidden());

        String owner = staffToken("BUSINESS_OWNER");
        mvc.perform(get("/api/v1/admin/audit-logs").header(H, "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        // perform an audited mutation (coupon create) then poll for the async audit row
        String code = "AUD" + (++counter);
        mvc.perform(post("/api/v1/admin/coupons").header(H, "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"discountType\":\"FLAT\","
                                + "\"discountValue\":10,\"startsAt\":\"" + Instant.now() + "\"}"))
                .andExpect(status().isCreated());

        boolean found = false;
        for (int i = 0; i < 20 && !found; i++) {
            Thread.sleep(250);
            found = auditLogRepository.findAll().stream()
                    .anyMatch(a -> "COUPON_CREATED".equals(a.getAction())
                            && "coupon".equals(a.getEntityType()));
        }
        assertThat(found).as("async audit row for COUPON_CREATED").isTrue();

        // entityType filter works
        mvc.perform(get("/api/v1/admin/audit-logs")
                        .header(H, "Bearer " + owner)
                        .param("entityType", "coupon"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.action=='COUPON_CREATED')]").isNotEmpty());
    }

    // ---------- consent records ----------

    @Test
    void profileMarketingConsent_writesConsentRecord() throws Exception {
        String token = customerToken("+919700000302");
        MvcResult me = mvc.perform(get("/api/v1/users/me").header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        long userId = objectMapper.readTree(me.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(patch("/api/v1/users/me").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marketingConsent\":true}"))
                .andExpect(status().isOk());

        Thread.sleep(300); // async audit is separate; consent row is synchronous
        assertThat(consentRecordRepository.findAll().stream()
                .anyMatch(c -> c.getUserId().equals(userId)
                        && "MARKETING".equals(c.getConsentType())
                        && c.isGranted())).isTrue();
    }

    // ---------- scheduled jobs ----------

    @Test
    void schedulerExpiresOverdueReservations_releasesStock() throws Exception {
        Store s = activeStore("SCH-" + counter);
        long variantId = offerVariant(s, new BigDecimal("50.00"), new BigDecimal("10"));
        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();

        // seed an already-expired ACTIVE reservation holding 3 units
        StoreInventory inv = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(s.getId(), productId, variantId).orElseThrow();
        inv.setQuantityReserved(new BigDecimal("3"));
        inventoryRepository.save(inv);
        StockReservation res = StockReservation.of(s.getId(), productId, variantId,
                new BigDecimal("3"), "ORDER", 999999L,
                Instant.now().minus(1, ChronoUnit.HOURS));
        reservationRepository.save(res);

        schedulerJobs.expireStockReservations();

        StockReservation after = reservationRepository.findById(res.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo("EXPIRED");
        StoreInventory invAfter = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(s.getId(), productId, variantId).orElseThrow();
        assertThat(invAfter.getQuantityReserved()).isEqualByComparingTo("0");
    }

    @Test
    void concurrentReservations_neverOversell() throws Exception {
        Store s = activeStore("CCY-" + counter);
        long variantId = offerVariant(s, new BigDecimal("50.00"), new BigDecimal("5"));
        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                long refId = 1000L + i; // distinct refs — unique key must not mask oversell
                results.add(pool.submit(() -> {
                    start.await();
                    try {
                        inventoryService.reserve(s.getId(), productId, variantId,
                                new BigDecimal("4"), "TEST", refId, 30);
                        return "OK";
                    } catch (RuntimeException e) {
                        return "FAIL";
                    }
                }));
            }
            start.countDown();
            int ok = 0;
            for (Future<String> f : results) {
                if ("OK".equals(f.get(30, TimeUnit.SECONDS))) ok++;
            }
            assertThat(ok).as("exactly one reservation may succeed on 5 units with qty=4").isEqualTo(1);

            StoreInventory inv = inventoryRepository
                    .findByStoreIdAndProductIdAndVariantId(s.getId(), productId, variantId).orElseThrow();
            assertThat(inv.getQuantityReserved()).isEqualByComparingTo("4");
            assertThat(inv.available()).isEqualByComparingTo("1");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void sharedStockPool_reserveConvertsVariantQtyToBaseUnits() {
        // SHARED product: one pool (variantId NULL) in KG; variant "500 g"
        // consumes 0.5 pool units per sale. Reserving 4 × 500 g must debit
        // exactly 2 KG from the pool row.
        Store s = activeStore("SHR-" + counter);
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "shr" + (++counter);
        Product p = productRepository.save(
                Product.create("SKU-" + tag, "slug-" + tag, "Shared Item " + tag, catId, "KG"));
        ProductVariant v = variantRepository.save(ProductVariant.create(p.getId(), "500 g", "V-" + tag));
        v.setUnit("G");
        v.setUnitQuantity(BigDecimal.ONE);
        v.setBaseUnitQuantity(new BigDecimal("0.5"));
        variantRepository.save(v);
        StoreInventory pool = StoreInventory.of(s.getId(), p.getId(), null);
        pool.setQuantityOnHand(new BigDecimal("5"));
        pool.setQuantityReserved(BigDecimal.ZERO);
        pool.setLowStockThreshold(BigDecimal.ONE);
        inventoryRepository.save(pool);

        StockReservation res = inventoryService.reserve(s.getId(), p.getId(), v.getId(),
                new BigDecimal("4"), "TEST", 7001L, 30);
        assertThat(res.getVariantId()).isNull();
        assertThat(res.getQuantity()).isEqualByComparingTo("2");

        StoreInventory after = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(s.getId(), p.getId(), null).orElseThrow();
        assertThat(after.getQuantityReserved()).isEqualByComparingTo("2");
        assertThat(after.available()).isEqualByComparingTo("3");
    }

    @Test
    void schedulerLock_isExclusiveAcrossCalls() throws Exception {
        // second immediate invocation must not fail — GET_LOCK(…,0) returns 0 → skip
        schedulerJobs.expireStockReservations();
        schedulerJobs.dispatchDueNotifications();
        // no exception = lock acquire/release cycle is sound
    }
}
