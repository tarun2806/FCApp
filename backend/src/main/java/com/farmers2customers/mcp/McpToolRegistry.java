package com.farmers2customers.mcp;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.farmers2customers.analytics.service.AnalyticsService;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.service.CatalogAdminService;
import com.farmers2customers.common.audit.AuditLogMapper;
import com.farmers2customers.common.audit.AuditLogRepository;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.service.AdminOrderService;
import com.farmers2customers.store.service.OutletScopeService;
import com.farmers2customers.store.service.StoreManagementService;
import com.farmers2customers.support.service.TicketService;

/**
 * Authorized MCP tool and resource registry backed by existing Spring business
 * services. Every call runs under the caller's {@link AppUserPrincipal},
 * enforces role + {@link OutletScopeService} checks, requires explicit
 * confirmation for write tools, and records forensic audit entries.
 */
@Component
public class McpToolRegistry {

    public record ToolDef(String name, String description, Map<String, Object> inputSchema, boolean readOnly) {}

    private static final Set<String> OVERVIEW_ROLES = Set.of(
            "SUPER_ADMIN", "BUSINESS_OWNER", "OUTLET_MANAGER", "FINANCE_STAFF");
    private static final Set<String> OUTLET_LIST_ROLES = Set.of(
            "SUPER_ADMIN", "BUSINESS_OWNER", "OUTLET_MANAGER", "ORDER_STAFF", "INVENTORY_STAFF", "FINANCE_STAFF");
    private static final Set<String> CATALOG_READ_ROLES = Set.of(
            "SUPER_ADMIN", "BUSINESS_OWNER", "OUTLET_MANAGER", "INVENTORY_STAFF");
    private static final Set<String> ORDER_READ_ROLES = Set.of(
            "SUPER_ADMIN", "BUSINESS_OWNER", "OUTLET_MANAGER", "ORDER_STAFF");
    private static final Set<String> ORDER_WRITE_ROLES = Set.of(
            "SUPER_ADMIN", "BUSINESS_OWNER", "OUTLET_MANAGER", "ORDER_STAFF");
    private static final Set<String> SUPPORT_ROLES = Set.of(
            "SUPER_ADMIN", "BUSINESS_OWNER", "OUTLET_MANAGER", "ORDER_STAFF", "SUPPORT_STAFF", "SUPPORT_AGENT");
    private static final Set<String> AUDIT_ROLES = Set.of(
            "SUPER_ADMIN", "BUSINESS_OWNER", "OUTLET_MANAGER");

    private final AnalyticsService analyticsService;
    private final StoreManagementService storeService;
    private final OutletScopeService outletScope;
    private final ProductRepository productRepository;
    private final CatalogAdminService catalogAdmin;
    private final AdminOrderService adminOrderService;
    private final TicketService ticketService;
    private final AuditLogRepository auditLogRepository;
    private final AuditLogMapper auditLogMapper;
    private final AuditService auditService;
    private final McpApprovalService approvalService;

    public McpToolRegistry(AnalyticsService analyticsService,
                           StoreManagementService storeService,
                           OutletScopeService outletScope,
                           ProductRepository productRepository,
                           CatalogAdminService catalogAdmin,
                           AdminOrderService adminOrderService,
                           TicketService ticketService,
                           AuditLogRepository auditLogRepository,
                           AuditLogMapper auditLogMapper,
                           AuditService auditService,
                           McpApprovalService approvalService) {
        this.analyticsService = analyticsService;
        this.storeService = storeService;
        this.outletScope = outletScope;
        this.productRepository = productRepository;
        this.catalogAdmin = catalogAdmin;
        this.adminOrderService = adminOrderService;
        this.ticketService = ticketService;
        this.auditLogRepository = auditLogRepository;
        this.auditLogMapper = auditLogMapper;
        this.auditService = auditService;
        this.approvalService = approvalService;
    }

