package com.farmers2customers.common.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
    record Unserializable(String value) {}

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
    void listedType_trimsWhitespaceAndIgnoresEmptyTokens() {
        DomainEvents events = new DomainEvents(repository, publisher, objectMapper,
                " , OrderPlacedEvent , ,  Ping , ");
        assertThat(events.getOutboxTypes()).containsExactlyInAnyOrder("OrderPlacedEvent", "Ping");

        events.emit(new Ping("ok"), "PING", "1");
        verify(repository).save(any(OutboxEvent.class));
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    void duplicateTypes_rejectedAtStartup() {
        assertThatThrownBy(() -> new DomainEvents(
                repository, publisher, objectMapper, "OrderPlacedEvent, OrderPlacedEvent"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("OrderPlacedEvent");
    }

    @Test
    void unknownEventType_inConfig_leavesKnownEventsOnLegacyPath() {
        DomainEvents events = new DomainEvents(
                repository, publisher, objectMapper, "UnknownFutureEvent");
        assertThat(events.getOutboxTypes()).containsExactly("UnknownFutureEvent");

        events.emit(new Ping("legacy"), "PING", "2");
        verify(publisher).publishEvent(any(Ping.class));
        verify(repository, never()).save(any());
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
    void serializationFailure_forOutboxType_throwsAndNeverFallsBackToPublisher() {
        ObjectMapper throwing = mock(ObjectMapper.class);
        org.mockito.Mockito.when(throwing.writeValueAsString(any()))
                .thenThrow(new RuntimeException("boom"));
        DomainEvents d2 = new DomainEvents(repository, publisher, throwing, "Unserializable");
        Unserializable bad = new Unserializable("x");

        assertThatThrownBy(() -> d2.emit(bad, "X", "1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unserializable");
        verify(publisher, never()).publishEvent(any());
        verify(repository, never()).save(any());
    }
}
