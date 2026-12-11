package com.farmers2customers.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.dto.OrderSummaryDto;
import com.farmers2customers.order.service.AdminOrderService;
import com.farmers2customers.store.service.OutletScopeService;

import tools.jackson.databind.ObjectMapper;

class McpServerServiceTest {

    private boolean transitionCalled;
    private List<AuditService.AuditEntry> auditEntries;
    private McpServerService server;

    @BeforeEach
    void setUp() {
        transitionCalled = false;
        auditEntries = new ArrayList<>();

        OutletScopeService outletScope = new OutletScopeService(null, null) {
            @Override
            public boolean hasAccess(Long userId, Set<String> roles, Long storeId) {
                return Long.valueOf(1L).equals(storeId);
            }
        };

        AdminOrderService adminOrderService = new AdminOrderService(
                null, null, null, null, null, null, null, null, null) {
            @Override
            public OrderSummaryDto transition(Long storeId, Long orderId, String toStatus,
                                              String note, Long actorUserId) {
                transitionCalled = true;
                return null;
            }
        };

        AuditService auditService = new AuditService(null, null, null) {
            @Override
            public void record(AuditEntry entry) {
                auditEntries.add(entry);
            }
        };

        McpToolRegistry registry = new McpToolRegistry(
                null, null, outletScope, null, null,
                adminOrderService, null, null, null, auditService);
        server = new McpServerService(registry, new ObjectMapper());
    }

    @Test
    @SuppressWarnings("unchecked")
    void initializeAndListTools() {
        var staff = new AppUserPrincipal(1L, "STAFF", Set.of("SUPER_ADMIN"));
        Map<String, Object> init = server.handle(staff, Map.of(
                "jsonrpc", "2.0", "id", 1, "method", "initialize"));
        Map<String, Object> initResult = (Map<String, Object>) init.get("result");
        assertEquals("2025-03-26", initResult.get("protocolVersion"));

        Map<String, Object> listed = server.handle(staff, Map.of(
                "jsonrpc", "2.0", "id", 2, "method", "tools/list"));
        Map<String, Object> listResult = (Map<String, Object>) listed.get("result");
        List<Map<String, Object>> tools = (List<Map<String, Object>>) listResult.get("tools");
        assertEquals(9, tools.size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsUnauthorizedRoleAndUnmappedOutlet() {
        var finance = new AppUserPrincipal(2L, "STAFF", Set.of("FINANCE_STAFF"));
        Map<String, Object> roleDenied = server.handle(finance, Map.of(
                "jsonrpc", "2.0", "id", 3, "method", "tools/call",
                "params", Map.of("name", "f2c_list_orders", "arguments", Map.of("storeId", 1))));
        Map<String, Object> roleRes = (Map<String, Object>) roleDenied.get("result");
        assertTrue(Boolean.TRUE.equals(roleRes.get("isError")));

        var manager = new AppUserPrincipal(3L, "STAFF", Set.of("OUTLET_MANAGER"));
        Map<String, Object> outletDenied = server.handle(manager, Map.of(
                "jsonrpc", "2.0", "id", 4, "method", "tools/call",
                "params", Map.of("name", "f2c_list_orders", "arguments", Map.of("storeId", 99))));
        Map<String, Object> outletRes = (Map<String, Object>) outletDenied.get("result");
        assertTrue(Boolean.TRUE.equals(outletRes.get("isError")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void writeToolRequiresConfirmationAndAudits() {
        var manager = new AppUserPrincipal(4L, "STAFF", Set.of("OUTLET_MANAGER"));

        Map<String, Object> unconfirmed = server.handle(manager, Map.of(
                "jsonrpc", "2.0", "id", 5, "method", "tools/call",
                "params", Map.of("name", "f2c_update_order_status",
                        "arguments", Map.of("storeId", 1, "orderId", 10, "toStatus", "CONFIRMED"))));
        Map<String, Object> unconfirmedRes = (Map<String, Object>) unconfirmed.get("result");
        assertTrue(Boolean.TRUE.equals(unconfirmedRes.get("isError")));
        assertFalse(transitionCalled);

        Map<String, Object> confirmed = server.handle(manager, Map.of(
                "jsonrpc", "2.0", "id", 6, "method", "tools/call",
                "params", Map.of("name", "f2c_update_order_status",
                        "arguments", Map.of("storeId", 1, "orderId", 10, "toStatus", "CONFIRMED",
                                "note", "ok", "confirmed", true))));
        Map<String, Object> confirmedRes = (Map<String, Object>) confirmed.get("result");
        assertNotNull(confirmedRes);
        assertFalse(Boolean.TRUE.equals(confirmedRes.get("isError")));
        assertTrue(transitionCalled);
        assertEquals(1, auditEntries.size());
        assertEquals("MCP_ORDER_STATUS_UPDATED", auditEntries.get(0).action());
    }
}
