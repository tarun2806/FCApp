package com.farmers2customers.auth.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * OTP challenge. The code is stored BCrypt-hashed — plaintext codes are never
 * persisted. Single-use via {@code consumedAt}; bounded attempts via
 * {@code attempts}/{@code maxAttempts}; short TTL via {@code expiresAt}.
 * {@code channel} is SMS or EMAIL; {@code identifier} is the destination
 * (E.164 phone or email address).
 */
@Entity
@Table(name = "otp_challenges")
public class OtpChallenge {

    public static final String PURPOSE_LOGIN = "LOGIN";
    public static final String CHANNEL_SMS = "SMS";
    public static final String CHANNEL_EMAIL = "EMAIL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 190)
    private String identifier;

    @Column(nullable = false, length = 10)
    private String channel = CHANNEL_SMS;

    @Column(nullable = false, length = 30)
    private String purpose = PURPOSE_LOGIN;

    @Column(name = "code_hash", nullable = false, length = 255)
    private String codeHash;

    @Column(nullable = false)
    private int attempts = 0;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "request_ip", length = 64)
    private String requestIp;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected OtpChallenge() {}

    public OtpChallenge(String identifier, String channel, String codeHash,
                        int maxAttempts, Instant expiresAt, String requestIp) {
        this.identifier = identifier;
        this.channel = channel;
        this.codeHash = codeHash;
        this.maxAttempts = maxAttempts;
        this.expiresAt = expiresAt;
        this.requestIp = requestIp;
    }

    public Long getId() { return id; }
    public String getIdentifier() { return identifier; }
    public String getChannel() { return channel; }
    public String getPurpose() { return purpose; }
    public String getCodeHash() { return codeHash; }
    public int getAttempts() { return attempts; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConsumedAt() { return consumedAt; }
    public String getRequestIp() { return requestIp; }
    public Instant getCreatedAt() { return createdAt; }

    public void incrementAttempts() { this.attempts++; }
    public void consume() { this.consumedAt = Instant.now(); }
    public boolean isUsable() {
        return consumedAt == null && attempts < maxAttempts && expiresAt.isAfter(Instant.now());
    }
}
