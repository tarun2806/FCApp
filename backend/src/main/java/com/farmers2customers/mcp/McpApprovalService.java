package com.farmers2customers.mcp;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;

import tools.jackson.databind.ObjectMapper;

/**
 * Single-use, time-bounded human approval tokens for mutating MCP tools.
 * Tokens are bound to (staff userId, toolName, canonical SHA-256 arguments hash)
 * so an AI agent cannot self-approve via confirmed=true or replay/alter args.
 */
@Service
public class McpApprovalService {

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(5);
    private static final Set<String> WRITE_TOOLS = Set.of(
            "f2c_reply_support_ticket",
            "f2c_update_order_status"
    );

    public record ApprovalIssued(String approvalToken, String tool, Instant expiresAt) {}

    private record ApprovalRecord(Long userId, String tool, String argsHash, Instant expiresAt) {}

    private final ConcurrentHashMap<String, ApprovalRecord> approvals = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final ObjectMapper objectMapper;

    public McpApprovalService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ApprovalIssued issue(AppUserPrincipal principal, String tool, Map<String, Object> arguments) {
        return issueWithTtl(principal, tool, arguments, DEFAULT_TTL);
    }

    /** Package-private helper for testing custom TTL/expiry. */
    ApprovalIssued issueWithTtl(AppUserPrincipal principal, String tool, Map<String, Object> arguments, Duration ttl) {
        if (principal == null || principal.userId() == null) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "Staff authentication required");
        }
        if (tool == null || !WRITE_TOOLS.contains(tool)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Approval only applies to write tools");
        }
        pruneExpired();
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        Instant expiresAt = Instant.now().plus(ttl);
        approvals.put(token, new ApprovalRecord(principal.userId(), tool, hashArgs(arguments), expiresAt));
        return new ApprovalIssued(token, tool, expiresAt);
    }

    public void consume(AppUserPrincipal principal, String tool, Map<String, Object> arguments, String approvalToken) {
        if (approvalToken == null || approvalToken.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Tool " + tool + " requires a valid human approvalToken");
        }
        ApprovalRecord rec = approvals.get(approvalToken);
        if (rec == null) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "Invalid or already used approvalToken");
        }
        if (Instant.now().isAfter(rec.expiresAt())) {
            approvals.remove(approvalToken);
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "Human approvalToken has expired");
        }
        if (principal == null || !rec.userId().equals(principal.userId())) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "approvalToken belongs to a different staff user");
        }
        if (!rec.tool().equals(tool)) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "approvalToken does not match tool " + tool);
        }
        String actualHash = hashArgs(arguments);
        if (!rec.argsHash().equals(actualHash)) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "approvalToken does not match operation arguments");
        }
        // Single-use: atomic remove on exact match
        if (approvals.remove(approvalToken, rec) == false) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "approvalToken has already been consumed");
        }
    }

    private String hashArgs(Map<String, Object> arguments) {
        TreeMap<String, Object> canonical = new TreeMap<>();
        if (arguments != null) {
            for (Map.Entry<String, Object> entry : arguments.entrySet()) {
                String k = entry.getKey();
                if ("approvalToken".equals(k) || "confirmed".equals(k)) {
                    continue;
                }
                canonical.put(k, entry.getValue());
            }
        }
        try {
            byte[] json = objectMapper.writeValueAsBytes(canonical);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(json);
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to hash MCP approval arguments", e);
        }
    }

    private void pruneExpired() {
        Instant now = Instant.now();
        approvals.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt()));
    }
}
