package com.farmers2customers.common.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes audit records asynchronously in their own transaction so auditing
 * never fails or slows the originating business operation.
 * Never log secrets, tokens, passwords or OTP codes — detailsJson must contain
 * only non-sensitive context.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditEntry entry) {
        try {
            AuditLog audit = new AuditLog(entry.action());
            audit.setActorId(entry.actorId());
            audit.setActorType(entry.actorType() == null ? "USER" : entry.actorType());
            audit.setEntityType(entry.entityType());
            audit.setEntityId(entry.entityId());
            audit.setStoreId(entry.storeId());
            audit.setIpAddress(entry.ipAddress());
            audit.setUserAgent(entry.userAgent());
            audit.setDetailsJson(entry.detailsJson());
            repository.save(audit);
        } catch (Exception e) {
            log.warn("Failed to write audit log for action {}", entry.action(), e);
        }
    }

    /** Convenience overload for the common auth-event case. */
    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAuth(String action, Long actorId, String ipAddress, String userAgent, String detailsJson) {
        // details_json is a JSON column — wrap free-text detail safely.
        String safeDetails = detailsJson == null ? null
                : "{\"detail\":\"" + detailsJson.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
        record(new AuditEntry(actorId, "USER", action, "user", actorId == null ? null : String.valueOf(actorId),
                null, ipAddress, userAgent, safeDetails));
    }

    public record AuditEntry(Long actorId, String actorType, String action, String entityType,
                             String entityId, Long storeId, String ipAddress, String userAgent,
                             String detailsJson) {}
}
