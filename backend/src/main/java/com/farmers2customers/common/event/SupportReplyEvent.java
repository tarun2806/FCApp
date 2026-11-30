package com.farmers2customers.common.event;

/**
 * Published when support staff replies to a customer ticket. Consumed
 * post-commit by {@code TransactionalEmailListener} for the reply
 * notification email (verified-email customers only).
 */
public record SupportReplyEvent(Long customerUserId, Long ticketId) {
}
