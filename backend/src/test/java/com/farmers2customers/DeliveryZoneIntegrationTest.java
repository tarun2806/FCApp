package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.LoggingOtpSender;
import com.farmers2customers.common.audit.AuditLogRepository;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreServiceAreaRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Delivery-zone polygons: admin CRUD, validation, and discovery coverage — disposable MySQL. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class DeliveryZoneIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    // Square around central Bengaluru: lng 77.60–77.62, lat 12.90–12.92.
    private static final String ZONE_SQUARE =
            "{\"type\":\"Polygon\",\"coordinates\":[[[77.60,12.90],[77.62,12.90],[77.62,12.92],"
                    + "[77.60,12.92],[77.60,12.90]]]}";
    // Second, disjoint square east of the first.
    private static final String ZONE_EAST =
            "{\"type\":\"Polygon\",\"coordinates\":[[[77.63,12.90],[77.65,12.90],[77.65,12.92],"
                    + "[77.63,12.92],[77.63,12.90]]]}";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private StoreUserRepository storeUserRepository;
    @Autowired private StoreServiceAreaRepository serviceAreaRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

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
        String email = "dz" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "DZ " + counter, role);
        return staffLogin(email);
    }

    private String staffLogin(String email) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String staffTokenWithStores(String role, java.util.List<Long> storeIds) throws Exception {
        String email = "dzm" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "DZM " + counter, role);
        var user = userAccountService.findByEmail(email).orElseThrow();
        boolean first = true;
        for (Long sid : storeIds) {
            storeUserRepository.save(new StoreUser(sid, user.id(), first));
            first = false;
        }
        return staffLogin(email);
    }

    private long createStore(String adminToken, String code, String extra) throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + code + " Outlet\",\"city\":\"Bengaluru\","
                + "\"state\":\"Karnataka\",\"deliveryRadiusKm\":50.0" + (extra != null ? "," + extra : "") + "}";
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

    /** Map-picker confirmation — only confirmed coordinates feed distance/coverage. */
    private void confirmLocation(String adminToken, long storeId, double lat, double lng) throws Exception {
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/location").header(H, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":" + lat + ",\"longitude\":" + lng + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationConfirmed").value(true));
    }

    private long createZone(String token, long storeId, String name, String boundary) throws Exception {
        return createZone(token, storeId, name, boundary, null);
    }

    private long createZone(String token, long storeId, String name, String boundary, Integer priority) throws Exception {
        String p = priority == null ? "" : ",\"priority\":" + priority;
        String body = "{\"name\":\"" + name + "\",\"boundary\":" + objectMapper.writeValueAsString(boundary)
                + ",\"active\":true" + p + "}";
        MvcResult r = mvc.perform(post("/api/v1/admin/stores/" + storeId + "/delivery-zones")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private org.springframework.test.web.servlet.ResultActions discover(double lat, double lng) throws Exception {
        return mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":" + lat + ",\"longitude\":" + lng + "}"))
                .andExpect(status().isOk());
    }

    /** Returns the discovery outlet entry for a specific store, or null. */
    private JsonNode outletFor(long storeId, double lat, double lng) throws Exception {
        MvcResult r = discover(lat, lng).andReturn();
        JsonNode body = objectMapper.readTree(r.getResponse().getContentAsString());
        for (JsonNode o : body.get("outlets")) {
            if (o.get("storeId").asLong() == storeId) return o;
        }
        return null;
    }

    // ---------- CRUD + validation ----------

    @Test
    void zoneCrud_andCanonicalStorage() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "Z1-" + counter, null);
        String base = "/api/v1/admin/stores/" + storeId + "/delivery-zones";

        mvc.perform(get(base).header(H, "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        long zoneId = createZone(admin, storeId, "Central", ZONE_SQUARE);

        mvc.perform(get(base).header(H, "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Central"))
                .andExpect(jsonPath("$[0].active").value(true))
                .andExpect(jsonPath("$[0].boundary").value(org.hamcrest.Matchers.containsString("Polygon")));

        // update name + boundary + priority
        mvc.perform(put(base + "/" + zoneId).header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Central North\",\"boundary\":"
                                + objectMapper.writeValueAsString(ZONE_EAST) + ",\"priority\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Central North"))
                .andExpect(jsonPath("$.priority").value(5));

        // status toggle
        mvc.perform(put(base + "/" + zoneId + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));

        // zone id belonging to another outlet -> 404
        long other = createStore(admin, "Z2-" + counter, null);
        mvc.perform(put("/api/v1/admin/stores/" + other + "/delivery-zones/" + zoneId)
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"boundary\":" + objectMapper.writeValueAsString(ZONE_SQUARE) + "}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete(base + "/" + zoneId).header(H, "Bearer " + admin))
                .andExpect(status().isNoContent());
    }

    @Test
    void zoneValidation_rejectsMalformedBoundaries() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ZV-" + counter, null);
        String base = "/api/v1/admin/stores/" + storeId + "/delivery-zones";

        java.util.function.BiConsumer<String, Integer> expect = (boundary, code) -> {
            try {
                mvc.perform(post(base).header(H, "Bearer " + admin)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"bad\",\"boundary\":"
                                        + objectMapper.writeValueAsString(boundary) + "}"))
                        .andExpect(status().isBadRequest());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        };

        expect.accept("not json", 400);                                            // malformed JSON
        expect.accept("{\"type\":\"Point\",\"coordinates\":[77.6,12.9]}", 400);      // wrong type
        expect.accept("{\"type\":\"Polygon\",\"coordinates\":[[[77.6,12.9],[77.7,12.9],[77.7,12.95]]]}", 400); // unclosed
        expect.accept("{\"type\":\"Polygon\",\"coordinates\":[[[77.6,12.9],[77.62,12.9],[77.62,12.92],[77.6,12.92],[77.6,12.9]],[[77.61,12.91],[77.615,12.91],[77.615,12.915],[77.61,12.915],[77.61,12.91]]]}", 400); // hole
        expect.accept("{\"type\":\"Polygon\",\"coordinates\":[[[77.6,12.9],[77.7,12.9],[77.7,95],[77.6,12.9]]]}", 400); // lat out of range
        expect.accept("{\"type\":\"Polygon\",\"coordinates\":[[[77.6,12.9],[77.62,12.92],[77.6,12.92],[77.62,12.9],[77.6,12.9]]]}", 400); // self-intersecting X
        expect.accept("{\"type\":\"Polygon\",\"coordinates\":[[[77.6,12.9],[77.62,12.9],[77.6,12.9]]]}", 400); // too few positions
    }

    // ---------- authorization & isolation ----------

    @Test
    void zones_roles_andOutletIsolation() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long s1 = createStore(admin, "ZI1-" + counter, null);
        long s2 = createStore(admin, "ZI2-" + counter, null);

        String customer = customerToken("+919700009002");
        mvc.perform(get("/api/v1/admin/stores/" + s1 + "/delivery-zones")
                        .header(H, "Bearer " + customer))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/stores/" + s1 + "/delivery-zones")
                        .header(H, "Bearer " + customer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"boundary\":" + objectMapper.writeValueAsString(ZONE_SQUARE) + "}"))
                .andExpect(status().isForbidden());

        // outlet manager scoped to s1: can read/write s1, denied on s2
        String mgr = staffTokenWithStores("OUTLET_MANAGER", java.util.List.of(s1));
        mvc.perform(get("/api/v1/admin/stores/" + s1 + "/delivery-zones").header(H, "Bearer " + mgr))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/stores/" + s2 + "/delivery-zones").header(H, "Bearer " + mgr))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/stores/" + s2 + "/delivery-zones")
                        .header(H, "Bearer " + mgr).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"boundary\":" + objectMapper.writeValueAsString(ZONE_SQUARE) + "}"))
                .andExpect(status().isForbidden());

        // order staff: read allowed within scope, mutations denied
        String orderStaff = staffTokenWithStores("ORDER_STAFF", java.util.List.of(s1));
        mvc.perform(get("/api/v1/admin/stores/" + s1 + "/delivery-zones").header(H, "Bearer " + orderStaff))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/admin/stores/" + s1 + "/delivery-zones")
                        .header(H, "Bearer " + orderStaff).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"boundary\":" + objectMapper.writeValueAsString(ZONE_SQUARE) + "}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void zoneMutations_writeAuditEvents() throws Exception {
        String admin = staffToken("BUSINESS_OWNER");
        long storeId = createStore(admin, "ZA-" + counter, null);
        long zoneId = createZone(admin, storeId, "Audited", ZONE_SQUARE);

        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/delivery-zones/" + zoneId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/admin/stores/" + storeId + "/delivery-zones/" + zoneId)
                        .header(H, "Bearer " + admin))
                .andExpect(status().isNoContent());

        boolean found = false;
        for (int i = 0; i < 30 && !found; i++) {
            Thread.sleep(250);
            found = auditLogRepository.findAll().stream()
                    .anyMatch(a -> "delivery_zone".equals(a.getEntityType())
                            && a.getAction().startsWith("DELIVERY_ZONE_"));
        }
        assertThat(found).as("async audit rows for delivery-zone mutations").isTrue();
    }

    // ---------- discovery coverage ----------

    @Test
    void discovery_pointInsideZone_isServiceable() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ZD-" + counter, null);
        activateStore(admin, storeId);
        createZone(admin, storeId, "Core", ZONE_SQUARE);

        // inside the polygon -> this outlet is serviceable with zone reason
        // (seed outlets may also match — assert on our store's entry specifically)
        JsonNode inside = outletFor(storeId, 12.91, 77.61);
        assertThat(inside).as("outlet inside its zone").isNotNull();
        assertThat(inside.get("reasons").toString())
                .contains("delivery zone 'Core'");

        // outside every zone -> this outlet not eligible even within its 50 km radius
        assertThat(outletFor(storeId, 12.95, 77.70)).as("outlet outside its zones").isNull();
    }

    @Test
    void discovery_zonesOverrideRadiusAndPincode() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ZO-" + counter, "\"pincode\":\"560777\"");
        activateStore(admin, storeId);
        createZone(admin, storeId, "Only Here", ZONE_SQUARE);

        // a pincode-only request cannot be polygon-tested -> this outlet excluded
        // (other outlets may legitimately match the pincode — assert per-store)
        MvcResult pin = mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pincode\":\"560777\"}"))
                .andExpect(status().isOk()).andReturn();
        JsonNode pinBody = objectMapper.readTree(pin.getResponse().getContentAsString());
        boolean pinHasStore = false;
        for (JsonNode o : pinBody.get("outlets")) {
            if (o.get("storeId").asLong() == storeId) pinHasStore = true;
        }
        assertThat(pinHasStore).as("pincode-only request skips zoned outlet").isFalse();

        // coords inside polygon -> serviceable via zone
        assertThat(outletFor(storeId, 12.905, 77.605)).as("coords inside zone").isNotNull();

        // coords inside polygon's bounding box but outside the ring
        assertThat(outletFor(storeId, 12.91, 77.625)).as("coords outside ring").isNull();
    }

    @Test
    void discovery_disabledZone_fallsBackToRadius() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        // store with coords + 50 km radius so radius path covers the point
        long storeId = createStore(admin, "ZF-" + counter,
                "\"latitude\":12.91,\"longitude\":77.61");
        confirmLocation(admin, storeId, 12.91, 77.61);
        activateStore(admin, storeId);
        long zoneId = createZone(admin, storeId, "Temp", ZONE_EAST);

        // point inside east zone -> this outlet serviceable via zone
        JsonNode viaZone = outletFor(storeId, 12.91, 77.64);
        assertThat(viaZone).isNotNull();
        assertThat(viaZone.get("reasons").toString()).contains("delivery zone 'Temp'");

        // disable the only zone -> radius fallback takes over (50 km covers everything nearby)
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/delivery-zones/" + zoneId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());
        JsonNode viaRadius = outletFor(storeId, 12.95, 77.70);
        assertThat(viaRadius).as("radius fallback after zone disabled").isNotNull();
        assertThat(viaRadius.get("reasons").toString()).contains("delivery radius");
    }

    @Test
    void discovery_multipleZonesAndOverlappingOutlets() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long s1 = createStore(admin, "ZM1-" + counter, null);
        long s2 = createStore(admin, "ZM2-" + counter, null);
        activateStore(admin, s1);
        activateStore(admin, s2);

        // s1 has two zones covering the same point -> still one outlet entry
        createZone(admin, s1, "North", ZONE_SQUARE);
        createZone(admin, s1, "South", ZONE_SQUARE);
        // s2's zone overlaps s1's -> both outlets eligible, deterministic order
        createZone(admin, s2, "Overlap", ZONE_SQUARE);

        // both overlapping outlets are eligible for the shared point
        assertThat(outletFor(s1, 12.91, 77.61)).as("s1 in overlap").isNotNull();
        assertThat(outletFor(s2, 12.91, 77.61)).as("s2 in overlap").isNotNull();
        // s1's two zones produce a single outlet entry
        MvcResult r = discover(12.91, 77.61).andReturn();
        JsonNode body = objectMapper.readTree(r.getResponse().getContentAsString());
        long s1Count = 0;
        for (JsonNode o : body.get("outlets")) {
            if (o.get("storeId").asLong() == s1) s1Count++;
        }
        assertThat(s1Count).as("one outlet entry despite two zones").isEqualTo(1);

        // edit s2's zone away -> only s1 remains eligible at this point
        MvcResult zones = mvc.perform(get("/api/v1/admin/stores/" + s2 + "/delivery-zones")
                        .header(H, "Bearer " + admin)).andReturn();
        JsonNode z = objectMapper.readTree(zones.getResponse().getContentAsString()).get(0);
        mvc.perform(put("/api/v1/admin/stores/" + s2 + "/delivery-zones/" + z.get("id").asLong())
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Moved\",\"boundary\":" + objectMapper.writeValueAsString(ZONE_EAST) + "}"))
                .andExpect(status().isOk());
        assertThat(outletFor(s2, 12.91, 77.61)).as("s2 after zone moved").isNull();
        assertThat(outletFor(s1, 12.91, 77.61)).as("s1 still eligible").isNotNull();
    }

    // ---------- admin zone check (test point) ----------

    private JsonNode zoneCheck(String token, long storeId, double lat, double lng) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/admin/stores/" + storeId + "/delivery-zones/check")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":" + lat + ",\"longitude\":" + lng + "}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    @Test
    void zoneCheck_reportsInsideZone_andOutletStatus() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ZC-" + counter, null);
        activateStore(admin, storeId);
        long zoneId = createZone(admin, storeId, "Core", ZONE_SQUARE);

        JsonNode inside = zoneCheck(admin, storeId, 12.91, 77.61);
        assertThat(inside.get("inside").asBoolean()).isTrue();
        assertThat(inside.get("zoneId").asLong()).isEqualTo(zoneId);
        assertThat(inside.get("zoneName").asText()).isEqualTo("Core");
        assertThat(inside.get("acceptsOrders").asBoolean()).isTrue();

        JsonNode outside = zoneCheck(admin, storeId, 12.99, 77.80);
        assertThat(outside.get("inside").asBoolean()).isFalse();
        assertThat(outside.get("zoneId").isNull()).isTrue();
        assertThat(outside.get("reason").asText()).contains("outside");
    }

    @Test
    void zoneCheck_insideZone_butOutletOffline() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ZB-" + counter, null);
        activateStore(admin, storeId);
        createZone(admin, storeId, "Core", ZONE_SQUARE);
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"acceptingOrders\":false}"))
                .andExpect(status().isOk());

        JsonNode res = zoneCheck(admin, storeId, 12.91, 77.61);
        assertThat(res.get("inside").asBoolean()).isTrue();
        assertThat(res.get("acceptsOrders").asBoolean()).isFalse();
        assertThat(res.get("reason").asText()).contains("not accepting orders");
    }

    @Test
    void zoneCheck_ignoresInactiveZones_andOtherOutlets() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long s1 = createStore(admin, "ZI1-" + counter, null);
        long s2 = createStore(admin, "ZI2-" + counter, null);
        activateStore(admin, s1);
        activateStore(admin, s2);
        long z1 = createZone(admin, s1, "S1Zone", ZONE_SQUARE);
        createZone(admin, s2, "S2Zone", ZONE_EAST);

        // disable s1's only zone -> point inside it reports outside
        mvc.perform(put("/api/v1/admin/stores/" + s1 + "/delivery-zones/" + z1 + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());
        assertThat(zoneCheck(admin, s1, 12.91, 77.61).get("inside").asBoolean())
                .as("inactive zone does not count").isFalse();

        // s2's zone must not leak into s1's check
        assertThat(zoneCheck(admin, s1, 12.91, 77.64).get("inside").asBoolean())
                .as("other outlet's zone ignored").isFalse();
        assertThat(zoneCheck(admin, s2, 12.91, 77.64).get("inside").asBoolean()).isTrue();
    }

    // Square (±0.01°) around an arbitrary center — used with unique remote
    // centers per test so zones/stores from other tests can't interfere.
    private static String squareAround(double lat, double lng) {
        return "{\"type\":\"Polygon\",\"coordinates\":[[[" + (lng - 0.01) + "," + (lat - 0.01) + "],["
                + (lng + 0.01) + "," + (lat - 0.01) + "],[" + (lng + 0.01) + "," + (lat + 0.01) + "],["
                + (lng - 0.01) + "," + (lat + 0.01) + "],[" + (lng - 0.01) + "," + (lat - 0.01) + "]]]}";
    }

    // ---------- zone priority semantics ----------

    @Test
    void zonePriority_sameOutlet_lowerNumberIsCredited() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ZP-" + counter, null);
        activateStore(admin, storeId);
        // created second but higher priority (1 beats 2)
        createZone(admin, storeId, "Backup", ZONE_SQUARE, 2);
        long highId = createZone(admin, storeId, "Primary", ZONE_SQUARE, 1);

        JsonNode check = zoneCheck(admin, storeId, 12.91, 77.61);
        assertThat(check.get("inside").asBoolean()).isTrue();
        assertThat(check.get("zoneId").asLong()).isEqualTo(highId);
        assertThat(check.get("zoneName").asText()).isEqualTo("Primary");
        assertThat(check.get("zonePriority").asInt()).isEqualTo(1);

        JsonNode outlet = outletFor(storeId, 12.91, 77.61);
        assertThat(outlet.get("reasons").toString()).contains("delivery zone 'Primary'");

        // swapping priorities swaps the credited zone — priority is editable
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/delivery-zones/" + highId)
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Primary\",\"boundary\":" + objectMapper.writeValueAsString(ZONE_SQUARE)
                                + ",\"priority\":9}"))
                .andExpect(status().isOk());
        JsonNode after = zoneCheck(admin, storeId, 12.91, 77.61);
        assertThat(after.get("zoneName").asText()).isEqualTo("Backup");
    }

    @Test
    void zonePriority_samePriority_breaksByZoneId() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ZT-" + counter, null);
        activateStore(admin, storeId);
        long firstId = createZone(admin, storeId, "First", ZONE_SQUARE, 1);
        createZone(admin, storeId, "Second", ZONE_SQUARE, 1);

        JsonNode check = zoneCheck(admin, storeId, 12.91, 77.61);
        assertThat(check.get("zoneId").asLong())
                .as("same priority -> lowest zone id wins (deterministic)").isEqualTo(firstId);
    }

    @Test
    void zonePriority_inactiveZone_neverInfluencesMatch() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ZI-" + counter, null);
        activateStore(admin, storeId);
        long topId = createZone(admin, storeId, "Top", ZONE_SQUARE, 1);
        createZone(admin, storeId, "Lower", ZONE_SQUARE, 5);
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/delivery-zones/" + topId + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());

        JsonNode check = zoneCheck(admin, storeId, 12.91, 77.61);
        assertThat(check.get("zoneName").asText()).isEqualTo("Lower");
    }

    @Test
    void outletSelection_zonePriorityNeverBeatsDistance() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        double lat = 13.00, lng = 79.00;
        // near outlet: coords == test point; far outlet: ~150 km away. Both zones
        // cover the point; far outlet's zone has HIGHER priority (1 vs 2) —
        // priority must not let it win over the nearer online outlet.
        long near = createStore(admin, "ZN-" + counter, "\"latitude\":" + lat + ",\"longitude\":" + lng);
        long far = createStore(admin, "ZF-" + counter,
                "\"latitude\":" + (lat + 1.0) + ",\"longitude\":" + (lng + 1.0));
        confirmLocation(admin, near, lat, lng);
        confirmLocation(admin, far, lat + 1.0, lng + 1.0);
        activateStore(admin, near);
        activateStore(admin, far);
        createZone(admin, near, "NearZone", squareAround(lat, lng), 2);
        createZone(admin, far, "FarZone", squareAround(lat, lng), 1);

        MvcResult r = discover(lat, lng).andReturn();
        JsonNode body = objectMapper.readTree(r.getResponse().getContentAsString());
        assertThat(body.get("recommendedStoreId").asLong())
                .as("nearest online outlet wins regardless of zone priority").isEqualTo(near);
        JsonNode first = body.get("outlets").get(0);
        assertThat(first.get("storeId").asLong()).isEqualTo(near);
        assertThat(first.get("distanceKm").asDouble()).isLessThan(1.0);
    }

    @Test
    void outletSelection_nearestOffline_otherOnlineWins() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        double lat = 13.00, lng = 80.00;
        long near = createStore(admin, "NO-" + counter, "\"latitude\":" + lat + ",\"longitude\":" + lng);
        long far = createStore(admin, "FO-" + counter,
                "\"latitude\":" + (lat + 1.0) + ",\"longitude\":" + (lng + 1.0));
        confirmLocation(admin, near, lat, lng);
        confirmLocation(admin, far, lat + 1.0, lng + 1.0);
        activateStore(admin, near);
        activateStore(admin, far);
        createZone(admin, near, "NearZone", squareAround(lat, lng), 1);
        createZone(admin, far, "FarZone", squareAround(lat, lng), 2);
        // nearest outlet stops accepting orders
        mvc.perform(put("/api/v1/admin/stores/" + near + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"acceptingOrders\":false}"))
                .andExpect(status().isOk());

        MvcResult r = discover(lat, lng).andReturn();
        JsonNode body = objectMapper.readTree(r.getResponse().getContentAsString());
        assertThat(body.get("recommendedStoreId").asLong())
                .as("online covering outlet wins over nearer offline one").isEqualTo(far);
        // the offline outlet is still reported as covering-but-unavailable
        boolean nearListed = false;
        for (JsonNode u : body.get("unavailableOutlets")) {
            if (u.get("storeId").asLong() == near) nearListed = true;
        }
        assertThat(nearListed).as("offline covering outlet reported").isTrue();
    }

    @Test
    void outletSelection_allCoveringOffline_serviceableFalse() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        double lat = 14.00, lng = 79.50;
        long s1 = createStore(admin, "AO1-" + counter, "\"latitude\":" + lat + ",\"longitude\":" + lng);
        long s2 = createStore(admin, "AO2-" + counter,
                "\"latitude\":" + (lat + 1.0) + ",\"longitude\":" + (lng + 1.0));
        activateStore(admin, s1);
        activateStore(admin, s2);
        createZone(admin, s1, "Z1", squareAround(lat, lng), 1);
        createZone(admin, s2, "Z2", squareAround(lat, lng), 1);
        for (long sid : new long[]{s1, s2}) {
            mvc.perform(put("/api/v1/admin/stores/" + sid + "/status")
                            .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"ACTIVE\",\"acceptingOrders\":false}"))
                    .andExpect(status().isOk());
        }
        MvcResult r = discover(lat, lng).andReturn();
        JsonNode body = objectMapper.readTree(r.getResponse().getContentAsString());
        assertThat(body.get("serviceable").asBoolean()).isFalse();
        assertThat(body.get("recommendedStoreId").isNull()).isTrue();
        assertThat(body.get("unavailableOutlets").size()).isGreaterThanOrEqualTo(2);
    }

    // ---------- cross-outlet preview ----------

    private JsonNode preview(String token, double lat, double lng) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/admin/delivery-zones/preview")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":" + lat + ",\"longitude\":" + lng + "}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    @Test
    void preview_listsEveryCoveringOutlet_andSelected() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        double lat = 14.00, lng = 80.50;
        long near = createStore(admin, "PV-" + counter, "\"latitude\":" + lat + ",\"longitude\":" + lng);
        long far = createStore(admin, "PF-" + counter,
                "\"latitude\":" + (lat + 1.0) + ",\"longitude\":" + (lng + 1.0));
        confirmLocation(admin, near, lat, lng);
        confirmLocation(admin, far, lat + 1.0, lng + 1.0);
        activateStore(admin, near);
        activateStore(admin, far);
        createZone(admin, near, "NearZone", squareAround(lat, lng), 3);
        createZone(admin, far, "FarZone", squareAround(lat, lng), 1);

        JsonNode res = preview(admin, lat, lng);
        assertThat(res.get("selectedStoreId").asLong()).isEqualTo(near);

        JsonNode nearRow = null, farRow = null;
        for (JsonNode o : res.get("outlets")) {
            if (o.get("storeId").asLong() == near) nearRow = o;
            if (o.get("storeId").asLong() == far) farRow = o;
        }
        assertThat(nearRow.get("covered").asBoolean()).isTrue();
        assertThat(nearRow.get("selected").asBoolean()).isTrue();
        assertThat(nearRow.get("matchingZones").get(0).get("name").asText()).isEqualTo("NearZone");
        assertThat(nearRow.get("matchingZones").get(0).get("priority").asInt()).isEqualTo(3);
        assertThat(nearRow.get("matchingZones").get(0).get("credited").asBoolean()).isTrue();
        assertThat(farRow.get("covered").asBoolean()).isTrue();
        assertThat(farRow.get("selected").asBoolean()).isFalse();
        assertThat(res.get("message").asText()).contains("would be selected");
    }

    @Test
    void preview_allCoveringOffline_explainsWhy() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        double lat = 15.00, lng = 80.00;
        long s1 = createStore(admin, "PA-" + counter, "\"latitude\":" + lat + ",\"longitude\":" + lng);
        activateStore(admin, s1);
        createZone(admin, s1, "Z", squareAround(lat, lng), 1);
        mvc.perform(put("/api/v1/admin/stores/" + s1 + "/status")
                        .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"acceptingOrders\":false}"))
                .andExpect(status().isOk());

        JsonNode res = preview(admin, lat, lng);
        assertThat(res.get("selectedStoreId").isNull()).isTrue();
        assertThat(res.get("message").asText()).contains("offline");
    }

    @Test
    void preview_nothingCovers_reportsNoCoverage() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        JsonNode res = preview(admin, 10.00, 70.00);
        assertThat(res.get("selectedStoreId").isNull()).isTrue();
        assertThat(res.get("message").asText()).contains("No outlet covers");
    }

    @Test
    void zoneCheck_noZones_reportsFallback() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ZN-" + counter, null);
        activateStore(admin, storeId);
        JsonNode res = zoneCheck(admin, storeId, 12.91, 77.61);
        assertThat(res.get("inside").asBoolean()).isFalse();
        assertThat(res.get("reason").asText()).contains("fallback");
    }

    // ---------- V0035: spatial service-area polygons ----------

    @Test
    void serviceAreaPolygon_spatialIndexResolvesCoverageInsideMySQL() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "SP-" + (++counter), null);

        // Square lng 77.60–77.62 / lat 12.90–12.92 in WGS84. MySQL 8 stores
        // SRID 4326 geometries in lat-long axis order, so the WKT ordinates
        // are (lat lng) pairs — the reverse of GeoJSON. Inserted through the
        // spatial column since no admin write path exists yet.
        jdbcTemplate.update(
                "INSERT INTO store_service_areas (store_id, name, is_active, polygon, created_at, updated_at) "
                        + "VALUES (?, 'Spatial zone', 1, "
                        + "ST_GeomFromText('POLYGON((12.90 77.60, 12.90 77.62, 12.92 77.62, "
                        + "12.92 77.60, 12.90 77.60))', 4326), NOW(6), NOW(6))",
                storeId);

        BigDecimal insideLat = new BigDecimal("12.91");
        BigDecimal insideLng = new BigDecimal("77.61");
        BigDecimal outsideLat = new BigDecimal("13.50");
        BigDecimal outsideLng = new BigDecimal("80.20");

        assertThat(serviceAreaRepository.countCoveringForStore(storeId, insideLat, insideLng))
                .isEqualTo(1);
        assertThat(serviceAreaRepository.countCoveringForStore(storeId, outsideLat, outsideLng))
                .isZero();
        assertThat(serviceAreaRepository.findStoreIdsCoveringPoint(insideLat, insideLng))
                .contains(storeId);
        assertThat(serviceAreaRepository.findStoreIdsCoveringPoint(outsideLat, outsideLng))
                .doesNotContain(storeId);
    }

    @Test
    void serviceAreaPolygon_emptyGeometry_neverMatches() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "SPN-" + (++counter), null);
        // radius/pincode-only area — polygon defaults to GEOMETRYCOLLECTION EMPTY
        jdbcTemplate.update(
                "INSERT INTO store_service_areas (store_id, name, pincode, is_active, created_at, updated_at) "
                        + "VALUES (?, 'Pincode area', '560001', 1, NOW(6), NOW(6))",
                storeId);
        assertThat(serviceAreaRepository.countCoveringForStore(storeId,
                new BigDecimal("12.91"), new BigDecimal("77.61"))).isZero();
    }
}
