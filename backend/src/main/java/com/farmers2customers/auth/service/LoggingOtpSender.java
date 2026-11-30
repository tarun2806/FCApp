package com.farmers2customers.auth.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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
    private final boolean logCodes;

    public LoggingOtpSender(@Value("${F2C_DEV_OTP:off}") String devOtp) {
        this.logCodes = "on".equalsIgnoreCase(devOtp) || "true".equalsIgnoreCase(devOtp);
    }

    @Override
    public void sendOtp(String destination, String code) {
        if (logCodes) {
            // E2E/dev only (F2C_DEV_OTP=on): the code must appear in the log so
            // Playwright can complete the real OTP flow. Never enabled in prod.
            log.info("OTP send (dev): destination={} code={}", destination, code);
        } else {
            log.info("OTP send (dev): destination={} codeLength={}", destination, code.length());
        }
        lastCodes.put(destination, code);
    }

    /** Test hook: last OTP code sent to the destination, or null. */
    public String lastCodeFor(String destination) {
        return lastCodes.get(destination);
    }
}
