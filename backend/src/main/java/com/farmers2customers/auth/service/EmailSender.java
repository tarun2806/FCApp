package com.farmers2customers.auth.service;

/**
 * Transactional email transport. Implementations:
 * {@link SesEmailSender} (AWS SES, staging/prod), {@link LoggingEmailSender}
 * (dev/test — captures messages for assertions), and an honest-failure stub
 * when no provider is configured.
 * Message bodies may contain OTP codes — implementations must never log them.
 */
public interface EmailSender {

    void send(Message message);

    record Message(String to, String subject, String textBody, String replyTo) {

        public static Message of(String to, String subject, String textBody) {
            return new Message(to, subject, textBody, null);
        }

        public static Message replyTo(String to, String subject, String textBody, String replyTo) {
            return new Message(to, subject, textBody, replyTo);
        }
    }
}
