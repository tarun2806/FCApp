package com.farmers2customers.notification.email;

import java.util.Set;

import org.springframework.stereotype.Component;

import com.farmers2customers.common.event.CustomerRegisteredEvent;
import com.farmers2customers.common.event.OrderDeliveredEvent;
import com.farmers2customers.common.event.OrderPlacedEvent;
import com.farmers2customers.common.event.OutboxConsumer;
import com.farmers2customers.common.event.OutboxEvent;
import com.farmers2customers.common.event.SupportReplyEvent;

import tools.jackson.databind.ObjectMapper;

/**
 * Outbox consumer for transactional email events. Delegates to the same
 * synchronous handler bodies used by the legacy
 * {@code @TransactionalEventListener} path, so behavior is identical whichever
 * mechanism delivered the event. Delivery is at-least-once: the email senders
 * are invoked again on redelivery — see handler javadoc for idempotency notes.
 */
@Component
public class TransactionalEmailOutboxConsumer implements OutboxConsumer {

    private final TransactionalEmailListener emailListener;
    private final DeliveryFeedbackEmailListener feedbackListener;
    private final ObjectMapper objectMapper;

    public TransactionalEmailOutboxConsumer(TransactionalEmailListener emailListener,
                                            DeliveryFeedbackEmailListener feedbackListener,
                                            ObjectMapper objectMapper) {
        this.emailListener = emailListener;
        this.feedbackListener = feedbackListener;
        this.objectMapper = objectMapper;
    }

    @Override
    public Set<String> eventTypes() {
        return Set.of("OrderPlacedEvent", "CustomerRegisteredEvent",
                "SupportReplyEvent", "OrderDeliveredEvent");
    }

    @Override
    public void consume(OutboxEvent event) throws Exception {
        switch (event.getEventType()) {
            case "OrderPlacedEvent" -> emailListener.handleOrderPlaced(
                    objectMapper.readValue(event.getPayload(), OrderPlacedEvent.class));
            case "CustomerRegisteredEvent" -> emailListener.handleCustomerRegistered(
                    objectMapper.readValue(event.getPayload(), CustomerRegisteredEvent.class));
            case "SupportReplyEvent" -> emailListener.handleSupportReply(
                    objectMapper.readValue(event.getPayload(), SupportReplyEvent.class));
            case "OrderDeliveredEvent" -> feedbackListener.handleOrderDelivered(
                    objectMapper.readValue(event.getPayload(), OrderDeliveredEvent.class));
            default -> throw new IllegalArgumentException(
                    "Unhandled event type " + event.getEventType());
        }
    }
}
