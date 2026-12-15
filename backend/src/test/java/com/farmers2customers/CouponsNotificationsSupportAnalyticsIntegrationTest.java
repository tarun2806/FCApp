package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockMultipartFile;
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
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.support.repository.SupportTicketRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Coupons, notifications, support tickets, analytics. */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=false"})
@AutoConfigureMockMvc
@Testcontainers
class CouponsNotificationsSupportAnalyticsIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ApplicationContext ctx;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreSettingRepository settingRepository;
    @Autowired private StoreProductRepository storeProductRepository;
    @Autowired private StoreProductPriceRepository priceRepository;
    @Autowired private StoreInventoryRepository inventoryRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private SupportTicketRepository ticketRepository;

    private static int counter = 0;
    private static int storeSeq = 200;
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
        String email = "f7staff" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Staff", role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String staffTokenWithStores(String role, java.util.List<Long> storeIds) throws Exception {
        String email = "f7mgr" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Mgr", role);
        var user = userAccountService.findByEmail(email).orElseThrow();
        var repo = ctx.getBean(StoreUserRepository.class);
        boolean first = true;
        for (Long sid : storeIds) {
            repo.save(new StoreUser(sid, user.id(), first));
            first = false;
        }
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
        double la = 12.9100 + (++storeSeq) * 0.01;
        double ln = 77.6100 + storeSeq * 0.01;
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
        String tag = "f7" + (++counter);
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

    private JsonNode readyCart(String phone, BigDecimal price, BigDecimal stock, int qty) throws Exception {
        String token = customerToken(phone);
        Store s = activeStore("G7-" + counter);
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

    private JsonNode placeCod(JsonNode ctx) throws Exception {
        String token = ctx.get("token").asText();
        MvcResult r = mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + ctx.get("addressId").asLong()
                                + ",\"paymentMethod\":\"COD\",\"deliveryMode\":\"ON_DEMAND\"}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    private long orderIdOf(String token) throws Exception {
        MvcResult r = mvc.perform(get("/api/v1/orders").header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString())
                .get("content").get(0).get("id").asLong();
    }

    // ---------- coupons ----------

    @Test
    void coupon_adminCrud_andCustomerValidate() throws Exception {
        String admin = staffToken("BUSINESS_OWNER");
        String code = "SAVE" + (++counter);

        mvc.perform(post("/api/v1/admin/coupons").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"discountType\":\"PERCENT\","
                                + "\"discountValue\":10,\"minOrderValue\":100,"
                                + "\"startsAt\":\"" + java.time.Instant.now().minusSeconds(60) + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code));

        // duplicate code → 409
        mvc.perform(post("/api/v1/admin/coupons").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"discountType\":\"FLAT\","
                                + "\"discountValue\":5,\"startsAt\":\"" + java.time.Instant.now() + "\"}"))
                .andExpect(status().isConflict());

        String customer = customerToken("+919700000201");
        // valid: subtotal 200 → 10% = 20
        mvc.perform(post("/api/v1/coupons/validate").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"cartSubtotal\":200}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.discountAmount").value(20.0));

        // below minimum → invalid with reason
        mvc.perform(post("/api/v1/coupons/validate").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"cartSubtotal\":50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));

        // unknown code → invalid
        mvc.perform(post("/api/v1/coupons/validate").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"NOPE\",\"cartSubtotal\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));

        // deactivate via PUT
        long id = orderRepository == null ? 0 : couponId(code);
        mvc.perform(put("/api/v1/admin/coupons/" + id).header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"discountType\":\"PERCENT\","
                                + "\"discountValue\":10,\"minOrderValue\":100,\"isActive\":false,"
                                + "\"startsAt\":\"" + java.time.Instant.now().minusSeconds(60) + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/coupons/validate").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"cartSubtotal\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));
    }

    private long couponId(String code) {
        return ctx.getBean(com.farmers2customers.order.repository.CouponRepository.class)
                .findByCodeIgnoreCase(code).orElseThrow().getId();
    }

    @Test
    void coupon_freeDelivery_appliesToQuote() throws Exception {
        JsonNode ctxNode = readyCart("+919700000202", new BigDecimal("50.00"), new BigDecimal("10"), 2);
        String token = ctxNode.get("token").asText();
        String admin = staffToken("BUSINESS_OWNER");
        String code = "FREESHIP" + (++counter);
        mvc.perform(post("/api/v1/admin/coupons").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"discountType\":\"FREE_DELIVERY\","
                                + "\"discountValue\":0,"
                                + "\"startsAt\":\"" + java.time.Instant.now().minusSeconds(60) + "\"}"))
                .andExpect(status().isCreated());

        // quote with coupon → discount equals the ₹30 delivery fee
        MvcResult r = mvc.perform(post("/api/v1/checkout/quote").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + ctxNode.get("addressId").asLong()
                                + ",\"paymentMethod\":\"COD\",\"couponCode\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        JsonNode q = objectMapper.readTree(r.getResponse().getContentAsString());
        assertThat(q.get("deliveryCharge").decimalValue()).isEqualByComparingTo("30");
        assertThat(q.get("discountTotal").decimalValue()).isEqualByComparingTo("30");
    }

    // ---------- notifications ----------

    @Test
    void notifications_deviceRegister_orderTransition_andReadOwnership() throws Exception {
        JsonNode ctxNode = readyCart("+919700000203", new BigDecimal("50.00"), new BigDecimal("10"), 1);
        String token = ctxNode.get("token").asText();
        long storeId = ctxNode.get("storeId").asLong();
        placeCod(ctxNode);
        long orderId = orderIdOf(token);

        // device registration
        String devTok = "devtok-" + counter;
        mvc.perform(post("/api/v1/notifications/devices").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"platform\":\"ANDROID\",\"token\":\"" + devTok + "\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/notifications/devices").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"platform\":\"BAD\",\"token\":\"x\"}"))
                .andExpect(status().isBadRequest());

        // transition → notification created
        String admin = staffToken("SUPER_ADMIN");
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/orders/" + orderId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toStatus\":\"CONFIRMED\"}"))
                .andExpect(status().isOk());

        MvcResult r = mvc.perform(get("/api/v1/notifications?unread=true").header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        JsonNode page = objectMapper.readTree(r.getResponse().getContentAsString());
        assertThat(page.get("content").size()).isGreaterThanOrEqualTo(1);
        JsonNode notif = page.get("content").get(0);
        assertThat(notif.get("type").asText()).isEqualTo("ORDER_STATUS");
        long notifId = notif.get("id").asLong();

        // mark read
        mvc.perform(post("/api/v1/notifications/" + notifId + "/read").header(H, "Bearer " + token))
                .andExpect(status().isOk());
        // The registration welcome notification may also be unread — assert
        // the marked notification specifically is gone from the unread list.
        MvcResult unread = mvc.perform(get("/api/v1/notifications?unread=true")
                        .header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        JsonNode unreadPage = objectMapper.readTree(unread.getResponse().getContentAsString());
        for (JsonNode n : unreadPage.get("content")) {
            assertThat(n.get("id").asLong()).isNotEqualTo(notifId);
        }

        // another user cannot mark it read → 404
        String other = customerToken("+919700000204");
        mvc.perform(post("/api/v1/notifications/" + notifId + "/read").header(H, "Bearer " + other))
                .andExpect(status().isNotFound());

        // unregister device → 204, re-register idempotent
        mvc.perform(delete("/api/v1/notifications/devices/" + devTok).header(H, "Bearer " + token))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/notifications/devices/nonexistent").header(H, "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    // ---------- support ----------

    @Test
    void support_ticketLifecycle_customerAndStaff() throws Exception {
        JsonNode ctxNode = readyCart("+919700000205", new BigDecimal("50.00"), new BigDecimal("10"), 1);
        String token = ctxNode.get("token").asText();
        placeCod(ctxNode);
        long orderId = orderIdOf(token);

        // bad category → 400
        mvc.perform(post("/api/v1/support/tickets").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"WRONG\",\"subject\":\"s\",\"description\":\"d\"}"))
                .andExpect(status().isBadRequest());

        // create ticket linked to own order
        MvcResult r = mvc.perform(post("/api/v1/support/tickets").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"ORDER\",\"subject\":\"Missing item\","
                                + "\"description\":\"One item was missing\",\"orderId\":" + orderId + "}"))
                .andExpect(status().isCreated()).andReturn();
        JsonNode view = objectMapper.readTree(r.getResponse().getContentAsString());
        long ticketId = view.get("ticket").get("id").asLong();
        assertThat(view.get("ticket").get("ticketNumber").asText()).startsWith("TKT-");
        assertThat(view.get("messages").size()).isEqualTo(1);

        // orderId belonging to someone else → 404
        String other = customerToken("+919700000206");
        mvc.perform(post("/api/v1/support/tickets").header(H, "Bearer " + other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"ORDER\",\"subject\":\"s\",\"description\":\"d\","
                                + "\"orderId\":" + orderId + "}"))
                .andExpect(status().isNotFound());

        // customer reply
        mvc.perform(post("/api/v1/support/tickets/" + ticketId + "/messages")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Following up\"}"))
                .andExpect(status().isCreated());

        // staff queue + reply
        String support = staffToken("SUPPORT_STAFF");
        mvc.perform(get("/api/v1/admin/support/tickets?status=OPEN").header(H, "Bearer " + support))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(ticketId));
        mvc.perform(post("/api/v1/admin/support/tickets/" + ticketId + "/messages")
                        .header(H, "Bearer " + support).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"We are looking into it\"}"))
                .andExpect(status().isCreated());

        // staff marks IN_PROGRESS then RESOLVED
        mvc.perform(put("/api/v1/admin/support/tickets/" + ticketId).header(H, "Bearer " + support)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        // customer reply on RESOLVED reopens to OPEN
        mvc.perform(post("/api/v1/support/tickets/" + ticketId + "/messages")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Still not resolved\"}"))
                .andExpect(status().isCreated());
        assertThat(ticketRepository.findById(ticketId).orElseThrow().getStatus()).isEqualTo("OPEN");

        // cross-user ticket access → 404
        mvc.perform(get("/api/v1/support/tickets/" + ticketId).header(H, "Bearer " + other))
                .andExpect(status().isNotFound());
    }

    @Test
    void support_chat_twoWay_unread_internalNotes_attachments_scoping() throws Exception {
        JsonNode ctxNode = readyCart("+919700000208", new BigDecimal("50.00"), new BigDecimal("10"), 1);
        String token = ctxNode.get("token").asText();
        placeCod(ctxNode);
        long orderId = orderIdOf(token);
        long storeId = ctxNode.get("storeId").asLong();

        // ticket inherits the order's outlet
        MvcResult r = mvc.perform(post("/api/v1/support/tickets").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"DAMAGED_PRODUCT\",\"subject\":\"Tomatoes crushed\","
                                + "\"description\":\"Half the box was damaged\",\"orderId\":" + orderId + "}"))
                .andExpect(status().isCreated()).andReturn();
        JsonNode view = objectMapper.readTree(r.getResponse().getContentAsString());
        long ticketId = view.get("ticket").get("id").asLong();
        assertThat(view.get("ticket").get("storeId").asLong()).isEqualTo(storeId);
        assertThat(view.get("history").get(0).get("toStatus").asText()).isEqualTo("OPEN");

        String support = staffToken("SUPPORT_STAFF");

        // staff queue shows the ticket with an unread customer message
        MvcResult q = mvc.perform(get("/api/v1/admin/support/tickets?status=OPEN")
                        .header(H, "Bearer " + support)).andExpect(status().isOk()).andReturn();
        JsonNode item = findTicket(objectMapper.readTree(q.getResponse().getContentAsString()), ticketId);
        assertThat(item.get("unreadCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(item.get("lastMessagePreview").asText()).contains("damaged");

        // staff detail marks read + exposes history
        mvc.perform(get("/api/v1/admin/support/tickets/" + ticketId).header(H, "Bearer " + support))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history[0].toStatus").value("OPEN"));

        // internal note: visible to staff, never to the customer
        mvc.perform(post("/api/v1/admin/support/tickets/" + ticketId + "/notes")
                        .header(H, "Bearer " + support).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"SECRET-NOTE-123\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/support/tickets/" + ticketId).header(H, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[*].body").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.containsString("SECRET-NOTE-123")))));
        mvc.perform(get("/api/v1/admin/support/tickets/" + ticketId).header(H, "Bearer " + support))
                .andExpect(jsonPath("$.messages[*].body").value(org.hamcrest.Matchers.hasItem("SECRET-NOTE-123")));

        // staff reply with image attachment
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4};
        mvc.perform(multipart("/api/v1/admin/support/tickets/" + ticketId + "/messages")
                        .file(new MockMultipartFile("file", "proof.png", "image/png", png))
                        .param("body", "We are checking the damage")
                        .header(H, "Bearer " + support))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attachmentUrl").isNotEmpty());

        // invalid attachment type rejected
        mvc.perform(multipart("/api/v1/admin/support/tickets/" + ticketId + "/messages")
                        .file(new MockMultipartFile("file", "evil.txt", "text/plain", "x".getBytes()))
                        .param("body", "bad file")
                        .header(H, "Bearer " + support))
                .andExpect(status().isBadRequest());

        // customer polls incrementally and sees the staff reply
        MvcResult poll = mvc.perform(get("/api/v1/support/tickets/" + ticketId + "/messages")
                        .param("afterId", "0").header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        JsonNode msgs = objectMapper.readTree(poll.getResponse().getContentAsString());
        assertThat(msgs.size()).isEqualTo(2); // description + staff reply (note excluded)
        assertThat(msgs.get(1).get("attachmentUrl").asText()).contains("/uploads/");

        // WAITING_FOR_CUSTOMER → customer reply moves back to IN_PROGRESS
        mvc.perform(put("/api/v1/admin/support/tickets/" + ticketId).header(H, "Bearer " + support)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"WAITING_FOR_CUSTOMER\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/support/tickets/" + ticketId + "/messages")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Any update?\"}"))
                .andExpect(status().isCreated());
        assertThat(ticketRepository.findById(ticketId).orElseThrow().getStatus()).isEqualTo("IN_PROGRESS");

        // resolve → customer reopens via dedicated endpoint
        mvc.perform(put("/api/v1/admin/support/tickets/" + ticketId).header(H, "Bearer " + support)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/support/tickets/" + ticketId + "/reopen")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.status").value("OPEN"));

        // outlet scoping: OUTLET_MANAGER of a different store cannot see the ticket
        Store other = activeStore("G7-SCOPE-" + counter);
        String mgr = staffTokenWithStores("OUTLET_MANAGER", java.util.List.of(other.getId()));
        mvc.perform(get("/api/v1/admin/support/tickets/" + ticketId).header(H, "Bearer " + mgr))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/admin/support/tickets/" + ticketId + "/messages")
                        .header(H, "Bearer " + mgr).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"intrusion\"}"))
                .andExpect(status().isNotFound());

        // but an OUTLET_MANAGER of the ticket's store can
        String mgrOk = staffTokenWithStores("OUTLET_MANAGER", java.util.List.of(storeId));
        mvc.perform(get("/api/v1/admin/support/tickets/" + ticketId).header(H, "Bearer " + mgrOk))
                .andExpect(status().isOk());
    }

    @Test
    void support_nullStoreTicket_blocksOutletScopedStaffUnlessAssigned_allowsBusinessOwnerAndSupport() throws Exception {
        JsonNode ctxNode = readyCart("+919700000299", new BigDecimal("80.00"), new BigDecimal("10"), 2);
        String customerToken = ctxNode.get("token").asText();
        long storeId = ctxNode.get("storeId").asLong();

        // Create unlinked ticket (no orderId -> storeId is null)
        MvcResult r = mvc.perform(post("/api/v1/support/tickets").header(H, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"ACCOUNT\",\"subject\":\"Account question\",\"description\":\"No store linked\"}"))
                .andExpect(status().isCreated()).andReturn();
        long unlinkedId = objectMapper.readTree(r.getResponse().getContentAsString())
                .get("ticket").get("id").asLong();

        // OUTLET_MANAGER and ORDER_STAFF (even with a store) must NOT access unlinked tickets
        String mgrToken = staffTokenWithStores("OUTLET_MANAGER", java.util.List.of(storeId));
        String orderStaffToken = staffTokenWithStores("ORDER_STAFF", java.util.List.of(storeId));
        mvc.perform(get("/api/v1/admin/support/tickets/" + unlinkedId).header(H, "Bearer " + mgrToken))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/admin/support/tickets/" + unlinkedId + "/messages")
                        .header(H, "Bearer " + mgrToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"unauthorized\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/support/tickets/" + unlinkedId).header(H, "Bearer " + orderStaffToken))
                .andExpect(status().isNotFound());

        // BUSINESS_OWNER, SUPPORT_STAFF, and SUPER_ADMIN CAN access unlinked tickets
        String ownerToken = staffToken("BUSINESS_OWNER");
        String supportToken = staffToken("SUPPORT_STAFF");
        String superAdminToken = staffToken("SUPER_ADMIN");
        mvc.perform(get("/api/v1/admin/support/tickets/" + unlinkedId).header(H, "Bearer " + ownerToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/support/tickets/" + unlinkedId).header(H, "Bearer " + superAdminToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/support/tickets/" + unlinkedId).header(H, "Bearer " + supportToken))
                .andExpect(status().isOk());

        // Once explicitly assigned to the OUTLET_MANAGER, they CAN access it
        String assigneeEmail = "g7mgr_assigned@test.local";
        var mgrUser = userAccountService.createStaffUser(
                assigneeEmail, passwordEncoder.encode("Passw0rd!"), "Assigned Mgr", "OUTLET_MANAGER");
        mvc.perform(put("/api/v1/admin/support/tickets/" + unlinkedId).header(H, "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedTo\":" + mgrUser.getId() + "}"))
                .andExpect(status().isOk());
        MvcResult assignedLogin = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + assigneeEmail + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        String assignedMgrToken = objectMapper.readTree(assignedLogin.getResponse().getContentAsString())
                .get("accessToken").asText();
        mvc.perform(get("/api/v1/admin/support/tickets/" + unlinkedId).header(H, "Bearer " + assignedMgrToken))
                .andExpect(status().isOk());
    }

    private JsonNode findTicket(JsonNode page, long id) {
        for (JsonNode t : page.get("content")) {
            if (t.get("id").asLong() == id) return t;
        }
        throw new AssertionError("ticket " + id + " not in queue");
    }

    // ---------- analytics ----------

    @Test
    void analytics_reports_andOutletScoping() throws Exception {
        JsonNode ctxNode = readyCart("+919700000207", new BigDecimal("100.00"), new BigDecimal("10"), 2);
        String token = ctxNode.get("token").asText();
        long storeId = ctxNode.get("storeId").asLong();
        placeCod(ctxNode);

        // FINANCE_STAFF is outlet-scoped under the WIP outletGuard rules —
        // grant it a store_users mapping for the order's outlet.
        String admin = staffTokenWithStores("FINANCE_STAFF", java.util.List.of(storeId));
        String today = LocalDate.now().toString();
        String yesterday = LocalDate.now().minusDays(1).toString();

        MvcResult sales = mvc.perform(get("/api/v1/admin/analytics/sales")
                        .header(H, "Bearer " + admin)
                        .param("storeId", String.valueOf(storeId))
                        .param("from", yesterday).param("to", today))
                .andExpect(status().isOk()).andReturn();
        JsonNode s = objectMapper.readTree(sales.getResponse().getContentAsString());
        assertThat(s.get("combined").get("orderCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(s.get("byStore").size()).isEqualTo(1);

        mvc.perform(get("/api/v1/admin/analytics/orders")
                        .header(H, "Bearer " + admin)
                        .param("storeId", String.valueOf(storeId))
                        .param("from", yesterday).param("to", today))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").isNumber());

        mvc.perform(get("/api/v1/admin/analytics/inventory")
                        .header(H, "Bearer " + admin)
                        .param("storeId", String.valueOf(storeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stores[0].trackedSkus").isNumber());

        // customer cannot access analytics
        mvc.perform(get("/api/v1/admin/analytics/sales")
                        .header(H, "Bearer " + token)
                        .param("from", yesterday).param("to", today))
                .andExpect(status().isForbidden());

        // outlet manager scoped to a DIFFERENT store → 403 on this storeId
        Store other = activeStore("G7X-" + counter);
        String mgr = staffTokenWithStores("OUTLET_MANAGER", java.util.List.of(other.getId()));
        mvc.perform(get("/api/v1/admin/analytics/sales")
                        .header(H, "Bearer " + mgr)
                        .param("storeId", String.valueOf(storeId))
                        .param("from", yesterday).param("to", today))
                .andExpect(status().isForbidden());

        // scoped manager without storeId only sees own store rows
        MvcResult scoped = mvc.perform(get("/api/v1/admin/analytics/inventory")
                        .header(H, "Bearer " + mgr))
                .andExpect(status().isOk()).andReturn();
        JsonNode inv = objectMapper.readTree(scoped.getResponse().getContentAsString());
        for (JsonNode row : inv.get("stores")) {
            assertThat(row.get("storeId").asLong()).isEqualTo(other.getId());
        }
    }
}
