package com.farmers2customers.common.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import tools.jackson.databind.ObjectMapper;

class DomainEventsTest {

    record SampleEvent(String reference) {}

    @Test
    void configuredTypeIsWrittenToOutboxInsteadOfPublishedInMemory() {
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        DomainEvents events = new DomainEvents(repository, publisher, new ObjectMapper(), "SampleEvent");
        SampleEvent event = new SampleEvent("order-123");

        events.emit(event, "ORDER", "order-123");

        verify(repository).save(argThat((OutboxEvent row) ->
                "SampleEvent".equals(row.getEventType())
                        && "ORDER".equals(row.getAggregateType())
                        && "order-123".equals(row.getAggregateId())
                        && row.getPayload().contains("order-123")));
        verifyNoInteractions(publisher);
    }

    @Test
    void unconfiguredTypeUsesLegacyApplicationEventPublisherOnly() {
        OutboxEventRepository repository = mock(OutboxEventRepository.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        DomainEvents events = new DomainEvents(repository, publisher, new ObjectMapper(), "");
        SampleEvent event = new SampleEvent("order-456");

        events.emit(event, "ORDER", "order-456");

        verify(publisher).publishEvent(event);
        verifyNoInteractions(repository);
    }

    @Test
    void configuredTypesAreTrimmedAndDuplicateNamesAreRejected() {
        assertThat(DomainEvents.parseOutboxTypes(" SampleEvent, OrderStatusChangedEvent "))
                .containsExactlyInAnyOrder("SampleEvent", "OrderStatusChangedEvent");

        assertThatThrownBy(() -> DomainEvents.parseOutboxTypes("SampleEvent, SampleEvent"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate outbox event type");
    }
}
