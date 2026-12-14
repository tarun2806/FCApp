package com.farmers2customers.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;

import tools.jackson.databind.ObjectMapper;

/**
 * JSON-RPC 2.0 MCP protocol dispatcher for Farmers2Customers.
 */
@Service
public class McpServerService {

    private static final Logger log = LoggerFactory.getLogger(McpServerService.class);
    private static final String PROTOCOL_VERSION = "2025-03-26";

    private final McpToolRegistry registry;
    private final ObjectMapper objectMapper;

    public McpServerService(McpToolRegistry registry, ObjectMapper objectMapper) {
        this.registry = registry;
        this.objectMapper = objectMapper;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> handle(AppUserPrincipal principal, Map<String, Object> request) {
        if (request == null) {
            return errorResponse(null, -32600, "Invalid Request");
        }
        Object id = request.get("id");
        Object methodObj = request.get("method");
        String method = methodObj == null ? "" : methodObj.toString();
        if (method.isBlank()) {
            return errorResponse(id, -32600, "Invalid Request: method is required");
        }
        Map<String, Object> params = request.get("params") instanceof Map<?, ?> m
                ? (Map<String, Object>) m
                : Map.of();

        try {
            if (principal == null || principal.userId() == null || "CUSTOMER".equalsIgnoreCase(principal.userType())) {
                throw ApiException.forbidden(ErrorCode.FORBIDDEN, "Staff access required");
            }
            Object result;
            switch (method) {
                case "initialize" -> result = Map.of(
                        "protocolVersion", PROTOCOL_VERSION,
                        "capabilities", Map.of(
                                "tools", Map.of("listChanged", false),
                                "resources", Map.of("subscribe", false, "listChanged", false)),
                        "serverInfo", Map.of(
                                "name", "farmers2customers-mcp",
                                "version", "1.0.0"));
                case "notifications/initialized", "ping" -> result = Map.of();
                case "tools/list" -> result = Map.of(
                        "tools", registry.listToolsFor(principal).stream()
                                .map(t -> Map.of(
                                        "name", t.name(),
                                        "description", t.description(),
                                        "inputSchema", t.inputSchema(),
                                        "annotations", Map.of("readOnlyHint", t.readOnly())))
                                .toList());
                case "tools/call" -> result = callTool(principal, params);
                case "resources/list" -> result = Map.of("resources", registry.listResourcesFor(principal));
                case "resources/read" -> result = readResource(principal, params);
                default -> {
                    return errorResponse(id, -32601, "Method not found: " + method);
                }
            }
            return okResponse(id, result);
        } catch (ApiException e) {
            if ("tools/call".equals(method)) {
                return okResponse(id, Map.of(
                        "isError", true,
                        "content", List.of(Map.of("type", "text", "text", e.getMessage()))));
            }
            return errorResponse(id, -32602, e.getMessage());
        } catch (Exception e) {
            log.error("MCP execution failed for method={}", method, e);
            return errorResponse(id, -32603, "Internal MCP error");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> callTool(AppUserPrincipal principal, Map<String, Object> params) throws Exception {
        Object nameObj = params.get("name");
        if (nameObj == null || nameObj.toString().isBlank()) {
            return Map.of(
                    "isError", true,
                    "content", List.of(Map.of("type", "text", "text", "Tool name is required")));
        }
        Map<String, Object> args = params.get("arguments") instanceof Map<?, ?> m
                ? (Map<String, Object>) m
                : Map.of();
        Object result = registry.executeTool(principal, nameObj.toString(), args);
        String json = objectMapper.writeValueAsString(result);
        return Map.of(
                "isError", false,
                "content", List.of(Map.of("type", "text", "text", json)));
    }

    private Map<String, Object> readResource(AppUserPrincipal principal, Map<String, Object> params) throws Exception {
        Object uriObj = params.get("uri");
        String uri = uriObj == null ? "" : uriObj.toString();
        Object data = registry.readResource(principal, uri);
        String json = objectMapper.writeValueAsString(data);
        return Map.of("contents", List.of(Map.of(
                "uri", uri,
                "mimeType", "application/json",
                "text", json)));
    }

    private static Map<String, Object> okResponse(Object id, Object result) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("jsonrpc", "2.0");
        res.put("id", id);
        res.put("result", result);
        return res;
    }

    private static Map<String, Object> errorResponse(Object id, int code, String message) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("jsonrpc", "2.0");
        res.put("id", id);
        res.put("error", Map.of("code", code, "message", message));
        return res;
    }
}
