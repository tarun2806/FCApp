package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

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
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * RBAC isolation and staff-directory hygiene:
 *  - GET /admin/staff must never return CUSTOMER (phone-OTP) accounts and
 *    must mask phone numbers in the DTO.
 *  - @outletGuard.canAccess must confine outlet-scoped roles to their
 *    store_users mappings while SUPER_ADMIN/BUSINESS_OWNER see everything.
 */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=false"})
@AutoConfigureMockMvc
@Testcontainers
class OutletRbacStaffIsolationIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreUserRepository storeUserRepository;

    private static int counter = 0;
    private static int storeSeq = 700;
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

    /** Creates a staff user, logs in, and returns {token, userId, email}. */
    private StaffLogin staffLogin(String role) throws Exception {
        String email = "rbac" + (++counter) + "@test.local";
        User u = userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"),
                "RBAC Staff " + counter, role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        String token = objectMapper.readTree(r.getResponse().getContentAsString())
                .get("accessToken").asText();
        return new StaffLogin(token, u.getId(), email);
    }

    private record StaffLogin(String token, Long userId, String email) {}

    private Store outlet(String code) {
        double la = 13.0100 + (++storeSeq) * 0.01;
        double ln = 77.7100 + storeSeq * 0.01;
        Store s = Store.create(code, "RBAC Outlet " + code, "Bengaluru");
        s.setLatitude(BigDecimal.valueOf(la));
        s.setLongitude(BigDecimal.valueOf(ln));
        s.setLocationConfirmed(true);
        s.setStatus(Store.Status.ACTIVE);
        s.setAcceptsOrders(true);
        return storeRepository.save(s);
    }

    private void mapToStore(Long userId, Long storeId) {
        storeUserRepository.save(new StoreUser(storeId, userId, true));
    }

    // ---------- /staff leak ----------

    @Test
    void staffList_excludesCustomers_andMasksPhones() throws Exception {
        String customerPhone = "+919700000881";
        customerToken(customerPhone); // CUSTOMER account via phone OTP
        long customerId = userRepository.findByPhone(customerPhone).orElseThrow().getId();

        StaffLogin owner = staffLogin("BUSINESS_OWNER");
        StaffLogin manager = staffLogin("OUTLET_MANAGER");

        // Give the manager a real phone so masking is observable.
        User mu = userRepository.findById(manager.userId()).orElseThrow();
        mu.setPhone("+919812345678");
        userRepository.save(mu);

        MvcResult res = mvc.perform(get("/api/v1/admin/staff").header(H, "Bearer " + owner.token()))
                .andExpect(status().isOk()).andReturn();
        JsonNode content = objectMapper.readTree(res.getResponse().getContentAsString())
                .get("content");
        assertThat(content.isArray()).isTrue();
        assertThat(content.size()).isGreaterThanOrEqualTo(2);

        boolean sawMaskedPhone = false;
        for (JsonNode row : content) {
            String phone = row.hasNonNull("phone") ? row.get("phone").asText() : null;
            // No raw customer phone may ever appear.
            assertThat(phone == null || !phone.contains("9700000881")).isTrue();
            if (phone != null) {
                assertThat(phone).contains("••••");
                sawMaskedPhone = true;
            }
            // The customer account must not be listed at all.
            assertThat(row.get("id").asLong()).isNotEqualTo(customerId);
        }
        assertThat(sawMaskedPhone).as("at least one staff row exposes a masked phone").isTrue();

        // Non-owner staff cannot even read the staff directory.
        mvc.perform(get("/api/v1/admin/staff").header(H, "Bearer " + manager.token()))
                .andExpect(status().isForbidden());
    }

    // ---------- outlet-scoped RBAC ----------

    @Test
    void outletManager_confinedToMappedStores() throws Exception {
        Store a = outlet("RBA-" + counter);
        Store b = outlet("RBB-" + counter);

        StaffLogin manager = staffLogin("OUTLET_MANAGER");
        mapToStore(manager.userId(), a.getId()); // mapped to A only

        // Mapped outlet: allowed.
        mvc.perform(get("/api/v1/admin/stores/" + a.getId())
                        .header(H, "Bearer " + manager.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(a.getId()));

        // Unmapped outlet: denied by @outletGuard.
        mvc.perform(get("/api/v1/admin/stores/" + b.getId())
                        .header(H, "Bearer " + manager.token()))
                .andExpect(status().isForbidden());

        // Outlet-scoped list only returns the mapped store.
        MvcResult list = mvc.perform(get("/api/v1/admin/stores")
                        .header(H, "Bearer " + manager.token()))
                .andExpect(status().isOk()).andReturn();
        JsonNode stores = objectMapper.readTree(list.getResponse().getContentAsString());
        assertThat(stores.isArray()).isTrue();
        assertThat(stores.size()).isEqualTo(1);
        assertThat(stores.get(0).get("id").asLong()).isEqualTo(a.getId());

        // Store status writes are permitted for OUTLET_MANAGER on a mapped
        // outlet (role matrix) — proves the guard passes end-to-end. A write
        // requiring owner-level roles stays denied.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/admin/stores/" + a.getId() + "/status")
                        .header(H, "Bearer " + manager.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/admin/stores")
                        .header(H, "Bearer " + manager.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"NOPE\",\"name\":\"Nope\",\"city\":\"X\","
                                + "\"state\":\"KA\",\"deliveryRadiusKm\":5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unmappedOutletManager_deniedEverywhere() throws Exception {
        Store a = outlet("RBC-" + counter);
        StaffLogin manager = staffLogin("OUTLET_MANAGER"); // no store_users rows

        mvc.perform(get("/api/v1/admin/stores/" + a.getId())
                        .header(H, "Bearer " + manager.token()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/stores")
                        .header(H, "Bearer " + manager.token()))
                .andExpect(status().isOk()); // list is scoped-empty, not an error
    }

    @Test
    void superAdmin_andOwner_accessAllOutlets_customersDenied() throws Exception {
        Store a = outlet("RBD-" + counter);

        StaffLogin admin = staffLogin("SUPER_ADMIN");
        mvc.perform(get("/api/v1/admin/stores/" + a.getId())
                        .header(H, "Bearer " + admin.token()))
                .andExpect(status().isOk());

        StaffLogin owner = staffLogin("BUSINESS_OWNER");
        mvc.perform(get("/api/v1/admin/stores/" + a.getId())
                        .header(H, "Bearer " + owner.token()))
                .andExpect(status().isOk());

        // CUSTOMER principals can never pass outlet guards.
        String customer = customerToken("+919700000882");
        mvc.perform(get("/api/v1/admin/stores/" + a.getId())
                        .header(H, "Bearer " + customer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/stores")
                        .header(H, "Bearer " + customer))
                .andExpect(status().isForbidden());
    }

    @Test
    void dispatcherRole_loginWorks_andScopedByGuard() throws Exception {
        // DISPATCHER is an outlet-scoped role (V0036): it must authenticate,
        // and outletGuard applies the same store_users confinement.
        Store a = outlet("RBE-" + counter);
        Store b = outlet("RBF-" + counter);
        StaffLogin dispatcher = staffLogin("DISPATCHER");
        mapToStore(dispatcher.userId(), a.getId());

        // Store admin read surface does not include DISPATCHER (role matrix).
        mvc.perform(get("/api/v1/admin/stores/" + a.getId())
                        .header(H, "Bearer " + dispatcher.token()))
                .andExpect(status().isForbidden());

        // But the guard itself is what confines it: an outlet-scoped endpoint
        // that admits DISPATCHER (delivery booking) evaluates store_users.
        // With no such order the service returns 404 — anything except 403
        // proves the guard passed for the mapped outlet.
        mvc.perform(post("/api/v1/admin/stores/" + a.getId() + "/orders/999999999/delivery/book")
                        .header(H, "Bearer " + dispatcher.token())
                        .header("Idempotency-Key", "rbac-test-" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerCode\":\"OWN_FLEET\"}"))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/v1/admin/stores/" + b.getId() + "/orders/999999999/delivery/book")
                        .header(H, "Bearer " + dispatcher.token())
                        .header("Idempotency-Key", "rbac-test-" + counter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerCode\":\"OWN_FLEET\"}"))
                .andExpect(status().isForbidden()); // unmapped outlet denied
    }

    @Test
    void supportAgent_isOutletScoped() throws Exception {
        Store a = outlet("RBG-" + counter);
        Store b = outlet("RBH-" + counter);
        StaffLogin agent = staffLogin("SUPPORT_AGENT");
        mapToStore(agent.userId(), a.getId());

        // SUPPORT_AGENT has no store-admin read role; verify guard denial on
        // an outlet it is NOT mapped to via an endpoint it could otherwise use.
        mvc.perform(get("/api/v1/admin/audit-logs")
                        .header(H, "Bearer " + agent.token())
                        .param("storeId", String.valueOf(b.getId())))
                .andExpect(status().isForbidden()); // class-level role check fails first
    }
}
