package com.farmers2customers.common.event;

import java.time.Instant;

import tools.jackson.databind.JsonNode;

/**
 * Versioned envelope delivered to external automation orchestrators (n8n).
 * Carries the minimum routing metadata plus the domain-event payload; the
 * payload is the serialized domain record and may contain customer PII —
 * receivers must treat it as sensitive and must not log it wholesale.
 *
 * <p>{@code deliveryId} equals the outbox {@code eventId}: it is the
 * idempotency key receivers must dedupe on (outbox delivery is at-least-once).</p>
 */
public record AutomationEnvelope(
        String deliveryId,
        String eventId,
        String eventType,
        int schemaVersion,
        String aggregateType,
        String aggregateId,
        Instant occurredAt,
        String correlationId,
        String causationId,
        JsonNode payload) {

    public static final int SCHEMA_VERSION = 1;

    public static AutomationEnvelope from(OutboxEvent event, JsonNode payload) {
        return new AutomationEnvelope(
                event.getEventId(),
                event.getEventId(),
                event.getEventType(),
                SCHEMA_VERSION,
                event.getAggregateType(),
                event.getAggregateId(),
                event.getOccurredAt(),
                null,
                null,
                payload);
    }
}
