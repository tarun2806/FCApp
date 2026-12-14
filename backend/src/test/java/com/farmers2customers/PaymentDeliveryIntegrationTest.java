package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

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
import com.farmers2customers.delivery.repository.DeliveryBookingRepository;
import com.farmers2customers.delivery.repository.DeliveryProviderRepository;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.payment.repository.RefundRepository;
import com.farmers2customers.payment.repository.WebhookEventRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Payments (Razorpay verify/webhook/refunds), COD capture, delivery providers. */
@SpringBootTest(properties = {
        "f2c.security.rate-limit-enabled=false",
        "f2c.payments.razorpay.key-id=test_key_id",
        "f2c.payments.razorpay.key-secret=test_key_secret",
        "f2c.payments.razorpay.webhook-secret=test_webhook_secret"})
@AutoConfigureMockMvc
@Testcontainers
class PaymentDeliveryIntegrationTest {

    private static final String KEY_SECRET = "test_key_secret";
    private static final String WH_SECRET = "test_webhook_secret";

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
    @Autowired private StoreUserRepository storeUserRepository;
    @Autowired private StoreProductRepository storeProductRepository;
    @Autowired private StoreProductPriceRepository priceRepository;
    @Autowired private StoreInventoryRepository inventoryRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private RefundRepository refundRepository;
    @Autowired private WebhookEventRepository webhookEventRepository;
    @Autowired private DeliveryProviderRepository deliveryProviderRepository;
    @Autowired private DeliveryBookingRepository deliveryBookingRepository;
    @Autowired private OrderRepository orderRepository;

    private static int counter = 0;
    private static int storeSeq = 100;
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
        String email = "f6staff" + (++counter) + "@test.local";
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
        String tag = "f6" + (++counter);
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