    public List<ToolDef> listTools() {
        return List.of(
                new ToolDef(
                        "f2c_business_overview",
                        "Read-only 30-day sales, order funnel, inventory summary, and accessible outlets.",
                        schema(Map.of(
                                "storeId", Map.of("type", "integer", "description", "Optional outlet ID")),
                                List.of()),
                        true),
                new ToolDef(
                        "f2c_list_outlets",
                        "List outlets accessible to the authenticated staff member.",
                        schema(Map.of(), List.of()),
                        true),
                new ToolDef(
                        "f2c_list_products",
                        "Search catalogue products by keyword or category.",
                        schema(Map.of(
                                "q", Map.of("type", "string", "description", "Search query"),
                                "categoryId", Map.of("type", "integer", "description", "Category ID"),
                                "page", Map.of("type", "integer", "default", 0),
                                "size", Map.of("type", "integer", "default", 20)),
                                List.of()),
                        true),
                new ToolDef(
                        "f2c_list_categories",
                        "List product categories.",
                        schema(Map.of(
                                "all", Map.of("type", "boolean", "default", false)),
                                List.of()),
                        true),
                new ToolDef(
                        "f2c_list_orders",
                        "List outlet orders for a specific storeId.",
                        schema(Map.of(
                                "storeId", Map.of("type", "integer", "description", "Outlet ID"),
                                "status", Map.of("type", "string", "description", "Optional order status"),
                                "q", Map.of("type", "string", "description", "Search order number/customer"),
                                "page", Map.of("type", "integer", "default", 0),
                                "size", Map.of("type", "integer", "default", 20)),
                                List.of("storeId")),
                        true),
                new ToolDef(
                        "f2c_list_support_tickets",
                        "List support tickets visible to the authenticated staff member.",
                        schema(Map.of(
                                "status", Map.of("type", "string"),
                                "storeId", Map.of("type", "integer"),
                                "page", Map.of("type", "integer", "default", 0),
                                "size", Map.of("type", "integer", "default", 20)),
                                List.of()),
                        true),
                new ToolDef(
                        "f2c_list_audit_logs",
                        "Search administrative audit logs (outlet-scoped for OUTLET_MANAGER).",
                        schema(Map.of(
                                "storeId", Map.of("type", "integer"),
                                "entityType", Map.of("type", "string"),
                                "page", Map.of("type", "integer", "default", 0),
                                "size", Map.of("type", "integer", "default", 20)),
                                List.of()),
                        true),
                new ToolDef(
                        "f2c_reply_support_ticket",
                        "GATED WRITE: Send a staff reply to a support ticket. Requires confirmed=true and single-use human approvalToken.",
                        schema(Map.of(
                                "ticketId", Map.of("type", "integer", "minimum", 1),
                                "body", Map.of("type", "string", "minLength", 1, "maxLength", 4000),
                                "confirmed", Map.of("type", "boolean", "description", "Must be true to execute"),
                                "approvalToken", Map.of("type", "string", "description", "Single-use human approval token from POST /admin/mcp/approvals")),
                                List.of("ticketId", "body", "confirmed", "approvalToken")),
                        false),
                new ToolDef(
                        "f2c_update_order_status",
                        "GATED WRITE: Transition an outlet order status. Requires confirmed=true and single-use human approvalToken.",
                        schema(Map.of(
                                "storeId", Map.of("type", "integer", "minimum", 1),
                                "orderId", Map.of("type", "integer", "minimum", 1),
                                "toStatus", Map.of("type", "string", "maxLength", 40),
                                "note", Map.of("type", "string", "maxLength", 255),
                                "confirmed", Map.of("type", "boolean", "description", "Must be true to execute"),
                                "approvalToken", Map.of("type", "string", "description", "Single-use human approval token from POST /admin/mcp/approvals")),
                                List.of("storeId", "orderId", "toStatus", "confirmed", "approvalToken")),
                        false)
        );
    }

    public List<Map<String, Object>> listResources() {
        return List.of(
                Map.of(
                        "uri", "f2c://outlets",
                        "name", "Accessible Outlets",
                        "description", "Outlets scoped to the current staff principal",
                        "mimeType", "application/json"),
                Map.of(
                        "uri", "f2c://overview",
                        "name", "Business Overview",
                        "description", "30-day sales, order funnel, and inventory summary",
                        "mimeType", "application/json")
        );
    }

    public List<ToolDef> listToolsFor(AppUserPrincipal principal) {
        return listTools().stream()
                .filter(t -> hasAnyRole(principal, allowedRolesForTool(t.name())))
                .toList();
    }

    public List<Map<String, Object>> listResourcesFor(AppUserPrincipal principal) {
        return listResources().stream()
                .filter(r -> {
                    String uri = String.valueOf(r.get("uri"));
                    return hasAnyRole(principal, "f2c://overview".equals(uri) ? OVERVIEW_ROLES : OUTLET_LIST_ROLES);
                })
                .toList();
    }

    private static Set<String> allowedRolesForTool(String name) {
        return switch (name) {
            case "f2c_business_overview" -> OVERVIEW_ROLES;
            case "f2c_list_outlets" -> OUTLET_LIST_ROLES;
            case "f2c_list_products", "f2c_list_categories" -> CATALOG_READ_ROLES;
            case "f2c_list_orders" -> ORDER_READ_ROLES;
            case "f2c_update_order_status" -> ORDER_WRITE_ROLES;
            case "f2c_list_support_tickets", "f2c_reply_support_ticket" -> SUPPORT_ROLES;
            case "f2c_list_audit_logs" -> AUDIT_ROLES;
            default -> Set.of();
        };
    }

