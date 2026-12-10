package com.farmers2customers.common.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

/**
 * Per-event-type rollout flag: types listed in {@code f2c.events.outbox.types}
 * are persisted to the outbox; everything else keeps the legacy in-memory
 * {@code ApplicationEventPublisher} path. A type is never routed to both.
 */
class DomainEventsTest {

    record Ping(String value) {}

    private final OutboxEventRepository repository = mock(OutboxEventRepository.class);
    private final org.springframework.context.ApplicationEventPublisher publisher =
            mock(org.springframework.context.ApplicationEventPublisher.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void unlistedType_usesLegacyPublisher() {
        DomainEvents events = new DomainEvents(repository, publisher, objectMapper, "");
        events.emit(new OrderPlacedEvent(1L, "F2C-1", BigDecimal.TEN, "INR"), "ORDER", "F2C-1");
        verify(publisher).publishEvent(any(OrderPlacedEvent.class));
        verify(repository, never()).save(any());
    }

    @Test
    void listedType_persistsOutboxRow() {
        DomainEvents events = new DomainEvents(repository, publisher, objectMapper,
                "OrderPlacedEvent, Ping");
        events.emit(new OrderPlacedEvent(1L, "F2C-1", BigDecimal.TEN, "INR"), "ORDER", "F2C-1");
        verify(repository).save(any(OutboxEvent.class));
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    void outboxRow_carriesStableIdentityAndAggregate() {
        DomainEvents events = new DomainEvents(repository, publisher, objectMapper, "Ping");
        events.emit(new Ping("x"), "PING", "agg-1");
        var captor = org.mockito.ArgumentCaptor.forClass(OutboxEvent.class);
        verify(repository).save(captor.capture());
        OutboxEvent row = captor.getValue();
        assertThat(row.getEventType()).isEqualTo("Ping");
        assertThat(row.getAggregateType()).isEqualTo("PING");
        assertThat(row.getAggregateId()).isEqualTo("agg-1");
        assertThat(row.getEventId()).isNotBlank();
        assertThat(row.getStatus()).isEqualTo(OutboxEvent.PENDING);
        assertThat(row.getNextAttemptAt()).isAfterOrEqualTo(Instant.now().minusSeconds(5));
        assertThat(row.getPayload()).contains("\"x\"");
    }

    @Test
    void serializationFailure_fallsBackToPublisher() {
        // A mapper failure must not silently drop a committed event — the
        // legacy in-memory path is the safety net.
        tools.jackson.databind.ObjectMapper throwing = mock(ObjectMapper.class);
        org.mockito.Mockito.when(throwing.writeValueAsString(any()))
                .thenThrow(new RuntimeException("boom"));
        DomainEvents d2 = new DomainEvents(repository, publisher, throwing, "Unserializable");
        Object bad = new Object();
        d2.emit(bad, "X", "1");
        verify(publisher).publishEvent(bad);
        verify(repository, never()).save(any());
    }
}
