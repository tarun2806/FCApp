package com.farmers2customers.auth.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

/**
 * Honest-failure email sender for staging/prod when
 * {@code f2c.email.provider} is not {@code ses}. Returns 503 rather than
 * silently dropping transactional mail.
 */
@Component
@Profile({"staging", "prod"})
@ConditionalOnProperty(name = "f2c.email.provider", havingValue = "unavailable", matchIfMissing = true)
public class UnavailableEmailSender implements EmailSender {

    @Override
    public void send(Message message) {
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE,
                "Email delivery is not configured in this environment");
    }
}
