package com.farmers2customers.auth.service;

/**
 * SMS OTP delivery transport (Indian DLT-registered route). No live provider
 * is wired until DLT registration + provider onboarding complete
 * (PBD-INT-002); dev/test uses {@link LoggingOtpSender} which captures codes
 * for test assertions, and staging/prod fails honestly with 503.
 */
public interface OtpSender {

    void sendOtp(String destination, String code);
}
