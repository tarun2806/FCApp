package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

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
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Outlet ONLINE/OFFLINE operating status: metadata, eligibility, history, checkout gate. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class OutletOperatingStatusIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreSettingRepository settingRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private StoreProductRepository storeProductRepository;
    @Autowired private StoreProductPriceRepository priceRepository;
    @Autowired private StoreInventoryRepository inventoryRepository;

    private static int counter = 0;
    private static int storeSeq = 0;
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
        String email = "ops" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Ops", role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long createStoreViaApi(String adminToken, String code) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/admin/stores").header(H, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"" + code
                                + " Outlet\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                                + "\"deliveryRadiusKm\":5.0}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private void setStatus(String token, long storeId, String body) throws Exception {
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    // ---------- lifecycle + operating status ----------

    @Test
    void offline_toggle_recordsReasonReopenTime_andHistory() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStoreViaApi(admin, "OP-" + counter);

        // DRAFT outlet starts not-operating
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingStatus").value("DRAFT"));

        // activate -> ONLINE
        setStatus(admin, storeId, "{\"status\":\"ACTIVE\",\"acceptingOrders\":true}");
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.operatingStatus").value("ONLINE"));

        // go OFFLINE with metadata — offline_until is datetime(6): the API
        // normalizes to microseconds (MySQL rounds half-up on write), so the
        // echoed value is the rounded instant, not the raw nanosecond input.
        Instant reopenInstant = Instant.now().plus(3, ChronoUnit.HOURS);
        String reopen = reopenInstant.toString();
        String reopenExpected = reopenInstant.plusNanos(500)
                .truncatedTo(ChronoUnit.MICROS).toString();
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acceptingOrders\":false,\"offlineReason\":\"Kitchen renovation\","
                                + "\"expectedReopenAt\":\"" + reopen + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingStatus").value("OFFLINE"))
                .andExpect(jsonPath("$.acceptsOrders").value(false))
                .andExpect(jsonPath("$.offlineReason").value("Kitchen renovation"))
                .andExpect(jsonPath("$.expectedReopenAt").value(reopenExpected));

        // public DTO exposes reopen time to customers (no staff internals)
        mvc.perform(get("/api/v1/stores/" + storeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expectedReopenAt").value(reopenExpected))
                .andExpect(jsonPath("$.acceptsOrders").value(false));

        // history endpoint returns the transitions
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/status-history").header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$[0].details").value(org.hamcrest.Matchers.containsString("OFFLINE")));

        // back ONLINE clears offline metadata
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acceptingOrders\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingStatus").value("ONLINE"))
                .andExpect(jsonPath("$.offlineReason").doesNotExist())
                .andExpect(jsonPath("$.expectedReopenAt").doesNotExist());
    }

    @Test
    void draftOutlet_cannotGoOnline() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStoreViaApi(admin, "DR-" + counter);
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acceptingOrders\":true}"))
                .andExpect(status().isBadRequest());
        // still DRAFT / not accepting
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.operatingStatus").value("DRAFT"));
    }

    @Test
    void closedOutlet_cannotGoOnline_andLifecycleChangeKeepsOfflineFlag() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStoreViaApi(admin, "CL-" + counter);
        setStatus(admin, storeId, "{\"status\":\"ACTIVE\",\"acceptingOrders\":true}");

        // explicit online request on non-ACTIVE lifecycle rejected
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\",\"acceptingOrders\":true}"))
                .andExpect(status().isBadRequest());

        // lifecycle-only change to CLOSED succeeds; derived status is CLOSED
        setStatus(admin, storeId, "{\"status\":\"CLOSED\"}");
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.operatingStatus").value("CLOSED"));
    }

    @Test
    void invalidReopenTime_rejected_andOutletIsolation() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long a = createStoreViaApi(admin, "OA-" + counter);
        long b = createStoreViaApi(admin, "OB-" + counter);
        setStatus(admin, a, "{\"status\":\"ACTIVE\",\"acceptingOrders\":true}");
        setStatus(admin, b, "{\"status\":\"ACTIVE\",\"acceptingOrders\":true}");

        // past reopen timestamp rejected
        mvc.perform(put("/api/v1/admin/stores/" + a + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acceptingOrders\":false,\"expectedReopenAt\":\"2020-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest());
        // malformed timestamp rejected
        mvc.perform(put("/api/v1/admin/stores/" + a + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acceptingOrders\":false,\"expectedReopenAt\":\"next Tuesday\"}"))
                .andExpect(status().isBadRequest());

        // A offline does not affect B
        setStatus(admin, a, "{\"acceptingOrders\":false}");
        mvc.perform(get("/api/v1/admin/stores/" + a).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.operatingStatus").value("OFFLINE"));
        mvc.perform(get("/api/v1/admin/stores/" + b).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.operatingStatus").value("ONLINE"));
    }

    @Test
    void unauthorizedCannotChangeStatus() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStoreViaApi(admin, "UA-" + counter);
        String customer = customerToken("+9197" + String.format("%08d", counter));
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acceptingOrders\":false}"))
                .andExpect(status().isForbidden());
    }

    // ---------- checkout enforcement ----------

    @Test
    void offlineOutlet_quoteIneligible_andPlaceRejected_thenOnlineRecovers() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        JsonNode ctx = readyCart(admin);
        long storeId = ctx.get("storeId").asLong();
        String token = ctx.get("token").asText();
        long addressId = ctx.get("addressId").asLong();
        String body = "{\"addressId\":" + addressId + ",\"paymentMethod\":\"COD\",\"deliveryMode\":\"ON_DEMAND\"}";

        // online: quote eligible
        mvc.perform(post("/api/v1/checkout/quote").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true));

        // admin takes outlet OFFLINE
        setStatus(admin, storeId, "{\"acceptingOrders\":false,\"offlineReason\":\"Power cut\"}");

        // quote now ineligible with clear issue; place rejected
        mvc.perform(post("/api/v1/checkout/quote").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.issues[0]").value("Selected outlet is not accepting orders"));
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "off-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is4xxClientError());

        // outlet B unaffected: a second store still quotes fine — verified by
        // per-outlet flag isolation in invalidReopenTime test; here verify
        // discovery excludes the offline outlet but a fresh online store appears.
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":" + ctx.get("lat").asDouble()
                                + ",\"longitude\":" + ctx.get("lng").asDouble() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outlets[?(@.storeId == " + storeId + ")]").isEmpty());

        // back ONLINE -> quote eligible again
        setStatus(admin, storeId, "{\"acceptingOrders\":true}");
        mvc.perform(post("/api/v1/checkout/quote").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true));
    }

    private JsonNode readyCart(String adminToken) throws Exception {
        String phone = "+9198" + String.format("%08d", ++counter);
        // build store + item via repository path
        double la = 12.9500 + storeSeq * 0.01;
        double ln = 77.6500 + storeSeq * 0.01;
        storeSeq++;
        Store s = Store.create("CK-" + counter, "Outlet CK-" + counter, "Bengaluru");
        s.setLatitude(BigDecimal.valueOf(la));
        s.setLongitude(BigDecimal.valueOf(ln));
        s.setLocationConfirmed(true); /* test fixture: confirmed physical location */
        s.setStatus(Store.Status.ACTIVE);
        s.setAcceptsOrders(true);
        Store saved = storeRepository.save(s);
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_radius_km", "10"));
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_fee", "30"));

        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "op" + counter;
        Product p = Product.create("SKU-" + tag, "slug-" + tag, "Item " + tag, catId, "KG");
        p.setTrackByVariant(true);
        productRepository.save(p);
        ProductVariant v = variantRepository.save(ProductVariant.create(p.getId(), "1 kg", "VS-" + tag));
        v.setUnit("KG");
        v.setUnitQuantity(BigDecimal.ONE);
        v.setBaseUnitQuantity(BigDecimal.ONE);
        variantRepository.save(v);
        StoreProduct sp = StoreProduct.of(saved.getId(), p.getId(), v.getId());
        sp.setOffered(true);
        sp.setAvailabilityStatus("IN_STOCK");
        storeProductRepository.save(sp);
        priceRepository.save(StoreProductPrice.of(saved.getId(), p.getId(), v.getId(),
                new BigDecimal("50.00"), null, java.time.LocalDate.now().minusDays(1), null));
        StoreInventory inv = StoreInventory.of(saved.getId(), p.getId(), v.getId());
        inv.setQuantityOnHand(new BigDecimal("10"));
        inv.setLowStockThreshold(BigDecimal.ONE);
        inventoryRepository.save(inv);

        String token = customerToken(phone);
        MvcResult ar = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\""
                                + phone.replaceAll("\\D", "") + "\",\"line1\":\"1 St\",\"city\":\"Bengaluru\","
                                + "\"state\":\"Karnataka\",\"pincode\":\"560102\",\"latitude\":" + la
                                + ",\"longitude\":" + ln + "}"))
                .andExpect(status().isCreated()).andReturn();
        long addressId = objectMapper.readTree(ar.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/" + v.getId()).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());

        var node = objectMapper.createObjectNode();
        node.put("storeId", saved.getId());
        node.put("variantId", v.getId());
        node.put("addressId", addressId);
        node.put("token", token);
        node.put("lat", la);
        node.put("lng", ln);
        return node;
    }
}
