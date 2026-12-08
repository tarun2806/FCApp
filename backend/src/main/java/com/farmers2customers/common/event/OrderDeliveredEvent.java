package com.farmers2customers.common.event;

/**
 * Published once when an order transitions to DELIVERED. Consumed post-commit
 * by the delivery-feedback email listener, which sends the delivery
 * confirmation + feedback-request email to customers with a verified email.
 */
public record OrderDeliveredEvent(Long orderId, Long userId, String orderNumber) {
}
