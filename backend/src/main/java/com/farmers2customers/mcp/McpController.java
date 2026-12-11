package com.farmers2customers.mcp;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;

/**
 * Staff-authenticated JSON-RPC 2.0 MCP endpoint over Streamable HTTP.
 * Protected by SecurityConfig (/api/v1/admin/**) and per-tool RBAC +
 * OutletScopeService inside {@link McpToolRegistry}.
 */
@RestController
@RequestMapping("/api/v1/admin/mcp")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF',"
        + "'INVENTORY_STAFF','SUPPORT_STAFF','FINANCE_STAFF','DISPATCHER','SUPPORT_AGENT')")
public class McpController {

    private final McpServerService mcpServerService;

    public McpController(McpServerService mcpServerService) {
        this.mcpServerService = mcpServerService;
    }

    @PostMapping
    public Map<String, Object> handle(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @RequestBody Map<String, Object> request) {
        return mcpServerService.handle(principal, request);
    }
}
