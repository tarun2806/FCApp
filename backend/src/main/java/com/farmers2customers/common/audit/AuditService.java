package com.farmers2customers.common.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.farmers2customers.common.security.SecurityProperties;
import com.farmers2customers.common.security.TrustedProxyMatcher;

import tools.jackson.databind.ObjectMapper;

/**
 * Writes audit records asynchronously in their own transaction so auditing
 * never fails or slows the originating business operation.
 * Never log secrets, tokens, passwords or OTP codes — detailsJson/before/after
 * must contain only non-sensitive context.
 *
 * Request context (client IP via trusted-proxy-aware X-Forwarded-For, and
 * User-Agent) is resolved on the CALLING thread — @Async workers cannot see
 * the servlet request — and merged into entries that did not set them
 * explicitly (e.g. auth flows pass their own values).
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditWriter writer;
    private final SecurityProperties securityProperties;
    private final ObjectMapper objectMapper;

    public AuditService(AuditWriter writer, SecurityProperties securityProperties,
                        ObjectMapper objectMapper) {
        this.writer = writer;
        this.securityProperties = securityProperties;
        this.objectMapper = objectMapper;
    }

    /** Enriches request context, then hands the row to the async writer. */
    public void record(AuditEntry entry) {
        writer.persist(enrich(entry));
    }

    /**
     * Convenience overload for mutations where before/after entity snapshots
     * matter: serializes both sides to JSON (nulls stay null).
     */
    public void recordChange(Long actorId, String actorType, String action, String entityType,
                             String entityId, Long storeId, Object before, Object after,
                             String detailsJson) {
        record(new AuditEntry(actorId, actorType, action, entityType, entityId, storeId,
                null, null, detailsJson, toJson(before), toJson(after)));
    }

    /** Convenience overload for the common auth-event case. */
    public void recordAuth(String action, Long actorId, String ipAddress, String userAgent, String detailsJson) {
        // details_json is a JSON column — wrap free-text detail safely.
        String safeDetails = detailsJson == null ? null
                : "{\"detail\":\"" + detailsJson.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
        record(new AuditEntry(actorId, "USER", action, "user", actorId == null ? null : String.valueOf(actorId),
                null, ipAddress, userAgent, safeDetails));
    }

    private AuditEntry enrich(AuditEntry e) {
        if (e.ipAddress() != null && e.userAgent() != null) {
            return e;
        }
        var attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes sra)) {
            return e;
        }
        jakarta.servlet.http.HttpServletRequest req = sra.getRequest();
        String ip = e.ipAddress();
        if (ip == null) {
            ip = clientIp(req);
        }
        String ua = e.userAgent();
        if (ua == null) {
            ua = req.getHeader("User-Agent");
        }
        if (ip == e.ipAddress() && ua == e.userAgent()) {
            return e;
        }
        return new AuditEntry(e.actorId(), e.actorType(), e.action(), e.entityType(), e.entityId(),
                e.storeId(), ip, ua, e.detailsJson(), e.beforeJson(), e.afterJson());
    }

    /**
     * X-Forwarded-For is honored only from configured trusted proxies —
     * same rule as RateLimitFilter, so audit/IP records cannot be spoofed.
     */
    private String clientIp(jakarta.servlet.http.HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (TrustedProxyMatcher.isTrusted(remote, securityProperties.getTrustedProxies())) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return remote;
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            log.warn("Audit snapshot serialization failed: {}", e.toString());
            return null;
        }
    }

    public record AuditEntry(Long actorId, String actorType, String action, String entityType,
                             String entityId, Long storeId, String ipAddress, String userAgent,
                             String detailsJson, String beforeJson, String afterJson) {
        /** Backwards-compatible 9-arg form — before/after snapshots default to null. */
        public AuditEntry(Long actorId, String actorType, String action, String entityType,
                          String entityId, Long storeId, String ipAddress, String userAgent,
                          String detailsJson) {
            this(actorId, actorType, action, entityType, entityId, storeId, ipAddress, userAgent,
                    detailsJson, null, null);
        }
    }
}
