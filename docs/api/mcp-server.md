# Farmers2Customers Model Context Protocol (MCP) Server Specification

## 1. Overview & Architecture
The Farmers2Customers MCP server is implemented inside the Spring Boot backend (`com.farmers2customers.mcp`) and delegates exclusively to authorized Spring business services (`AnalyticsService`, `StoreManagementService`, `ProductRepository`, `CatalogAdminService`, `AdminOrderService`, `TicketService`, `AuditLogRepository`, `AuditService`). It never bypasses RBAC or executes unrestricted SQL.

- **Controller:** `backend/src/main/java/com/farmers2customers/mcp/McpController.java`
- **Protocol Dispatcher:** `backend/src/main/java/com/farmers2customers/mcp/McpServerService.java`
- **Tool & Resource Registry:** `backend/src/main/java/com/farmers2customers/mcp/McpToolRegistry.java`

## 2. Transport & Authentication
- **Transport:** JSON-RPC 2.0 over Streamable HTTP at `POST /api/v1/admin/mcp`.
- **Authentication:** Requires a valid staff RS256 Bearer JWT (`Authorization: Bearer <token>`). Customer tokens and unauthenticated requests are rejected by `SecurityConfig` (`/api/v1/admin/**`).
- **Authorization:** Every `tools/call` and `resources/read` invocation runs under the caller's `AppUserPrincipal`, enforcing per-tool role sets and `OutletScopeService.hasAccess(...)` for outlet-scoped roles (`OUTLET_MANAGER`, `ORDER_STAFF`, `INVENTORY_STAFF`, `SUPPORT_AGENT`, `DISPATCHER`).

## 3. Supported JSON-RPC Methods
- `initialize` — Returns `protocolVersion: "2025-03-26"`, `serverInfo`, and `tools` + `resources` capabilities.
- `notifications/initialized`, `ping` — Lifecycle and liveness acknowledgement.
- `tools/list` — Returns registered tool definitions with JSON Schema `inputSchema` and `readOnlyHint` annotations.
- `tools/call` — Validates arguments, enforces RBAC and confirmation gates, invokes the underlying service, and returns `content: [{ type: "text", text: "<json>" }]` with `isError: true|false`.
- `resources/list` / `resources/read` — Exposes read-only JSON resources `f2c://outlets` and `f2c://overview`.

## 4. Tool Inventory

### Read-Only Tools
| Tool Name | Allowed Roles | Description |
| :--- | :--- | :--- |
| `f2c_business_overview` | All staff (outlet-scoped) | 30-day sales, order funnel, inventory summary, and accessible outlets |
| `f2c_list_outlets` | All staff (outlet-scoped) | List outlets accessible to the caller |
| `f2c_list_products` | `SUPER_ADMIN`, `BUSINESS_OWNER`, `OUTLET_MANAGER`, `INVENTORY_STAFF`, `ORDER_STAFF` | Search products by `q` and/or `categoryId` |
| `f2c_list_categories` | Same as `f2c_list_products` | List category tree |
| `f2c_list_orders` | `SUPER_ADMIN`, `BUSINESS_OWNER`, `OUTLET_MANAGER`, `ORDER_STAFF`, `DISPATCHER` | Outlet-scoped order queue (`storeId` required) |
| `f2c_list_support_tickets` | `SUPER_ADMIN`, `BUSINESS_OWNER`, `OUTLET_MANAGER`, `ORDER_STAFF`, `SUPPORT_STAFF`, `SUPPORT_AGENT` | Staff support ticket queue |
| `f2c_list_audit_logs` | `SUPER_ADMIN`, `BUSINESS_OWNER`, `OUTLET_MANAGER` | Administrative audit logs (`storeId` required for `OUTLET_MANAGER`) |

### Gated Write Tools
Both write tools require `"confirmed": true` in `arguments` and record a forensic `AuditService` entry:
- `f2c_reply_support_ticket` (`ticketId`, `body`, `confirmed: true`) — Records `MCP_SUPPORT_REPLY`.
- `f2c_update_order_status` (`storeId`, `orderId`, `toStatus`, `note`, `confirmed: true`) — Records `MCP_ORDER_STATUS_UPDATED`.

## 5. Error Handling & Operational Deployment
- Unknown JSON-RPC methods return `-32601`; invalid protocol params return `-32602`; internal failures return `-32603`.
- Tool-level validation, confirmation-gate, or RBAC failures return a structured MCP tool result with `isError: true` so AI clients can recover or prompt for confirmation without crashing the session.
- Because MCP runs inside the Spring Boot backend container (`backend/Dockerfile`), it scales with the ECS Fargate service behind the ALB/WAF with zero extra infrastructure.
