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
    private final McpApprovalService approvalService;
    private final McpToolRegistry toolRegistry;

    public McpController(McpServerService mcpServerService,
                         McpApprovalService approvalService,
                         McpToolRegistry toolRegistry) {
        this.mcpServerService = mcpServerService;
        this.approvalService = approvalService;
        this.toolRegistry = toolRegistry;
    }

    @PostMapping
    public Map<String, Object> handle(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @RequestBody Map<String, Object> request) {
        return mcpServerService.handle(principal, request);
    }

    public record ApprovalRequest(String tool, Map<String, Object> arguments) {}

    /** Human-only endpoint to issue a single-use, argument-bound approval token for an MCP write tool. */
    @PostMapping("/approvals")
    public McpApprovalService.ApprovalIssued issueApproval(@AuthenticationPrincipal AppUserPrincipal principal,
                                                           @RequestBody ApprovalRequest req) {
        String tool = req == null ? null : req.tool();
        toolRegistry.requireRoleForTool(principal, tool);
        return approvalService.issue(principal, tool, req == null ? Map.of() : req.arguments());
    }
}
