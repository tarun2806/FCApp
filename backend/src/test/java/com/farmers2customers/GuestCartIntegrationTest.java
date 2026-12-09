package com.farmers2customers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
import com.farmers2customers.cart.repository.CartItemRepository;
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
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.ObjectMapper;

/** Guest carts: token-scoped browsing cart, merge-on-login, auth boundaries. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class GuestCartIntegrationTest {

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
    @Autowired private CartRepository cartRepository;
    @Autowired private CartItemRepository cartItemRepository;

    private static int counter = 0;
    private static int phoneSeq = 0;
    private static final String H = "Authorization";
    private static final String G = "X-Guest-Token";

    private String guestToken() { return UUID.randomUUID().toString(); }

    private String customerToken() throws Exception {
        String phone = "+919720" + String.format("%06d", ++phoneSeq);
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}")).andExpect(status().isOk());
        String code = otpSender.lastCodeFor(phone);
        MvcResult r = mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private static int storeSeq = 0;

    private Store activeStore(String code) {
        double la = 13.0000 + (++storeSeq) * 0.01;
        double ln = 78.0000 + storeSeq * 0.01;
        Store s = Store.create(code, "Outlet " + code, "Bengaluru");
        s.setLatitude(BigDecimal.valueOf(la));
        s.setLongitude(BigDecimal.valueOf(ln));
        s.setLocationConfirmed(true); /* test fixture: confirmed physical location */
        s.setStatus(Store.Status.ACTIVE);
        s.setAcceptsOrders(true);
        Store saved = storeRepository.save(s);
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_radius_km", "10"));
        return saved;
    }

    private long offerVariant(Store store, BigDecimal price, BigDecimal stock) {
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "g" + (++counter);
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

    private void guestContext(String gt, long storeId) throws Exception {
        mvc.perform(put("/api/v1/cart/context").header(G, gt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"storeId\":" + storeId + "}"))
                .andExpect(status().isOk());
    }

    // ---------- auth boundary ----------

    @Test
    void cart_endpoints_requireAuthOrGuestToken() throws Exception {
        // no credentials at all -> 401
        mvc.perform(get("/api/v1/cart")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/cart/items/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantity\":1}")).andExpect(status().isUnauthorized());
        // malformed guest token -> 401
        mvc.perform(get("/api/v1/cart").header(G, "not-a-uuid"))
                .andExpect(status().isUnauthorized());
        // well-formed but unknown token -> empty cart, not an error
        mvc.perform(get("/api/v1/cart").header(G, guestToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void guestToken_cannotReachAccountEndpoints() throws Exception {
        String gt = guestToken();
        mvc.perform(get("/api/v1/orders").header(G, gt)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/addresses").header(G, gt)).andExpect(status().isUnauthorized());
        // authenticated-only cart endpoints reject guests (403 via method security)
        mvc.perform(post("/api/v1/cart/migration/preview").header(G, gt)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/cart/merge").header(G, gt)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"guestToken\":\"" + gt + "\"}")).andExpect(status().isForbidden());
    }

    // ---------- guest cart lifecycle ----------

    @Test
    void guest_canBuildAndUpdateCart() throws Exception {
        String gt = guestToken();
        Store s = activeStore("G-" + counter);
        long variantId = offerVariant(s, new BigDecimal("45.00"), new BigDecimal("10"));

        // context by storeId (guests have no saved addresses)
        guestContext(gt, s.getId());

        // add qty 2 -> priced from the outlet catalogue, never client price
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(G, gt)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].unitPrice").value(45.00))
                .andExpect(jsonPath("$.storeId").value(s.getId()));

        // update qty, then remove
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(G, gt)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(3));
        mvc.perform(delete("/api/v1/cart/items/" + variantId).header(G, gt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void guestCart_isolatedPerToken_andRejectsBadContext() throws Exception {
        String gtA = guestToken();
        String gtB = guestToken();
        Store s = activeStore("GI-" + counter);
        long variantId = offerVariant(s, new BigDecimal("10.00"), new BigDecimal("5"));
        guestContext(gtA, s.getId());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(G, gtA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());

        // token B sees an empty cart — cannot read A's items
        mvc.perform(get("/api/v1/cart").header(G, gtB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        // context for a store that does not accept orders is rejected
        Store offline = Store.create("OFF-" + counter, "Offline " + counter, "Bengaluru");
        offline.setStatus(Store.Status.ACTIVE);
        offline.setAcceptsOrders(false);
        storeRepository.save(offline);
        mvc.perform(put("/api/v1/cart/context").header(G, gtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"storeId\":" + offline.getId() + "}"))
                .andExpect(status().isBadRequest());
    }

    /**
     * Concurrent first-touch on the same guest token must not hit
     * uk_carts_guest / uk_cart_items duplicate-key errors (previously a 500).
     */
    @Test
    void guestCart_concurrentFirstRequests_shareOneCartAndItem() throws Exception {
        for (int round = 0; round < 3; round++) {
            String gt = guestToken();
            Store s = activeStore("CC" + round + "-" + counter);
            long variantId = offerVariant(s, new BigDecimal("20.00"), new BigDecimal("50"));

            // 12 simultaneous context writes race to create the guest cart row
            runConcurrently(12, () -> {
                try {
                    mvc.perform(put("/api/v1/cart/context").header(G, gt)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"storeId\":" + s.getId() + "}"))
                            .andExpect(status().isOk());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            assertEquals(1, cartRepository.findAll().stream()
                    .filter(c -> gt.equals(c.getGuestToken())).count(),
                    "expected exactly one cart row for guest token");

            // 8 simultaneous adds of the same variant race on uk_cart_items
            runConcurrently(8, () -> {
                try {
                    mvc.perform(put("/api/v1/cart/items/" + variantId).header(G, gt)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"quantity\":2}"))
                            .andExpect(status().isOk());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            Long cartId = cartRepository.findByGuestToken(gt).orElseThrow().getId();
            assertEquals(1, cartItemRepository.findByCartId(cartId).size(),
                    "expected exactly one cart_items row for the variant");
        }
    }

    private void runConcurrently(int threads, Runnable task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                task.run();
                return null;
            }));
        }
        ready.await();
        go.countDown();
        for (Future<?> f : futures) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();
    }

    @Test
    void guestCart_contextChangeWithItemsIsRejected() throws Exception {
        String gt = guestToken();
        Store s1 = activeStore("GC1-" + counter);
        Store s2 = activeStore("GC2-" + counter);
        long variantId = offerVariant(s1, new BigDecimal("10.00"), new BigDecimal("5"));
        guestContext(gt, s1.getId());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(G, gt)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        // switching outlet with items present must not silently reprice
        mvc.perform(put("/api/v1/cart/context").header(G, gt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"storeId\":" + s2.getId() + "}"))
                .andExpect(status().isConflict());
    }

    // ---------- merge on login ----------

    @Test
    void mergeGuestCart_adoptsCartWhenUserHasNone() throws Exception {
        String gt = guestToken();
        Store s = activeStore("MA-" + counter);
        long variantId = offerVariant(s, new BigDecimal("20.00"), new BigDecimal("10"));
        guestContext(gt, s.getId());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(G, gt)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}"))
                .andExpect(status().isOk());

        String user = customerToken();
        mvc.perform(post("/api/v1/cart/merge").header(H, "Bearer " + user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guestToken\":\"" + gt + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.storeId").value(s.getId()));

        // the adopted cart is now the user's cart; guest token sees nothing
        mvc.perform(get("/api/v1/cart").header(H, "Bearer " + user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(2));
        mvc.perform(get("/api/v1/cart").header(G, gt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        // merge is idempotent — second call is a no-op
        mvc.perform(post("/api/v1/cart/merge").header(H, "Bearer " + user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guestToken\":\"" + gt + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(2));
    }

    @Test
    void mergeGuestCart_sumsQuantitiesAndClampsToStock() throws Exception {
        String user = customerToken();
        Store s = activeStore("MM-" + counter);
        long variantId = offerVariant(s, new BigDecimal("15.00"), new BigDecimal("4"));

        // user cart: qty 3 via address context is heavy; set store context via
        // guest-style is not possible for users — use merge adoption instead:
        // user cart gets qty 3 by first adopting a guest cart, then a second
        // guest cart merges on top.
        String gt1 = guestToken();
        guestContext(gt1, s.getId());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(G, gt1)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/cart/merge").header(H, "Bearer " + user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guestToken\":\"" + gt1 + "\"}"))
                .andExpect(status().isOk());

        // second guest cart qty 3 -> combined 6 clamped to stock 4
        String gt2 = guestToken();
        guestContext(gt2, s.getId());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(G, gt2)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/cart/merge").header(H, "Bearer " + user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guestToken\":\"" + gt2 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(4));
    }

    @Test
    void mergeGuestCart_unknownTokenIsNoOp() throws Exception {
        String user = customerToken();
        mvc.perform(post("/api/v1/cart/merge").header(H, "Bearer " + user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guestToken\":\"" + guestToken() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }
}
