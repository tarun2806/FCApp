package com.farmers2customers.notification.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.farmers2customers.common.event.OrderDeliveredEvent;
import com.farmers2customers.order.service.DeliveryFeedbackService;

/**
 * Sends the post-delivery email (delivery confirmation + secure feedback
 * link) asynchronously after the delivery transition commits. All
 * eligibility, dedupe, and send-status tracking lives in
 * {@link DeliveryFeedbackService}.
 */
@Component
public class DeliveryFeedbackEmailListener {

    private static final Logger log = LoggerFactory.getLogger(DeliveryFeedbackEmailListener.class);

    private final DeliveryFeedbackService deliveryFeedbackService;

    public DeliveryFeedbackEmailListener(DeliveryFeedbackService deliveryFeedbackService) {
        this.deliveryFeedbackService = deliveryFeedbackService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderDelivered(OrderDeliveredEvent event) {
        handleOrderDelivered(event);
    }

    /** Synchronous body — also invoked by the transactional-outbox consumer. */
    public void handleOrderDelivered(OrderDeliveredEvent event) {
        try {
            deliveryFeedbackService.handleOrderDelivered(event.orderId());
        } catch (Exception e) {
            // Never let a feedback-email failure affect the order flow; the
            // feedback row (if created) records FAILED for later inspection.
            log.warn("Delivery feedback handling failed for order {}: {}",
                    event.orderNumber(), e.getMessage());
        }
    }
}
