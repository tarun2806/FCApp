package com.farmers2customers.auth.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Dev/test OTP sender: logs the destination and stores the last code per
 * destination so integration tests can complete the OTP flow. Never enabled
 * in staging/prod.
 */
@Component
@Profile("!staging & !prod")
public class LoggingOtpSender implements OtpSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingOtpSender.class);

    private final Map<String, String> lastCodes = new ConcurrentHashMap<>();

    @Override
    public void sendOtp(String destination, String code) {
        // OTP codes are secrets — log only that a send happened, not the code.
        log.info("OTP send (dev): destination={} codeLength={}", destination, code.length());
        lastCodes.put(destination, code);
    }

    /** Test hook: last OTP code sent to the destination, or null. */
    public String lastCodeFor(String destination) {
        return lastCodes.get(destination);
    }
}
