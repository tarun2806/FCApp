package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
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
import com.farmers2customers.common.audit.AuditLogRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Manual outlet location picker: provisional vs confirmed coordinates,
 * validation, authorization, audit, optimistic concurrency and the rule that
 * only confirmed locations feed distance/discovery downstream.
 */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class StoreLocationIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreUserRepository storeUserRepository;
    @Autowired private AuditLogRepository auditLogRepository;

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
        String email = "loc" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Loc " + counter, role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long createStore(String adminToken, String code, String coordsJson) throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + code
                + " Outlet\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                + "\"deliveryRadiusKm\":10.0" + (coordsJson != null ? "," + coordsJson : "") + "}";
        MvcResult r = mvc.perform(post("/api/v1/admin/stores").header(H, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private void confirm(String token, long storeId, String lat, String lng) throws Exception {
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/location").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":" + lat + ",\"longitude\":" + lng + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationConfirmed").value(true));
    }

    private void updateProfile(String token, long storeId, String coordsJson) throws Exception {
        String body = "{\"code\":\"U" + storeId + "\",\"name\":\"Renamed\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                + "\"deliveryRadiusKm\":10.0" + (coordsJson != null ? "," + coordsJson : "") + "}";
        mvc.perform(put("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    // ---------- provisional -> confirmed lifecycle ----------

    @Test
    void createWithCoords_isProvisional_untilMapConfirmation() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "PV-" + counter, "\"latitude\":12.97,\"longitude\":77.59");

        // coordinates entered at create time are NOT confirmed
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationConfirmed").value(false))
                .andExpect(jsonPath("$.latitude").value(12.97))
                .andExpect(jsonPath("$.longitude").value(77.59));

        // manual confirmation persists coords + audit metadata
        confirm(admin, storeId, "12.9716", "77.5946");
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.locationConfirmed").value(true))
                .andExpect(jsonPath("$.locationConfirmedAt").exists())
                .andExpect(jsonPath("$.locationConfirmedBy").isNumber());

        // audit trail recorded the confirmation
        assertThat(auditLogRepository.search("store", String.valueOf(storeId), storeId, null,
                org.springframework.data.domain.Pageable.ofSize(10)).getContent().stream()
                .anyMatch(a -> "STORE_LOCATION_CONFIRMED".equals(a.getAction())))
                .as("location confirmation audited").isTrue();
    }

    @Test
    void confirmLocation_moveMarkerAndReconfirm() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "MV-" + counter, null);

        confirm(admin, storeId, "12.9000", "77.6000");
        // authorized admin repositions the marker and reconfirms
        confirm(admin, storeId, "12.9350", "77.6245");
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.latitude").value(12.935))
                .andExpect(jsonPath("$.longitude").value(77.6245))
                .andExpect(jsonPath("$.locationConfirmed").value(true));
    }

    // ---------- validation ----------

    @Test
    void confirmLocation_rejectsInvalidAndUnpairedCoordinates() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "IV-" + counter, null);
        String url = "/api/v1/admin/stores/" + storeId + "/location";

        mvc.perform(put(url).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":95,\"longitude\":77.6}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9,\"longitude\":200}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":-91,\"longitude\":77.6}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"longitude\":77.6}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // boundary values are valid
        confirm(admin, storeId, "-90", "-180");
        confirm(admin, storeId, "90", "180");
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.latitude").value(90))
                .andExpect(jsonPath("$.longitude").value(180));
    }

    @Test
    void storeInput_alsoValidatesCoordinateRanges() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        mvc.perform(post("/api/v1/admin/stores").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BR-" + counter + "\",\"name\":\"Bad\",\"city\":\"Bengaluru\","
                                + "\"state\":\"Karnataka\",\"deliveryRadiusKm\":5,"
                                + "\"latitude\":12.9}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/admin/stores").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BR2-" + counter + "\",\"name\":\"Bad\",\"city\":\"Bengaluru\","
                                + "\"state\":\"Karnataka\",\"deliveryRadiusKm\":5,"
                                + "\"latitude\":500,\"longitude\":77.6}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- authorization ----------

    @Test
    void confirmLocation_requiresOutletManagementRole() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "AU-" + counter, null);
        String customer = customerToken("+9197" + String.format("%08d", counter));

        // customers cannot confirm locations
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/location").header(H, "Bearer " + customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9,\"longitude\":77.6}"))
                .andExpect(status().isForbidden());

        // order staff lack the outlet-management role entirely
        String orderStaff = staffToken("ORDER_STAFF");
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/location").header(H, "Bearer " + orderStaff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9,\"longitude\":77.6}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void confirmLocation_outletManagerCannotTouchForeignOutlet() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long mine = createStore(admin, "OM-" + counter, null);
        long theirs = createStore(admin, "OT-" + counter, null);

        String email = "locmgr" + counter + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Mgr", "OUTLET_MANAGER");
        var mgr = userAccountService.findByEmail(email).orElseThrow();
        storeUserRepository.save(new StoreUser(mine, mgr.id(), true));

        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        String mgrToken = objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();

        // scoped manager confirms their own outlet
        confirm(mgrToken, mine, "12.9", "77.6");
        // but not another outlet's location
        mvc.perform(put("/api/v1/admin/stores/" + theirs + "/location").header(H, "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9,\"longitude\":77.6}"))
                .andExpect(status().isForbidden());
    }

    // ---------- confirmed location immutability via profile edits ----------

    @Test
    void profileEdit_preservesConfirmedLocation_andDemotesNothing() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "PF-" + counter, "\"latitude\":12.97,\"longitude\":77.59");
        confirm(admin, storeId, "12.9716", "77.5946");

        // unrelated profile edit that still carries (stale/geocoded) coords
        // must not move or un-confirm the physical location
        updateProfile(admin, storeId, "\"latitude\":28.61,\"longitude\":77.20");
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.name").value("Renamed"))
                .andExpect(jsonPath("$.latitude").value(12.9716))
                .andExpect(jsonPath("$.longitude").value(77.5946))
                .andExpect(jsonPath("$.locationConfirmed").value(true));

        // profile edit with NO coords also preserves everything
        updateProfile(admin, storeId, null);
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.latitude").value(12.9716))
                .andExpect(jsonPath("$.locationConfirmed").value(true));
    }

    @Test
    void provisionalCoords_stayProvisionalThroughProfileEdits() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "PR-" + counter, "\"latitude\":12.97,\"longitude\":77.59");

        // geocoded/search coords via profile update remain provisional
        updateProfile(admin, storeId, "\"latitude\":12.98,\"longitude\":77.60");
        mvc.perform(get("/api/v1/admin/stores/" + storeId).header(H, "Bearer " + admin))
                .andExpect(jsonPath("$.latitude").value(12.98))
                .andExpect(jsonPath("$.longitude").value(77.6))
                .andExpect(jsonPath("$.locationConfirmed").value(false));
    }

    // ---------- downstream: only confirmed coords feed discovery ----------

    @Test
    void discovery_ignoresProvisionalCoords_untilConfirmed() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        // isolated coordinate pair far from seeded outlets
        double lat = 13.35, lng = 78.35;
        long storeId = createStore(admin, "DS-" + counter,
                "\"latitude\":" + lat + ",\"longitude\":" + lng);
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"acceptingOrders\":true}"))
                .andExpect(status().isOk());

        // provisional coords must NOT qualify the outlet for radius coverage
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":" + lat + ",\"longitude\":" + lng + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outlets[?(@.storeId == " + storeId + ")]").isEmpty());

        // after manual confirmation the same coordinates drive discovery
        confirm(admin, storeId, String.valueOf(lat), String.valueOf(lng));
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":" + lat + ",\"longitude\":" + lng + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.recommendedStoreId").value(storeId));
    }

    // ---------- optimistic concurrency ----------

    @Test
    void confirmLocation_concurrentEdits_neverSilentlyOverwrite() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "CC-" + counter, null);

        // fire concurrent confirmations at different coordinates; every
        // request must succeed or fail cleanly (409), never 500, and the
        // persisted location must be exactly one of the submitted pairs
        double[][] coords = {{12.91, 77.61}, {12.92, 77.62}, {12.93, 77.63}, {12.94, 77.64}};
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        List<Future<Integer>> futures = new ArrayList<>();
        for (double[] c : coords) {
            futures.add(pool.submit((Callable<Integer>) () -> {
                ready.countDown();
                ready.await(10, TimeUnit.SECONDS);
                try {
                    var res = mvc.perform(put("/api/v1/admin/stores/" + storeId + "/location")
                                    .header(H, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"latitude\":" + c[0] + ",\"longitude\":" + c[1] + "}"))
                            .andReturn();
                    return res.getResponse().getStatus();
                } catch (Exception e) {
                    return -1;
                }
            }));
        }
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : futures) statuses.add(f.get(30, TimeUnit.SECONDS));
        pool.shutdown();

        assertThat(statuses).allMatch(s -> s == 200 || s == 409);
        assertThat(statuses).contains(200);

        Store saved = storeRepository.findById(storeId).orElseThrow();
        assertThat(saved.isLocationConfirmed()).isTrue();
        boolean matchesOne = false;
        for (double[] c : coords) {
            if (saved.getLatitude().compareTo(BigDecimal.valueOf(c[0])) == 0
                    && saved.getLongitude().compareTo(BigDecimal.valueOf(c[1])) == 0) {
                matchesOne = true;
            }
        }
        assertThat(matchesOne).as("persisted coords are one submitted pair, never torn").isTrue();
    }

    // ---------- per-outlet independence ----------

    @Test
    void confirmLocation_multipleOutlets_keepIndependentCoordinates() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long a = createStore(admin, "MI-A-" + counter, null);
        long b = createStore(admin, "MI-B-" + counter, null);

        confirm(admin, a, "12.9116", "77.6474");
        confirm(admin, b, "12.9352", "77.7050");

        Store sa = storeRepository.findById(a).orElseThrow();
        Store sb = storeRepository.findById(b).orElseThrow();
        assertThat(sa.getLatitude()).isEqualByComparingTo("12.9116");
        assertThat(sa.getLongitude()).isEqualByComparingTo("77.6474");
        assertThat(sb.getLatitude()).isEqualByComparingTo("12.9352");
        assertThat(sb.getLongitude()).isEqualByComparingTo("77.7050");
        assertThat(sa.isLocationConfirmed() && sb.isLocationConfirmed()).isTrue();

        // moving outlet A must not disturb outlet B
        confirm(admin, a, "13.0000", "78.0000");
        sa = storeRepository.findById(a).orElseThrow();
        sb = storeRepository.findById(b).orElseThrow();
        assertThat(sa.getLatitude()).isEqualByComparingTo("13.0000");
        assertThat(sb.getLatitude()).isEqualByComparingTo("12.9352");
    }
}
