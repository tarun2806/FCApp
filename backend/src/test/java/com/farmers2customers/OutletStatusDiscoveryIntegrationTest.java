package com.farmers2customers;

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
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.LoggingOtpSender;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.ObjectMapper;

/** INACTIVE outlet status + coordinate/pincode discovery fallback. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class OutletStatusDiscoveryIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    private static final String H = "Authorization";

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
        String email = "tr2staff" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Staff " + counter, role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long createStore(String adminToken, String code, String coords) throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + code + " Outlet\",\"city\":\"Bengaluru\","
                + "\"state\":\"Karnataka\",\"deliveryRadiusKm\":5.0" + (coords != null ? "," + coords : "") + "}";
        MvcResult r = mvc.perform(post("/api/v1/admin/stores").header(H, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private ResultActions setStoreStatus(String token, long storeId, String statusJson) throws Exception {
        return mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(statusJson))
                .andExpect(status().isOk());
    }

    private void activateStore(String token, long storeId) throws Exception {
        setStoreStatus(token, storeId, "{\"status\":\"ACTIVE\",\"acceptingOrders\":true}");
    }

    /** Map-picker confirmation — radius/coordinate coverage requires it. */
    private void confirmLocation(String token, long storeId, double lat, double lng) throws Exception {
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/location").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":" + lat + ",\"longitude\":" + lng + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationConfirmed").value(true));
    }

    private void addServiceArea(String token, long storeId, String body) throws Exception {
        mvc.perform(post("/api/v1/admin/stores/" + storeId + "/service-areas")
                        .header(H, "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
    }

    private long createAddress(String customerToken, String pincode, String coords) throws Exception {
        String body = "{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"9700009200\","
                + "\"line1\":\"1 St\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                + "\"pincode\":\"" + pincode + "\"" + (coords != null ? "," + coords : "") + "}";
        MvcResult r = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private ResultActions discoverByAddress(String customerToken, long addressId) throws Exception {
        return mvc.perform(post("/api/v1/store-discovery").header(H, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
    }

    // ---------- fix 1: INACTIVE outlet status ----------

    @Test
    void outletStatus_inactiveAccepted_excludedFromDiscovery_reactivatable() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "IN-" + counter,
                "\"latitude\":12.9352,\"longitude\":77.6245");
        confirmLocation(admin, storeId, 12.9352, 77.6245);
        activateStore(admin, storeId);

        // INACTIVE is now a valid status (previously 400 "Invalid status")
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        // inactive outlet is not discoverable by coordinates
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9352,\"longitude\":77.6245}"))
                .andExpect(jsonPath("$.outlets[?(@.storeId == " + storeId + ")]").isEmpty());

        // reactivation restores discovery
        activateStore(admin, storeId);
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9352,\"longitude\":77.6245}"))
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.outlets[?(@.storeId == " + storeId + ")]").isNotEmpty());
    }

    @Test
    void outletStatus_existingValues_stillWork() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long storeId = createStore(admin, "ST-" + counter, null);
        for (String st : new String[]{"PAUSED", "CLOSED", "DRAFT", "ACTIVE"}) {
            setStoreStatus(admin, storeId, "{\"status\":\"" + st + "\"}");
        }
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/status").header(H, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"BOGUS\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- fix 2: coordinate address + pincode service-area fallback ----------

    @Test
    void discovery_addressWithCoords_pincodeServiceAreaFallback() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        String customer = customerToken("+919700008001");

        // Outlet WITHOUT coordinates, serving pincode 560701 via service area
        long noCoordStore = createStore(admin, "NC-" + counter, null);
        activateStore(admin, noCoordStore);
        addServiceArea(admin, noCoordStore, "{\"pincode\":\"560701\"}");

        // Address WITH coordinates far outside any outlet radius, pincode 560701.
        // Previously the coordinate path dropped the pincode -> not serviceable.
        long addrMatch = createAddress(customer, "560701",
                "\"latitude\":28.6139,\"longitude\":77.2090");
        discoverByAddress(customer, addrMatch)
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.outlets[0].storeId").value(noCoordStore))
                .andExpect(jsonPath("$.outlets[0].reasons[?(@ == 'Service area covers pincode 560701')]")
                        .isNotEmpty());

        // Same coordinates, non-matching pincode -> still not serviceable
        long addrMiss = createAddress(customer, "560702",
                "\"latitude\":28.6139,\"longitude\":77.2090");
        discoverByAddress(customer, addrMiss)
                .andExpect(jsonPath("$.serviceable").value(false));

        // Outlet WITH coordinates: customer coords inside radius win via coord match
        long coordStore = createStore(admin, "CS-" + counter,
                "\"latitude\":12.9352,\"longitude\":77.6245");
        confirmLocation(admin, coordStore, 12.9352, 77.6245);
        activateStore(admin, coordStore);
        long addrNear = createAddress(customer, "560702",
                "\"latitude\":12.9360,\"longitude\":77.6250");
        discoverByAddress(customer, addrNear)
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.outlets[?(@.storeId == " + coordStore + ")]").isNotEmpty());

        // Customer coords OUTSIDE coordStore radius but pincode matches its
        // declared service area -> service-area exception applies
        addServiceArea(admin, coordStore, "{\"pincode\":\"560703\"}");
        long addrFarMatch = createAddress(customer, "560703",
                "\"latitude\":28.6139,\"longitude\":77.2090");
        discoverByAddress(customer, addrFarMatch)
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.outlets[?(@.storeId == " + coordStore + ")]").isNotEmpty());

        // Far coords + unmatched pincode -> neither outlet eligible
        long addrFarMiss = createAddress(customer, "560704",
                "\"latitude\":28.6139,\"longitude\":77.2090");
        discoverByAddress(customer, addrFarMiss)
                .andExpect(jsonPath("$.serviceable").value(false));
    }

    @Test
    void discovery_savedAddress_withoutCoords_unchanged() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        String customer = customerToken("+919700008002");

        long storeId = createStore(admin, "PC-" + counter, null);
        activateStore(admin, storeId);
        addServiceArea(admin, storeId, "{\"pincode\":\"560801\"}");

        long addr = createAddress(customer, "560801", null);
        discoverByAddress(customer, addr)
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.outlets[0].storeId").value(storeId));
    }

    // ---------- structured status / reason codes for the customer UI ----------

    @Test
    void discovery_reportsStructuredStatusAndReasonCodes() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        // Unique coordinates — other tests in this class leave ACTIVE
        // outlets at 12.9352,77.6245 which would mask the offline state.
        long storeId = createStore(admin, "ST-" + counter,
                "\"latitude\":13.0100,\"longitude\":77.5500");
        confirmLocation(admin, storeId, 13.0100, 77.5500);
        activateStore(admin, storeId);

        String inside = "{\"latitude\":13.0100,\"longitude\":77.5500}";
        String outside = "{\"latitude\":12.0000,\"longitude\":78.0000}";

        // DELIVERABLE — eligible outlet serves the point
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content(inside))
                .andExpect(jsonPath("$.serviceable").value(true))
                .andExpect(jsonPath("$.status").value("DELIVERABLE"));

        // STORE_OFFLINE — coverage matches but the outlet stopped taking orders
        setStoreStatus(admin, storeId,
                "{\"status\":\"ACTIVE\",\"acceptingOrders\":false,\"offlineReason\":\"Kitchen closed\"}");
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content(inside))
                .andExpect(jsonPath("$.serviceable").value(false))
                .andExpect(jsonPath("$.status").value("STORE_OFFLINE"))
                .andExpect(jsonPath("$.statusReason").value("OUTLET_NOT_ACCEPTING_ORDERS"))
                .andExpect(jsonPath("$.unavailableOutlets[0].reasonCode")
                        .value("OUTLET_NOT_ACCEPTING_ORDERS"))
                .andExpect(jsonPath("$.unavailableOutlets[0].reason").value(
                        org.hamcrest.Matchers.containsString("Kitchen closed")));

        // INACTIVE status maps to its own reason code
        setStoreStatus(admin, storeId, "{\"status\":\"INACTIVE\"}");
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content(inside))
                .andExpect(jsonPath("$.status").value("STORE_OFFLINE"))
                .andExpect(jsonPath("$.statusReason").value("OUTLET_INACTIVE"));

        // NOT_DELIVERABLE — no outlet covers the point at all
        activateStore(admin, storeId);
        mvc.perform(post("/api/v1/store-discovery").contentType(MediaType.APPLICATION_JSON)
                        .content(outside))
                .andExpect(jsonPath("$.serviceable").value(false))
                .andExpect(jsonPath("$.status").value("NOT_DELIVERABLE"))
                .andExpect(jsonPath("$.statusReason").value("NO_COVERAGE"));
    }
}
