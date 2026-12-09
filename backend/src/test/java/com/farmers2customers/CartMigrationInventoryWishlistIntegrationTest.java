package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Cart, migration, wishlist, inventory adjustments — real MySQL. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class CartMigrationInventoryWishlistIntegrationTest {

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
    @Autowired private StoreUserRepository storeUserRepository;

    private static int counter = 0;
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
        String email = "d5staff" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Staff", role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long createAddress(String token, String phone, String lat, String lng) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"" + phone
                                + "\",\"line1\":\"1 St\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                                + "\"pincode\":\"560102\",\"latitude\":" + lat + ",\"longitude\":" + lng + "}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private static int storeSeq = 0;

    private Store activeStore(String code) {
        // unique coords per store so discovery's nearest-outlet ranking is deterministic
        double la = 12.9000 + (++storeSeq) * 0.01;
        double ln = 77.6000 + storeSeq * 0.01;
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

    /** product + variant + offer + price + inventory at a store; returns variantId */
    private long offerVariant(Store store, BigDecimal price, BigDecimal stock) {
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "d5" + (++counter);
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
        inv.setLowStockThreshold(BigDecimal.ONE);
        inventoryRepository.save(inv);
        return v.getId();
    }

    /** SHARED product with no variants — sold at product level (variantId NULL rows). */
    private long offerSharedProduct(Store store, BigDecimal price, BigDecimal stock) {
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "d5s" + (++counter);
        Product p = Product.create("SKU-" + tag, "slug-" + tag, "Loose " + tag, catId, "KG");
        productRepository.save(p);
        StoreProduct sp = StoreProduct.of(store.getId(), p.getId(), null);
        sp.setOffered(true);
        sp.setAvailabilityStatus("IN_STOCK");
        storeProductRepository.save(sp);
        priceRepository.save(StoreProductPrice.of(store.getId(), p.getId(), null,
                price, null, LocalDate.now().minusDays(1), null));
        StoreInventory inv = StoreInventory.of(store.getId(), p.getId(), null);
        inv.setQuantityOnHand(stock);
        inventoryRepository.save(inv);
        return p.getId();
    }

    // ---------- cart basics ----------

    @Test
    void cart_requiresAuth_andEmptyCartShape() throws Exception {
        mvc.perform(get("/api/v1/cart")).andExpect(status().isUnauthorized());
        String token = customerToken("+919710000001");
        mvc.perform(get("/api/v1/cart").header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.totals.itemsSubtotal").value(0));
    }

    @Test
    void addItem_requiresContext_thenPricedCart() throws Exception {
        String token = customerToken("+919710000002");
        Store s = activeStore("CTX-" + counter);
        long variantId = offerVariant(s, new BigDecimal("45.00"), new BigDecimal("10"));
        long addressId = createAddress(token, "9871000002", s.getLatitude().toPlainString(), s.getLongitude().toPlainString());

        // no context yet -> 400
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}"))
                .andExpect(status().isBadRequest());

        // set context -> resolves outlet
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.migrationRequired").value(false))
                .andExpect(jsonPath("$.cart.storeId").value(s.getId()))
                .andExpect(jsonPath("$.cart.addressId").value(addressId));

        // add item -> priced server-side
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].variantId").value(variantId))
                .andExpect(jsonPath("$.items[0].unitPrice").value(45.00))
                .andExpect(jsonPath("$.items[0].lineTotal").value(90.00))
                .andExpect(jsonPath("$.items[0].availabilityStatus").value("IN_STOCK"))
                .andExpect(jsonPath("$.totals.grandTotal").value(90.00));

        // quantity 0 removes
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void productLevelItem_forVariantlessSharedProduct() throws Exception {
        String token = customerToken("+919710000010");
        Store s = activeStore("PLV-" + counter);
        long productId = offerSharedProduct(s, new BigDecimal("40.00"), new BigDecimal("25"));
        long addressId = createAddress(token, "9871000010",
                s.getLatitude().toPlainString(), s.getLongitude().toPlainString());
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());

        // product-scoped endpoint prices the line server-side with variantId null
        mvc.perform(put("/api/v1/cart/items/product/" + productId).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].productId").value(productId))
                .andExpect(jsonPath("$.items[0].variantId").doesNotExist())
                .andExpect(jsonPath("$.items[0].unit").value("KG"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(40.00))
                .andExpect(jsonPath("$.items[0].lineTotal").value(80.00))
                .andExpect(jsonPath("$.totals.grandTotal").value(80.00));

        // over stock rejected
        mvc.perform(put("/api/v1/cart/items/product/" + productId).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":30}"))
                .andExpect(status().isBadRequest());

        // delete removes the line
        mvc.perform(delete("/api/v1/cart/items/product/" + productId).header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));

        // variant-bearing products cannot be added at product level
        long variantId = offerVariant(s, new BigDecimal("10.00"), new BigDecimal("5"));
        long pid = variantRepository.findById(variantId).orElseThrow().getProductId();
        mvc.perform(put("/api/v1/cart/items/product/" + pid).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void addItem_rejectsOverStock_andUnknownVariant() throws Exception {
        String token = customerToken("+919710000003");
        Store s = activeStore("STK-" + counter);
        long variantId = offerVariant(s, new BigDecimal("10.00"), new BigDecimal("3"));
        long addressId = createAddress(token, "9871000003", s.getLatitude().toPlainString(), s.getLongitude().toPlainString());
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"));

        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":5}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/cart/items/999999").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isNotFound());
        // not offered at this outlet -> 400
        long catId = categoryRepository.findAll().get(0).getId();
        Product p2 = Product.create("SKU-NO-" + counter, "slug-no-" + counter,
                "NoOffer", catId, "KG");
        p2.setTrackByVariant(true);
        productRepository.save(p2);
        ProductVariant v2 = variantRepository.save(ProductVariant.create(p2.getId(), "pack", "VS-NO-" + counter));
        variantRepository.save(v2);
        mvc.perform(put("/api/v1/cart/items/" + v2.getId()).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validate_reportsIssues_afterStockDrops() throws Exception {
        String token = customerToken("+919710000004");
        Store s = activeStore("VAL-" + counter);
        long variantId = offerVariant(s, new BigDecimal("20.00"), new BigDecimal("5"));
        long addressId = createAddress(token, "9871000004", s.getLatitude().toPlainString(), s.getLongitude().toPlainString());
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"));
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":4}"));
        mvc.perform(post("/api/v1/cart/validate").header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        // drain stock via adjustment -> validate flags insufficient stock
        long invId = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(s.getId(),
                        variantRepository.findById(variantId).orElseThrow().getProductId(), variantId)
                .orElseThrow().getId();
        String admin = staffToken("SUPER_ADMIN");
        mvc.perform(post("/api/v1/admin/stores/" + s.getId() + "/inventory/" + invId + "/adjustments")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"WASTAGE\",\"quantityDelta\":4,\"reason\":\"spoilage\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/cart/validate").header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.issues[0].code").value("INSUFFICIENT_STOCK"));
    }

    // ---------- migration ----------

    @Test
    void migration_preview_confirm_idempotent_andCancel() throws Exception {
        String token = customerToken("+919710000005");
        Store a = activeStore("MGA-" + counter);
        Store b = activeStore("MGB-" + counter);
        long variantId = offerVariant(a, new BigDecimal("40.00"), new BigDecimal("10"));
        // same product offered at B with different price and less stock
        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();
        StoreProduct spB = StoreProduct.of(b.getId(), productId, variantId);
        spB.setOffered(true);
        spB.setAvailabilityStatus("IN_STOCK");
        storeProductRepository.save(spB);
        priceRepository.save(StoreProductPrice.of(b.getId(), productId, variantId,
                new BigDecimal("55.00"), null, LocalDate.now().minusDays(1), null));
        StoreInventory invB = StoreInventory.of(b.getId(), productId, variantId);
        invB.setQuantityOnHand(new BigDecimal("2"));
        inventoryRepository.save(invB);

        long addressId = createAddress(token, "9871000005", a.getLatitude().toPlainString(), a.getLongitude().toPlainString());
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"));
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":5}"));

        // preview to B: qty reduced to 2, repriced
        MvcResult pv = mvc.perform(post("/api/v1/cart/migration/preview").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"storeId\":" + b.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toStore.storeId").value(b.getId()))
                .andExpect(jsonPath("$.items[0].action").value("QTY_REDUCED"))
                .andExpect(jsonPath("$.items[0].newQuantity").value(2))
                .andExpect(jsonPath("$.items[0].newUnitPrice").value(55.00))
                .andReturn();
        long migrationId = objectMapper.readTree(pv.getResponse().getContentAsString())
                .get("migrationId").asLong();

        // cart still on A until confirmed
        mvc.perform(get("/api/v1/cart").header(H, "Bearer " + token))
                .andExpect(jsonPath("$.storeId").value(a.getId()));

        // confirm requires Idempotency-Key
        mvc.perform(post("/api/v1/cart/migration/confirm").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"migrationId\":" + migrationId + "}"))
                .andExpect(status().isBadRequest());

        MvcResult cf = mvc.perform(post("/api/v1/cart/migration/confirm").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "idem-" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"migrationId\":" + migrationId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storeId").value(b.getId()))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].unitPrice").value(55.00))
                .andReturn();

        // idempotent re-confirm returns same cart
        mvc.perform(post("/api/v1/cart/migration/confirm").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "idem-" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"migrationId\":" + migrationId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storeId").value(b.getId()));
    }

    @Test
    void migration_cancel_leavesCartUntouched() throws Exception {
        String token = customerToken("+919710000006");
        Store a = activeStore("MCA-" + counter);
        Store b = activeStore("MCB-" + counter);
        long variantId = offerVariant(a, new BigDecimal("30.00"), new BigDecimal("8"));
        long addressId = createAddress(token, "9871000006", a.getLatitude().toPlainString(), a.getLongitude().toPlainString());
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"));
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"));

        MvcResult pv = mvc.perform(post("/api/v1/cart/migration/preview").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"storeId\":" + b.getId() + "}"))
                .andExpect(status().isOk()).andReturn();
        long migrationId = objectMapper.readTree(pv.getResponse().getContentAsString())
                .get("migrationId").asLong();

        mvc.perform(post("/api/v1/cart/migration/cancel").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"migrationId\":" + migrationId + "}"))
                .andExpect(status().isNoContent());

        // confirm after cancel -> 409
        mvc.perform(post("/api/v1/cart/migration/confirm").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "k" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"migrationId\":" + migrationId + "}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/cart").header(H, "Bearer " + token))
                .andExpect(jsonPath("$.storeId").value(a.getId()))
                .andExpect(jsonPath("$.items[0].quantity").value(3));
    }

    @Test
    void migration_unavailableItem_markedAndRemovedOnConfirm() throws Exception {
        String token = customerToken("+919710000007");
        Store a = activeStore("MUA-" + counter);
        Store b = activeStore("MUB-" + counter);
        long variantId = offerVariant(a, new BigDecimal("25.00"), new BigDecimal("6"));
        long addressId = createAddress(token, "9871000007", a.getLatitude().toPlainString(), a.getLongitude().toPlainString());
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"));
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}"));

        // item NOT offered at B -> UNAVAILABLE
        MvcResult pv = mvc.perform(post("/api/v1/cart/migration/preview").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"storeId\":" + b.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.requiresItemRemoval").value(true))
                .andReturn();
        long migrationId = objectMapper.readTree(pv.getResponse().getContentAsString())
                .get("migrationId").asLong();
        mvc.perform(post("/api/v1/cart/migration/confirm").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "u" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"migrationId\":" + migrationId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storeId").value(b.getId()))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void migration_otherUsersCart_returns404() throws Exception {
        String t1 = customerToken("+919710000008");
        String t2 = customerToken("+919710000009");
        Store a = activeStore("MXA-" + counter);
        Store b = activeStore("MXB-" + counter);
        long variantId = offerVariant(a, new BigDecimal("15.00"), new BigDecimal("4"));
        long addressId = createAddress(t1, "9871000008", a.getLatitude().toPlainString(), a.getLongitude().toPlainString());
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"));
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"));
        MvcResult pv = mvc.perform(post("/api/v1/cart/migration/preview").header(H, "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"storeId\":" + b.getId() + "}"))
                .andExpect(status().isOk()).andReturn();
        long migrationId = objectMapper.readTree(pv.getResponse().getContentAsString())
                .get("migrationId").asLong();
        // user2 cannot confirm/cancel user1's migration
        mvc.perform(post("/api/v1/cart/migration/confirm").header(H, "Bearer " + t2)
                        .header("Idempotency-Key", "x" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"migrationId\":" + migrationId + "}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/cart/migration/cancel").header(H, "Bearer " + t2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"migrationId\":" + migrationId + "}"))
                .andExpect(status().isNotFound());
    }

    // ---------- inventory admin ----------

    @Test
    void adjustments_updateStock_andWriteLedger() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        Store s = activeStore("INV-" + counter);
        long variantId = offerVariant(s, new BigDecimal("12.00"), new BigDecimal("10"));
        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();
        long invId = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(s.getId(), productId, variantId).orElseThrow().getId();

        // RECEIPT +5
        mvc.perform(post("/api/v1/admin/stores/" + s.getId() + "/inventory/" + invId + "/adjustments")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"RECEIPT\",\"quantityDelta\":5,\"reason\":\"supplier delivery\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantityOnHandAfter").value(15));

        // short reason -> 400
        mvc.perform(post("/api/v1/admin/stores/" + s.getId() + "/inventory/" + invId + "/adjustments")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"ADJUSTMENT\",\"quantityDelta\":-1,\"reason\":\"x\"}"))
                .andExpect(status().isBadRequest());

        // would go negative -> 400
        mvc.perform(post("/api/v1/admin/stores/" + s.getId() + "/inventory/" + invId + "/adjustments")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"WASTAGE\",\"quantityDelta\":99,\"reason\":\"too much\"}"))
                .andExpect(status().isBadRequest());

        // ledger has entries
        mvc.perform(get("/api/v1/admin/stores/" + s.getId() + "/stock-movements")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].movementType").exists());
    }

    @Test
    void adjustments_outletScopeEnforced() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        Store s1 = activeStore("SCP-" + counter);
        Store s2 = activeStore("SCQ-" + counter);
        String email = "invmgr" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Inv Mgr", "INVENTORY_STAFF");
        var user = userAccountService.findByEmail(email).orElseThrow();
        storeUserRepository.save(new StoreUser(s1.getId(), user.id(), true));
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        String mgr = objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();

        long variantId = offerVariant(s2, new BigDecimal("9.00"), new BigDecimal("4"));
        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();
        long invId = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(s2.getId(), productId, variantId).orElseThrow().getId();

        // manager scoped to s1 cannot adjust s2's inventory
        mvc.perform(post("/api/v1/admin/stores/" + s2.getId() + "/inventory/" + invId + "/adjustments")
                        .header(H, "Bearer " + mgr).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"RECEIPT\",\"quantityDelta\":1,\"reason\":\"test stock\"}"))
                .andExpect(status().isForbidden());
        assertThat(admin).isNotBlank();
    }

    // ---------- wishlist ----------

    @Test
    void wishlist_lifecycle_andOwnership() throws Exception {
        String t1 = customerToken("+919710000010");
        String t2 = customerToken("+919710000011");
        Store s = activeStore("WL-" + counter);
        long variantId = offerVariant(s, new BigDecimal("18.00"), new BigDecimal("7"));
        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();

        mvc.perform(get("/api/v1/wishlist").header(H, "Bearer " + t1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mvc.perform(post("/api/v1/wishlist").header(H, "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"productId\":" + productId + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.productId").value(productId));

        // duplicate add returns existing (no dup rows)
        mvc.perform(post("/api/v1/wishlist").header(H, "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"productId\":" + productId + "}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/wishlist").header(H, "Bearer " + t1))
                .andExpect(jsonPath("$.length()").value(1));

        // other user's wishlist unaffected; delete is user-scoped (204 either way)
        mvc.perform(delete("/api/v1/wishlist/items/" + productId).header(H, "Bearer " + t2))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/wishlist").header(H, "Bearer " + t1))
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(delete("/api/v1/wishlist/items/" + productId).header(H, "Bearer " + t1))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/wishlist").header(H, "Bearer " + t1))
                .andExpect(jsonPath("$.length()").value(0));
    }
}
