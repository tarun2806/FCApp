package com.farmers2customers.common.audit;

import java.time.Instant;

/**
 * Admin-facing audit row with human-readable actor/store names resolved
 * server-side, so the UI never has to render raw "USER 6" / "store #2".
 */
public record AuditLogResponse(
        Long id,
        Long actorId,
        String actorName,
        String actorType,
        String action,
        String entityType,
        String entityId,
        Long storeId,
        String storeName,
        String ipAddress,
        String userAgent,
        String detailsJson,
        String beforeJson,
        String afterJson,
        Instant createdAt) {
}
