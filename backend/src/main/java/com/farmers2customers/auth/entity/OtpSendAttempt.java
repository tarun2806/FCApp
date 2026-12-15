package com.farmers2customers.auth.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One row per OTP send attempt (CRM-40). The health sweep counts failures
 * in a trailing window and raises an ops alert past the threshold.
 */
@Entity
@Table(name = "otp_send_attempts")
public class OtpSendAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String channel;

    @Column(nullable = false)
    private boolean success;

    @Column(length = 255)
    private String error;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected OtpSendAttempt() {}

    public static OtpSendAttempt of(String channel, boolean success, String error) {
        OtpSendAttempt a = new OtpSendAttempt();
        a.channel = channel;
        a.success = success;
        a.error = error == null ? null : error.substring(0, Math.min(error.length(), 255));
        return a;
    }

    public String getChannel() { return channel; }
    public boolean isSuccess() { return success; }
}