    /** Store + stocked item + customer cart with 2 units; returns context node. */
    private JsonNode readyCart(String phone, BigDecimal price, BigDecimal stock, int qty) throws Exception {
        String token = customerToken(phone);
        Store s = activeStore("FD-" + counter);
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

    private JsonNode placeCod(JsonNode ctx, int qtyHint) throws Exception {
        String token = ctx.get("token").asText();
        String body = "{\"addressId\":" + ctx.get("addressId").asLong()
                + ",\"paymentMethod\":\"COD\",\"deliveryMode\":\"ON_DEMAND\"}";
        MvcResult r = mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    private long orderIdOf(String token) throws Exception {
        MvcResult r = mvc.perform(get("/api/v1/orders").header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString())
                .get("content").get(0).get("id").asLong();
    }

    private void transition(String staffToken, long storeId, long orderId, String to) throws Exception {
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/status")
                        .header(H, "Bearer " + staffToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toStatus\":\"" + to + "\"}"))
                .andExpect(status().isOk());
    }

    private static String hmac(String secret, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    // ---------- COD lifecycle: delivery captures payment + consumes stock ----------

    @Test
    void codOrder_delivered_capturesPaymentAndConsumesStock() throws Exception {
        JsonNode ctx = readyCart("+919700000101", new BigDecimal("50.00"), new BigDecimal("10"), 2);
        String token = ctx.get("token").asText();
        long storeId = ctx.get("storeId").asLong();
        long variantId = ctx.get("variantId").asLong();
        JsonNode placed = placeCod(ctx, 2);
        assertThat(placed.get("orderNumber").asText()).startsWith("F2C-");
        long orderId = orderIdOf(token);

        String mgr = staffToken("SUPER_ADMIN");
        // PLACED -> CONFIRMED -> PICKING -> PACKED -> READY_FOR_DISPATCH -> OUT_FOR_DELIVERY -> DELIVERED
        for (String s : new String[]{"CONFIRMED", "PICKING", "PACKED", "READY_FOR_DISPATCH",
                "OUT_FOR_DELIVERY", "DELIVERED"}) {
            transition(mgr, storeId, orderId, s);
        }

        var payment = paymentRepository.findFirstByOrderIdOrderByIdDesc(orderId).orElseThrow();
        assertThat(payment.getMethod()).isEqualTo("COD");
        assertThat(payment.getStatus()).isEqualTo("CAPTURED");
        assertThat(payment.getPaidAt()).isNotNull();

        long productId = variantRepository.findById(variantId).orElseThrow().getProductId();
        var inv = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(storeId, productId, variantId).orElseThrow();
        assertThat(inv.getQuantityOnHand()).isEqualByComparingTo("8");   // 10 - 2 sold
        assertThat(inv.getQuantityReserved()).isEqualByComparingTo("0"); // reservation consumed

        // transaction ledger has the COD charge
        var txns = mvc.perform(get("/api/v1/admin/payments/" + payment.getId() + "/transactions")
                        .header(H, "Bearer " + staffToken("FINANCE_STAFF")))
                .andExpect(status().isOk()).andReturn();
        assertThat(txns.getResponse().getContentAsString()).contains("CHARGE");
    }

    // ---------- Razorpay verify + webhook ----------

    @Test
    void razorpayVerify_badSignature_rejected_goodSignature_captures() throws Exception {
        JsonNode ctx = readyCart("+919700000102", new BigDecimal("50.00"), new BigDecimal("10"), 1);
        String token = ctx.get("token").asText();
        JsonNode placed = placeCod(ctx, 1);
        String orderNumber = placed.get("orderNumber").asText();
        long orderId = orderIdOf(token);

        // simulate an ONLINE payment row for this order (checkout ONLINE needs live gateway)
        var payment = paymentRepository.findFirstByOrderIdOrderByIdDesc(orderId).orElseThrow();
        payment.setMethod("ONLINE");
        payment.setProvider("RAZORPAY");
        payment.setProviderOrderId("order_test_" + orderId);
        paymentRepository.save(payment);

        // owner can resume the pending online payment; another customer cannot
        mvc.perform(get("/api/v1/orders/" + orderNumber + "/payment").header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.razorpayOrderId").value("order_test_" + orderId))
                .andExpect(jsonPath("$.keyId").value("test_key_id"));
        mvc.perform(get("/api/v1/orders/" + orderNumber + "/payment")
                        .header(H, "Bearer " + customerToken("+919700000103")))
                .andExpect(status().isNotFound());

        String badSig = "tampered-signature-value";
        mvc.perform(post("/api/v1/payments/razorpay/verify").header(H, "Bearer " + token)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razorpayOrderId\":\"order_test_" + orderId
                                + "\",\"razorpayPaymentId\":\"pay_bad\",\"razorpaySignature\":\"" + badSig + "\"}"))
                .andExpect(status().isUnauthorized());

        String goodSig = hmac(KEY_SECRET, "order_test_" + orderId + "|pay_good_1");
        mvc.perform(post("/api/v1/payments/razorpay/verify").header(H, "Bearer " + token)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razorpayOrderId\":\"order_test_" + orderId
                                + "\",\"razorpayPaymentId\":\"pay_good_1\",\"razorpaySignature\":\"" + goodSig + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));

        // idempotent replay
        mvc.perform(post("/api/v1/payments/razorpay/verify").header(H, "Bearer " + token)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razorpayOrderId\":\"order_test_" + orderId
                                + "\",\"razorpayPaymentId\":\"pay_good_1\",\"razorpaySignature\":\"" + goodSig + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));

        // captured payments are no longer resumable
        mvc.perform(get("/api/v1/orders/" + orderNumber + "/payment").header(H, "Bearer " + token))
                .andExpect(status().isNotFound());

        // another customer's token cannot verify this payment (404)
        String other = customerToken("+919700000103");
        mvc.perform(post("/api/v1/payments/razorpay/verify").header(H, "Bearer " + other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razorpayOrderId\":\"order_test_" + orderId
                                + "\",\"razorpayPaymentId\":\"pay_x\",\"razorpaySignature\":\"" + goodSig + "\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void razorpayWebhook_signatureVerified_andDeduplicated() throws Exception {
        JsonNode ctx = readyCart("+919700000104", new BigDecimal("50.00"), new BigDecimal("10"), 1);
        String token = ctx.get("token").asText();
        placeCod(ctx, 1);
        long orderId = orderIdOf(token);
        var payment = paymentRepository.findFirstByOrderIdOrderByIdDesc(orderId).orElseThrow();
        payment.setMethod("ONLINE");
        payment.setProvider("RAZORPAY");
        payment.setProviderOrderId("order_wh_" + orderId);
        paymentRepository.save(payment);

        String body = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":"
                + "{\"id\":\"pay_wh_1\",\"order_id\":\"order_wh_" + orderId + "\"}}}}";
        String sig = hmac(WH_SECRET, body);

        // bad signature → 401
        mvc.perform(post("/api/v1/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", "deadbeef").content(body))
                .andExpect(status().isUnauthorized());

        // good signature → 200, payment captured
        mvc.perform(post("/api/v1/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", sig).content(body))
                .andExpect(status().isOk());
        assertThat(paymentRepository.findById(payment.getId()).orElseThrow().getStatus())
                .isEqualTo("CAPTURED");

        // duplicate delivery → 200, still one webhook event row
        mvc.perform(post("/api/v1/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", sig).content(body))
                .andExpect(status().isOk());
        long events = webhookEventRepository.findAll().stream()
                .filter(e -> "RAZORPAY".equals(e.getProvider())).count();
        assertThat(events).isEqualTo(1);
    }

    @Test
    void razorpayWebhook_amountOrCurrencyMismatch_doesNotCapture() throws Exception {
        JsonNode ctx = readyCart("+919700000199", new BigDecimal("50.00"), new BigDecimal("10"), 1);
        String token = ctx.get("token").asText();
        placeCod(ctx, 1);
        long orderId = orderIdOf(token);
        var payment = paymentRepository.findFirstByOrderIdOrderByIdDesc(orderId).orElseThrow();
        payment.setMethod("ONLINE");
        payment.setProvider("RAZORPAY");
        payment.setProviderOrderId("order_wh_mismatch_" + orderId);
        paymentRepository.save(payment);

        // Wrong amount (100 paise instead of 5000 paise)
        String body = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":"
                + "{\"id\":\"pay_wh_bad_amt\",\"order_id\":\"order_wh_mismatch_" + orderId
                + "\",\"amount\":100,\"currency\":\"INR\"}}}}";
        mvc.perform(post("/api/v1/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", hmac(WH_SECRET, body)).content(body))
                .andExpect(status().isOk());

        var reloaded = paymentRepository.findById(payment.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo("INITIATED");
        assertThat(reloaded.getFailureReason()).contains("mismatch");
    }

    // ---------- refunds + admin payments ----------

    @Test
    void refund_offlineChannel_processed_idempotent_andScopeEnforced() throws Exception {
        JsonNode ctx = readyCart("+919700000105", new BigDecimal("100.00"), new BigDecimal("10"), 1);
        String token = ctx.get("token").asText();
        placeCod(ctx, 1);
        long orderId = orderIdOf(token);

        // capture the COD payment first (simulate delivered)
        var payment = paymentRepository.findFirstByOrderIdOrderByIdDesc(orderId).orElseThrow();
        payment.setStatus("CAPTURED");
        payment.setPaidAt(java.time.Instant.now());
        paymentRepository.save(payment);

        String finance = staffToken("FINANCE_STAFF");
        String owner = staffToken("BUSINESS_OWNER");
        String refundBody = "{\"amount\":40.00,\"reason\":\"partial refund\",\"channel\":\"UPI\"}";

        // finance can inspect payments but cannot execute refunds
        mvc.perform(post("/api/v1/admin/orders/" + orderId + "/refunds")
                        .header(H, "Bearer " + finance)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(refundBody))
                .andExpect(status().isForbidden());

        String idem = java.util.UUID.randomUUID().toString();
        MvcResult r = mvc.perform(post("/api/v1/admin/orders/" + orderId + "/refunds")
                        .header(H, "Bearer " + owner)
                        .header("Idempotency-Key", idem)
                        .contentType(MediaType.APPLICATION_JSON).content(refundBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.channel").value("UPI"))
                .andReturn();
        long refundId = objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();

        // idempotent replay → same refund
        mvc.perform(post("/api/v1/admin/orders/" + orderId + "/refunds")
                        .header(H, "Bearer " + owner)
                        .header("Idempotency-Key", idem)
                        .contentType(MediaType.APPLICATION_JSON).content(refundBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(refundId));

        // over-refund rejected (order total 100+30 fee=130; 40 committed, try 200)
        mvc.perform(post("/api/v1/admin/orders/" + orderId + "/refunds")
                        .header(H, "Bearer " + owner)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":200.00,\"reason\":\"too much\",\"channel\":\"BANK\"}"))
                .andExpect(status().isBadRequest());

        // payment now PARTIALLY_REFUNDED
        assertThat(paymentRepository.findById(payment.getId()).orElseThrow().getStatus())
                .isEqualTo("PARTIALLY_REFUNDED");

        // refund queue lists it
        mvc.perform(get("/api/v1/admin/refunds?status=PROCESSED")
                        .header(H, "Bearer " + finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(refundId));

        // outlet staff cannot refund (403)
        String orderStaff = staffToken("ORDER_STAFF");
        mvc.perform(post("/api/v1/admin/orders/" + orderId + "/refunds")
                        .header(H, "Bearer " + orderStaff)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10.00,\"reason\":\"x\",\"channel\":\"UPI\"}"))
                .andExpect(status().isForbidden());

        // COD reconciliation sees the order
        long storeId = orderRepository.findById(orderId).orElseThrow().getStoreId();
        mvc.perform(get("/api/v1/admin/reconciliation/cod?storeId=" + storeId)
                        .header(H, "Bearer " + finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderCount").isNumber());

        // admin payments list
        mvc.perform(get("/api/v1/admin/payments?storeId=" + storeId + "&status=PARTIALLY_REFUNDED")
                        .header(H, "Bearer " + finance))
                .andExpect(status().isOk());
    }

    // ---------- delivery providers ----------

    @Test
    void deliveryProviders_configQuoteBookCancel() throws Exception {
        JsonNode ctx = readyCart("+919700000106", new BigDecimal("50.00"), new BigDecimal("10"), 1);
        String token = ctx.get("token").asText();
        long storeId = ctx.get("storeId").asLong();
        placeCod(ctx, 1);
        long orderId = orderIdOf(token);

        String owner = staffToken("BUSINESS_OWNER");
        String mgr = staffToken("SUPER_ADMIN");

        // list providers — OWN_FLEET seeded inactive
        mvc.perform(get("/api/v1/admin/delivery-providers").header(H, "Bearer " + mgr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code=='OWN_FLEET')].active").value(org.hamcrest.Matchers.hasItem(false)));

        // enable + configure OWN_FLEET
        mvc.perform(put("/api/v1/admin/delivery-providers/OWN_FLEET").header(H, "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"priority\":5,\"config\":{\"deliveryFee\":25,\"etaMinutes\":30}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.priority").value(5));

        // quotes
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/delivery/quote")
                        .header(H, "Bearer " + mgr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quotes[0].providerCode").value("OWN_FLEET"))
                .andExpect(jsonPath("$.quotes[0].amount").value(25.0));

        // book — idempotent on repeat
        String idem = java.util.UUID.randomUUID().toString();
        MvcResult b1 = mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId
                                + "/delivery/book")
                        .header(H, "Bearer " + mgr)
                        .header("Idempotency-Key", idem)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerCode\":\"OWN_FLEET\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BOOKED"))
                .andExpect(jsonPath("$.providerBookingId").exists())
                .andReturn();
        long bookingId = objectMapper.readTree(b1.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/delivery/book")
                        .header(H, "Bearer " + mgr)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerCode\":\"OWN_FLEET\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId));

        // cancel
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/delivery/cancel")
                        .header(H, "Bearer " + mgr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // unknown provider → 404
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/delivery/book")
                        .header(H, "Bearer " + mgr)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerCode\":\"NOPE\"}"))
                .andExpect(status().isNotFound());

        // customer cannot book delivery
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/delivery/quote")
                        .header(H, "Bearer " + token))
                .andExpect(status().isForbidden());

        // outlet-scoped staff assigned to a different store -> 403
        String scopedEmail = "f6mgr" + (++counter) + "@test.local";
        Store other = activeStore("DLV-" + counter);
        userAccountService.createStaffUser(scopedEmail, passwordEncoder.encode("Passw0rd!"),
                "Scoped", "ORDER_STAFF");
        var scopedUser = userAccountService.findByEmail(scopedEmail).orElseThrow();
        storeUserRepository.save(new StoreUser(other.getId(), scopedUser.id(), true));
        MvcResult scopedLogin = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + scopedEmail + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        String scoped = objectMapper.readTree(scopedLogin.getResponse().getContentAsString())
                .get("accessToken").asText();
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/delivery/quote")
                        .header(H, "Bearer " + scoped))
                .andExpect(status().isForbidden());
    }

    @Test
    void deliveryWebhook_unknownProvider_404_ownFleet_401() throws Exception {
        mvc.perform(post("/api/v1/webhooks/delivery/NOPE").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/webhooks/delivery/OWN_FLEET").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
