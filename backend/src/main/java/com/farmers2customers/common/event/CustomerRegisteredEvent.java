package com.farmers2customers.common.event;

/**
 * Published after a customer account is first created via OTP verification.
 * Consumed post-commit by {@code TransactionalEmailListener} for the welcome
 * email. {@code channel} is the verification channel (SMS or EMAIL).
 */
public record CustomerRegisteredEvent(Long userId, String channel) {
}
