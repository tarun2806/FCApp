package com.farmers2customers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.common.security.JwtTokenProvider;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.ObjectMapper;

/**
 * Integration security tests for {@code /api/v1/admin/mcp}:
 * anonymous 401, customer 403, role matrix, and cross-outlet isolation.
 */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class McpSecurityIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    private static int counter = 0;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtTokenProvider jwtProvider;
    @Autowired private StoreUserRepository storeUserRepository;

    private String loginStaff(String role, List<Long> storeIds) throws Exception {
        String email = "mcpsec" + (++counter) + "@test.local";
        var user = userAccountService.createStaffUser(
                email, passwordEncoder.encode("Passw0rd!"), "McpSec " + counter, role);
        if (storeIds != null) {
            for (Long sid : storeIds) {
                storeUserRepository.save(new StoreUser(sid, user.getId(), true));
            }
        }
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String mcpCall(String toolName, String argsJson) {
        return "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\","
                + "\"params\":{\"name\":\"" + toolName + "\",\"arguments\":" + argsJson + "}}";
    }

    @Test
    void anonymous_andCustomer_areDenied() throws Exception {
        String body = mcpCall("f2c_business_overview", "{}");
        mvc.perform(post("/api/v1/admin/mcp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        String customerToken = jwtProvider.issueAccessToken(99999L, "CUSTOMER", Set.of("CUSTOMER"));
        mvc.perform(post("/api/v1/admin/mcp")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffRoles_andCrossOutletScope_areEnforcedOverHttp() throws Exception {
        String dispatcherToken = loginStaff("DISPATCHER", List.of(1L));
        mvc.perform(post("/api/v1/admin/mcp")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mcpCall("f2c_business_overview", "{}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(true));

        mvc.perform(post("/api/v1/admin/mcp")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mcpCall("f2c_list_orders", "{}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(true));

        String managerStore1Token = loginStaff("OUTLET_MANAGER", List.of(1L));
        mvc.perform(post("/api/v1/admin/mcp")
                        .header("Authorization", "Bearer " + managerStore1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mcpCall("f2c_list_orders", "{\"storeId\":2}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(true));

        mvc.perform(post("/api/v1/admin/mcp")
                        .header("Authorization", "Bearer " + managerStore1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mcpCall("f2c_business_overview", "{\"storeId\":1}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(false))
                .andExpect(jsonPath("$.error").doesNotExist());
    }
}