    public Object readResource(AppUserPrincipal principal, String uri) {
        return switch (uri) {
            case "f2c://outlets" -> listOutlets(principal);
            case "f2c://overview" -> businessOverview(principal, null);
            default -> throw ApiException.notFound(ErrorCode.NOT_FOUND, "Unknown MCP resource: " + uri);
        };
    }

    public Object executeTool(AppUserPrincipal principal, String name, Map<String, Object> args) {
        Map<String, Object> safeArgs = args == null ? Map.of() : args;
        return switch (name) {
            case "f2c_business_overview" -> businessOverview(principal, optLong(safeArgs, "storeId"));
            case "f2c_list_outlets" -> listOutlets(principal);
            case "f2c_list_products" -> {
                requireAnyRole(principal, CATALOG_READ_ROLES);
                String q = optString(safeArgs, "q", 120);
                Long categoryId = optPositiveLong(safeArgs, "categoryId");
                yield productRepository.search(categoryId, q, pageable(safeArgs));
            }
            case "f2c_list_categories" -> {
                requireAnyRole(principal, CATALOG_READ_ROLES);
                boolean all = Boolean.TRUE.equals(safeArgs.get("all"));
                yield catalogAdmin.categoryTree(all);
            }
            case "f2c_list_orders" -> {
                requireAnyRole(principal, ORDER_READ_ROLES);
                Long storeId = reqPositiveLong(safeArgs, "storeId");
                requireOutletAccess(principal, storeId);
                yield adminOrderService.queue(
                        storeId,
                        optString(safeArgs, "status", 40),
                        null,
                        null,
                        optString(safeArgs, "q", 120),
                        null,
                        pageable(safeArgs));
            }
            case "f2c_list_support_tickets" -> {
                requireAnyRole(principal, SUPPORT_ROLES);
                Long storeId = optPositiveLong(safeArgs, "storeId");
                if (storeId != null) {
                    requireOutletAccess(principal, storeId);
                }
                yield ticketService.staffQueue(
                        principal,
                        optString(safeArgs, "status", 40),
                        null,
                        null,
                        storeId,
                        null,
                        false,
                        null,
                        pageable(safeArgs));
            }
            case "f2c_list_audit_logs" -> {
                requireAnyRole(principal, AUDIT_ROLES);
                Long storeId = optPositiveLong(safeArgs, "storeId");
                if (!OutletScopeService.isAllOutlet(principal.roles())) {
                    if (storeId == null) {
                        throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                                "storeId is required for outlet-scoped roles");
                    }
                    requireOutletAccess(principal, storeId);
                }
                yield auditLogMapper.toPage(auditLogRepository.search(
                        optString(safeArgs, "entityType", 64), null, storeId, null, pageable(safeArgs)));
            }
            case "f2c_reply_support_ticket" -> {
                requireAnyRole(principal, SUPPORT_ROLES);
                requireConfirmed(safeArgs, "f2c_reply_support_ticket");
                Long ticketId = reqPositiveLong(safeArgs, "ticketId");
                String body = reqString(safeArgs, "body", 4000);
                approvalService.consume(principal, "f2c_reply_support_ticket", safeArgs,
                        optString(safeArgs, "approvalToken"));
                var msg = ticketService.staffReply(principal, ticketId, body, null, null, null);
                auditService.record(new AuditService.AuditEntry(
                        principal.userId(), "STAFF", "MCP_SUPPORT_REPLY", "support_ticket",
                        String.valueOf(ticketId), null, null, null,
                        "{\"messageId\":" + msg.id() + "}"));
                yield msg;
            }
            case "f2c_update_order_status" -> {
                requireAnyRole(principal, ORDER_WRITE_ROLES);
                requireConfirmed(safeArgs, "f2c_update_order_status");
                Long storeId = reqPositiveLong(safeArgs, "storeId");
                Long orderId = reqPositiveLong(safeArgs, "orderId");
                String toStatus = reqString(safeArgs, "toStatus", 40);
                String note = optString(safeArgs, "note", 255);
                requireOutletAccess(principal, storeId);
                approvalService.consume(principal, "f2c_update_order_status", safeArgs,
                        optString(safeArgs, "approvalToken"));
                var updated = adminOrderService.transition(storeId, orderId, toStatus, note, principal.userId());
                String sanitizedStatus = toStatus.replace("\\", "\\\\").replace("\"", "\\\"");
                auditService.record(new AuditService.AuditEntry(
                        principal.userId(), "STAFF", "MCP_ORDER_STATUS_UPDATED", "order",
                        String.valueOf(orderId), storeId, null, null,
                        "{\"toStatus\":\"" + sanitizedStatus + "\"}"));
                yield updated;
            }
            default -> throw ApiException.notFound(ErrorCode.NOT_FOUND, "Unknown MCP tool: " + name);
        };
    }

    private Map<String, Object> businessOverview(AppUserPrincipal principal, Long storeId) {
        requireAnyRole(principal, OVERVIEW_ROLES);
        if (storeId != null) {
            if (storeId <= 0) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "storeId must be positive");
            }
            if (!principal.roles().contains("FINANCE_STAFF")) {
                requireOutletAccess(principal, storeId);
            }
        }
        LocalDate to = LocalDate.now();
        LocalDate from = to.minusDays(30);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", from.toString());
        out.put("to", to.toString());
        out.put("outlets", storeService.listForStaff(
                outletScope.storeIdsForUser(principal.userId(), principal.roles()),
                OutletScopeService.isAllOutlet(principal.roles()) || principal.roles().contains("FINANCE_STAFF")));
        out.put("sales", analyticsService.sales(principal.userId(), principal.roles(), storeId, from, to));
        out.put("orders", analyticsService.orders(principal.userId(), principal.roles(), storeId, from, to));
        out.put("inventory", analyticsService.inventory(principal.userId(), principal.roles(), storeId));
        return out;
    }

    private Object listOutlets(AppUserPrincipal principal) {
        requireAnyRole(principal, OUTLET_LIST_ROLES);
        boolean all = OutletScopeService.isAllOutlet(principal.roles()) || principal.roles().contains("FINANCE_STAFF");
        return storeService.listForStaff(outletScope.storeIdsForUser(principal.userId(), principal.roles()), all);
    }

    private static boolean hasAnyRole(AppUserPrincipal principal, Set<String> allowed) {
        return principal != null
                && !"CUSTOMER".equalsIgnoreCase(principal.userType())
                && principal.roles().stream().anyMatch(allowed::contains);
    }

    public void requireRoleForTool(AppUserPrincipal principal, String toolName) {
        Set<String> allowed = allowedRolesForTool(toolName == null ? "" : toolName);
        if (allowed.isEmpty()) {
            throw ApiException.notFound(ErrorCode.NOT_FOUND, "Unknown MCP tool: " + toolName);
        }
        requireAnyRole(principal, allowed);
    }

    private void requireAnyRole(AppUserPrincipal principal, Set<String> allowed) {
        if (!hasAnyRole(principal, allowed)) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "Insufficient role for MCP tool");
        }
    }

    private void requireOutletAccess(AppUserPrincipal principal, Long storeId) {
        if (!outletScope.hasAccess(principal.userId(), principal.roles(), storeId)) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "No access to outlet " + storeId);
        }
    }

    private static void requireConfirmed(Map<String, Object> args, String toolName) {
        if (!Boolean.TRUE.equals(args.get("confirmed"))) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Tool " + toolName + " is a write action and requires confirmed=true");
        }
    }

    private static PageRequest pageable(Map<String, Object> args) {
        int page = optInt(args, "page", 0);
        int size = Math.min(Math.max(optInt(args, "size", 20), 1), 100);
        return PageRequest.of(Math.max(page, 0), size);
    }

    private static int optInt(Map<String, Object> args, String key, int fallback) {
        Object v = args.get(key);
        if (v instanceof Number n) return n.intValue();
        if (v instanceof String s && !s.isBlank()) {
            try { return Integer.parseInt(s.trim()); } catch (NumberFormatException ignored) {}
        }
        return fallback;
    }

    private static Long optLong(Map<String, Object> args, String key) {
        Object v = args.get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        if (v instanceof String s && !s.isBlank()) {
            try { return Long.valueOf(s.trim()); } catch (NumberFormatException e) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, key + " must be a valid integer");
            }
        }
        throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, key + " must be an integer");
    }

    private static Long reqLong(Map<String, Object> args, String key) {
        Long val = optLong(args, key);
        if (val == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, key + " is required");
        }
        return val;
    }

    private static Long optPositiveLong(Map<String, Object> args, String key) {
        Long val = optLong(args, key);
        if (val != null && val <= 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, key + " must be a positive integer");
        }
        return val;
    }

    private static Long reqPositiveLong(Map<String, Object> args, String key) {
        Long val = reqLong(args, key);
        if (val <= 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, key + " must be a positive integer");
        }
        return val;
    }

    private static String optString(Map<String, Object> args, String key) {
        Object v = args.get(key);
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static String optString(Map<String, Object> args, String key, int maxLen) {
        String s = optString(args, key);
        if (s != null && s.length() > maxLen) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    key + " must be at most " + maxLen + " characters");
        }
        return s;
    }

    private static String reqString(Map<String, Object> args, String key) {
        String s = optString(args, key);
        if (s == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, key + " is required");
        }
        return s;
    }

    private static String reqString(Map<String, Object> args, String key, int maxLen) {
        String s = optString(args, key, maxLen);
        if (s == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, key + " is required");
        }
        return s;
    }

    private static Map<String, Object> schema(Map<String, Object> properties, List<String> required) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("type", "object");
        s.put("properties", properties);
        s.put("required", required);
        return s;
    }
}
