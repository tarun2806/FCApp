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
import com.farmers2customers.common.audit.AuditLogRepository;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Phase T-R1: outlet service-area management + pincode discovery — disposable MySQL. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class PhaseTr1IntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AuditLogRepository auditLogRepository;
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
        String email = "staff" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Staff " + counter, role);
        return staffLogin(email);
    }

    private String staffLogin(String email) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String staffTokenWithStores(String role, java.util.List<Long> storeIds) throws Exception {
        String email = "mgr" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Mgr " + counter, role);
        var user = userAccountService.findByEmail(email).orElseThrow();
        boolean first = true;
        for (Long sid : storeIds) {
            storeUserRepository.save(new StoreUser(sid, user.id(), first));
            first = false;
        }
        return staffLogin(email);
    }

    private long createStore(String adminToken, String code, String pincode) throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + code + " Outlet\",\"city\":\"Bengaluru\","
                + "\"state\":\"Karnataka\",\"deliveryRadiusKm\":5.0" + (pincode != null ? ",\"pincode\":\"" + pincode + "\"" : "") + "}";
        MvcResult r = mvc.perform(post("/api/v1/admin/stores").header(H, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private void activateStore(String adminToken, long storeId) throws Exception {
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"acceptingOrders\":true}"))
                .andExpect(status().isOk());
    }

    private long createServiceArea(String token, long storeId, String body) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private org.springframework.test.web.servlet.ResultActions discover(String body) throws Exception {
        return mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    // ---------- CRUD ----------

    @Test
    void serviceAreaCrud_listCreateUpdateStatusDelete() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "SA1-" + counter, null);

        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)); // store create seeds one profile area row

        long areaId = createServiceArea(admin, storeId,
                "{\"name\":\"HSR Layout\",\"pincode\":\"560102\",\"active\":true}");

        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // update
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/service-areas/" + areaId)
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"HSR North\",\"pincode\":\"560102\",\"radiusKm\":4.5,\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("HSR North"))
                .andExpect(jsonPath("$.radiusKm").value(4.5));

        // status toggle
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/service-areas/" + areaId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        // filters
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + admin).param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].pincode").value("560102"));
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + admin).param("pincode", "560102"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + admin).param("q", "hsr"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // delete
        mvc.perform(delete("/api/v1/admin/stores/" + storeId + "/service-areas/" + areaId)
                        .header(H, "Bearer " + admin))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void serviceAreaDuplicatePincode_rejectedPerOutlet() throws Exception {
        String admin = staffToken("BUSINESS_OWNER");
        long storeId = createStore(admin, "SA2-" + counter, null);

        createServiceArea(admin, storeId, "{\"pincode\":\"560102\"}");

        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"560102\"}"))
                .andExpect(status().isConflict());

        // same pincode on a different outlet is fine
        long other = createStore(admin, "SA3-" + counter, null);
        createServiceArea(admin, other, "{\"pincode\":\"560102\"}");

        // updating to a taken pincode conflicts; updating itself does not
        mvc.perform(get("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + admin).param("pincode", "560102"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult list = mvc.perform(get("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + admin).param("pincode", "560102"))
                .andExpect(status().isOk()).andReturn();
        JsonNode areas = objectMapper.readTree(list.getResponse().getContentAsString());
        long dupId = -1;
        for (JsonNode a : areas) {
            if ("560102".equals(a.get("pincode").asText())) dupId = a.get("id").asLong();
        }
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/service-areas/" + dupId)
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"560102\",\"name\":\"renamed\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/service-areas/" + dupId)
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"560103\"}"))
                .andExpect(status().isOk());
        // now 560102 is free again -> re-adding succeeds
        createServiceArea(admin, storeId, "{\"pincode\":\"560102\"}");
    }

    @Test
    void serviceAreaValidation_invalidInput() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "SV-" + counter, null);
        String base = "/api/v1/admin/stores/" + storeId + "/service-areas";

        // bad pincode format
        mvc.perform(post(base).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"56010\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(base).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"56010A\"}"))
                .andExpect(status().isBadRequest());
        // lat without lng
        mvc.perform(post(base).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9}"))
                .andExpect(status().isBadRequest());
        // out-of-range latitude
        mvc.perform(post(base).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":95,\"longitude\":77.6}"))
                .andExpect(status().isBadRequest());
        // negative radius
        mvc.perform(post(base).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"560102\",\"radiusKm\":-1}"))
                .andExpect(status().isBadRequest());
        // no coverage at all (name only)
        mvc.perform(post(base).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Nowhere\"}"))
                .andExpect(status().isBadRequest());
        // area id belonging to another outlet -> 404
        long other = createStore(admin, "SV2-" + counter, null);
        long foreignArea = createServiceArea(admin, other, "{\"pincode\":\"560201\"}");
        mvc.perform(put(base + "/" + foreignArea).header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pincode\":\"560202\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete(base + "/" + foreignArea).header(H, "Bearer " + admin))
                .andExpect(status().isNotFound());
        // nonexistent store -> 404
        mvc.perform(get("/api/v1/admin/stores/999999/service-areas").header(H, "Bearer " + admin))
                .andExpect(status().isNotFound());
    }

    // ---------- authorization & outlet isolation ----------

    @Test
    void serviceAreas_roles_andOutletIsolation() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long s1 = createStore(admin, "SC1-" + counter, null);
        long s2 = createStore(admin, "SC2-" + counter, null);

        // customer: forbidden everywhere
        String customer = customerToken("+919700009001");
        mvc.perform(get("/api/v1/admin/stores/" + s1 + "/service-areas")
                        .header(H, "Bearer " + customer))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/stores/" + s1 + "/service-areas")
                        .header(H, "Bearer " + customer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"560102\"}"))
                .andExpect(status().isForbidden());

        // outlet manager scoped to s1 only
        String mgr = staffTokenWithStores("OUTLET_MANAGER", java.util.List.of(s1));
        mvc.perform(get("/api/v1/admin/stores/" + s1 + "/service-areas")
                        .header(H, "Bearer " + mgr))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/stores/" + s2 + "/service-areas")
                        .header(H, "Bearer " + mgr))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/stores/" + s2 + "/service-areas")
                        .header(H, "Bearer " + mgr).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"560102\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/admin/stores/" + s2 + "/service-areas/1")
                        .header(H, "Bearer " + mgr))
                .andExpect(status().isForbidden());

        // manager CAN mutate own outlet
        createServiceArea(mgr, s1, "{\"pincode\":\"560301\"}");

        // order staff (read-mostly role): GET allowed via outlet scope, mutations denied
        String orderStaff = staffTokenWithStores("ORDER_STAFF", java.util.List.of(s1));
        mvc.perform(get("/api/v1/admin/stores/" + s1 + "/service-areas")
                        .header(H, "Bearer " + orderStaff))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/admin/stores/" + s1 + "/service-areas")
                        .header(H, "Bearer " + orderStaff).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"560302\"}"))
                .andExpect(status().isForbidden());
    }

    // ---------- audit ----------

    @Test
    void serviceAreaMutations_writeAuditEvents() throws Exception {
        String admin = staffToken("BUSINESS_OWNER");
        long storeId = createStore(admin, "AU-" + counter, null);
        long areaId = createServiceArea(admin, storeId, "{\"pincode\":\"560401\"}");

        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/service-areas/" + areaId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/admin/stores/" + storeId + "/service-areas/" + areaId)
                        .header(H, "Bearer " + admin))
                .andExpect(status().isNoContent());

        boolean found = false;
        for (int i = 0; i < 30 && !found; i++) {
            Thread.sleep(250);
            found = auditLogRepository.findAll().stream()
                    .anyMatch(a -> "store_service_area".equals(a.getEntityType())
                            && a.getAction().startsWith("SERVICE_AREA_"));
        }
        assertThat(found).as("async audit rows for service-area mutations").isTrue();
    }

    // ---------- discovery integration ----------

    @Test
    void pincodeDiscovery_matchesManagedServiceAreas() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "DI1-" + counter, null);
        activateStore(admin, storeId);
        long areaId = createServiceArea(admin, storeId, "{\"name\":\"Test Zone\",\"pincode\":\"560501\"}");

        // matching pincode -> serviceable, outlet listed
        discover("{\"pincode\":\"560501\"}")
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.outlets[0].storeId").value(storeId));

        // non-matching pincode -> not serviceable
        discover("{\"pincode\":\"560999\"}")
                .andExpect(jsonPath("$.serviceable").value(false))
                .andExpect(jsonPath("$.outlets").isEmpty());

        // invalid pincode -> not serviceable (no silent outlet selection)
        discover("{\"pincode\":\"abc\"}")
                .andExpect(jsonPath("$.serviceable").value(false));

        // inactive service area -> excluded
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/service-areas/" + areaId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());
        discover("{\"pincode\":\"560501\"}")
                .andExpect(jsonPath("$.serviceable").value(false));
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/service-areas/" + areaId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk());

        // multiple eligible outlets -> both returned
        long store2 = createStore(admin, "DI2-" + counter, null);
        activateStore(admin, store2);
        createServiceArea(admin, store2, "{\"pincode\":\"560501\"}");
        discover("{\"pincode\":\"560501\"}")
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.outlets.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));

        // inactive outlet -> excluded even with matching area
        mvc.perform(put("/api/v1/admin/stores/" + store2 + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAUSED\",\"acceptingOrders\":false}"))
                .andExpect(status().isOk());
        discover("{\"pincode\":\"560501\"}")
                .andExpect(jsonPath("$.outlets.length()").value(1))
                .andExpect(jsonPath("$.outlets[0].storeId").value(storeId));

        // missing location source -> 400
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pincodeDiscovery_viaSavedAddress_andEmptyFreshState() throws Exception {
        // seeded launch outlets are active but service other pincodes -> nothing for this one
        discover("{\"pincode\":\"560777\"}")
                .andExpect(jsonPath("$.serviceable").value(false));

        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "AD-" + counter, null);
        activateStore(admin, storeId);
        createServiceArea(admin, storeId, "{\"pincode\":\"560601\"}");

        // authenticated customer saves an address (no coordinates -> pincode path)
        String customer = customerToken("+919700009002");
        MvcResult addr = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"9700009002\","
                                + "\"line1\":\"1 St\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                                + "\"pincode\":\"560601\"}"))
                .andExpect(status().isCreated()).andReturn();
        long addressId = objectMapper.readTree(addr.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/store-discovery").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.outlets[0].storeId").value(storeId));

        // address outside service areas -> not serviceable
        MvcResult addr2 = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Work\",\"contactName\":\"T\",\"contactPhone\":\"9700009002\","
                                + "\"line1\":\"2 St\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                                + "\"pincode\":\"110001\"}"))
                .andExpect(status().isCreated()).andReturn();
        long addressId2 = objectMapper.readTree(addr2.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/v1/store-discovery").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId2 + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceable").value(false));
    }
}
