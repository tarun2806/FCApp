package com.farmers2customers.auth.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

/**
 * Honest-failure SMS sender for staging/prod while no DLT-registered provider
 * is configured (PBD-INT-002). Returns 503 rather than silently dropping OTPs.
 */
@Component
@Profile({"staging", "prod"})
@ConditionalOnProperty(name = "f2c.sms.provider", havingValue = "unavailable", matchIfMissing = true)
public class UnavailableOtpSender implements OtpSender {

    @Override
    public void sendOtp(String destination, String code) {
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE,
                "SMS delivery is not configured in this environment");
    }
}
