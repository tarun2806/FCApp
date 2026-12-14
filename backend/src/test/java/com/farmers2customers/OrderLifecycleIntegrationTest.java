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
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Checkout quote/place, orders, admin fulfilment — real MySQL. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class OrderLifecycleIntegrationTest {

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
    @Autowired private com.farmers2customers.delivery.repository.DeliveryBookingRepository deliveryBookingRepository;
    @Autowired private com.farmers2customers.delivery.repository.DeliveryProviderRepository deliveryProviderRepository;
    @Autowired private com.farmers2customers.common.audit.AuditLogRepository auditLogRepository;
    @Autowired private com.farmers2customers.notification.repository.NotificationRepository notificationRepository;
    @Autowired private com.farmers2customers.order.repository.OrderRepository orderRepository;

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
        String email = "e5staff" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Staff", role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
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

    private Store activeStore(String code) {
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
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_fee", "30"));
        return saved;
    }

    private long offerVariant(Store store, BigDecimal price, BigDecimal stock) {
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "e5" + (++counter);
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

    /** Full setup: store + item + customer with context + cart item. Returns {storeId, variantId, addressId}. */
    private JsonNode readyCart(String phone, BigDecimal price, BigDecimal stock, int qty) throws Exception {
        String token = customerToken(phone);
        Store s = activeStore("CK-" + counter);
        long variantId = offerVariant(s, price, stock);
        long addressId = createAddress(token, phone, s);
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":" + qty + "}"))
                .andExpect(status().isOk());
        var node = objectMapper.createObjectNode();
        node.put("storeId", s.getId());
        node.put("variantId", variantId);
        node.put("addressId", addressId);
        node.put("token", token);
        return node;
    }

    private String placeBody(long addressId) {
        return "{\"addressId\":" + addressId + ",\"paymentMethod\":\"COD\",\"deliveryMode\":\"ON_DEMAND\"}";
    }

    // ---------- quote & place ----------

    @Test
    void quote_thenPlaceCodOrder_reservesStock_andMarksCart() throws Exception {
        JsonNode ctx = readyCart("+919720000001", new BigDecimal("50.00"), new BigDecimal("10"), 2);
        String token = ctx.get("token").asText();
        long storeId = ctx.get("storeId").asLong();
        long variantId = ctx.get("variantId").asLong();
        long addressId = ctx.get("addressId").asLong();

        // quote: 2*50=100 + 30 fee = 130
        mvc.perform(post("/api/v1/checkout/quote").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addressId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true))
                .andExpect(jsonPath("$.itemsSubtotal").value(100.00))
                .andExpect(jsonPath("$.deliveryCharge").value(30.00))
                .andExpect(jsonPath("$.grandTotal").value(130.00))
                .andExpect(jsonPath("$.paymentMethods[0]").value("COD"));

        // place
        MvcResult placed = mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "place-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addressId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value(org.hamcrest.Matchers.startsWith("F2C-")))
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andReturn();
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString())
                .get("orderNumber").asText();
        assertThat(orderNumber).matches("F2C-\\d{4}-\\d{6}");

        // idempotent replay -> same order
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "place-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addressId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value(orderNumber));

        // new key on the consumed cart -> cart reactivates empty -> 400 (was 409
        // while the checked-out cart stayed ACTIVE-blocked; T-R3R D-01 fix)
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "place2-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addressId)))
                .andExpect(status().isBadRequest());

        // stock reserved: available = 10-2 = 8
        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();
        var inv = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(storeId, productId, variantId).orElseThrow();
        assertThat(inv.getQuantityReserved()).isEqualByComparingTo("2");
        assertThat(inv.available()).isEqualByComparingTo("8");

        // order detail
        mvc.perform(get("/api/v1/orders/" + orderNumber).header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.paymentMethod").value("COD"))
                .andExpect(jsonPath("$.store.id").value(storeId))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].unitPrice").value(50.00))
                .andExpect(jsonPath("$.totals.totalAmount").value(130.00))
                .andExpect(jsonPath("$.statusHistory[0].toStatus").value("PLACED"));

        // orders list
        mvc.perform(get("/api/v1/orders").header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].orderNumber").value(orderNumber));
    }

    @Test
    void quote_flagsIneligible_andOnlinePaymentBlocked() throws Exception {
        JsonNode ctx = readyCart("+919720000002", new BigDecimal("20.00"), new BigDecimal("5"), 1);
        String token = ctx.get("token").asText();
        long addressId = ctx.get("addressId").asLong();

        // ONLINE not configured -> 503
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "on-" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"paymentMethod\":\"ONLINE\"}"))
                .andExpect(status().isServiceUnavailable());

        // bad payment method -> 400
        mvc.perform(post("/api/v1/checkout/quote").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"paymentMethod\":\"WALLET\"}"))
                .andExpect(status().isBadRequest());

        // unknown coupon -> quote ineligible
        mvc.perform(post("/api/v1/checkout/quote").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"paymentMethod\":\"COD\","
                                + "\"deliveryMode\":\"ON_DEMAND\",\"couponCode\":\"NOPE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false));
    }

    @Test
    void place_requiresContext_andNonEmptyCart() throws Exception {
        String token = customerToken("+919720000003");
        // nonexistent address -> 404 (ownership-checked)
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "nc-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":999999,\"paymentMethod\":\"COD\"}"))
                .andExpect(status().isNotFound());
        // missing Idempotency-Key -> 400
        JsonNode ctx = readyCart("+919720000004", new BigDecimal("10.00"), new BigDecimal("3"), 1);
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + ctx.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(ctx.get("addressId").asLong())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerCancel_releasesStock_andBlocksSecondCancel() throws Exception {
        JsonNode ctx = readyCart("+919720000005", new BigDecimal("40.00"), new BigDecimal("6"), 3);
        String token = ctx.get("token").asText();
        long storeId = ctx.get("storeId").asLong();
        long variantId = ctx.get("variantId").asLong();
        long addressId = ctx.get("addressId").asLong();

        MvcResult placed = mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "cx-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addressId)))
                .andExpect(status().isCreated()).andReturn();
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString())
                .get("orderNumber").asText();

        mvc.perform(post("/api/v1/orders/" + orderNumber + "/cancel").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"changed mind\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.statusHistory[1].toStatus").value("CANCELLED"));

        // stock released
        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();
        var inv = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(storeId, productId, variantId).orElseThrow();
        assertThat(inv.getQuantityReserved()).isEqualByComparingTo("0");
        assertThat(inv.available()).isEqualByComparingTo("6");

        // second cancel -> 409
        mvc.perform(post("/api/v1/orders/" + orderNumber + "/cancel").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
    }

    @Test
    void reorder_addsAvailableItems_toCart() throws Exception {
        JsonNode ctx = readyCart("+919720000006", new BigDecimal("15.00"), new BigDecimal("4"), 2);
        String token = ctx.get("token").asText();
        long addressId = ctx.get("addressId").asLong();

        MvcResult placed = mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "ro-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addressId)))
                .andExpect(status().isCreated()).andReturn();
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString())
                .get("orderNumber").asText();

        // cancel so stock frees, then reorder
        mvc.perform(post("/api/v1/orders/" + orderNumber + "/cancel").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        mvc.perform(post("/api/v1/orders/" + orderNumber + "/reorder").header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.added").value(1));
        mvc.perform(get("/api/v1/cart").header(H, "Bearer " + token))
                .andExpect(jsonPath("$.items[0].quantity").value(2));
    }

    @Test
    void adminQueue_transitions_stateMachine_andItemUpdate() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        JsonNode ctx = readyCart("+919720000007", new BigDecimal("60.00"), new BigDecimal("8"), 1);
        String customer = ctx.get("token").asText();
        long storeId = ctx.get("storeId").asLong();
        long addressId = ctx.get("addressId").asLong();

        MvcResult placed = mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + customer)
                        .header("Idempotency-Key", "adm-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addressId)))
                .andExpect(status().isCreated()).andReturn();
        long orderId = Long.parseLong(
                objectMapper.readTree(mvc.perform(get("/api/v1/orders")
                                .header(H, "Bearer " + customer)).andReturn()
                        .getResponse().getContentAsString()).get("content").get(0).get("id").asText());
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString())
                .get("orderNumber").asText();

        // queue
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders?status=PLACED")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.orderNumber=='" + orderNumber + "')]").exists());

        // detail
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders/" + orderId).header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].fulfilmentStatus").value("PENDING"));

        // invalid jump PLACED->DELIVERED -> 409
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toStatus\":\"DELIVERED\"}"))
                .andExpect(status().isConflict());

        // PLACED->CONFIRMED ok
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toStatus\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        // item packed update
        long itemId = objectMapper.readTree(mvc.perform(
                        get("/api/v1/admin/stores/" + storeId + "/orders/" + orderId).header(H, "Bearer " + admin))
                .andReturn().getResponse().getContentAsString()).get("items").get(0).get("id").asLong();
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/items/" + itemId)
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packedQuantity\":1,\"fulfilmentStatus\":\"PACKED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fulfilmentStatus").value("PACKED"));

        // walk to DELIVERED
        for (String s : new String[]{"PICKING", "PACKED", "READY_FOR_DISPATCH", "OUT_FOR_DELIVERY", "DELIVERED"}) {
            mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/status")
                            .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"toStatus\":\"" + s + "\"}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/orders/" + orderNumber).header(H, "Bearer " + customer))
                .andExpect(jsonPath("$.status").value("DELIVERED"));
    }

    @Test
    void adminQueue_searchAndDetail_enrichment() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        JsonNode ctx = readyCart("+919720000011", new BigDecimal("40.00"), new BigDecimal("6"), 1);
        String customer = ctx.get("token").asText();
        long storeId = ctx.get("storeId").asLong();
        long addressId = ctx.get("addressId").asLong();

        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + customer)
                        .header("Idempotency-Key", "enr-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addressId)))
                .andExpect(status().isCreated());
        JsonNode orders = objectMapper.readTree(mvc.perform(get("/api/v1/orders")
                        .header(H, "Bearer " + customer)).andReturn()
                .getResponse().getContentAsString());
        long orderId = orders.get("content").get(0).get("id").asLong();
        String orderNumber = orders.get("content").get(0).get("orderNumber").asText();

        // queue row carries customer + payment fields
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders?q=" + orderNumber)
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].orderNumber").value(orderNumber))
                .andExpect(jsonPath("$.content[0].contactPhone").exists())
                .andExpect(jsonPath("$.content[0].paymentMethod").value("COD"))
                .andExpect(jsonPath("$.content[0].itemCount").value(1));

        // search by phone digits also matches
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders?q=9720000011")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.orderNumber=='" + orderNumber + "')]").exists());

        // non-matching search returns empty
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders?q=zzz-no-match")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        // payment-status filter: COD order starts INITIATED, not CAPTURED
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders?paymentStatus=INITIATED")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.orderNumber=='" + orderNumber + "')]").exists());
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders?paymentStatus=CAPTURED")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.orderNumber=='" + orderNumber + "')]").doesNotExist());

        // delivery booking surfaces on queue row and order detail
        long providerId = deliveryProviderRepository.findAll().get(0).getId();
        var booking = com.farmers2customers.delivery.entity.DeliveryBooking.of(
                orderId, providerId, storeId, "{}", new BigDecimal("40.00"));
        booking.setStatus("OUT_FOR_DELIVERY");
        deliveryBookingRepository.save(booking);
        assertThat(deliveryBookingRepository.findByOrderIdOrderByIdDesc(orderId)).isNotEmpty();
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders?q=" + orderNumber)
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].deliveryStatus").value("OUT_FOR_DELIVERY"));
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders/" + orderId)
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.delivery.status").value("OUT_FOR_DELIVERY"));

        // detail exposes contact fields and full transition history with actor
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toStatus\":\"CONFIRMED\",\"note\":\"ok\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/orders/" + orderId)
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contactPhone").exists())
                .andExpect(jsonPath("$.paymentAmount").exists())
                .andExpect(jsonPath("$.items[0].productName").exists())
                .andExpect(jsonPath("$.items[0].unitPrice").exists())
                .andExpect(jsonPath("$.statusHistory[?(@.toStatus=='CONFIRMED')].fromStatus")
                        .value(org.hamcrest.Matchers.hasItem("PLACED")))
                .andExpect(jsonPath("$.statusHistory[?(@.toStatus=='CONFIRMED')].changedByName")
                        .value(org.hamcrest.Matchers.hasItem("Staff")));
    }

    @Test
    void adminReject_releasesStock_andScopedStaffBlocked() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        JsonNode ctx = readyCart("+919720000008", new BigDecimal("25.00"), new BigDecimal("5"), 2);
        String customer = ctx.get("token").asText();
        long storeId = ctx.get("storeId").asLong();
        long variantId = ctx.get("variantId").asLong();
        long addressId = ctx.get("addressId").asLong();

        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + customer)
                        .header("Idempotency-Key", "rj-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addressId)))
                .andExpect(status().isCreated());
        JsonNode orders = objectMapper.readTree(mvc.perform(get("/api/v1/orders")
                        .header(H, "Bearer " + customer)).andReturn()
                .getResponse().getContentAsString());
        long orderId = orders.get("content").get(0).get("id").asLong();

        // outlet-scoped staff without access -> 403
        String email = "e5mgr" + (++counter) + "@test.local";
        Store other = activeStore("OTH-" + counter);
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "M", "ORDER_STAFF");
        var u = userAccountService.findByEmail(email).orElseThrow();
        storeUserRepository.save(new StoreUser(other.getId(), u.id(), true));
        MvcResult lr = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        String scoped = objectMapper.readTree(lr.getResponse().getContentAsString())
                .get("accessToken").asText();
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/reject")
                        .header(H, "Bearer " + scoped).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"cannot fulfil\"}"))
                .andExpect(status().isForbidden());

        // admin rejects -> FAILED + stock released
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/reject")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"items unavailable\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        // reject() must audit and notify exactly like a normal transition
        assertThat(auditLogRepository.search("order", String.valueOf(orderId), storeId, null,
                org.springframework.data.domain.Pageable.ofSize(10)).getContent().stream()
                .anyMatch(a -> "ORDER_STATUS_CHANGED".equals(a.getAction())
                        && a.getDetailsJson() != null && a.getDetailsJson().contains("reject")))
                .isTrue();
        var customerUserId = orderRepository.findById(orderId).orElseThrow().getUserId();
        assertThat(notificationRepository
                .findByUserIdOrderByCreatedAtDesc(customerUserId,
                        org.springframework.data.domain.Pageable.ofSize(10)).getContent().stream()
                .anyMatch(n -> "ORDER_STATUS".equals(n.getType())
                        && n.getTitle() != null && n.getTitle().contains("FAILED")))
                .isTrue();

        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();
        var inv = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(storeId, productId, variantId).orElseThrow();
        assertThat(inv.getQuantityReserved()).isEqualByComparingTo("0");
        assertThat(inv.available()).isEqualByComparingTo("5");
    }

    @Test
    void customerCannotSeeOthersOrders() throws Exception {
        JsonNode ctx = readyCart("+919720000009", new BigDecimal("10.00"), new BigDecimal("3"), 1);
        String t1 = ctx.get("token").asText();
        String t2 = customerToken("+919720000010");
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + t1)
                        .header("Idempotency-Key", "priv-" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(ctx.get("addressId").asLong())))
                .andExpect(status().isCreated());
        JsonNode orders = objectMapper.readTree(mvc.perform(get("/api/v1/orders")
                        .header(H, "Bearer " + t1)).andReturn()
                .getResponse().getContentAsString());
        String orderNumber = orders.get("content").get(0).get("orderNumber").asText();
        mvc.perform(get("/api/v1/orders/" + orderNumber).header(H, "Bearer " + t2))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/orders/" + orderNumber + "/cancel").header(H, "Bearer " + t2)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void checkout_rejectsUnserviceableAndCrossOutletAddress_evenAfterCartContextSet() throws Exception {
        JsonNode ctx = readyCart("+919720000012", new BigDecimal("25.00"), new BigDecimal("5"), 1);
        String token = ctx.get("token").asText();

        // Far-away unserviceable address (Delhi coords vs Bengaluru outlet)
        MvcResult farRes = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Far\",\"contactName\":\"T\",\"contactPhone\":\"9720000012\","
                                + "\"line1\":\"Far St\",\"city\":\"Delhi\",\"state\":\"Delhi\","
                                + "\"pincode\":\"110001\",\"latitude\":28.6139,\"longitude\":77.2090}"))
                .andExpect(status().isCreated()).andReturn();
        long farAddrId = objectMapper.readTree(farRes.getResponse().getContentAsString()).get("id").asLong();

        // Quote marks unserviceable address ineligible
        mvc.perform(post("/api/v1/checkout/quote").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + farAddrId + ",\"paymentMethod\":\"COD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false));

        // Place rejects unserviceable address even though cart context was already set
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "unserv-" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(farAddrId)))
                .andExpect(status().isBadRequest());

        // Cross-outlet address (served by storeB 50km away, not cart's storeA)
        Store farStore = Store.create("FAR-" + (++storeSeq), "Far Outlet", "Mysuru");
        farStore.setLatitude(BigDecimal.valueOf(12.2958));
        farStore.setLongitude(BigDecimal.valueOf(76.6394));
        farStore.setLocationConfirmed(true);
        farStore.setStatus(Store.Status.ACTIVE);
        farStore.setAcceptsOrders(true);
        farStore = storeRepository.save(farStore);
        settingRepository.save(StoreSetting.of(farStore.getId(), "delivery_radius_km", "5"));

        long otherOutletAddrId = createAddress(token, "+919720000012", farStore);
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "cross-" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(placeBody(otherOutletAddrId)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reorder_variantlessSharedProduct_mergesWithoutDuplicateRow() throws Exception {
        Store s = activeStore("S-REORDER");
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "shared" + (++counter);
        Product p = Product.create("SKU-" + tag, "slug-" + tag, "Shared Item " + tag, catId, "KG");
        p.setTrackByVariant(false);
        p = productRepository.save(p);

        StoreProduct sp = StoreProduct.of(s.getId(), p.getId(), null);
        sp.setOffered(true);
        sp.setAvailabilityStatus("IN_STOCK");
        storeProductRepository.save(sp);
        priceRepository.save(StoreProductPrice.of(s.getId(), p.getId(), null,
                new BigDecimal("40.00"), null, LocalDate.now().minusDays(1), null));
        com.farmers2customers.catalog.entity.StoreInventory inv =
                com.farmers2customers.catalog.entity.StoreInventory.of(s.getId(), p.getId(), null);
        inv.setQuantityOnHand(new BigDecimal("10"));
        inventoryRepository.save(inv);

        String token = customerToken("+919720000013");
        long addrId = createAddress(token, "+919720000013", s);
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addrId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/product/" + p.getId()).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}"))
                .andExpect(status().isOk());
        MvcResult placed = mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "shared-ro-" + counter)
                        .contentType(MediaType.APPLICATION_JSON).content(placeBody(addrId)))
                .andExpect(status().isCreated()).andReturn();
        String orderNumber = objectMapper.readTree(placed.getResponse().getContentAsString())
                .get("orderNumber").asText();

        // Add same variantless product to fresh cart, then reorder
        mvc.perform(put("/api/v1/cart/items/product/" + p.getId()).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/orders/" + orderNumber + "/reorder").header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.added").value(1));

        // Verify cart has exactly 1 line for this variantless product (no duplicate row)
        mvc.perform(get("/api/v1/cart").header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].productId").value(p.getId()));
    }
}
