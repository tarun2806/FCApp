package com.farmers2customers.common.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Async persistence half of {@link AuditService}: separate bean so the
 * {@code @Async}/{@code @Transactional(REQUIRES_NEW)} proxies actually apply
 * (self-invocation would bypass them). Failures are logged, never propagated.
 */
@Service
class AuditWriter {

    private static final Logger log = LoggerFactory.getLogger(AuditWriter.class);

    private final AuditLogRepository repository;

    AuditWriter(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void persist(AuditService.AuditEntry entry) {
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
            audit.setBeforeJson(entry.beforeJson());
            audit.setAfterJson(entry.afterJson());
            repository.save(audit);
        } catch (Exception e) {
            log.warn("Failed to write audit log for action {}", entry.action(), e);
        }
    }
}
