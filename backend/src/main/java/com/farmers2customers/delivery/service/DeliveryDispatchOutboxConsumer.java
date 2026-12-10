package com.farmers2customers.delivery.service;

import java.util.Set;

import org.springframework.stereotype.Component;

import com.farmers2customers.common.event.OrderStatusChangedEvent;
import com.farmers2customers.common.event.OutboxConsumer;
import com.farmers2customers.common.event.OutboxEvent;

import tools.jackson.databind.ObjectMapper;

/**
 * Outbox consumer for {@link OrderStatusChangedEvent} — the durable path for
 * delivery dispatch. Guarantees a committed PACKED/READY_FOR_DISPATCH
 * transition cannot permanently lose its dispatch trigger: the event row
 * survives a JVM crash and the relay redelivers until handled.
 *
 * <p>Duplicate-delivery safety comes from {@link DeliveryDispatchService}: a
 * live booking short-circuits dispatch, FAILED/declined attempts are persisted
 * per provider, and provider adapters carry their own idempotency keys. The
 * 10-minute dispatch-recovery sweep remains as the last-resort backstop for
 * events that exhaust outbox retries (DEAD).</p>
 */
@Component
public class DeliveryDispatchOutboxConsumer implements OutboxConsumer {

    private final DeliveryDispatchService dispatchService;
    private final ObjectMapper objectMapper;

    public DeliveryDispatchOutboxConsumer(DeliveryDispatchService dispatchService,
                                          ObjectMapper objectMapper) {
        this.dispatchService = dispatchService;
        this.objectMapper = objectMapper;
    }

    @Override
    public Set<String> eventTypes() {
        return Set.of("OrderStatusChangedEvent");
    }

    @Override
    public void consume(OutboxEvent event) throws Exception {
        OrderStatusChangedEvent statusEvent = objectMapper.readValue(
                event.getPayload(), OrderStatusChangedEvent.class);
        dispatchService.handleOrderStatusChanged(statusEvent);
    }
}
