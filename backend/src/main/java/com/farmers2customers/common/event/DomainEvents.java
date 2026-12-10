package com.farmers2customers.common.event;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

/**
 * Single entry point for domain events. When the event's simple class name is
 * listed in {@code f2c.events.outbox.types}, the event is persisted to
 * {@code event_outbox} inside the caller's transaction (durable, relayed
 * asynchronously). Otherwise it falls back to the legacy in-memory
 * {@link ApplicationEventPublisher} path consumed by
 * {@code @TransactionalEventListener}s — this is the per-type rollout flag.
 *
 * A type must never be handled by both paths: the flag is checked once, at
 * publish time, inside the business transaction.
 */
@Component
public class DomainEvents {

    private final OutboxEventRepository outboxRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final Set<String> outboxTypes;

    public DomainEvents(OutboxEventRepository outboxRepository,
                        ApplicationEventPublisher eventPublisher,
                        ObjectMapper objectMapper,
                        @Value("${f2c.events.outbox.types:}") String outboxTypes) {
        this.outboxRepository = outboxRepository;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.outboxTypes = outboxTypes == null || outboxTypes.isBlank()
                ? Set.of()
                : Set.of(outboxTypes.split(","));
    }

    /**
     * Emits a domain event. Must be called inside the business transaction —
     * the outbox row commits or rolls back atomically with the state change.
     *
     * @param aggregateType coarse aggregate kind, e.g. "ORDER", "USER", "TICKET"
     * @param aggregateId   stable business identifier of the aggregate
     */
    public void emit(Object event, String aggregateType, String aggregateId) {
        String type = event.getClass().getSimpleName();
        if (!outboxTypes.contains(type)) {
            eventPublisher.publishEvent(event);
            return;
        }
        try {
            String payload = objectMapper.writeValueAsString(event);
            outboxRepository.save(OutboxEvent.pending(
                    UUID.randomUUID().toString(), type, aggregateType, aggregateId,
                    payload, Instant.now()));
        } catch (Exception e) {
            // Serialization failure must not silently drop a committed event —
            // fall back to the in-memory path rather than lose it entirely.
            eventPublisher.publishEvent(event);
        }
    }
}
