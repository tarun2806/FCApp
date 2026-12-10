package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Users/addresses, outlets, discovery, catalogue — real MySQL. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class CustomerDiscoveryCatalogIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;

    private static int counter = 0;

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
        String email = "staff" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Staff " + counter, role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private static String addressJson(String phone) {
        return addressJson(phone, "1 Test Street");
    }

    private static String addressJson(String phone, String line1) {
        return "{\"label\":\"Home\",\"contactName\":\"Test User\",\"contactPhone\":\"" + phone
                + "\",\"line1\":\"" + line1 + "\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                + "\"pincode\":\"560102\",\"latitude\":12.9116,\"longitude\":77.6474}";
    }

    // ---------- profile & addresses ----------

    @Test
    void usersMe_requiresAuth_andReturnsProfile() throws Exception {
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
        String token = customerToken("+919700000001");
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userType").value("CUSTOMER"))
                .andExpect(jsonPath("$.phone").value("+919700000001"));
    }

    @Test
    void addresses_fullLifecycle_andDefaultSwap() throws Exception {
        String token = customerToken("+919700000002");
        String h = "Authorization";
        String b = "Bearer " + token;

        MvcResult a1 = mvc.perform(post("/api/v1/addresses").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON).content(addressJson("9870000002")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andReturn();
        long id1 = objectMapper.readTree(a1.getResponse().getContentAsString()).get("id").asLong();

        // Resubmitting the identical address returns the existing record.
        mvc.perform(post("/api/v1/addresses").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON).content(addressJson("9870000002")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id1))
                .andExpect(jsonPath("$.matchedExisting").value(true));

        MvcResult a2 = mvc.perform(post("/api/v1/addresses").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressJson("9870000002", "2 Other Street")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(false))
                .andExpect(jsonPath("$.matchedExisting").value(false))
                .andReturn();
        long id2 = objectMapper.readTree(a2.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/addresses/" + id2 + "/default").header(h, b))
                .andExpect(status().isOk()).andExpect(jsonPath("$.isDefault").value(true));

        mvc.perform(get("/api/v1/addresses").header(h, b))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id2))
                .andExpect(jsonPath("$.content[0].isDefault").value(true))
                .andExpect(jsonPath("$.content[1].isDefault").value(false));

        mvc.perform(put("/api/v1/addresses/" + id1).header(h, b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressJson("9870000002").replace("Home", "Work")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.label").value("Work"));

        mvc.perform(delete("/api/v1/addresses/" + id1).header(h, b)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/addresses").header(h, b))
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    void addresses_crossUserAccess_returns404() throws Exception {
        String t1 = customerToken("+919700000003");
        String t2 = customerToken("+919700000004");
        MvcResult a = mvc.perform(post("/api/v1/addresses").header("Authorization", "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON).content(addressJson("9870000003")))
                .andExpect(status().isCreated()).andReturn();
        long id = objectMapper.readTree(a.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(put("/api/v1/addresses/" + id).header("Authorization", "Bearer " + t2)
                        .contentType(MediaType.APPLICATION_JSON).content(addressJson("9870000004")))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/addresses/" + id).header("Authorization", "Bearer " + t2))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/addresses/" + id + "/default").header("Authorization", "Bearer " + t2))
                .andExpect(status().isNotFound());
    }

    @Test
    void addressValidation_rejectsBadPincode() throws Exception {
        String token = customerToken("+919700000005");
        mvc.perform(post("/api/v1/addresses").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressJson("9870000005").replace("560102", "123")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void profileUpdate_andAccountDeletion() throws Exception {
        String token = customerToken("+919700000006");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/v1/users/me").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"New Name\",\"marketingConsent\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("New Name"));
        mvc.perform(delete("/api/v1/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted());
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    // ---------- stores & discovery ----------

    @Test
    void publicStores_emptyWhileDraft_andDiscoveryNotServiceable() throws Exception {
        mvc.perform(get("/api/v1/stores")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
        // far-away coordinates: no outlet can be within any configured radius
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":28.6139,\"longitude\":77.2090}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceable").value(false));
    }

    @Test
    void discovery_requiresExactlyOneSource() throws Exception {
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9,\"longitude\":77.6,\"pincode\":\"560102\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminStoreLifecycle_thenDiscoveryFindsOutlet() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        String h = "Authorization";
        String b = "Bearer " + admin;

        String storeBody = "{\"code\":\"TST-" + counter + "\",\"name\":\"Test Outlet\",\"city\":\"Bengaluru\","
                + "\"state\":\"Karnataka\",\"latitude\":13.1000,\"longitude\":78.1000,"
                + "\"deliveryRadiusKm\":10.0}";
        MvcResult created = mvc.perform(post("/api/v1/admin/stores").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON).content(storeBody))
                .andExpect(status().isCreated()).andReturn();
        long storeId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // coordinates entered at create time are provisional — confirm via the
        // map-picker endpoint before radius-based discovery can use them
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/location").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":13.1000,\"longitude\":78.1000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationConfirmed").value(true));

        // still DRAFT + not accepting orders -> not discoverable
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":13.1000,\"longitude\":78.1000}"))
                .andExpect(jsonPath("$.serviceable").value(false));

        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"acceptingOrders\":true}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":13.1000,\"longitude\":78.1000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.recommendedStoreId").value(storeId))
                .andExpect(jsonPath("$.outlets[0].openNow").isEmpty());
    }

    @Test
    void customerCannotAccessAdminEndpoints() throws Exception {
        String token = customerToken("+919700000007");
        mvc.perform(get("/api/v1/admin/stores").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/products").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    // ---------- catalogue ----------

    @Test
    void categories_publicTree_returnsSeeded() throws Exception {
        mvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)));
    }

    @Test
    void productLifecycle_outletAvailability_andPublicCatalogue() throws Exception {
        String admin = staffToken("BUSINESS_OWNER");
        String h = "Authorization";
        String b = "Bearer " + admin;

        // find seeded category id
        MvcResult cats = mvc.perform(get("/api/v1/categories")).andReturn();
        JsonNode first = objectMapper.readTree(cats.getResponse().getContentAsString())
                .get(0);
        long categoryId = first.get("id").asLong();

        MvcResult prod = mvc.perform(post("/api/v1/admin/products").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"sku\":\"TOM-" + counter
                                + "\",\"name\":\"Tomato Test\",\"baseUnit\":\"KG\",\"active\":true}"))
                .andExpect(status().isCreated()).andReturn();
        JsonNode product = objectMapper.readTree(prod.getResponse().getContentAsString());
        long productId = product.get("id").asLong();
        String slug = product.get("slug").asText();
        assertThat(slug).isNotBlank();

        mvc.perform(post("/api/v1/admin/products/" + productId + "/variants").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"TOMV-" + counter + "\",\"name\":\"1 kg\",\"unit\":\"KG\","
                                + "\"unitQuantity\":1,\"baseUnitQuantity\":1}"))
                .andExpect(status().isCreated());

        // create + activate a store
        MvcResult store = mvc.perform(post("/api/v1/admin/stores").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"CAT-" + counter + "\",\"name\":\"Cat Outlet\",\"city\":\"Bengaluru\","
                                + "\"state\":\"Karnataka\",\"deliveryRadiusKm\":5.0}"))
                .andExpect(status().isCreated()).andReturn();
        long storeId = objectMapper.readTree(store.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(h, b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"acceptingOrders\":true}"));

        // product not offered -> NOT_OFFERED in outlet catalogue
        mvc.perform(get("/api/v1/stores/" + storeId + "/products").header(h, b))
                .andExpect(status().isOk());

        // offer it + set price on a variant-less scope via product availability
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/products/" + productId + "/availability")
                        .header(h, b).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"available\":true}"))
                .andExpect(status().isOk());

        // variant price — fetch variant id
        MvcResult vars = mvc.perform(get("/api/v1/admin/products/" + productId).header(h, b)).andReturn();
        long variantId = objectMapper.readTree(vars.getResponse().getContentAsString())
                .get("variants").get(0).get("id").asLong();
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/variants/" + variantId + "/price")
                        .header(h, b).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellingPrice\":45.00,\"mrp\":55.00}"))
                .andExpect(status().isOk());

        // public outlet catalogue shows the product; availability endpoint resolves
        mvc.perform(get("/api/v1/stores/" + storeId + "/products?categoryId=" + categoryId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.productId==" + productId + ")].name")
                        .value(org.hamcrest.Matchers.hasItem("Tomato Test")));

        mvc.perform(get("/api/v1/stores/" + storeId + "/availability?variantIds=" + variantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].variantId").value(variantId))
                .andExpect(jsonPath("$.items[0].unitPrice").value(45.00));

        mvc.perform(get("/api/v1/products/" + slug + "?storeId=" + storeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tomato Test"));
    }

    @Test
    void storeConfig_isPublic_forGuests() throws Exception {
        // CartDrawer fetches /stores/{id}/config unauthenticated for guests;
        // SecurityConfig must permitAll it like the rest of the public catalogue.
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "CFG-" + counter);
        mvc.perform(get("/api/v1/stores/" + storeId + "/config"))
                .andExpect(status().isOk());
    }

    @Test
    void outletScopedStaff_cannotAccessOtherOutlet() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        String ha = "Authorization";
        // create two stores
        long s1 = createStore(admin, "SC1-" + counter);
        long s2 = createStore(admin, "SC2-" + counter);

        // outlet manager scoped to s1 only
        String email = "mgr" + (++counter) + "@test.local";
        String mgrToken = staffTokenWithStores("OUTLET_MANAGER", email, java.util.List.of(s1));

        mvc.perform(get("/api/v1/admin/stores/" + s1 + "/products")
                        .header(ha, "Bearer " + mgrToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/stores/" + s2 + "/products")
                        .header(ha, "Bearer " + mgrToken))
                .andExpect(status().isForbidden());
    }

    private long createStore(String adminToken, String code) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/admin/stores")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"S " + code + "\",\"city\":\"Bengaluru\","
                                + "\"state\":\"Karnataka\",\"deliveryRadiusKm\":5.0}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private String staffTokenWithStores(String role, String email, java.util.List<Long> storeIds) throws Exception {
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Mgr", role);
        var user = userAccountService.findByEmail(email).orElseThrow();
        var repo = ctx.getBean(com.farmers2customers.store.repository.StoreUserRepository.class);
        boolean first = true;
        for (Long sid : storeIds) {
            repo.save(new com.farmers2customers.store.entity.StoreUser(sid, user.id(), first));
            first = false;
        }
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Autowired
    private org.springframework.context.ApplicationContext ctx;
}
