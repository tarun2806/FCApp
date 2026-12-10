package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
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
import com.farmers2customers.order.entity.Coupon;
import com.farmers2customers.order.repository.CouponRedemptionRepository;
import com.farmers2customers.order.repository.CouponRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Concurrency regression tests: parallel requests must not violate
 * invariants that single-threaded tests cannot see — refresh-token rotation
 * atomicity (SEC-02), inventory oversell, and coupon usage-limit overshoot.
 */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=false"})
@AutoConfigureMockMvc
@Testcontainers
class RefreshCheckoutConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    private static final String H = "Authorization";
    private static int counter = 0;
    private static int storeSeq = 950;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreSettingRepository settingRepository;
    @Autowired private StoreProductRepository storeProductRepository;
    @Autowired private StoreProductPriceRepository priceRepository;
    @Autowired private StoreInventoryRepository inventoryRepository;
    @Autowired private CouponRepository couponRepository;
    @Autowired private CouponRedemptionRepository redemptionRepository;

    // ---------- helpers ----------

    private String customerToken() throws Exception {
        String phone = "+9198" + String.format("%08d", 10000000 + (++counter * 41) % 100000000);
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}")).andExpect(status().isOk());
        String code = otpSender.lastCodeFor(phone);
        MvcResult r = mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String loginTokens() throws Exception {
        String phone = "+9198" + String.format("%08d", 20000000 + (++counter * 53) % 100000000);
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}")).andExpect(status().isOk());
        String code = otpSender.lastCodeFor(phone);
        MvcResult r = mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("refreshToken").asText();
    }

    private long createAddress(String token, Store s) throws Exception {
        String mobile = "97" + String.format("%08d", (++counter * 13) % 100000000);
        MvcResult r = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"" + mobile
                                + "\",\"line1\":\"1 St\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                                + "\"pincode\":\"560102\",\"latitude\":" + s.getLatitude()
                                + ",\"longitude\":" + s.getLongitude() + "}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private Store activeStore(String code) {
        double la = 13.0000 + (++storeSeq) * 0.01;
        double ln = 77.7000 + storeSeq * 0.01;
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
        String tag = "cc" + (++counter);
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
                price, null, LocalDate.now().minusDays(1), null));
        StoreInventory inv = StoreInventory.of(store.getId(), p.getId(), v.getId());
        inv.setQuantityOnHand(stock);
        inv.setLowStockThreshold(BigDecimal.ONE);
        inventoryRepository.save(inv);
        return v.getId();
    }

    private void readyCart(String token, Store s, long variantId, long addressId, int qty) throws Exception {
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":" + qty + "}"))
                .andExpect(status().isOk());
    }

    private int placeCodStatus(String token, long addressId, String couponCode) {
        try {
            String coupon = couponCode == null ? "" : ",\"couponCode\":\"" + couponCode + "\"";
            MvcResult r = mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                            .header("Idempotency-Key", UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"addressId\":" + addressId + coupon
                                    + ",\"paymentMethod\":\"COD\",\"deliveryMode\":\"ON_DEMAND\"}"))
                    .andReturn();
            return r.getResponse().getStatus();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** Runs {@code n} tasks concurrently behind a start latch; returns their results in order. */
    private <T> List<T> runParallel(int n, java.util.function.IntFunction<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    try {
                        start.await();
                        return task.apply(idx);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }));
            }
            start.countDown();
            return futures.stream().map(f -> {
                try { return f.get(60, TimeUnit.SECONDS); }
                catch (Exception e) { throw new RuntimeException(e); }
            }).toList();
        } finally {
            pool.shutdownNow();
        }
    }

    // ---------- tests ----------

    @Test
    void parallelRefresh_sameToken_exactlyOneRotationWins() throws Exception {
        String refreshToken = loginTokens();

        List<Integer> statuses = runParallel(5, i -> {
            try {
                MvcResult r = mvc.perform(post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                        .andReturn();
                return r.getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        long ok = statuses.stream().filter(s -> s == 200).count();
        assertThat(ok).as("exactly one concurrent refresh may rotate the token, got %s", statuses)
                .isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 401).count())
                .as("all losers must be rejected, got %s", statuses)
                .isEqualTo(4);
    }

    @Test
    void sequentialRefresh_oldTokenWithinGrace_replaysSameSuccessor() throws Exception {
        String oldRefresh = loginTokens();

        MvcResult first = mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + oldRefresh + "\"}"))
                .andExpect(status().isOk()).andReturn();
        String firstSuccessor = objectMapper.readTree(first.getResponse().getContentAsString())
                .get("refreshToken").asText();

        MvcResult replay = mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + oldRefresh + "\"}"))
                .andExpect(status().isOk()).andReturn();
        String replayedSuccessor = objectMapper.readTree(replay.getResponse().getContentAsString())
                .get("refreshToken").asText();

        assertThat(replayedSuccessor)
                .as("grace replay must return the committed successor, not mint another token")
                .isEqualTo(firstSuccessor);
    }

    @Test
    void parallelRefresh_losersDoNotRevokeFamily_andRetryReplays() throws Exception {
        // Regression: concurrent tabs share one refresh cookie, so parallel
        // /auth/refresh calls are normal traffic — not token theft. The
        // rotation losers' 401s must never escalate to family revocation,
        // and a post-commit retry of the presented token must replay the
        // committed successor.
        String presented = loginTokens();

        List<MvcResult> results = runParallel(5, i -> {
            try {
                return mvc.perform(post("/api/v1/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"" + presented + "\"}"))
                        .andReturn();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        List<Integer> statuses = results.stream()
                .map(r -> r.getResponse().getStatus()).toList();
        assertThat(statuses.stream().filter(s -> s == 200).count())
                .as("exactly one rotation wins, got %s", statuses).isEqualTo(1);

        // Post-commit retry of the same presented token replays the winner's
        // successor — the path a second browser tab takes after losing the race.
        MvcResult replay = mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + presented + "\"}"))
                .andExpect(status().isOk()).andReturn();
        String successor = objectMapper.readTree(replay.getResponse().getContentAsString())
                .get("refreshToken").asString();

        // The family must still be alive: the successor rotates normally.
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + successor + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void parallelCheckout_singleUnit_stock_neverOversells() throws Exception {
        Store s = activeStore("CC-S" + (++counter));
        long variantId = offerVariant(s, new BigDecimal("40"), BigDecimal.ONE);

        // Two distinct customers race for the last unit.
        String[] tokens = new String[2];
        long[] addresses = new long[2];
        for (int i = 0; i < 2; i++) {
            tokens[i] = customerToken();
            addresses[i] = createAddress(tokens[i], s);
            readyCart(tokens[i], s, variantId, addresses[i], 1);
        }

        List<Integer> statuses = runParallel(2, i -> placeCodStatus(tokens[i], addresses[i], null));

        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();
        String invDump = inventoryRepository.findByStoreIdAndProductId(s.getId(), productId).stream()
                .map(i -> "store=" + i.getStoreId() + " prod=" + i.getProductId()
                        + " var=" + i.getVariantId() + " onHand=" + i.getQuantityOnHand()
                        + " res=" + i.getQuantityReserved())
                .toList().toString();

        long created = statuses.stream().filter(st -> st == 201).count();
        assertThat(created).as("exactly one order may claim the last unit, got %s inv=%s",
                statuses, invDump).isEqualTo(1);
        assertThat(statuses.stream().filter(st -> st >= 400 && st < 500).count())
                .as("loser must fail with a client error, got %s", statuses)
                .isEqualTo(1);

        StoreInventory inv = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(s.getId(),
                        variantRepository.findById(variantId).orElseThrow().getProductId(), variantId)
                .orElseThrow();
        assertThat(inv.getQuantityReserved()).isLessThanOrEqualTo(BigDecimal.ONE);
        assertThat(inv.available()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
    }

    @Test
    void parallelCheckout_couponUsageLimit_oneRedemptionOnly() throws Exception {
        Store s = activeStore("CC-C" + (++counter));
        long variantId = offerVariant(s, new BigDecimal("100"), new BigDecimal("50"));

        String code = "RACE" + (++counter);
        Coupon coupon = Coupon.of(code, "FLAT", new BigDecimal("10"));
        coupon.setUsageLimit(1);
        coupon.setStartsAt(Instant.now().minusSeconds(60));
        couponRepository.save(coupon);

        // Four customers race on a single-use coupon.
        int n = 4;
        String[] tokens = new String[n];
        long[] addresses = new long[n];
        for (int i = 0; i < n; i++) {
            tokens[i] = customerToken();
            addresses[i] = createAddress(tokens[i], s);
            readyCart(tokens[i], s, variantId, addresses[i], 1);
        }

        List<Integer> statuses = runParallel(n, i -> placeCodStatus(tokens[i], addresses[i], code));
        long created = statuses.stream().filter(st -> st == 201).count();

        assertThat(redemptionRepository.countByCouponId(coupon.getId()))
                .as("usageLimit=1 must yield at most one redemption under concurrency")
                .isLessThanOrEqualTo(1);
        assertThat(created).isLessThanOrEqualTo(1);
    }
}
