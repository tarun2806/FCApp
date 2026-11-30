package com.farmers2customers.common.event;

import java.math.BigDecimal;

/**
 * Published once when a checkout placement commits. Consumed post-commit by
 * {@code TransactionalEmailListener} for the order-confirmation email.
 * Idempotent replays return before publication, so each order emits at most
 * one event.
 */
public record OrderPlacedEvent(Long userId, String orderNumber,
                               BigDecimal total, String currency) {
}
