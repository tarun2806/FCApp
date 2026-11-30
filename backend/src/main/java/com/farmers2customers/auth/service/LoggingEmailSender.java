package com.farmers2customers.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Dev/test email sender: captures the last message per recipient for test
 * assertions and logs only metadata (never bodies — they may carry OTP codes).
 * Never enabled in staging/prod.
 */
@Component
@Profile("!staging & !prod")
public class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

    private final java.util.Map<String, Message> lastMessages = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public void send(Message message) {
        log.info("Email send (dev): to={} subject={}", message.to(), message.subject());
        lastMessages.put(message.to(), message);
    }

    /** Test hook: last message sent to the address, or null. */
    public Message lastMessageFor(String to) {
        return lastMessages.get(to);
    }
}
